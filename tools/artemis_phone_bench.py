#!/usr/bin/env python3
"""Opt-in, phone-only screen-read comparison: MAGIN X's ADB route vs ARTEMIS helper.

Does not install or enable anything unless explicitly invoked with --install-helper.
No screenshot is taken, and screen contents are neither printed nor uploaded.
This compares screen-reading primitives only, not full ARTEMIS/MAGIN X task speed.
"""
import argparse
import base64
import hashlib
import json
import os
import select
import secrets
import statistics
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

ARTEMIS_COMMIT = "351ca8422f7b5b54e80a9c1ce03a222e02415b6b"
APK_SHA256 = "133e373fe03615c251cd74b03a38539c844d09a074954bca2d2dde6684561969"
APK_URL = ("https://api.github.com/repos/google/artemis/contents/"
           "packages/artemis-accessibility-helper/ArtemisAccessibilityHelper.apk?ref=" + ARTEMIS_COMMIT)
PACKAGE = "com.artemis.helper"
RECEIVER = PACKAGE + "/.TokenReceiver"
ACTION = PACKAGE + ".SET_TOKEN"
HELPER = "http://127.0.0.1:18888"


class BenchError(Exception):
    pass


def adb(*args, timeout=25):
    try:
        result = subprocess.run(["adb", *args], capture_output=True, timeout=timeout, check=False)
    except FileNotFoundError as exc:
        raise BenchError("ADB is not installed in Termux.") from exc
    except subprocess.TimeoutExpired as exc:
        raise BenchError("ADB timed out. Check the wireless debugging connection.") from exc
    if result.returncode != 0:
        # ADB's stderr may contain device IDs and paths. Do not print those or any screen data.
        raise BenchError("ADB command failed. Check that exactly one device is connected and authorized.")
    return result.stdout


def require_device():
    if adb("get-state", timeout=10).decode("utf-8", "replace").strip() != "device":
        raise BenchError("No authorized device. Pair and connect wireless debugging first.")


def install_helper():
    require_device()
    installed = adb("shell", "pm", "list", "packages", PACKAGE, timeout=10).decode("utf-8", "replace").splitlines()
    if "package:" + PACKAGE in (line.strip() for line in installed):
        print("ARTEMIS helper is already installed. It was not replaced or changed.")
        return
    with tempfile.TemporaryDirectory(prefix="artemis-helper-") as temp:
        apk = Path(temp) / "ArtemisAccessibilityHelper.apk"
        try:
            req = urllib.request.Request(APK_URL, headers={"User-Agent": "MAGIN-X-benchmark/1"})
            with urllib.request.urlopen(req, timeout=45) as response:
                raw = response.read(2_000_001)
            if len(raw) > 2_000_000:
                raise BenchError("Helper response was too large. Nothing was installed.")
            payload = json.loads(raw)
            if payload.get("encoding") != "base64":
                raise BenchError("Unexpected helper response. Nothing was installed.")
            data = base64.b64decode("".join(payload.get("content", "").split()), validate=True)
        except (urllib.error.URLError, OSError, ValueError, TypeError) as exc:
            raise BenchError("Could not download the official ARTEMIS helper. Nothing was installed.") from exc
        if len(data) > 2_000_000 or hashlib.sha256(data).hexdigest() != APK_SHA256:
            raise BenchError("Helper checksum did not match the pinned official file. Nothing was installed.")
        apk.write_bytes(data)
        adb("install", str(apk), timeout=90)
    print("ARTEMIS helper installed. It has NOT been enabled.")
    print("Enable ARTEMIS in Android Settings > Accessibility yourself, then run --measure.")


def http_get(path, token=None, timeout=3):
    headers = {"X-Artemis-Token": token} if token else {}
    req = urllib.request.Request(HELPER + path, headers=headers)
    try:
        # Hierarchies can be large. Do not print response bodies, including on errors.
        with urllib.request.urlopen(req, timeout=timeout) as response:
            result = response.read(8_000_001)
    except (urllib.error.URLError, OSError) as exc:
        raise BenchError("ARTEMIS helper is not responding. Check its Accessibility toggle.") from exc
    if len(result) > 8_000_000:
        raise BenchError("The helper's screen hierarchy was too large to compare safely.")
    return result


def ping(token=None):
    try:
        obj = json.loads(http_get("/ping", token))
        if (obj.get("service") != "ArtemisAccessibilityService" or
                obj.get("protocol_version") != 2 or obj.get("version_code") != 6):
            raise BenchError("A different helper/version is running; this test only supports the pinned version.")
        return obj
    except (ValueError, TypeError) as exc:
        raise BenchError("The ARTEMIS helper returned an invalid status.") from exc


def wait_helper():
    deadline = time.monotonic() + 12
    while True:
        try:
            return ping()
        except BenchError:
            if time.monotonic() >= deadline:
                raise BenchError("ARTEMIS helper did not respond. Check that it is enabled in Accessibility settings.")
            time.sleep(0.5)


def readable_count(raw):
    try:
        root = ET.fromstring(raw)
    except ET.ParseError as exc:
        raise BenchError("Screen hierarchy could not be parsed. No speed result was recorded.") from exc
    if root.tag != "hierarchy":
        raise BenchError("Unexpected screen data. No speed result was recorded.")
    count = sum(1 for n in root.iter("node") if (n.get("text") or n.get("content-desc")) and n.get("bounds"))
    if count == 0:
        raise BenchError("No readable elements. Unlock the phone, open a screen with text and retry.")
    return count


class PersistentAdb:
    """Same persistent-shell strategy as MAGIN X, avoiding one ADB spawn per sample."""
    def __init__(self):
        try:
            self.process = subprocess.Popen(["adb", "shell"], stdin=subprocess.PIPE,
                                            stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        except OSError as exc:
            raise BenchError("Could not start the ADB shell.") from exc

    def read_screen(self):
        path = "/data/local/tmp/mxbench-" + secrets.token_hex(12) + ".xml"
        marker = "MXBENCH_" + secrets.token_hex(12)
        # No screen XML is printed to the terminal; a shell-private temporary file is removed
        # immediately after each dump. A failure cannot return an old screen as a success.
        shell = ("umask 077; p=" + path + "; uiautomator dump --compressed \"$p\" >/dev/null 2>&1 "
                 "&& cat \"$p\"; ec=$?; rm -f \"$p\"; echo " + marker + ":$ec\n")
        try:
            self.process.stdin.write(shell.encode())
            self.process.stdin.flush()
            buf = b""
            deadline = time.monotonic() + 30
            sentinel = marker.encode() + b":"
            while time.monotonic() < deadline:
                ready, _, _ = select.select([self.process.stdout], [], [], 0.25)
                if not ready:
                    continue
                chunk = os.read(self.process.stdout.fileno(), 65536)
                if not chunk:
                    break
                buf += chunk
                if len(buf) > 8_000_000:
                    raise BenchError("ADB screen hierarchy was too large to compare safely.")
                index = buf.rfind(sentinel)
                if index >= 0:
                    end = buf.find(b"\n", index)
                    if end >= 0:
                        if buf[index + len(sentinel):end].strip() != b"0":
                            raise BenchError("ADB couldn't read the screen. Unlock the phone and retry.")
                        return buf[:index].strip()
        except (OSError, ValueError) as exc:
            raise BenchError("The ADB shell connection was lost during the test.") from exc
        raise BenchError("ADB screen read timed out; comparison incomplete.")

    def close(self):
        # Closing this shell does not stop or disconnect the device or other Termux sessions.
        try:
            self.process.terminate()
        except ProcessLookupError:
            pass
        try:
            self.process.wait(timeout=3)
        except subprocess.TimeoutExpired:
            self.process.kill()
            self.process.wait()
        self.process.stdin.close()
        self.process.stdout.close()


def sample(read, count=5):
    times, counts = [], []
    for _ in range(count):
        started = time.monotonic()
        raw = read()
        elapsed = (time.monotonic() - started) * 1000
        counts.append(readable_count(raw))
        times.append(elapsed)
    return times, counts


def set_token(token=None):
    args = ["shell", "am", "broadcast", "-n", RECEIVER, "-a", ACTION]
    if token is not None:
        args += ["--es", "token", token]
    adb(*args, timeout=15)


def measure():
    require_device()
    initial = wait_helper()
    if initial.get("token_set"):
        raise BenchError("The helper is already in use. This test will not replace another session's token.")
    print("Measuring. Keep this screen open and still; no screen text will be displayed or uploaded.", flush=True)
    shell = PersistentAdb()
    try:
        adb_times, adb_counts = sample(shell.read_screen)
    finally:
        shell.close()
    # ADB UIAutomator may temporarily suppress accessibility. Wait for the helper to reconnect.
    current = wait_helper()
    if current.get("token_set"):
        raise BenchError("Another helper session started during the test; its token was left alone.")
    token = secrets.token_hex(32)
    token_sent = False
    try:
        set_token(token)
        token_sent = True
        if not ping(token).get("authenticated"):
            raise BenchError("The helper did not accept the test session; comparison incomplete.")
        helper_times, helper_counts = sample(lambda: http_get("/dump_xml", token, timeout=10))
    finally:
        if token_sent:
            try:
                # Clear only our own session; never reset another client's token knowingly.
                if ping(token).get("authenticated"):
                    set_token()
            except BenchError:
                print("Note: helper session could not be cleared; disable the helper in Accessibility settings.")
    a, h = statistics.median(adb_times), statistics.median(helper_times)
    print("\nSCREEN READ COMPARISON (5 samples each; median wall-clock time)")
    print("MAGIN X ADB: %.0f ms; readable elements %d–%d" % (a, min(adb_counts), max(adb_counts)))
    print("ARTEMIS helper: %.0f ms; readable elements %d–%d" % (h, min(helper_counts), max(helper_counts)))
    print("Screen content was not printed or uploaded. This does not measure complete AI task speed.")
    print("Disable the ARTEMIS helper in Android Accessibility settings when finished.")


def main():
    parser = argparse.ArgumentParser(description="Opt-in ARTEMIS screen-reader comparison for one Android phone")
    choice = parser.add_mutually_exclusive_group(required=True)
    choice.add_argument("--install-helper", action="store_true", help="Download and install the pinned helper; does not enable it")
    choice.add_argument("--measure", action="store_true", help="Run a read-only screen benchmark after manually enabling the helper")
    args = parser.parse_args()
    try:
        if args.install_helper:
            install_helper()
        else:
            measure()
    except BenchError as exc:
        print("Cannot complete the test: " + str(exc), file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
