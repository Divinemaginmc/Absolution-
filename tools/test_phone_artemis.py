#!/usr/bin/env python3
"""Exercise the actual MAGIN X helper integration without accessing a real phone."""
import importlib.util
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

path = Path(__file__).resolve().parent.parent / 'maginx/src/main/assets/linux/phone-mcp.py'
spec = importlib.util.spec_from_file_location('phone_mcp', path)
phone = importlib.util.module_from_spec(spec)
spec.loader.exec_module(phone)
XML = b'<hierarchy><node text="Example" clickable="true" bounds="[0,0][20,20]"/></hierarchy>'


class Integration(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        base = Path(self.tmp.name)
        phone.CONF = str(base / 'phone.json')
        phone.STOP_FILE = str(base / 'stopped')
        phone.ARTEMIS_TOKEN_FILE = str(base / 'token')
        phone.ARTEMIS_LOCK_FILE = str(base / 'lock')
        phone._artemis_token = None
        phone._artemis_retry_at = 0
        self.token = None
        self.xml = XML
        self.calls = []
        self.enabled(True)

    def enabled(self, value):
        Path(phone.CONF).write_text(json.dumps({'artemis_enabled': value}))

    def http(self, path, token=None, timeout=2):
        self.calls.append(path)
        if path == '/ping':
            return json.dumps({'service': 'ArtemisAccessibilityService', 'protocol_version': 2,
                'token_set': bool(self.token), 'authenticated': bool(self.token and token == self.token)}).encode()
        if token != self.token or not token:
            raise OSError('unauthorized')
        return self.xml

    def broadcast(self, args, **kwargs):
        self.token = args[-1]
        return subprocess.CompletedProcess(args, 0, b'', b'')

    def test_opt_in_auth_reuse_and_disable(self):
        with patch.object(phone, 'artemis_http', self.http), patch.object(phone.subprocess, 'run', self.broadcast):
            self.enabled(False)
            self.assertIsNone(phone.artemis_screen())
            self.assertEqual(self.calls, [])
            self.enabled(True)
            lines, via = phone.artemis_screen()
            self.assertIn("Example", lines[0]); self.assertIn('ARTEMIS', via)
            self.assertEqual(os.stat(phone.ARTEMIS_TOKEN_FILE).st_mode & 0o777, 0o600)
            phone._artemis_token = None  # Another MAGIN X process can reuse its own token.
            self.assertTrue(phone.artemis_screen())
            self.enabled(False)
            calls = len(self.calls)
            self.assertIsNone(phone.artemis_screen())
            self.assertEqual(len(self.calls), calls)

    def test_another_session_is_not_replaced(self):
        self.token = 'other-client'
        with patch.object(phone, 'artemis_http', self.http), patch.object(phone.subprocess, 'run', side_effect=AssertionError('token takeover')):
            self.assertIsNone(phone.artemis_screen())
            self.assertFalse(Path(phone.ARTEMIS_TOKEN_FILE).exists())

    def test_empty_bad_and_offline_fall_back(self):
        with patch.object(phone, 'artemis_http', self.http), patch.object(phone.subprocess, 'run', self.broadcast), \
             patch.object(phone, 'agent', return_value=None), patch.object(phone, 'adb_lines', return_value=['adb screen']):
            for data in (b'', b'<hierarchy/>', b'<wrong/>', b'<broken'):
                self.xml = data
                phone._artemis_retry_at = 0
                self.assertEqual(phone.raw_lines(), (['adb screen'], '[adb]'))
        with patch.object(phone, 'artemis_http', side_effect=OSError('offline')), \
             patch.object(phone, 'agent', return_value=None), patch.object(phone, 'adb_lines', return_value=['adb screen']):
            phone._artemis_retry_at = 0
            self.assertEqual(phone.raw_lines(), (['adb screen'], '[adb]'))

    def test_stop_latches_across_processes(self):
        with patch.object(phone.session, 'kill'), patch.object(phone, 'run') as run:
            phone.t_phone_stop({})
            self.assertTrue(Path(phone.STOP_FILE).exists())
            phone._dev_ok_until = 1e20
            self.assertIn('stopped', phone.ensure().lower())
            run.assert_called_once_with(['adb', 'disconnect'], timeout=8)
            Path(phone.STOP_FILE).unlink()
            self.assertIsNone(phone.ensure())

if __name__ == '__main__':
    unittest.main()
