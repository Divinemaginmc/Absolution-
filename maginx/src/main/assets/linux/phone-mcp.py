#!/usr/bin/env python3
# MAGIN X phone-control MCP server. Pure Python stdlib (no pip installs — pydantic doesn't build on Termux).
# Runs in Termux, drives THIS phone over wireless debugging (adb). Every action tool answers with the FRESH
# screen state, so MAGIN X does Look -> Act -> Verify in one round-trip per action (fast, no lag).
# MAGIN X installs this to ~/.maginx/phone-mcp.py and starts it as an MCP server (bridge /mcp/start).

import base64
import json
import os
import re
import select
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from urllib.parse import quote

HOME = os.path.expanduser("~")
CONF = os.path.join(HOME, ".maginx", "phone.json")
DUMP = "/sdcard/mx_screen.xml"

KEYCODES = {"home": "3", "back": "4", "enter": "66", "tab": "61", "vol_up": "24", "vol_down": "25", "power": "26"}
DUMP_CMD = "uiautomator dump " + DUMP + " >/dev/null 2>&1; cat " + DUMP
ALIASES = {
    "google": "com.google.android.googlequicksearchbox", "instagram": "com.instagram.android",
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

def parse_screen(xml_text, cap=60):
    try:
        root = ET.fromstring(xml_text)
    except Exception:
        return ("Could not read the screen (the system refused the dump). wait_seconds 1 and read_screen again — "
                "do NOT tap guessed coordinates.")
    out = []
    for n in root.iter("node"):
        text = (n.get("text") or "").strip()
        desc = (n.get("content-desc") or "").strip()
        label = text or desc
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
    if not out:
        return ("(the screen has no readable text — it may be an image, a lock screen, or still loading; "
                "wait_seconds 1 and read_screen again — do NOT tap guessed coordinates)")
    if len(out) < 3:
        # A half-drawn screen (the app is still animating): taps here are random clicks. Say so, loudly.
        out.append("(the screen looks half-drawn or still loading: wait_seconds 1 and read_screen again — "
                   "do NOT tap guessed coordinates)")
    return "\n".join(out)[:1400]

def read_screen_text():
    """Dump + parse; an empty or half-drawn screen (the app is still animating) gets one re-dump before it's
    returned, so the AI never plans taps against a splash screen (that was the 30 s of random clicking)."""
    text = ""
    for i in range(2):
        text = parse_screen(sh(DUMP_CMD))
        lines = text.count("\n") + 1
        junk = "still loading" in text or "Could not read" in text
        if lines >= 3 and not junk:
            return text
        if i == 0:
            time.sleep(0.7)
    return text

def screen_size():
    """Cached: the screen doesn't change size mid-session, and a spare adb spawn costs half a second."""
    global _screen
    if _screen:
        return _screen
    m = re.search(r"(\d+)x(\d+)", sh("wm size", timeout=10))
    _screen = (int(m.group(1)), int(m.group(2))) if m else (1080, 2400)
    return _screen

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
    w, h = screen_size()
    x, y = clamp(a.get("x"), 0, w), clamp(a.get("y"), 0, h)
    # act + fresh screen in ONE adb round-trip (fast)
    xml = sh("input tap " + str(x) + " " + str(y) + "; uiautomator dump " + DUMP + " >/dev/null 2>&1; cat " + DUMP)
    return parse_screen(xml)

def t_swipe_screen(a):
    w, h = screen_size()
    x1, y1 = clamp(a.get("x1"), 0, w), clamp(a.get("y1"), 0, h)
    x2, y2 = clamp(a.get("x2"), 0, w), clamp(a.get("y2"), 0, h)
    ms = clamp(a.get("ms", 300), 50, 3000)
    xml = sh("input swipe " + " ".join(str(v) for v in (x1, y1, x2, y2, ms)) +
             "; uiautomator dump " + DUMP + " >/dev/null 2>&1; cat " + DUMP)
    return parse_screen(xml)

def type_text(text):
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
    type_text(text)
    if a.get("send"):
        sh("input keyevent 66")
    xml = sh("uiautomator dump " + DUMP + " >/dev/null 2>&1; cat " + DUMP)
    return parse_screen(xml)

def t_press_key(a):
    key = str(a.get("key") or "back").lower()
    code = KEYCODES.get(key)
    if not code:
        return "ERROR: key must be one of " + ", ".join(KEYCODES)
    xml = sh("input keyevent " + code + "; uiautomator dump " + DUMP + " >/dev/null 2>&1; cat " + DUMP)
    return parse_screen(xml)

def wait_focus(pkg, timeout=4.0):
    """Polls the focused window instead of a fixed sleep: returns as soon as the app is up (usually <1 s)."""
    end = time.time() + timeout
    while time.time() < end:
        if pkg in sh("dumpsys window | grep mCurrentFocus", timeout=10):
            return True
        time.sleep(0.3)
    return False

def find_label(label):
    """A visible label on the CURRENT screen → (score, (x, y), shown) or None. Exact-ish matches win."""
    label = (label or "").strip().lower()
    if not label:
        return None
    try:
        root = ET.fromstring(sh(DUMP_CMD))
    except Exception:
        return None
    best = None
    for n in root.iter("node"):
        text = (n.get("text") or "").strip()
        desc = (n.get("content-desc") or "").strip()
        hay = (text or desc).strip().lower()
        if not hay:
            continue
        m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", n.get("bounds") or "")
        if not m:
            continue
        exact = hay == label or hay.startswith(label) or hay.endswith(label)
        if not exact and label not in hay:
            continue
        score = 0 if exact else 1
        c = ((int(m.group(1)) + int(m.group(3))) // 2, (int(m.group(2)) + int(m.group(4))) // 2)
        if best is None or score < best[0]:
            best = (score, c, (text or desc)[:40])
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
    """Launch an app and wait for it to be focused → (ok, note)."""
    pkg = ALIASES.get(name.lower(), name)
    out = sh("monkey -p " + pkg + " -c android.intent.category.LAUNCHER 1 2>&1 | tail -1")
    if "No activities found" in out or "Error" in out:
        hits = sh("pm list packages | grep -i " + json.dumps(name.lower().replace("'", "")))
        if hits:
            return False, "Couldn't open " + pkg + ". Packages matching '" + name + "':\n" + hits[:400] + \
                "\nCall open_app again with the full package name."
        return False, "Couldn't open " + pkg + " and no installed package matches '" + name + "'."
    wait_focus(pkg)
    return True, pkg

def t_open_app(a):
    name = str(a.get("app") or "").strip()
    if not name:
        return "ERROR: app (package or common name) is required."
    ok, note = open_app_core(name)
    if not ok:
        return note
    # Re-dump until something is actually drawn (max ~2 s): focus flips on while the app is still a splash
    # screen, and taps planned against a splash are random clicks.
    return read_screen_text()

def t_google_search(a):
    """The whole search flow in ONE call (one round-trip): opens Google with the query already typed."""
    q = str(a.get("query") or "").strip()[:120]
    if not q:
        return "ERROR: query is required."
    xml = sh("am start -a android.intent.action.WEB_SEARCH --es query " + json.dumps(q) +
             "; sleep 1.2; uiautomator dump " + DUMP + " >/dev/null 2>&1; cat " + DUMP)
    out = parse_screen(xml)
    if "Could not read" in out or "no readable text" in out:
        return out + "\n(The results may still be loading — wait_seconds 2, then read_screen.)"
    return "Results for '" + q + "':\n" + out

DEEP_SEARCH = {
    "youtube": lambda q: "android.intent.action.VIEW -d 'https://www.youtube.com/results?search_query=" + quote(q) + "'",
    "maps": lambda q: "android.intent.action.VIEW -d 'geo:0,0?q=" + quote(q) + "'",
    "play": lambda q: "android.intent.action.VIEW -d 'market://search?q=" + quote(q) + "'",
}

def t_app_search(a):
    """Search INSIDE a known app the way a user's link would jump there: one intent, results on screen."""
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
    sh("am start -a " + mk(quote(q)))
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
        return "Nothing called '" + label + "' is on screen. Here is what IS on screen now:\n" + parse_screen(sh(DUMP_CMD))
    x, y = best[1]
    xml2 = sh("input tap " + str(x) + " " + str(y) + "; " + DUMP_CMD)
    return "Tapped '" + (best[2] or label) + "' (" + str(x) + "," + str(y) + ").\n" + parse_screen(xml2)

STEP_ACTIONS = "open, deep, tap_text, type, key, wait_text, wait, read"

def step_deep(uri):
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
                    sh("input tap " + str(x) + " " + str(y))
                    ok, out = True, "tapped '" + (best[2] or s.get("label")) + "' (" + str(x) + "," + str(y) + ")"
            elif act == "type":
                type_text(str(s.get("text") or "")[:2000])
                if s.get("send"):
                    sh("input keyevent 66")
                ok, out = True, "typed " + str(len(str(s.get("text") or ""))) + " chars"
            elif act == "key":
                key = str(s.get("key") or "back").lower()
                code = KEYCODES.get(key)
                ok, out = (True, "pressed " + key) if code else (False, "unknown key (use " + ", ".join(KEYCODES) + ")")
                if code:
                    sh("input keyevent " + code)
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
        except Exception as e:
            ok, out = False, str(e)[:150]
        results.append(str(i + 1) + ". " + act + ": " + ("OK — " if ok else "FAIL — ") + str(out).split("\n")[0][:120])
        if not ok and a.get("continue_on_error") is not True:
            break
    results.append("FINAL SCREEN:\n" + read_screen_text())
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
    out = sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp' | head -2")
    return out or "Couldn't tell (maybe transitioning)."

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

def t_phone_stop(a):
    session.kill()
    run(["adb", "disconnect"], timeout=8)
    return "Disconnected adb. Nothing is controlling the phone now; tap Connect in the Phone tab to resume."

TOOLS = [
    ("read_screen", "Reads the phone's current screen: every visible text, button and input as [T]/[C] 'label' (x,y). "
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
    ("press_key", "Presses a phone key: home, back, enter, tab, vol_up, vol_down, power. Returns the fresh screen.",
     t_press_key, {"type": "object", "properties": {"key": {"type": "string"}}, "required": ["key"]}),
    ("open_app", "Opens an app by package name or a common name (google, instagram, whatsapp, youtube, settings…), "
        "waits for it to load, then returns the fresh screen. On failure it lists matching installed packages.",
     t_open_app, {"type": "object", "properties": {"app": {"type": "string"}}, "required": ["app"]}),
    ("google_search", "FAST PATH for searches: opens Google with the query already typed and returns the results "
        "screen in ONE step. Always prefer this over open_app + tapping the search box.",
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
    ("app_search", "Search INSIDE a known app in one call (deep link straight to the results): youtube, maps, play. "
        "Google/chrome/web route to google_search.",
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
        p = msg.get("params") or {}
        name = p.get("name") or ""
        fn = next((f for (n, d, f, s) in TOOLS if n == name), None)
        if fn is None:
            return error(msg, -32602, "Unknown tool: " + name)
        args = p.get("arguments") or {}
        try:
            down = ensure()
            text = ("✖ " + down) if down else fn(args)
            return result(msg, {"content": [{"type": "text", "text": str(text)[:1400]}],
                                "isError": bool(down) or str(text).startswith("ERROR")})
        except Exception as e:
            return result(msg, {"content": [{"type": "text", "text": "✖ " + str(e)[:300]}], "isError": True})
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
    main()
