#!/usr/bin/env python3
"""Exercise the emulator script with fake adb; never contacts a device."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parent

class SmokeScriptTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.bin = self.root / 'bin'
        self.bin.mkdir()
        self.apk_dir = self.root / 'maginx-next/app/build/outputs/apk/github/debug'
        self.apk_dir.mkdir(parents=True)
        (self.apk_dir / 'app-github-universal-debug.apk').touch()
        adb = self.bin / 'adb'
        adb.write_text('''#!/usr/bin/env bash
set -eu
printf '%s\\n' "$*" >> "$ADB_LOG"
if [[ "${ADB_FAIL:-}" != '' && "$*" == *"$ADB_FAIL"* ]]; then exit 1; fi
if [[ "$*" == *"am start"* ]]; then printf '%s\\n' "${ADB_START_OUTPUT:-Status: ok}"; fi
if [[ "$*" == *"pidof"* ]]; then printf '%s\\n' '1234'; fi
if [[ "$*" == *"dumpsys activity"* ]]; then printf '%s\\n' 'mResumedActivity com.absolute.maginx.next.debug/me.rerere.rikkahub.RouteActivity'; fi
if [[ "$*" == *"cat /sdcard/maginx-next-window.xml"* ]]; then printf '%s\\n' '<node package="com.absolute.maginx.next.debug" />'; fi
''')
        adb.chmod(0o755)
        self.env = dict(os.environ, RUNNER_TEMP=str(self.root), ADB_LOG=str(self.root/'adb.log'), PATH=str(self.bin)+os.pathsep+os.environ['PATH'])

    def run_smoke(self):
        return subprocess.run(['bash', str(ROOT / 'offline_smoke.sh')], env=self.env, text=True, capture_output=True)

    def test_network_disabled_before_install_and_launch(self):
        result = self.run_smoke()
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        commands = (self.root/'adb.log').read_text().splitlines()
        self.assertEqual(commands[:2], ['shell svc wifi disable', 'shell svc data disable'])
        self.assertTrue(commands[2].startswith('install '))
        self.assertIn('universal', commands[2])
        self.assertIn('am start -W -n com.absolute.maginx.next.debug/', commands[3])
        self.assertIn('pidof com.absolute.maginx.next.debug', commands[4])

    def test_missing_apk_does_not_install_or_launch(self):
        next(self.apk_dir.iterdir()).unlink()
        result = self.run_smoke()
        self.assertNotEqual(result.returncode, 0)
        self.assertIn('Failed during locate-apk', result.stdout)
        self.assertNotIn('install ', (self.root/'adb.log').read_text())

    def test_launch_error_is_not_success(self):
        self.env['ADB_START_OUTPUT'] = 'Error type 3'
        result = self.run_smoke()
        self.assertNotEqual(result.returncode, 0)
        self.assertIn('Failed during launch', result.stdout)
        self.assertNotIn('pidof', (self.root/'adb.log').read_text())

    def test_timeout_needs_same_process_and_resumed_activity(self):
        self.env['ADB_START_OUTPUT'] = 'Status: timeout'
        result = self.run_smoke()
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        log = (self.root/'adb.log').read_text()
        self.assertIn('uiautomator dump', log)
        self.assertIn('dumpsys activity activities', log)

    def test_timeout_without_ui_idle_is_failure(self):
        self.env['ADB_START_OUTPUT'] = 'Status: timeout'
        self.env['ADB_FAIL'] = 'uiautomator'
        result = self.run_smoke()
        self.assertNotEqual(result.returncode, 0)
        self.assertIn('Failed during wait-ui-idle', result.stdout)

    def test_process_check_failure_is_not_success(self):
        self.env['ADB_FAIL'] = 'pidof'
        result = self.run_smoke()
        self.assertNotEqual(result.returncode, 0)
        self.assertIn('Failed during check-process', result.stdout)

if __name__ == '__main__':
    unittest.main()
