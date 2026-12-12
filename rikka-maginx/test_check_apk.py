#!/usr/bin/env python3
import struct
import tempfile
import unittest
import zipfile
from pathlib import Path
import check_apk

BADGING = "package: name='com.absolute.maginx.next.debug' versionCode='1' versionName='0.1.0-preview'\nsdkVersion:'26'\napplication-debuggable\n"
TREE = '''    E: application
      E: meta-data
        A: android:name(0x01010003)="firebase_analytics_collection_deactivated" (Raw: "firebase_analytics_collection_deactivated")
        A: android:value(0x01010024)=(type 0x12)0xffffffff
      E: meta-data
        A: android:name(0x01010003)="firebase_crashlytics_collection_enabled" (Raw: "firebase_crashlytics_collection_enabled")
        A: android:value(0x01010024)=(type 0x12)0x0
'''

class ApkTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.apk = Path(self.temp.name) / 'test.apk'
        def fake_elf(machine):
            data = bytearray(100_100)
            data[:6] = b'\x7fELF\x02\x01'
            struct.pack_into('<H', data, 18, machine)
            data[64:64 + len(b'sqlite3_simple_init\0')] = b'sqlite3_simple_init\0'
            return bytes(data)
        self.entries = {k: fake_elf(machine) for k, machine in check_apk.EXPECTED_LIBS.items()}
        self.write(self.entries)

    def write(self, entries):
        with zipfile.ZipFile(self.apk, 'w') as z:
            for key, value in entries.items(): z.writestr(key, value)

    def test_valid(self):
        check_apk.check(self.apk, BADGING, TREE)

    def test_missing_or_modified_library_fails(self):
        for entries in ({}, {**self.entries, next(iter(self.entries)): b'changed'}):
            self.write(entries)
            with self.assertRaises(ValueError): check_apk.check(self.apk, BADGING, TREE)

    def test_wrong_package_or_privacy_flags_fail(self):
        for badging, tree in ((BADGING.replace('.debug', ''), TREE),
                              (BADGING, TREE.replace('0xffffffff', '0x0')),
                              (BADGING, TREE.replace('0x0\n', '0xffffffff\n'))):
            with self.assertRaises(ValueError): check_apk.check(self.apk, badging, tree)

if __name__ == '__main__': unittest.main()
