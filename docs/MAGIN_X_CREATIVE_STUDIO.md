# Creative Studio (first version)

MAGIN X's bundled Creative Studio gives connected chat models small, structured, phone-local editing tools. It does not modify or train NVIDIA, Cloudflare, Pollinations or any other model; model tool-calling quality varies. It does not generate new video. FFmpeg and ImageMagick are independent Termux packages, not embedded executables or third-party MCP servers. No automatic package install is performed.

## Set up on the phone

1. Finish any existing Termux package operation and verify `node -v` works. In MAGIN X, connect **Settings → Linux → This phone (Termux)**. Do not assume the prior Node repair succeeded without checking.
2. In Termux, install the packages you need, reviewing the package changes and prompts:
   ```sh
   pkg install python ffmpeg imagemagick poppler
   termux-setup-storage
   ```
   Grant Termux storage access if you choose to use the shared Downloads folder. `poppler` supplies `pdftotext`; it is optional if PDF text is not needed. FFmpeg and ImageMagick are likewise only needed for their corresponding operations. If a package operation is already running, let it finish; do not delete package-manager locks.
3. Open MAGIN X with plugins enabled. Creative Studio is added once for existing installations and listed under Plugins. It can be disabled or removed. Ask it to **check Creative Studio status**: this creates `Downloads/MAGIN-X-Creative` if storage is available and reports which programs are found. Put **copies** of source files in that folder using your phone's Files app. The current chat attachment picker does not transfer files into the Termux Creative folder.
4. Ask, for example, “List my Creative Studio files, inspect `sample.mp4`, then trim the first 10 seconds into `sample-cut.mp4`.” A successfully created file appears in `Downloads/MAGIN-X-Creative`; it is not automatically attached to chat. Verify the output visually and audibly before sharing.

## Current tools and limits

- List local files; inspect MP4/MOV/MKV/WebM with FFprobe.
- Trim or resize an existing clip to H.264/AAC MP4 with FFmpeg, with a 55-second processing timeout. Output must have a new filename. Resolution limits, media input limits and validation apply. Long videos may time out; there is no background-render/resume system yet.
- Resize JPEG/PNG/WebP with ImageMagick, stripping metadata on the new file. This is image processing, not image generation.
- Read UTF-8 text/Markdown, basic DOCX text, or selectable PDF text (`pdftotext`); create new TXT, Markdown or simple DOCX files. No scanned-PDF OCR, layout-preserving PDF/DOCX editing, PDF creation, spreadsheets or presentations. Text is capped at 20,000 characters.
- No clip merging, audio mixing, effects, animated captions, timeline editor, AI-generated video or publishing. These require future work and device testing.

The tools use fixed argument lists rather than model-generated shell commands, accept only names inside the dedicated folder, reject links and overwrites, restrict common media input formats/protocols, and leave originals unchanged in normal operation. They are **not an Android security sandbox**: Termux and its native programs retain their granted permissions, files can change concurrently, and malformed media can expose bugs in native decoders. Only process files you trust. Failed or interrupted processes may leave temporary files or an empty reserved output: inspect the folder before retrying.

Files processed by FFmpeg/ImageMagick stay local, but filenames, extracted document text and tool results can be included in the conversation sent to the model provider selected by MAGIN X. Cloud model use may require internet or incur costs under the provider's terms. No live model, Termux device, Android shared-storage flow or phone performance has been verified by the automated tests.
