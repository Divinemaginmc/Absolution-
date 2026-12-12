#!/usr/bin/env python3
"""Fail-closed checks for the experimental universal debug APK (not a release audit)."""
import hashlib
import re
import sys
import zipfile
from pathlib import Path

EXPECTED_LIBS = {
    'lib/arm64-v8a/libsimple.so': '1cbe46439047b7cb9e50e7b620b8977f7142fe283ed42cbe24adf504d3819815',
    'lib/x86_64/libsimple.so': 'ea3677977ccb4f6480cdc9ad09f6931801ce8dfee99108cea31609e4a41a40e3',
}


def check(apk: Path, badging: str, tree: str) -> None:
    if not re.search(r"^package: name='com\.absolute\.maginx\.next\.debug'", badging, re.M):
        raise ValueError('Unexpected package ID')
    if not re.search(r"^sdkVersion:'26'", badging, re.M):
        raise ValueError('Unexpected minimum Android version')
    if not re.search(r'^application-debuggable', badging, re.M):
        raise ValueError('Expected explicit debug-only build')
    if "versionName='0.1.0-preview'" not in badging:
        raise ValueError('Unexpected preview version')
    # aapt indents each E: meta-data's attributes immediately underneath it.
    sections = re.findall(r'^\s*E: meta-data[^\n]*\n((?:\s*A: [^\n]*\n)*)', tree, re.M)
    for name, value in (
        ('firebase_analytics_collection_deactivated', '0xffffffff'),
        ('firebase_crashlytics_collection_enabled', '0x0'),
    ):
        matches = [chunk for chunk in sections if f'"{name}"' in chunk]
        if len(matches) != 1 or not re.search(r'android:value[^\n]*\)\s*' + re.escape(value) + r'(?:\s|$)', matches[0]):
            raise ValueError(f'Expected manifest flag missing or incorrect: {name}')
    with zipfile.ZipFile(apk) as z:
        names = z.namelist()
        if len(names) != len(set(names)):
            raise ValueError('Duplicate APK entries')
        for entry, expected in EXPECTED_LIBS.items():
            if entry not in names:
                raise ValueError(f'Missing {entry}')
            actual = hashlib.sha256(z.read(entry)).hexdigest()
            if actual != expected:
                raise ValueError(f'Unexpected native library contents: {entry}')


if __name__ == '__main__':
    if len(sys.argv) != 4:
        raise SystemExit('usage: check_apk.py APK BADGING_FILE XMLTREE_FILE')
    try:
        check(Path(sys.argv[1]), Path(sys.argv[2]).read_text(), Path(sys.argv[3]).read_text())
    except (ValueError, OSError, zipfile.BadZipFile) as exc:
        raise SystemExit(str(exc))
    print('Verified debug identity, minimum Android, manifest flags, and both native ABIs.')
