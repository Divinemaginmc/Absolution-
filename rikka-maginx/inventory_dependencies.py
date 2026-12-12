#!/usr/bin/env python3
"""Produce a preliminary Gradle/POM and web license inventory, NOT legal clearance."""
import argparse
import json
import re
import xml.etree.ElementTree as ET
from pathlib import Path

LINE = re.compile(r'(?:\+---|\\---)\s+([\w.\-]+):([\w.\-]+):(.+)$', re.M)
VERSION = re.compile(r'^[A-Za-z0-9][A-Za-z0-9._+\-]*$')


def inventory(graph: str, cache: Path):
    rows = {}
    for group, artifact, descriptor in LINE.findall(graph):
        # Constraints and unselected alternatives are not proof of runtime
        # artifacts. Where Gradle shows a resolution, use the selected version.
        if ' -> ' in descriptor:
            version = descriptor.split(' -> ', 1)[1].split()[0]
        elif descriptor.startswith('{prefer '):
            version = descriptor[len('{prefer '):].split('}', 1)[0].strip()
        else:
            version = descriptor.split()[0]
        if not VERSION.fullmatch(version):
            continue
        key = (group, artifact, version)
        if key in rows: continue
        poms = list((cache / group / artifact / version).rglob('*.pom'))
        licenses = set()
        for path in poms:
            try:
                root = ET.parse(path).getroot()
                for section in root.findall('./{*}licenses/{*}license'):
                    name = section.findtext('{*}name')
                    url = section.findtext('{*}url')
                    if name: licenses.add((name.strip(), (url or '').strip()))
            except (ET.ParseError, OSError):
                continue
        rows[key] = {'group': group, 'name': artifact, 'version': version,
                     'pom_files_found': len(poms),
                     'declared_licenses': [{'name': n, 'url': u} for n, u in sorted(licenses)]}
    return [rows[k] for k in sorted(rows)]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('graph', type=Path)
    parser.add_argument('cache', type=Path)
    parser.add_argument('web', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    android = inventory(args.graph.read_text(), args.cache)
    if not android: raise SystemExit('No Android dependencies parsed; inventory is incomplete')
    web = json.loads(args.web.read_text())
    if not isinstance(web, dict) or not web: raise SystemExit('No web license data; inventory is incomplete')
    result = {'warning': 'Preliminary metadata only; not a verified packaged-dependency or license audit.',
              'android_runtime': android, 'web_report': web}
    args.output.write_text(json.dumps(result, indent=2, ensure_ascii=False) + '\n')
    unknown = [f"{d['group']}:{d['name']}:{d['version']}" for d in android if not d['declared_licenses']]
    print(f"::notice title=Preliminary dependency inventory::{len(android)} Android coordinates; "
          f"{len(unknown)} without a license in cached POM metadata. Web metadata groups: {len(web)}. Manual review required.")
    for start in range(0, len(unknown), 10):
        print('::warning title=Android metadata requires review::' + ', '.join(unknown[start:start + 10])[:2500])
    for license_name in web:
        if license_name.lower() in ('unknown', 'unlicensed', 'undefined', 'missing'):
            print('::warning title=Web metadata requires review::' + license_name)
    print('Do not treat missing or present POM metadata as a legal conclusion.')

if __name__ == '__main__': main()
