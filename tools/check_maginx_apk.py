#!/usr/bin/env python3
"""Check ZIP integrity and basic APK contents; Android tools still verify metadata and signatures."""
import collections
import pathlib
import sys
import zipfile


def check(path: pathlib.Path) -> None:
    if not zipfile.is_zipfile(path):
        raise ValueError("not a readable ZIP/APK")
    with zipfile.ZipFile(path) as apk:
        infos = apk.infolist()
        counts = collections.Counter(info.filename for info in infos)
        duplicate = [name for name, count in counts.items() if count > 1]
        if duplicate:
            raise ValueError("duplicate ZIP entries: " + ", ".join(duplicate[:5]))
        for info in infos:
            if info.flag_bits & 1:
                raise ValueError("encrypted ZIP entry: " + info.filename)
        required = {"AndroidManifest.xml", "resources.arsc", "classes.dex"}
        missing = required - counts.keys()
        if missing:
            raise ValueError("missing APK entries: " + ", ".join(sorted(missing)))
        bad = apk.testzip()
        if bad:
            raise ValueError("ZIP CRC/header failure: " + bad)
        abis = sorted({name.split("/")[1] for name in counts if name.startswith("lib/") and name.endswith(".so") and len(name.split("/")) >= 3})
        print(f"ZIP: {len(infos)} entries, all CRCs pass; size: {path.stat().st_size} bytes")
        print("Native ABIs: " + (", ".join(abis) if abis else "none"))


if __name__ == "__main__":
    try:
        check(pathlib.Path(sys.argv[1]))
    except (IndexError, OSError, ValueError, zipfile.BadZipFile) as exc:
        sys.exit(f"APK ZIP check failed: {exc}")
