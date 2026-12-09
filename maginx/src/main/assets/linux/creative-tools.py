#!/usr/bin/env python3
"""MAGIN X Creative Studio: one structured request on stdin, one JSON result on stdout.
No network or shell commands; user-selected files live in a dedicated Downloads folder.
"""
import json
import math
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile
from xml.etree import ElementTree as ET
from xml.sax.saxutils import escape

ROOT = Path.home() / 'storage' / 'downloads' / 'MAGIN-X-Creative'
MAX_INPUT = 1_000_000_000
MAX_TEXT = 20_000
VIDEO = {'.mp4', '.mov', '.mkv', '.webm'}
IMAGE = {'.jpg', '.jpeg', '.png', '.webp'}
DOC = {'.txt', '.md', '.docx', '.pdf'}

class Problem(Exception):
    pass

def filename(value, allowed):
    if not isinstance(value, str) or not value or len(value) > 180 or value in ('.', '..'):
        raise Problem('Use a file name in MAGIN-X-Creative, not a path.')
    if '/' in value or '\\' in value or value.startswith('.') or any(ord(c) < 32 for c in value):
        raise Problem('Use a file name in MAGIN-X-Creative, not a path.')
    if Path(value).suffix.lower() not in allowed:
        raise Problem('Unsupported file type. Allowed: ' + ', '.join(sorted(allowed)))
    return ROOT / value

def prepare():
    if not ROOT.parent.is_dir():
        raise Problem('Downloads storage is not available to Termux. In Termux run termux-setup-storage and allow access, then retry.')
    ROOT.mkdir(mode=0o700, exist_ok=True)
    if ROOT.is_symlink() or not ROOT.is_dir():
        raise Problem('Creative folder must be a real directory, not a link.')

def input_file(value, allowed):
    p = filename(value, allowed)
    if p.is_symlink() or not p.is_file():
        raise Problem('Input not found as a regular file in MAGIN-X-Creative: ' + p.name)
    if p.stat().st_size > MAX_INPUT:
        raise Problem('Input exceeds the 1 GB safety limit.')
    return p

def output_reserve(name, allowed):
    p = filename(name, allowed)
    try:
        fd = os.open(str(p), os.O_CREAT | os.O_EXCL | os.O_WRONLY | getattr(os, 'O_NOFOLLOW', 0), 0o600)
        os.close(fd)
    except FileExistsError:
        raise Problem('Output already exists; choose a new name. Nothing was overwritten.')
    return p

def run(argv, timeout=55):
    try:
        result = subprocess.run(argv, stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=timeout, check=False)
    except FileNotFoundError:
        raise Problem('Missing ' + argv[0] + '. Install it from MAGIN X Termux Plugins or Termux, then retry.')
    except subprocess.TimeoutExpired:
        raise Problem('Processing exceeded the time limit; no output was kept. Try a shorter or smaller input.')
    if result.returncode:
        err = result.stderr.decode('utf-8', 'replace').strip()
        raise Problem('Processing failed; no output was kept. ' + err[-600:])
    if len(result.stdout) > 2_000_000:
        raise Problem('Result was too large to inspect safely.')
    return result.stdout.decode('utf-8', 'replace')

def publish(output, allowed, callback):
    final = output_reserve(output, allowed)
    tmp = None
    try:
        fd, name = tempfile.mkstemp(prefix='.mx-', suffix=final.suffix, dir=str(ROOT))
        os.close(fd)
        tmp = Path(name)
        callback(tmp)
        if not tmp.is_file() or tmp.stat().st_size == 0:
            raise Problem('Processing produced no output; nothing was kept.')
        os.replace(str(tmp), str(final))
        tmp = None
        return {'message': 'Created a new file; the original was not changed.', 'file': final.name,
                'location': 'Downloads/MAGIN-X-Creative/' + final.name, 'bytes': final.stat().st_size}
    except BaseException:
        try: final.unlink()
        except OSError: pass
        raise
    finally:
        if tmp is not None:
            try: tmp.unlink()
            except OSError: pass

def number(value, label, low, high):
    if isinstance(value, bool): raise Problem(label + ' must be a number.')
    try: n = float(value)
    except (TypeError, ValueError): raise Problem(label + ' must be a number.')
    if not math.isfinite(n) or not low <= n <= high: raise Problem(label + ' is outside the supported range.')
    return n

def dimension(v, label):
    n = number(v, label, 16, 4096)
    if int(n) != n: raise Problem(label + ' must be a whole number.')
    return int(n)

def media_info(p):
    data = run(['ffprobe', '-v', 'error', '-protocol_whitelist', 'file,pipe', '-format_whitelist', 'mov,matroska', '-show_entries',
                'format=duration,size:stream=codec_type,codec_name,width,height', '-of', 'json', str(p) ], timeout=15)
    try: obj = json.loads(data)
    except ValueError: raise Problem('Could not parse media information.')
    streams = obj.get('streams', [])[:10]
    return {'file': p.name, 'duration_seconds': obj.get('format', {}).get('duration'), 'streams': streams}

def video(a, resize=False):
    src = input_file(a.get('input'), VIDEO)
    out = a.get('output')
    if Path(str(out or '')).suffix.lower() != '.mp4':
        raise Problem('Video output must be a new .mp4 file.')
    start = number(a.get('start', 0), 'start', 0, 86400)
    duration = number(a.get('duration'), 'duration', 0.1, 1800)
    opts = ['ffmpeg', '-hide_banner', '-loglevel', 'error', '-nostdin', '-y', '-protocol_whitelist', 'file,pipe',
            '-ss', str(start), '-format_whitelist', 'mov,matroska', '-i', str(src), '-t', str(duration)]
    if resize:
        width, height = dimension(a.get('width'), 'width'), dimension(a.get('height'), 'height')
        if width % 2 or height % 2: raise Problem('Width and height must be even numbers for MP4 encoding.')
        opts += ['-vf', 'scale=%d:%d:force_original_aspect_ratio=decrease:force_divisible_by=2' % (width, height)]
    opts += ['-map', '0:v:0', '-map', '0:a:0?', '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '23',
             '-pix_fmt', 'yuv420p', '-c:a', 'aac', '-movflags', '+faststart']
    def work(tmp):
        run(opts + [str(tmp)])
        info = media_info(tmp)
        if not any(x.get('codec_type') == 'video' for x in info.get('streams', [])):
            raise Problem('Output has no video stream; nothing was kept.')
        try:
            duration_out = float(info.get('duration_seconds') or 0)
        except (TypeError, ValueError):
            duration_out = 0
        if not math.isfinite(duration_out) or duration_out <= 0:
            raise Problem('Output has no playable duration; nothing was kept.')
    return publish(out, {'.mp4'}, work)

def image(a):
    src = input_file(a.get('input'), IMAGE)
    out = a.get('output')
    w, h = dimension(a.get('width'), 'width'), dimension(a.get('height'), 'height')
    exe = shutil.which('magick') or shutil.which('convert')
    if not exe: raise Problem('ImageMagick is missing. Install imagemagick in Termux, then retry.')
    fmt = {'.jpg': 'JPEG', '.jpeg': 'JPEG', '.png': 'PNG', '.webp': 'WEBP'}
    def work(tmp):
        run([exe, '-limit', 'memory', '128MiB', '-limit', 'map', '256MiB', '-limit', 'disk', '512MiB',
             fmt[src.suffix.lower()] + ':' + str(src) + '[0]', '-auto-orient', '-resize', '%dx%d>' % (w, h), '-strip',
             fmt[tmp.suffix.lower()] + ':' + str(tmp)])
    return publish(out, IMAGE, work)

def document_read(a):
    p = input_file(a.get('input'), DOC)
    if p.stat().st_size > 20_000_000: raise Problem('Document is too large to read (20 MB maximum).')
    if p.suffix.lower() in ('.txt', '.md'):
        return {'file': p.name, 'text': p.read_bytes()[:MAX_TEXT].decode('utf-8', 'replace'), 'truncated': p.stat().st_size > MAX_TEXT}
    if p.suffix.lower() == '.pdf':
        text = run(['pdftotext', '-enc', 'UTF-8', str(p), '-' ], timeout=15)
        if not text.strip(): raise Problem('No selectable PDF text found; scanned PDFs need OCR, which is not provided here.')
        return {'file': p.name, 'text': text[:MAX_TEXT], 'truncated': len(text) > MAX_TEXT}
    try:
        with zipfile.ZipFile(p) as z:
            info = z.getinfo('word/document.xml')
            if info.file_size > 5_000_000: raise Problem('DOCX content is too large to read.')
            root = ET.fromstring(z.read(info))
        ns = {'w': 'http://schemas.openxmlformats.org/wordprocessingml/2006/main'}
        text = '\n'.join(''.join(n.text or '' for n in para.findall('.//w:t', ns)) for para in root.findall('.//w:p', ns))
        return {'file': p.name, 'text': text[:MAX_TEXT], 'truncated': len(text) > MAX_TEXT,
                'note': 'Extracted text only; formatting, images, headers and footers are not preserved.'}
    except (KeyError, zipfile.BadZipFile, ET.ParseError):
        raise Problem('Could not read this DOCX document.')

def document_write(a):
    name, text = a.get('output'), a.get('text')
    if not isinstance(text, str) or not text.strip() or len(text) > MAX_TEXT:
        raise Problem('Document text must be nonempty and at most 20,000 characters.')
    if any(ord(ch) < 32 and ch not in ('\n', '\r', '\t') for ch in text):
        raise Problem('Document text contains unsupported control characters.')
    suffix = Path(str(name or '')).suffix.lower()
    def work(tmp):
        if suffix in ('.txt', '.md'):
            tmp.write_text(text, encoding='utf-8'); return
        paras = ''.join('<w:p><w:r><w:t xml:space="preserve">' + escape(line) + '</w:t></w:r></w:p>' for line in text.split('\n'))
        xml = '<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>' + paras + '<w:sectPr/></w:body></w:document>'
        types = '<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>'
        rels = '<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>'
        with zipfile.ZipFile(tmp, 'w', zipfile.ZIP_DEFLATED) as z:
            z.writestr('[Content_Types].xml', types); z.writestr('_rels/.rels', rels); z.writestr('word/document.xml', xml)
    return publish(name, {'.txt', '.md', '.docx'}, work)

def main(request):
    prepare()
    op = request.get('tool')
    a = request.get('arguments') or {}
    if not isinstance(a, dict): raise Problem('Arguments must be an object.')
    if op == 'status':
        return {'folder': 'Downloads/MAGIN-X-Creative', 'tools': {x: bool(shutil.which(x)) for x in ['python3', 'ffmpeg', 'ffprobe', 'magick', 'convert', 'pdftotext']},
                'instructions': 'Put copies of files in this folder. Output files are new; existing files are never overwritten. Text and filenames sent to the AI provider depend on your model settings.'}
    if op == 'list_files':
        files = sorted((p.name for p in ROOT.iterdir() if not p.name.startswith('.') and not p.is_symlink() and p.is_file()), key=str.casefold)
        return {'folder': 'Downloads/MAGIN-X-Creative', 'files': files[:200], 'truncated': len(files) > 200}
    if op == 'inspect_video': return media_info(input_file(a.get('input'), VIDEO))
    if op == 'trim_video': return video(a)
    if op == 'resize_video': return video(a, True)
    if op == 'resize_image': return image(a)
    if op == 'read_document': return document_read(a)
    if op == 'write_document': return document_write(a)
    raise Problem('Unknown creative tool.')

if __name__ == '__main__':
    try:
        raw = sys.stdin.buffer.read(1_000_001)
        if len(raw) > 1_000_000: raise Problem('Request is too large.')
        result = main(json.loads(raw.decode('utf-8')))
        print(json.dumps({'ok': True, 'result': result}, ensure_ascii=False))
    except (Problem, OSError, ValueError, TypeError) as e:
        print(json.dumps({'ok': False, 'error': str(e)}, ensure_ascii=False))
