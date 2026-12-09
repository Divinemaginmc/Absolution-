#!/usr/bin/env python3
# MAGIN X phone-control MCP server. Pure Python stdlib (no pip installs — pydantic doesn't build on Termux).
# Runs in Termux, drives THIS phone over wireless debugging (adb). Every action tool answers with the FRESH
# screen state, so MAGIN X does Look -> Act -> Verify in one round-trip per action (fast, no lag).
# MAGIN X installs this to ~/.maginx/phone-mcp.py and starts it as an MCP server (bridge /mcp/start).

import base64
import fcntl
import json
import os
import re
import secrets
import select
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from urllib.parse import quote
import urllib.request

HOME = os.path.expanduser("~")
CONF = os.path.join(HOME, ".maginx", "phone.json")
STOP_FILE = os.path.join(HOME, ".maginx", "phone-stopped")
SCOPE_FILE = os.path.join(HOME, ".maginx", "phone-app-scope")
_scope_mode = False
_scope_selected = None
_scope_stamp = None
_paused_scope = None

class ScopeError(Exception):
    pass

def scoped_package():
    try:
        with open(SCOPE_FILE) as f:
            pkg = f.read(200).splitlines()[0].strip()
        if re.fullmatch(r"[A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)+", pkg):
            return pkg
    except (OSError, IndexError):
        pass
    return None

def scope_stamp():
    try:
        with open(SCOPE_FILE) as f:
            return f.read(200)
    except OSError:
        return None

def foreground_package():
    # Only focused window, never a substring search or a stale accessibility event.
    out = sh("dumpsys window | grep -E 'mCurrentFocus' | head -1", timeout=10)
    m = re.search(r"\s([A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)+)/[A-Za-z0-9_.$]+", out or "")
    return m.group(1) if m else None

def require_scope(focus=True):
    if not _scope_mode:
        return None
    global _paused_scope
    target = _scope_selected
    if not target:
        raise ScopeError("No app selected. Ask MAGIN X to open a specific app first.")
    if _paused_scope == _scope_stamp and _scope_stamp is not None:
        raise ScopeError("App control is paused after focus was lost. Ask again to resume the selected app.")
    if scoped_package() != target or scope_stamp() != _scope_stamp:
        _paused_scope = _scope_stamp
        raise ScopeError("App selection changed during this action; control paused.")
    if focus:
        actual = foreground_package()
        if actual != target:
            _paused_scope = _scope_stamp
            raise ScopeError("App control paused: target " + target + "; focused app " + (actual or "unknown") +
                             ". Return to the target app or explicitly request another app; no further action was taken.")
    return target

DUMP = "/sdcard/mx_screen.xml"

KEYCODES = {"home": "3", "back": "4", "enter": "66", "tab": "61", "vol_up": "24", "vol_down": "25", "power": "26"}
DUMP_PLAIN = "uiautomator dump " + DUMP + " >/dev/null 2>&1 && cat " + DUMP
# --compressed skips insignificant nodes: a faster dump AND fewer lines to parse.
DUMP_CMD = "uiautomator dump --compressed " + DUMP + " >/dev/null 2>&1 && cat " + DUMP
ALIASES = {
    "google": "com.google.android.googlequicksearchbox", "instagram": "com.instagram.android", "insta": "com.instagram.android",
    "whatsapp": "com.whatsapp", "youtube": "com.google.android.youtube", "chrome": "com.android.chrome",
    "gmail": "com.google.android.gm", "settings": "com.android.settings", "camera": "com.android.camera2",
    "telegram": "org.telegram.messenger", "facebook": "com.facebook.katana",
    "x": "com.twitter.android", "twitter": "com.twitter.android", "tiktok": "com.zhiliaoapp.musically",
    "spotify": "com.spotify.music", "maps": "com.google.android.apps.maps", "play": "com.android.vending",
    "files": "com.google.android.documentsui", "phone": "com.android.dialer", "messages": "com.google.android.apps.messaging",
}

# ------------------------------------------------------------------ adb plumbing
# Speed: every extra `adb` spawn costs 0.2-0.5 s, so each tool call must use exactly ONE. The device check and
# the screen size are cached in this process (they don't change while the phone stays connected).

_dev_ok_until = 0.0
_screen = None
_kb = None

def run(args, timeout=20):
    try:
        r = subprocess.run(args, capture_output=True, timeout=timeout)
        return (r.stdout or b"").decode("utf-8", "replace").strip()
    except Exception as e:
        return ""

def load_port():
    try:
        with open(CONF) as f:
            return str(json.load(f).get("port") or "")
    except Exception:
        return ""

# ------------------------------------------------------------------ optional external ARTEMIS screen reader
# ARTEMIS is a separate app; it is never installed or enabled here. Once the user enables it in Android
# and opts in to MAGIN X's Phone settings, its authenticated loopback API may supply the UI hierarchy.
# Gestures and typing still use the existing ADB path. If the helper fails, ADB remains the fallback.

ARTEMIS_URL = "http://127.0.0.1:18888"
ARTEMIS_TOKEN_FILE = os.path.join(HOME, ".maginx", "artemis-token")
ARTEMIS_LOCK_FILE = os.path.join(HOME, ".maginx", "artemis-token.lock")
_artemis_token = None
_artemis_retry_at = 0.0


def artemis_enabled():
    try:
        with open(CONF) as f:
            return json.load(f).get("artemis_enabled") is True
    except (OSError, ValueError, TypeError):
        return False


def artemis_http(path, token=None, timeout=2):
    headers = {"X-Artemis-Token": token} if token else {}
    req = urllib.request.Request(ARTEMIS_URL + path, headers=headers)
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        raw = resp.read(2_000_001)
    if len(raw) > 2_000_000:
        raise ValueError("helper response too large")
    return raw


def artemis_ping(token=None):
    p = json.loads(artemis_http("/ping", token))
    if p.get("service") != "ArtemisAccessibilityService" or p.get("protocol_version") != 2:
        raise ValueError("unrecognized helper")
    return p


def artemis_auth():
    """Reuse our private token; never replace another client's live helper session."""
    global _artemis_token
    os.makedirs(os.path.dirname(ARTEMIS_TOKEN_FILE), mode=0o700, exist_ok=True)
    flags = os.O_RDWR | os.O_CREAT | getattr(os, "O_NOFOLLOW", 0)
    lockfd = os.open(ARTEMIS_LOCK_FILE, flags, 0o600)
    try:
        fcntl.flock(lockfd, fcntl.LOCK_EX)
        token = _artemis_token
        if not token:
            try:
                with open(ARTEMIS_TOKEN_FILE) as f:
                    candidate = f.read(200).strip()
                token = candidate if re.fullmatch(r"[0-9a-f]{64}", candidate) else None
            except OSError:
                token = None
        state = artemis_ping(token)
        if state.get("authenticated") and token:
            _artemis_token = token
            return token
        if state.get("token_set"):
            return None  # Another Artemis client owns it; do not take over.
        if not token:
            token = secrets.token_hex(32)
        # Write the private token before pushing it so a later process can reattach safely.
        flags = os.O_WRONLY | os.O_CREAT | os.O_TRUNC | getattr(os, "O_NOFOLLOW", 0)
        fd = os.open(ARTEMIS_TOKEN_FILE, flags, 0o600)
        with os.fdopen(fd, "w") as f:
            os.fchmod(f.fileno(), 0o600)
            f.write(token)
        r = subprocess.run(["adb", "shell", "am", "broadcast", "-n", "com.artemis.helper/.TokenReceiver",
                            "-a", "com.artemis.helper.SET_TOKEN", "--es", "token", token],
                           capture_output=True, timeout=10)
        if r.returncode != 0 or not artemis_ping(token).get("authenticated"):
            return None
        _artemis_token = token
        return token
    finally:
        fcntl.flock(lockfd, fcntl.LOCK_UN)
        os.close(lockfd)


def artemis_screen():
    global _artemis_retry_at
    if not artemis_enabled() or time.monotonic() < _artemis_retry_at:
        return None
    try:
        start = time.monotonic()
        token = artemis_auth()
        if not token:
            _artemis_retry_at = time.monotonic() + 10
            return None
        xml = artemis_http("/dump_xml", token, timeout=4)
        root = ET.fromstring(xml)
        if root.tag != "hierarchy":
            return None
        lines = xml_to_lines(xml)
        if not lines:
            return None
        return lines, "[ARTEMIS %dms]" % int((time.monotonic() - start) * 1000)
    except (OSError, ValueError, TypeError, ET.ParseError, subprocess.SubprocessError):
        _artemis_retry_at = time.monotonic() + 10
        return None

# Legacy hook for existing installations. The current APK has no in-app accessibility service.

def agent(op, data=None, timeout=3):
    """One call into the app's Agent Service → dict, or None when unavailable (then adb handles it)."""
    try:
        with open(CONF) as f:
            conf = json.load(f)
        k, p = conf.get("agent_key"), conf.get("agent_port")
        if not k or not p:
            return None
        req = urllib.request.Request(
            "http://127.0.0.1:%d/%s" % (int(p), op),
            data=json.dumps(data or {}).encode("utf-8"),
            headers={"Content-Type": "application/json", "X-MX-Key": str(k)})
        r = json.loads(urllib.request.urlopen(req, timeout=timeout).read().decode("utf-8", "replace"))
        return r if r.get("ok") else None
    except Exception:
        return None

def ms_tag(r):
    return "[a11y %dms]" % int(r.get("ms", 0)) if r else "[adb]"

def device_lines():
    out = run(["adb", "devices"])
    return [l for l in out.splitlines() if l.endswith("\tdevice")]

def lost(out):
    """A tool result that means the connection died (clear the cache so the next call reconnects)."""
    global _dev_ok_until
    low = (out or "").lower()
    if "device offline" in low or "device not found" in low or "no devices" in low or "closed" in low or "error: " in low[:20]:
        _dev_ok_until = 0.0
        return True
    return False

def ensure():
    """Connected (cached for a minute), or connect once from the saved port. Error string or None."""
    global _dev_ok_until
    if os.path.exists(STOP_FILE):
        return "Phone control stopped. Tap Connect in MAGIN X to resume."
    if time.time() < _dev_ok_until:
        return None
    if device_lines():
        _dev_ok_until = time.time() + 60
        return None
    port = load_port()
    if not port:
        return "Not connected. Open MAGIN X /termux > Phone and tap Connect (wireless debugging must be on)."
    run(["adb", "connect", "127.0.0.1:" + port], timeout=12)
    if not device_lines():
        return ("Couldn't connect to 127.0.0.1:" + port + ". Wireless debugging is probably off, or its port "
                "changed: open Developer options > Wireless debugging, check the port, and tap Connect again.")
    _dev_ok_until = time.time() + 60
    return None

def sh(script, timeout=25):
    """One round-trip with the whole script over the PERSISTENT shell (a real user's phone responds instantly —
    ~3 ms transport instead of ~60+ ms for a fresh adb spawn). Falls back to a one-shot adb call on anything
    suspicious (timeout, broken pipe), so a stale stream can never poison an answer."""
    got = session.ask(script, timeout)
    out = got[0] if got is not None else run(["adb", "shell", script], timeout=timeout)
    lost(out)
    return out

class Session:
    """One long-lived `adb shell` with a marker protocol. Multi-line scripts are never sent through it."""
    def __init__(self):
        self.p = None

    def _start(self):
        try:
            self.p = subprocess.Popen(["adb", "shell"], stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                      stderr=subprocess.STDOUT)
        except Exception:
            self.p = None

    def ask(self, script, timeout=25):
        if "\n" in script:
            return None
        if self.p is None or self.p.poll() is not None:
            self._start()
        if self.p is None:
            return None
        mark = "MXZ%d" % (os.getpid() % 899989 + 10)
        try:
            self.p.stdin.write((script + "; echo " + mark + ":$?\n").encode())
            self.p.stdin.flush()
        except Exception:
            self.kill()
            return None
        buf = b""
        end = time.time() + timeout
        while time.time() < end:
            r, _, _ = select.select([self.p.stdout], [], [], 0.25)
            if not r:
                continue
            chunk = os.read(self.p.stdout.fileno(), 65536)
            if not chunk:
                break
            buf += chunk
            text = buf.decode("utf-8", "replace")
            i = text.rfind(mark + ":")
            if i >= 0:
                j = text.find("\n", i)
                if j >= 0:
                    return text[:i].rstrip("\r"), text[i + len(mark) + 1:j].strip()
        self.kill()
        return None

    def kill(self):
        if self.p:
            try:
                self.p.kill()
            except Exception:
                pass
        self.p = None

session = Session()

# ------------------------------------------------------------------ screen reading

LINE_RX = re.compile(r"^\[([TC])\] '(.*)' \((-?\d+),(-?\d+)\)$")

def xml_to_lines(xml_text, cap=60):
    """The uiautomator XML → the same [T]/[C] 'label' (x,y) lines the Agent Service produces."""
    try:
        root = ET.fromstring(xml_text)
    except Exception:
        return None
    out = []
    target = _scope_selected if _scope_mode else None
    for n in root.iter("node"):
        text = (n.get("text") or "").strip()
        desc = (n.get("content-desc") or "").strip()
        label = text or desc
        if _scope_mode and (n.get("package") != target or n.get("password") == "true"):
            continue
        if not label:
            continue
        m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", n.get("bounds") or "")
        if not m:
            continue
        x = (int(m.group(1)) + int(m.group(3))) // 2
        y = (int(m.group(2)) + int(m.group(4))) // 2
        tag = "C" if n.get("clickable") == "true" else "T"
        label = label.replace("\n", " ")[:60]
        out.append("[" + tag + "] '" + label + "' (" + str(x) + "," + str(y) + ")")
        if len(out) >= cap:
            break
    return out

def finish_lines(lines):
    """The shared post-processing: caps + the loud half-drawn-screen warning (taps here are random clicks)."""
    lines = (lines or [])[:60]
    if not lines:
        return ("(the screen has no readable text — it may be an image, a lock screen, or still loading; "
                "wait_seconds 1 and read_screen again — do NOT tap guessed coordinates)")
    if len(lines) < 3:
        lines.append("(the screen looks half-drawn or still loading: wait_seconds 1 and read_screen again — "
                     "do NOT tap guessed coordinates)")
    return "\n".join(lines)[:1400]

def parse_screen(xml_text, cap=60):
    if xml_text is None:
        return ("Could not read the screen (the system refused the dump). wait_seconds 1 and read_screen again — "
                "do NOT tap guessed coordinates.")
    return finish_lines(xml_to_lines(xml_text, cap))

def read_screen_text():
    """The screen, readable: the a11y fast path first, an empty/half-drawn screen gets one more try (the app is
    still animating), so the AI never plans taps against a splash screen (that was the 30 s of random clicking).
    Every answer carries its path+time tag, so the user sees which path each step took."""
    target = require_scope()
    lines, via = raw_lines()
    require_scope()
    text = finish_lines(lines)
    junk = "still loading" in text or "no readable text" in text or "Could not read" in text
    if via == "[adb]" and junk:
        time.sleep(0.7)
        text = parse_screen(sh(DUMP_CMD))
        via = "[adb re-dump]"
    elif junk and via != "[adb]" and not via.startswith("[ARTEMIS"):
        # A legacy in-app agent can get an ADB second opinion.
        text = parse_screen(sh(DUMP_CMD))
    require_scope()
    return (("Active app: " + target + " (verified focused)\n") if target else "") + text + "\n(via " + via + ")"

def tap_xy(x, y):
    """One tap on the fastest path; returns (ok, path tag)."""
    require_scope()
    r = agent("tap", {"x": int(x), "y": int(y)})
    if r:
        return True, ms_tag(r)
    require_scope()
    sh("input tap " + str(int(x)) + " " + str(int(y)))
    return True, "[adb]"

def swipe_xy(x1, y1, x2, y2, ms):
    require_scope()
    r = agent("swipe", {"x1": int(x1), "y1": int(y1), "x2": int(x2), "y2": int(y2), "ms": int(ms)})
    if r:
        return True, ms_tag(r)
    require_scope()
    sh("input swipe " + " ".join(str(int(v)) for v in (x1, y1, x2, y2, int(ms))))
    return True, "[adb]"

def screen_size():
    """Read current display dimensions and rotation each time; never change the user's rotation setting."""
    size = sh("wm size", timeout=10)
    matches = re.findall(r"(?:Physical|Override) size:\s*(\d+)x(\d+)", size or "")
    if not matches:
        return None
    rotation = sh("dumpsys input | grep -E 'SurfaceOrientation|SurfaceRotation' | head -1", timeout=10)
    m = re.search(r"(?:SurfaceOrientation|SurfaceRotation)\s*:\s*([0-3])\b", rotation or "")
    if not m:
        return None
    w, h = map(int, matches[-1])
    return (h, w) if int(m.group(1)) in (1, 3) else (w, h)

def clamp(v, lo, hi):
    try:
        v = int(v)
    except Exception:
        return lo
    return max(lo, min(hi, v))

# ------------------------------------------------------------------ tools

def t_read_screen(a):
    return read_screen_text()

def t_tap_screen(a):
    require_scope()
    size = screen_size()
    if not size:
        return "ERROR: couldn't determine current display rotation and size; tap not sent."
    w, h = size
    x, y = int(a.get("x", -1)), int(a.get("y", -1))
    if not (0 <= x < w and 0 <= y < h):
        return "ERROR: coordinates are outside the current display; tap not sent."
    if _scope_mode:
        lines, _ = raw_lines()
        require_scope()
        visible = {(int(m.group(3)), int(m.group(4))) for line in lines if (m := LINE_RX.match(line.strip()))}
        if (x, y) not in visible:
            return "ERROR: coordinates are not a visible target-app element on the current screen; tap not sent."
    ok, tag = tap_xy(x, y)
    return ("Tapped (" + str(x) + "," + str(y) + ") " + tag + "\n" + read_screen_text()) if ok else "Tap failed."

def t_swipe_screen(a):
    require_scope()
    size = screen_size()
    if not size:
        return "ERROR: couldn't determine current display rotation and size; swipe not sent."
    w, h = size
    x1, y1 = int(a.get("x1", -1)), int(a.get("y1", -1))
    x2, y2 = int(a.get("x2", -1)), int(a.get("y2", -1))
    if not all((0 <= x1 < w, 0 <= x2 < w, 0 <= y1 < h, 0 <= y2 < h)):
        return "ERROR: coordinates are outside the current display; swipe not sent."
    if _scope_mode and not all((w * 0.1 <= x1 < w * 0.9, w * 0.1 <= x2 < w * 0.9,
                                h * 0.1 <= y1 < h * 0.9, h * 0.1 <= y2 < h * 0.9)):
        return "ERROR: edge swipes can open system controls; swipe not sent."
    ms = clamp(a.get("ms", 300), 50, 3000)
    ok, tag = swipe_xy(x1, y1, x2, y2, ms)
    return ("Swiped " + tag + "\n" + read_screen_text()) if ok else "Swipe failed."

def type_text(text):
    require_scope()
    global _kb
    if _kb is None:
        _kb = "com.android.adbkeyboard" in sh("ime list -s", timeout=10)
    if _kb:
        b64 = base64.b64encode(text.encode("utf-8")).decode("ascii")
        sh("am broadcast -a ADB_INPUT_B64 --es msg " + b64)
    else:
        safe = text.replace("\\", "\\\\").replace("'", "'\\''").replace(" ", "%s").replace("$", "\\$")
        sh("input text '" + safe + "'")

def t_type_message(a):
    text = str(a.get("text") or "")[:2000]
    if not text:
        return "ERROR: text is required."
    require_scope()
    r = agent("type", {"text": text})
    if not r:
        # No editable focus (or service off): ADBKeyBoard types into whatever is focused.
        type_text(text)
        tag = "[adb keyboard]"
    else:
        tag = ms_tag(r)
    if a.get("send"):
        press_keycode(66)
    return "Typed " + str(len(text)) + " chars " + tag + "\n" + read_screen_text()

def press_keycode(code):
    """Global keys through the service (ms), everything else through adb keyevent."""
    require_scope()
    if _scope_mode and code not in (4, 61, 66):
        raise ScopeError("Global device keys are blocked while an app is selected.")
    if code in (3, 4, 187) and agent("key", {"code": int(code)}):
        return "[a11y]"
    require_scope()
    sh("input keyevent " + str(code))
    return "[adb]"

def t_press_key(a):
    key = str(a.get("key") or "back").lower()
    code = KEYCODES.get(key)
    if not code:
        return "ERROR: key must be one of " + ", ".join(KEYCODES)
    tag = press_keycode(int(code))
    return "Pressed " + key + " " + tag + "\n" + read_screen_text()

def wait_focus(pkg, timeout=4.0):
    end = time.time() + timeout
    while time.time() < end:
        if foreground_package() == pkg:
            return True
        time.sleep(0.3)
    return False

def raw_lines():
    """The CURRENT screen as raw lines: the a11y fast path first (ms), the adb dump when it's off."""
    fast = artemis_screen()
    if fast:
        return fast
    r = None if _scope_mode else agent("screen")  # legacy plain lines lack package attribution
    if r and r.get("lines"):
        return r["lines"].split("\n"), ms_tag(r)
    return adb_lines(), "[adb]"

def adb_lines():
    """The uiautomator dump (compressed when the ROM allows, plain when it doesn't) → lines."""
    lines = xml_to_lines(sh(DUMP_CMD))
    if lines is None:
        lines = xml_to_lines(sh(DUMP_PLAIN))
    return lines or []

def find_label(label):
    """A visible label on the CURRENT screen → (score, (x, y), shown) or None. Exact-ish matches win."""
    require_scope()
    label = (label or "").strip().lower()
    if not label:
        return None
    best = None
    lines = raw_lines()[0]
    require_scope()
    for line in lines:
        m = LINE_RX.match(line.strip())
        if not m:
            continue
        hay = m.group(2).strip().lower()
        if not hay:
            continue
        exact = hay == label or hay.startswith(label) or hay.endswith(label)
        if not exact and label not in hay:
            continue
        score = 0 if exact else 1
        c = (int(m.group(3)), int(m.group(4)))
        if best is None or score < best[0]:
            best = (score, c, m.group(2)[:40])
    return best

def wait_for_text(label, timeout=6.0):
    """Polls until a label appears (or the cap, max 8 s) — replaces blind sleeps."""
    end = time.time() + min(max(timeout, 1.0), 8.0)
    while time.time() < end:
        best = find_label(label)
        if best:
            return best
        time.sleep(0.5)
    return None

def open_app_core(name):
    """Launch an app and wait for it to be focused → (ok, note). The a11y launch (real intent) first, adb second."""
    pkg = ALIASES.get(name.lower(), name)
    target = require_scope(focus=False)
    if not re.fullmatch(r"[A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)+", pkg):
        return False, "Invalid package name."
    if target and pkg != target:
        return False, "App scope is " + target + "; cannot launch " + pkg + ". Ask the user to request the other app explicitly."
    if agent("app", {"pkg": pkg}):
        return (True, pkg) if wait_focus(pkg) else (False, "Could not verify " + pkg + " is in the foreground.")
    require_scope(focus=False)
    out = sh("monkey -p " + pkg + " -c android.intent.category.LAUNCHER 1 2>&1 | tail -1")
    if "No activities found" in out or "Error" in out:
        hits = sh("pm list packages | grep -i " + json.dumps(name.lower().replace("'", "")))
        if hits:
            return False, "Couldn't open " + pkg + ". Packages matching '" + name + "':\n" + hits[:400] + \
                "\nCall open_app again with the full package name."
        return False, "Couldn't open " + pkg + " and no installed package matches '" + name + "'."
    return (True, pkg) if wait_focus(pkg) else (False, "Could not verify " + pkg + " is in the foreground.")

def t_open_app(a):
    name = str(a.get("app") or "").strip()
    if not name:
        return "ERROR: app (package or common name) is required."
    ok, note = open_app_core(name)
    if not ok:
        return "ERROR: " + note
    # Re-dump until something is actually drawn (max ~2 s): focus flips on while the app is still a splash
    # screen, and taps planned against a splash are random clicks.
    return read_screen_text()

_browser = None

def default_browser():
    """The user's default browser package (a11y resolve first, one adb query otherwise), cached."""
    global _browser
    if _browser:
        return _browser
    r = agent("resolve")
    pkg = str(r.get("pkg") or "") if r else ""
    if not pkg:
        out = sh("cmd package resolve-activity --brief -a android.intent.action.VIEW -d https://www.google.com 2>/dev/null | tail -1", timeout=10)
        cand = out.strip().split("/")[0].strip()
        if cand and "." in cand and " " not in cand and not cand.startswith("priority"):
            pkg = cand
    if pkg:
        _browser = pkg
    return pkg

def t_google_search(a):
    """The whole search flow in ONE call: the results screen opens directly — no 'open with' chooser
    (the WEB_SEARCH intent caused exactly that on phones without a default search app)."""
    if _scope_mode:
        return "ERROR: external search shortcuts are disabled while an app is selected; search inside the selected app."
    q = str(a.get("query") or "").strip()[:120]
    if not q:
        return "ERROR: query is required."
    url = "https://www.google.com/search?q=" + quote(q)
    pkg = default_browser()
    tag = ""
    r = agent("url", {"uri": url, "pkg": pkg} if pkg else {"uri": url})
    if r:
        tag = ms_tag(r)
    else:
        tag = "[adb]"
        if pkg:
            sh("am start -a android.intent.action.VIEW -d " + json.dumps(url) + " -p " + pkg)
        else:
            sh("am start -a android.intent.action.WEB_SEARCH --es query " + json.dumps(q))
        time.sleep(1.0)
    out = read_screen_text()
    if "Could not read" in out or "no readable text" in out:
        return out + "\n(The results may still be loading — wait_seconds 2, then read_screen.)"
    return "Results for '" + q + "' (opened " + (pkg or "search") + " " + tag + "):\n" + out

DEEP_SEARCH = {
    "youtube": lambda q: "android.intent.action.VIEW -d 'https://www.youtube.com/results?search_query=" + quote(q) + "'",
    "maps": lambda q: "android.intent.action.VIEW -d 'geo:0,0?q=" + quote(q) + "'",
    "play": lambda q: "android.intent.action.VIEW -d 'market://search?q=" + quote(q) + "'",
}

def t_app_search(a):
    """Search INSIDE a known app the way a user's link would jump there: one intent, results on screen."""
    if _scope_mode:
        return "ERROR: external search shortcuts are disabled while an app is selected; search inside the selected app."
    app = str(a.get("app") or "").strip().lower()
    q = str(a.get("query") or "").strip()[:120]
    if not app or not q:
        return "ERROR: app and query are required."
    if app in ("google", "chrome", "browser", "web"):
        return t_google_search({"query": q})
    mk = DEEP_SEARCH.get(app)
    if mk is None:
        return ("ERROR: no search shortcut for '" + app + "'. Known: youtube, maps, play (Google uses google_search); "
                "for anything else use run_task with open + tap_text steps.")
    intent = mk(quote(q))
    tag = ""
    if intent.startswith("android.intent.action.VIEW -d 'http"):
        # An https deep link can go straight through the a11y service (Android picks the right app, no adb).
        uri = intent.split(" -d '")[1].rstrip("'")
        r = agent("url", {"uri": uri})
        tag = ms_tag(r) if r else ""
    if not tag:
        sh("am start -a " + intent)
        time.sleep(1.2)
    out = read_screen_text()
    if "Could not read" in out or "still loading" in out:
        return out + "\n(The results may still be loading — wait_seconds 2, then read_screen.)"
    return "Results for '" + q + "' in " + app + ":\n" + out

def t_wait_for_text(a):
    """Waits until a label appears on screen (honest timeout: says so, shows the real screen)."""
    label = str(a.get("label") or "").strip()
    if not label:
        return "ERROR: label is required."
    try:
        t = float(a.get("timeout", 6))
    except Exception:
        t = 6
    best = wait_for_text(label, t)
    if best is None:
        return "'" + label + "' never appeared within " + str(t) + "s. The screen right now:\n" + read_screen_text()
    return "Found '" + label + "' at (" + str(best[1][0]) + "," + str(best[1][1]) + ")."

def t_tap_label(a):
    """Taps a visible text or button BY ITS LABEL (what the AI saw on screen), not by guessed coordinates."""
    label = str(a.get("label") or "").strip()
    if not label:
        return "ERROR: label is required."
    best = find_label(label)
    if best is None:
        return "Nothing called '" + label + "' is on screen. Here is what IS on screen now:\n" + read_screen_text()
    x, y = best[1]
    ok, tag = tap_xy(x, y)
    return "Tapped '" + (best[2] or label) + "' (" + str(x) + "," + str(y) + ") " + tag + ".\n" + read_screen_text()

STEP_ACTIONS = "open, tap_text, type, key, wait_text, wait, read (deep links blocked)"

def step_deep(uri):
    if _scope_mode:
        return False, "External deep links are blocked while an app is selected."
    u = str(uri or "").strip()
    if not u or " " in u or not (u.startswith("http") or "://" in u):
        return False, "deep needs a clean URI (no spaces)"
    sh("am start -a android.intent.action.VIEW -d " + json.dumps(u))
    time.sleep(1.0)
    return True, "opened " + u[:80]

def t_run_task(a):
    """The real-user fast path: ONE call runs a whole small flow (open -> wait for it -> tap -> read), with no AI
    thinking between steps. Steps are tiny dicts; it stops at the first failure unless continue_on_error=true."""
    steps = a.get("steps")
    if not isinstance(steps, list) or not steps or len(steps) > 10:
        return "ERROR: steps must be a list of 1-10 step objects. Actions: " + STEP_ACTIONS
    results = []
    for i, s in enumerate(steps):
        if not isinstance(s, dict):
            return "ERROR: step " + str(i + 1) + " is not an object."
        act = str(s.get("action") or "").strip().lower()
        ok, out = True, ""
        try:
            require_scope(focus=act != "open")
            if act == "open":
                ok, out = open_app_core(str(s.get("app") or ""))
            elif act == "deep":
                ok, out = step_deep(s.get("uri"))
            elif act == "tap_text":
                best = find_label(str(s.get("label") or ""))
                if best is None:
                    ok, out = False, "'" + str(s.get("label")) + "' is not on screen"
                else:
                    x, y = best[1]
                    _, tag = tap_xy(x, y)
                    ok, out = True, "tapped '" + (best[2] or s.get("label")) + "' (" + str(x) + "," + str(y) + ") " + tag
            elif act == "type":
                text = str(s.get("text") or "")[:2000]
                require_scope()
                r = agent("type", {"text": text})
                if not r:
                    type_text(text)
                if s.get("send"):
                    press_keycode(66)
                ok, out = True, "typed " + str(len(text)) + " chars" + (" [a11y]" if r else " [adb]")
            elif act == "key":
                key = str(s.get("key") or "back").lower()
                code = KEYCODES.get(key)
                ok, out = (True, "pressed " + key) if code else (False, "unknown key (use " + ", ".join(KEYCODES) + ")")
                if code:
                    press_keycode(int(code))
            elif act == "wait_text":
                best = wait_for_text(str(s.get("label") or ""), float(s.get("timeout", 6)))
                ok, out = (True, "saw '" + str(s.get("label")) + "'") if best else \
                    (False, "'" + str(s.get("label")) + "' never appeared")
            elif act == "wait":
                try:
                    t = float(s.get("seconds", 1))
                except Exception:
                    t = 1
                time.sleep(max(0.2, min(t, 5)))
                ok, out = True, "waited"
            elif act == "read":
                out = read_screen_text()
            else:
                ok, out = False, "unknown action '" + act + "' (use " + STEP_ACTIONS + ")"
            if ok:
                require_scope()
        except Exception as e:
            ok, out = False, str(e)[:200]
        results.append(str(i + 1) + ". " + act + ": " + ("OK — " if ok else "FAIL — ") + str(out).split("\n")[0][:120])
        if not ok and (_scope_mode or a.get("continue_on_error") is not True):
            break
    try:
        results.append("FINAL SCREEN:\n" + read_screen_text())
    except ScopeError as e:
        results.append("FINAL SCREEN NOT READ: " + str(e))
    return "\n".join(results)[:3000]

def t_find_app(a):
    q = str(a.get("keyword") or "").strip().lower().replace("'", "")
    if not q:
        return "ERROR: keyword is required."
    if q in ALIASES:
        return q + " = " + ALIASES[q]
    hits = sh("pm list packages | grep -i '" + q + "'")
    return hits[:800] or "No installed package matches '" + q + "'."

def t_current_app(a):
    r = agent("current")
    if r and r.get("pkg"):
        return r["pkg"] + " [a11y %dms]" % int(r.get("ms", 0))
    out = sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp' | head -2")
    return (out or "Couldn't tell (maybe transitioning).") + " [adb]"

def t_speed_test(a):
    """The Speed Lab: the SAME zero-side-effect operations timed on every path, so the user can compare."""
    down = ensure()
    if down:
        return "SPEED LAB: no valid measurement — " + down
    rows = []
    # A fast error or an empty hierarchy is not a successful screen read.
    t0 = time.time(); xml = sh(DUMP_CMD); adb_ms = int((time.time() - t0) * 1000)
    parsed = xml_to_lines(xml)
    if not parsed:
        return ("SPEED LAB: no valid measurement — adb could not read any screen elements. "
                "Unlock the phone, open a screen with visible text, and try again. "
                "If it persists, check wireless debugging and the device connection.")
    adb_n = len(parsed)
    r = agent("screen"); a_ms = int(r.get("ms", 0)) if r and r.get("lines") else -1; a_n = len(str(r.get("lines") or "").split("\n")) if r and r.get("lines") else 0
    rows.append("read screen   adb " + str(adb_ms) + "ms (" + str(adb_n) + " elements) | agent " + (str(a_ms) + "ms (" + str(a_n) + ")" if a_ms >= 0 else "OFF"))
    fast = artemis_screen()
    rows.append("ARTEMIS screen " + (fast[1] + " (" + str(len(fast[0])) + " elements)" if fast else "unavailable or not enabled"))
    # 2) Find a label that never exists (pure search cost — nothing gets tapped).
    t0 = time.time(); find_label("mx-bench-nope"); adb_ms = int((time.time() - t0) * 1000)
    r2 = agent("tap_text", {"label": "mx-bench-nope"}); a_ms = int(r2.get("ms", 0)) if r2 is not None else -1
    rows.append("find text     adb " + str(adb_ms) + "ms | agent " + (str(a_ms) + "ms" if a_ms >= 0 else "OFF"))
    # 3) Current app: dumpsys round-trip vs the a11y package name.
    t0 = time.time(); sh("dumpsys window | grep mCurrentFocus", timeout=10); adb_ms = int((time.time() - t0) * 1000)
    r3 = agent("current"); a_ms = int(r3.get("ms", 0)) if r3 else -1
    rows.append("current app   adb " + str(adb_ms) + "ms | agent " + (str(a_ms) + "ms" if a_ms >= 0 else "OFF"))
    # 4) Native extras only the in-app path can do.
    b = agent("battery")
    rows.append("native        battery " + (str(b.get("pct")) + "%" if b and b.get("pct") is not None else "?") + " | service " + ("ON" if b or (r and r.get("lines")) else "OFF"))
    verdict = ("VERDICT: agent service is ON — every tool used it first (ms-level), adb stays as fallback."
               if a_ms >= 0 else
               ("VERDICT: ARTEMIS screen reads available; actions still use adb."
                if fast else "VERDICT: agent service OFF — this measurement used adb only; no accessibility comparison was made."))
    return "SPEED LAB (same ops, zero side effects)\n" + "\n".join(rows) + "\n" + verdict

def t_wait_seconds(a):
    try:
        s = float(a.get("seconds", 2))
    except Exception:
        s = 2
    time.sleep(max(0.5, min(s, 10)))
    return "Waited " + str(s) + "s."

def t_read_notifications(a):
    out = sh("dumpsys notification --noredact | grep -E 'android.title=|android.text=' | head -24")
    return (out[:1000]) if out else "No notifications (or none readable)."

SCREEN_STATE_CMD = ("dumpsys power | grep -E 'mWakefulness=' | head -1; "
                    "dumpsys window policy | grep -iE 'keyguard' | head -4")

def screen_gated():
    """(asleep, locked): is the screen off or the lock screen up? Tapping then would fight the keyguard."""
    out = sh(SCREEN_STATE_CMD, timeout=10)
    asleep = "mWakefulness=Asleep" in out
    locked = bool(re.search(r"(?i)keyguardshowing=true|mshowinglockscreen=true|mDreamingLockscreen=true", out))
    return asleep, locked

DM_FLOWS = {
    "instagram": [("open", {"app": "instagram"}), ("wait_text", {"label": "messages", "timeout": "6"}),
                  ("tap_text", {"label": "messages"}), ("wait", {"seconds": "1"}), ("read", {})],
    "whatsapp": [("open", {"app": "whatsapp"}), ("wait", {"seconds": "1.5"}), ("read", {})],
}

def t_check_dms(a):
    """BACKGROUND-SAFE DM check: with the screen free it opens the inbox like a user; with the screen off/locked
    it stops without reading unfiltered notifications or tapping through the keyguard."""
    app = str(a.get("app") or "").strip().lower()
    if app not in DM_FLOWS:
        return "ERROR: app must be one of " + ", ".join(DM_FLOWS)
    asleep, locked = screen_gated()
    if asleep or locked:
        # dumpsys notification output is not reliably grouped by package. Never label other apps' messages as
        # belonging to this app or infer anything about unread DMs from notifications alone.
        return ("ERROR: the screen is " + ("off" if asleep else "locked") +
                "; the " + app + " inbox was not opened or checked. Unlock the phone and try again.")
    results = []
    failed = False
    for i, s in enumerate(DM_FLOWS[app]):
        act, arg = s
        ok, out = True, ""
        try:
            require_scope(focus=act != "open")
        except ScopeError as e:
            return "ERROR: " + str(e)
        if act == "open":
            ok, out = open_app_core(arg["app"])
        elif act == "wait_text":
            best = wait_for_text(arg["label"], float(arg.get("timeout", 6)))
            ok, out = (True, "saw '" + arg["label"] + "'") if best else (False, "'" + arg["label"] + "' never appeared")
        elif act == "tap_text":
            best = find_label(arg["label"])
            if best is None:
                ok, out = False, "'" + arg["label"] + "' is not on screen"
            else:
                _, tag = tap_xy(best[1][0], best[1][1])
                ok, out = True, "tapped '" + (best[2] or arg["label"]) + "' " + tag
        elif act == "wait":
            time.sleep(float(arg.get("seconds", 1)))
            ok, out = True, "waited"
        elif act == "read":
            out = read_screen_text()
        results.append(str(i + 1) + ". " + act + ": " + ("OK — " if ok else "FAIL — ") + str(out).split("\n")[0][:120])
        if not ok:
            failed = True
            break
    results.append("FINAL SCREEN (may not be the inbox):\n" + read_screen_text())
    if failed:
        return "ERROR: " + app + " DM navigation failed; the inbox was not verified.\n" + "\n".join(results)[:2500]
    return (app + " navigation steps finished, but opening the inbox and unread status are NOT verified. "
            "Only describe labels actually visible below; do not claim there are no unread messages.\n" + "\n".join(results))[:3000]

def t_phone_stop(a):
    os.makedirs(os.path.dirname(STOP_FILE), mode=0o700, exist_ok=True)
    with open(STOP_FILE, "w") as f:
        f.write("stopped\n")
    try:
        os.unlink(SCOPE_FILE)
    except FileNotFoundError:
        pass
    session.kill()
    run(["adb", "disconnect"], timeout=8)
    return "MAGIN X disconnected adb. The separate ARTEMIS helper may still be enabled in Android Accessibility settings; disable it there to revoke its access."

TOOLS = [
    ("read_screen", "[app-scope-v1] Reads only the verified target app's current screen: every visible text, button and input as [T]/[C] 'label' (x,y). "
        "RULES: always call this (or another tool — every tool's answer ALREADY contains the fresh screen) before tapping; "
        "never guess coordinates; after acting, read the screen the tool returned instead of calling read_screen again.", t_read_screen,
     {"type": "object", "properties": {}}),
    ("tap_screen", "Taps exactly the (x, y) you saw in the LAST screen result — never numbers you invent or remember "
        "from an earlier screen — then returns the fresh screen. If the last result said the screen is loading/empty, "
        "wait_seconds 1 and read_screen instead of tapping.", t_tap_screen,
     {"type": "object", "properties": {"x": {"type": "integer"}, "y": {"type": "integer"}}, "required": ["x", "y"]}),
    ("swipe_screen", "Swipes (scrolls) between coordinates you saw in the LAST screen result, then returns the fresh "
        "screen. Use for lists, keyboards, galleries.", t_swipe_screen,
     {"type": "object", "properties": {"x1": {"type": "integer"}, "y1": {"type": "integer"}, "x2": {"type": "integer"},
         "y2": {"type": "integer"}, "ms": {"type": "integer"}}, "required": ["x1", "y1", "x2", "y2"]}),
    ("type_message", "Types text into the focused input box (handles emojis/spaces/quotes safely), optionally presses "
        "Enter (send=true), then returns the fresh screen.", t_type_message,
     {"type": "object", "properties": {"text": {"type": "string"}, "send": {"type": "boolean"}}, "required": ["text"]}),
    ("press_key", "Presses back, enter, or tab within the selected app. Global device keys are blocked.",
     t_press_key, {"type": "object", "properties": {"key": {"type": "string"}}, "required": ["key"]}),
    ("open_app", "Opens an app by package name or a common name (google, instagram, whatsapp, youtube, settings…), "
        "waits for it to load, then returns the fresh screen. On failure it lists matching installed packages.",
     t_open_app, {"type": "object", "properties": {"app": {"type": "string"}}, "required": ["app"]}),
    ("google_search", "Unavailable while app-scoped; search in the selected app using its on-screen controls.",
     t_google_search, {"type": "object", "properties": {"query": {"type": "string"}}, "required": ["query"]}),
    ("tap_label", "Taps a visible text or button BY ITS LABEL, e.g. label \"Messages\" — use this instead of "
        "tap_screen whenever the last screen showed the label, it can't miss. Returns the fresh screen.",
     t_tap_label, {"type": "object", "properties": {"label": {"type": "string"}}, "required": ["label"]}),
    ("run_task", "FASTEST PATH — runs a WHOLE small flow in one call with no thinking between steps, like a user "
        "doing it: steps like [{\"action\":\"open\",\"app\":\"instagram\"},{\"action\":\"wait_text\",\"label\":\"Messages\"},"
        "{\"action\":\"tap_text\",\"label\":\"Messages\"},{\"action\":\"read\"}]. Actions: " + STEP_ACTIONS +
        ". Stops at the first failure and reports exactly which step failed.",
     t_run_task, {"type": "object", "properties": {"steps": {"type": "array"}, "continue_on_error": {"type": "boolean"}},
         "required": ["steps"]}),
    ("wait_for_text", "Waits until a label appears on screen (max 8 s) instead of blind guessing. Honest on timeout.",
     t_wait_for_text, {"type": "object", "properties": {"label": {"type": "string"}, "timeout": {"type": "number"}},
         "required": ["label"]}),
    ("app_search", "Unavailable while app-scoped; search in the selected app using its on-screen controls.",
     t_app_search, {"type": "object", "properties": {"app": {"type": "string"}, "query": {"type": "string"}},
         "required": ["app", "query"]}),
    ("find_app", "Finds an app's package name by keyword (for open_app).", t_find_app,
     {"type": "object", "properties": {"keyword": {"type": "string"}}, "required": ["keyword"]}),
    ("current_app", "Which app and screen is in front right now.", t_current_app,
     {"type": "object", "properties": {}}),
    ("wait_seconds", "Waits for a page or app to load (capped at 10 s).", t_wait_seconds,
     {"type": "object", "properties": {"seconds": {"type": "number"}}}),
    ("read_notifications", "Reads the current notification titles and texts (the shade's contents).", t_read_notifications,
     {"type": "object", "properties": {}}),
    ("phone_stop", "EMERGENCY STOP: disconnects adb so nothing controls the phone until Connect runs again.", t_phone_stop,
     {"type": "object", "properties": {}}),
    ("speed_test", "SPEED LAB: times the same zero-side-effect ops on every path (adb vs the in-app Agent Service) "
        "and reports which is active. Run when the user asks about phone speed or wants to compare paths.",
     t_speed_test, {"type": "object", "properties": {}}),
    ("check_dms", "Attempts DM navigation for instagram/whatsapp. Returns the observed screen; it does not verify "
        "the inbox or unread status. If locked or a step fails it stops and reports the failure. Never infer unread status "
        "or message details unless clearly shown by a verified screen.",
     t_check_dms, {"type": "object", "properties": {"app": {"type": "string"}}, "required": ["app"]}),
]

# ------------------------------------------------------------------ MCP (JSON-RPC 2.0 over stdio, line-delimited)

def result(msg, obj):
    return {"jsonrpc": "2.0", "id": msg.get("id"), "result": obj}

def error(msg, code, text):
    return {"jsonrpc": "2.0", "id": msg.get("id"), "error": {"code": code, "message": text}}

def handle(msg):
    method = msg.get("method") or ""
    if "id" not in msg or msg.get("id") is None:
        return None  # notification (initialized…) — nothing to answer
    if method == "initialize":
        p = msg.get("params") or {}
        return result(msg, {"protocolVersion": p.get("protocolVersion") or "2024-11-05",
                            "capabilities": {"tools": {}},
                            "serverInfo": {"name": "maginx-phone", "version": "1.0.0"}})
    if method == "ping":
        return result(msg, {})
    if method == "tools/list":
        return result(msg, {"tools": [
            {"name": n, "description": d, "inputSchema": s} for (n, d, f, s) in TOOLS]})
    if method == "tools/call":
        global _scope_mode, _scope_selected, _scope_stamp
        p = msg.get("params") or {}
        name = p.get("name") or ""
        fn = next((f for (n, d, f, s) in TOOLS if n == name), None)
        if fn is None:
            return error(msg, -32602, "Unknown tool: " + name)
        args = p.get("arguments") or {}
        try:
            down = None if name == "phone_stop" else ensure()
            exempt = name in ("phone_stop", "speed_test", "current_app", "find_app", "wait_seconds")
            _scope_mode = not exempt
            _scope_selected = scoped_package() if _scope_mode else None
            _scope_stamp = scope_stamp() if _scope_mode else None
            if not down and _scope_mode:
                require_scope(focus=name not in ("open_app", "run_task", "check_dms"))
            if not down and name in ("read_notifications", "speed_test"):
                raise ScopeError("Notification and action diagnostics are blocked during app-scoped control.")
            text = ("✖ " + down) if down else fn(args)
            if not down and _scope_mode and not str(text).startswith("ERROR"):
                target = require_scope()
                text = "[Target app: " + target + " · foreground verified]\n" + str(text)
            return result(msg, {"content": [{"type": "text", "text": str(text)[:1400]}],
                                "isError": bool(down) or str(text).startswith("ERROR") or
                                    (name == "run_task" and "FAIL —" in str(text).split("FINAL SCREEN:")[0])})
        except Exception as e:
            return result(msg, {"content": [{"type": "text", "text": "ERROR: " + str(e)[:300]}], "isError": True})
        finally:
            _scope_mode = False
            _scope_selected = None
            _scope_stamp = None
    return error(msg, -32601, "Method not supported: " + method)

def main():
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            msg = json.loads(line)
        except Exception:
            continue
        out = handle(msg)
        if out is not None:
            sys.stdout.write(json.dumps(out) + "\n")
            sys.stdout.flush()

if __name__ == "__main__":
    if len(sys.argv) > 1 and sys.argv[1] == "--bench":
        print(t_speed_test({}))
        sys.exit(0)
    main()
