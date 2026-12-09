#!/usr/bin/env python3
"""Fake ADB and a local HTTP helper: no real device or screen data required."""
import contextlib
import importlib.util
import io
import json
import os
from pathlib import Path
import tempfile
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from unittest import mock

spec = importlib.util.spec_from_file_location("bench", Path(__file__).with_name("artemis_phone_bench.py"))
bench = importlib.util.module_from_spec(spec)
spec.loader.exec_module(bench)

FAKE_ADB = r'''#!/usr/bin/env python3
import os, re, sys
p = os.environ['TEST_TOKEN_FILE']
a = sys.argv[1:]
if a == ['get-state']:
    print('device')
elif a == ['shell']:
    for line in sys.stdin:
        marker = re.search(r'(MXBENCH_[0-9a-f]+):\$ec', line).group(1)
        print('<hierarchy><node text="PRIVATE_TEST_SCREEN" bounds="[0,0][10,10]"/></hierarchy>')
        print(marker + ':0', flush=True)
elif a[:3] == ['shell', 'am', 'broadcast']:
    if '--es' in a:
        open(p, 'w').write(a[-1])
    elif os.path.exists(p):
        os.unlink(p)
else:
    print('unexpected fake command', file=sys.stderr)
    sys.exit(1)
'''

class BenchmarkTest(unittest.TestCase):
    def test_measure_uses_persistent_adb_and_does_not_print_screen_or_token(self):
        with tempfile.TemporaryDirectory() as folder:
            Path(folder, "adb").write_text(FAKE_ADB)
            Path(folder, "adb").chmod(0o755)
            token_file = Path(folder, "session")
            class Handler(BaseHTTPRequestHandler):
                def log_message(self, *_args): pass
                def do_GET(self):
                    token = token_file.read_text() if token_file.exists() else None
                    if self.path == "/ping":
                        body = json.dumps({"service": "ArtemisAccessibilityService", "protocol_version": 2,
                                           "version_code": 6, "token_set": bool(token),
                                           "authenticated": bool(token and self.headers.get("X-Artemis-Token") == token)}).encode()
                        self.send_response(200)
                    elif self.path == "/dump_xml" and token and self.headers.get("X-Artemis-Token") == token:
                        body = b'<hierarchy><node text="PRIVATE_HELPER_SCREEN" bounds="[0,0][10,10]"/></hierarchy>'
                        self.send_response(200)
                    else:
                        body = b'{}'; self.send_response(401)
                    self.send_header("Content-Length", str(len(body)))
                    self.end_headers(); self.wfile.write(body)
            server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
            thread = threading.Thread(target=server.serve_forever, daemon=True)
            thread.start()
            output = io.StringIO()
            try:
                with mock.patch.dict(os.environ, {"PATH": folder + os.pathsep + os.environ["PATH"], "TEST_TOKEN_FILE": str(token_file)}), \
                     mock.patch.object(bench, "HELPER", "http://127.0.0.1:%d" % server.server_port), \
                     contextlib.redirect_stdout(output):
                    bench.measure()
                report = output.getvalue()
                self.assertIn("MAGIN X ADB:", report)
                self.assertIn("ARTEMIS helper:", report)
                self.assertIn("readable elements 1–1", report)
                self.assertNotIn("PRIVATE_TEST_SCREEN", report)
                self.assertNotIn("PRIVATE_HELPER_SCREEN", report)
                self.assertFalse(token_file.exists(), "temporary token should be cleared")
            finally:
                server.shutdown(); server.server_close(); thread.join()

    def test_refuses_to_replace_existing_session_token(self):
        with mock.patch.object(bench, "require_device"), mock.patch.object(bench, "ping", return_value={"token_set": True}), \
             mock.patch.object(bench, "set_token") as set_token:
            with self.assertRaisesRegex(bench.BenchError, "already in use"):
                bench.measure()
            set_token.assert_not_called()

    def test_empty_hierarchy_is_not_a_valid_measurement(self):
        with self.assertRaises(bench.BenchError): bench.readable_count(b"<hierarchy/>")
        with self.assertRaises(bench.BenchError): bench.readable_count(b"error: no device")

    def test_wrong_download_hash_is_not_installed(self):
        class Response:
            def __enter__(self): return self
            def __exit__(self, *_args): pass
            def read(self, *_args): return b'{"encoding":"base64","content":"bm90IHRoZSBvZmZpY2lhbCBhcGs="}'
        with mock.patch.object(bench, "require_device"), mock.patch.object(bench, "adb", return_value=b"") as adb, \
             mock.patch.object(bench.urllib.request, "urlopen", return_value=Response()):
            with self.assertRaisesRegex(bench.BenchError, "checksum"):
                bench.install_helper()
            self.assertFalse(any(call.args[0] == "install" for call in adb.call_args_list))

if __name__ == "__main__": unittest.main()
