#!/usr/bin/env python3
"""Exercise the bundled Creative Studio over its real JSON/stdin boundary."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest
import zipfile

SCRIPT = Path(__file__).resolve().parents[1] / 'maginx/src/main/assets/linux/creative-tools.py'

class CreativeStudioTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(); self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name) / 'storage' / 'downloads' / 'MAGIN-X-Creative'
        self.root.parent.mkdir(parents=True)
        self.env = dict(os.environ, HOME=self.tmp.name)

    def call(self, name, **kwargs):
        p = subprocess.run([sys.executable, str(SCRIPT)], input=json.dumps({'tool':name,'arguments':kwargs}),
                           text=True, capture_output=True, env=self.env, timeout=80)
        self.assertEqual(0, p.returncode, p.stderr)
        return json.loads(p.stdout)

    def test_status_listing_and_file_location(self):
        status = self.call('status')
        self.assertTrue(status['ok']); self.assertIn('MAGIN-X-Creative', status['result']['folder'])
        self.assertIn('ffmpeg', status['result']['tools'])
        (self.root / 'file.txt').write_text('data')
        self.assertEqual(['file.txt'], self.call('list_files')['result']['files'])

    def test_docx_round_trip_and_cannot_overwrite(self):
        text = 'Hello & welcome\nA < B\n© 2026'
        result = self.call('write_document', output='story.docx', text=text)
        self.assertTrue(result['ok'], result)
        saved = (self.root / 'story.docx').read_bytes()
        with zipfile.ZipFile(self.root / 'story.docx') as z:
            self.assertIn('word/document.xml', z.namelist())
        self.assertEqual(text, self.call('read_document', input='story.docx')['result']['text'])
        self.assertFalse(self.call('write_document', output='story.docx', text='overwrite')['ok'])
        self.assertEqual(saved, (self.root / 'story.docx').read_bytes())

    def test_paths_extensions_symlinks_and_control_characters_rejected(self):
        self.call('status')
        (self.root / 'link.txt').symlink_to('/etc/passwd')
        for name in ('../escape.txt','/tmp/escape.txt','evil\\name.txt','.hidden.txt'):
            self.assertFalse(self.call('write_document', output=name, text='bad')['ok'], name)
        self.assertFalse(self.call('read_document', input='link.txt')['ok'])
        self.assertFalse(self.call('write_document', output='bad.docx', text='x\u0000z')['ok'])
        self.assertFalse(self.call('write_document', output='bad.pdf', text='x')['ok'])
        self.assertFalse((self.root / 'bad.docx').exists())

    def test_missing_input_and_package_failure_do_not_leave_output(self):
        self.call('status')
        self.assertFalse(self.call('trim_video', input='absent.mp4', output='out.mp4', start=0, duration=1)['ok'])
        (self.root / 'broken.mp4').write_bytes(b'not video')
        result = self.call('trim_video', input='broken.mp4', output='out.mp4', start=0, duration=1)
        self.assertFalse(result['ok'], result)
        self.assertFalse((self.root / 'out.mp4').exists())
        self.assertFalse(any(x.name.startswith('.mx-') for x in self.root.iterdir()))

    def test_docx_size_limit(self):
        self.call('status')
        with zipfile.ZipFile(self.root / 'big.docx', 'w', zipfile.ZIP_DEFLATED) as z:
            z.writestr('word/document.xml', 'x' * 5_000_001)
        self.assertFalse(self.call('read_document', input='big.docx')['ok'])

    def test_filename_cannot_turn_into_shell_command(self):
        self.call('status')
        result = self.call('write_document', output='name;still-a-file.txt', text='ordinary text')
        self.assertTrue(result['ok'], result)
        self.assertEqual('ordinary text', (self.root / 'name;still-a-file.txt').read_text())

    @unittest.skipUnless(shutil.which('ffprobe'), 'FFprobe is not installed')
    def test_disguised_playlist_does_not_access_remote_or_other_files(self):
        self.call('status')
        (self.root / 'playlist.mp4').write_text('#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nhttps://example.invalid/test.m3u8\n')
        result = self.call('inspect_video', input='playlist.mp4')
        self.assertFalse(result['ok'], result)

    @unittest.skipUnless(shutil.which('ffmpeg') and shutil.which('ffprobe'), 'FFmpeg and FFprobe are not installed')
    def test_real_video_trim_resize_and_inspect(self):
        self.call('status')
        src = self.root / 'sample.mp4'
        subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-f','lavfi','-i','testsrc2=size=160x120:rate=15',
                        '-t','2','-c:v','libx264','-pix_fmt','yuv420p',str(src)], check=True, timeout=20)
        original = src.read_bytes()
        inspected = self.call('inspect_video', input=src.name)
        self.assertTrue(inspected['ok'], inspected)
        self.assertGreater(float(inspected['result']['duration_seconds']), 1.9)
        result = self.call('trim_video', input=src.name, output='cut.mp4', start=0.3, duration=1)
        self.assertTrue(result['ok'], result)
        self.assertTrue((self.root / 'cut.mp4').stat().st_size > 100)
        result = self.call('resize_video', input=src.name, output='small.mp4', start=0, duration=1, width=80, height=80)
        self.assertTrue(result['ok'], result)
        info = self.call('inspect_video', input='small.mp4')['result']
        video = next(x for x in info['streams'] if x['codec_type'] == 'video')
        self.assertLessEqual(video['width'], 80); self.assertLessEqual(video['height'], 80)
        self.assertEqual(original, src.read_bytes())
        self.assertFalse(self.call('trim_video', input='sample.mp4', output='sample.mp4', start=0, duration=1)['ok'])
        self.assertEqual(original, src.read_bytes())

    @unittest.skipUnless(shutil.which('magick') or shutil.which('convert'), 'ImageMagick is not installed')
    def test_real_image_resize(self):
        self.call('status')
        magick = shutil.which('magick') or shutil.which('convert')
        subprocess.run([magick, '-size', '200x100', 'xc:red', str(self.root / 'red.png')], check=True, timeout=10)
        original = (self.root / 'red.png').read_bytes()
        r = self.call('resize_image', input='red.png', output='small.png', width=100, height=100)
        self.assertTrue(r['ok'], r)
        self.assertTrue((self.root / 'small.png').is_file())
        self.assertEqual(original, (self.root / 'red.png').read_bytes())

if __name__ == '__main__': unittest.main()
