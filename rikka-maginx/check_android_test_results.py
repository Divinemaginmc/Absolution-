#!/usr/bin/env python3
"""Fail closed unless the intended Android UI test actually ran and passed."""
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def verify(directory: Path) -> None:
    found = []
    for report in directory.rglob('*.xml'):
        root = ET.parse(report).getroot()
        for case in root.iter('testcase'):
            if (case.get('classname', '').endswith('.MaginWelcomeTest') and
                    case.get('name') == 'starterSetsDraftButNeverOverwritesOrSends'):
                found.append(case)
    if len(found) != 1:
        raise ValueError(f'Expected exactly one welcome UI test result, found {len(found)}')
    if any(child.tag in ('failure', 'error', 'skipped') for child in found[0]):
        raise ValueError('Welcome UI test did not pass')


if __name__ == '__main__':
    if len(sys.argv) != 2:
        raise SystemExit('usage: check_android_test_results.py RESULT_DIR')
    try:
        verify(Path(sys.argv[1]))
    except (ValueError, ET.ParseError, OSError) as exc:
        root = Path(sys.argv[1])
        entries = []
        for report in root.rglob('*.xml'):
            try:
                parsed = ET.parse(report).getroot()
                entries.extend(f"{report.name}:{case.get('classname')}#{case.get('name')}" for case in parsed.iter('testcase'))
            except ET.ParseError:
                entries.append(f"{report.name}: invalid XML")
        details = str(exc) + '; reports: ' + (', '.join(entries) if entries else 'none found')
        print('::error title=Android test report check failed::' + details.replace('%', '%25')[:3500])
        raise SystemExit(1)
    print('Verified that the expected welcome UI test ran and passed.')
