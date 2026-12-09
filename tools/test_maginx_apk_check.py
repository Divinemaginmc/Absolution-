import tempfile
import unittest
import warnings
import zipfile
from pathlib import Path

from check_maginx_apk import check


class ApkCheckTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.apk = Path(self.tmp.name) / "test.apk"

    def make_zip(self, names):
        with warnings.catch_warnings():
            warnings.simplefilter("ignore", UserWarning)
            with zipfile.ZipFile(self.apk, "w") as z:
                for name in names:
                    z.writestr(name, b"contents")

    def test_valid_archive(self):
        self.make_zip(["AndroidManifest.xml", "resources.arsc", "classes.dex"])
        check(self.apk)

    def test_rejects_duplicates(self):
        self.make_zip(["AndroidManifest.xml", "resources.arsc", "classes.dex", "classes.dex"])
        with self.assertRaisesRegex(ValueError, "duplicate"):
            check(self.apk)

    def test_rejects_missing_or_non_zip(self):
        self.make_zip(["AndroidManifest.xml"])
        with self.assertRaisesRegex(ValueError, "missing"):
            check(self.apk)
        self.apk.write_bytes(b"not an APK")
        with self.assertRaisesRegex(ValueError, "ZIP"):
            check(self.apk)

    def test_rejects_corrupted_entry(self):
        self.make_zip(["AndroidManifest.xml", "resources.arsc", "classes.dex"])
        data = self.apk.read_bytes().replace(b"contents", b"corrupt!", 1)
        self.apk.write_bytes(data)
        with self.assertRaisesRegex(ValueError, "CRC"):
            check(self.apk)


if __name__ == "__main__":
    unittest.main()
