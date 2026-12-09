#!/usr/bin/env python3
"""CI only: real helper and MAGIN X integration via emulator ADB forward; never print screen content."""
import importlib.util
import json
from pathlib import Path
import tempfile

path = Path(__file__).resolve().parent.parent / 'maginx/src/main/assets/linux/phone-mcp.py'
spec = importlib.util.spec_from_file_location('phone_mcp', path)
phone = importlib.util.module_from_spec(spec)
spec.loader.exec_module(phone)
with tempfile.TemporaryDirectory() as d:
    base = Path(d)
    phone.CONF = str(base / 'phone.json')
    phone.ARTEMIS_TOKEN_FILE = str(base / 'token')
    phone.ARTEMIS_LOCK_FILE = str(base / 'lock')
    (base / 'phone.json').write_text(json.dumps({'artemis_enabled': True}))
    screen = phone.artemis_screen()
    assert screen and screen[0] and screen[1].startswith('[ARTEMIS'), 'Helper screen path failed'
    assert phone.artemis_ping(phone._artemis_token).get('authenticated'), 'Helper auth failed'
    (base / 'phone.json').write_text(json.dumps({'artemis_enabled': False}))
    assert phone.artemis_screen() is None, 'Opt-out failed'
    print('MAGIN X helper integration: authenticated XML read and opt-out passed')
