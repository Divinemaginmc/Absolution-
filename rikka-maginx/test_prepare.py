#!/usr/bin/env python3
"""Offline regression checks for source reconstruction (pass the pinned tarball)."""
import subprocess
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent
ARCHIVE = Path(sys.argv.pop(1)).resolve() if len(sys.argv) > 1 else None

class PrepareTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.target = Path(self.temp.name) / 'source'

    def run_prepare(self, archive):
        return subprocess.run([str(ROOT / 'prepare.sh'), str(self.target), str(archive)], capture_output=True, text=True)

    def test_reconstruction_and_no_overwrite(self):
        self.assertEqual(self.run_prepare(ARCHIVE).returncode, 0)
        app = self.target / 'app'
        self.assertIn('applicationId = "com.absolute.maginx.next"', (app / 'build.gradle.kts').read_text())
        self.assertIn('android:icon="@drawable/maginx_launcher"', (app / 'src/main/AndroidManifest.xml').read_text())
        manifest = ET.parse(app / 'src/main/AndroidManifest.xml')
        android = '{http://schemas.android.com/apk/res/android}'
        metadata = {node.get(android + 'name'): node.get(android + 'value') for node in manifest.findall('./application/meta-data')}
        self.assertEqual(metadata['firebase_analytics_collection_deactivated'], 'true')
        self.assertEqual(metadata['firebase_crashlytics_collection_enabled'], 'false')
        self.assertIn('sqlite-android = "80cedc8888df2fe1d22d7f9bf8d9287f621624be"', (self.target / 'gradle/libs.versions.toml').read_text())
        self.assertIn('versionName = "0.1.0-preview"', (app / 'build.gradle.kts').read_text())
        ET.parse(app / 'src/main/res/drawable/maginx_launcher.xml')
        page = app / 'src/main/java/me/rerere/rikkahub/ui/pages/chat'
        self.assertIn('conversation.messageNodes.isEmpty() && !loading', (page / 'ChatList.kt').read_text())
        welcome = (page / 'MaginWelcome.kt').read_text()
        self.assertIn('input.isEditing() || !input.isEmpty()', welcome)
        self.assertNotIn('handleMessageSend', welcome)
        self.assertIn('opticalPress(interaction)', welcome)
        components = app / 'src/main/java/me/rerere/rikkahub/ui/components/ai'
        self.assertIn('opticalGlass(containerShape', (components / 'ChatInput.kt').read_text())
        self.assertIn('translucent = displaySetting.enableBlurEffect', (components / 'ChatTopBarCapsule.kt').read_text())
        self.assertIn('collectIsPressedAsState', (components / 'OpticalGlass.kt').read_text())
        self.assertIn('false && // This fork cannot install RikkaHub updates', (page / 'ChatVM.kt').read_text())
        for path in (app / 'src/main/res').glob('values*/strings.xml'):
            doc = ET.parse(path)
            for element in doc.findall('.//string[@name="app_name"]'):
                self.assertEqual(element.text, 'MAGIN X Next')
        sentinel = self.target / 'do-not-overwrite'
        sentinel.write_text('preserved')
        self.assertNotEqual(self.run_prepare(ARCHIVE).returncode, 0)
        self.assertEqual(sentinel.read_text(), 'preserved')

    def test_rejects_wrong_archive_before_creating_tree(self):
        wrong = Path(self.temp.name) / 'wrong.tar.gz'
        wrong.write_bytes(b'wrong source')
        self.assertNotEqual(self.run_prepare(wrong).returncode, 0)
        self.assertFalse(self.target.exists())

if __name__ == '__main__':
    if ARCHIVE is None:
        raise SystemExit('usage: test_prepare.py PATH_TO_PINNED_ARCHIVE')
    unittest.main()
