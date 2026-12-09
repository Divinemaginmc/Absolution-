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

## Video Studio workspace

Open **Menu → Video Studio**. The first time, select the existing **internal storage / Download / MAGIN-X-Creative** folder using Android's folder picker. If it doesn't exist yet, create it in Files or ask MAGIN X to check Creative Studio status after configuring Termux. Video Studio takes a persistent grant to that exact folder; it cannot use a folder on an SD card or one with a different name. Import copies an MP4, MOV, MKV or WebM (up to 1 GB) into that folder; it never writes to the source. Tap a clip to play it using the phone's video player, use the two range handles to select an in/out point and tap Preview selection to play that portion of the original. Enter a new `.mp4` name and confirm Export. The output is selected after the tool succeeds and the folder can see it. If the preview player doesn't support the format, FFmpeg may still support it.

The Ask MAGIN X panel sends the selected filename and your prompt through the current chat model. Live Activity shows real Creative Studio calls, including calls from chat and manual export, while MAGIN X is running. Running is an indeterminate state: the existing bridge does **not** stream FFmpeg progress or render intermediate frames. The player shows the source until a completed output is available, not a live preview of the render. Activity is session-only and may include filenames. Stop in chat does not guarantee an already-started Termux process has stopped; inspect the folder before retrying. Requires plugins and Creative Studio enabled, Linux configured for this phone, Termux storage access, Python, FFmpeg and FFprobe. The usual Linux rules still apply. Android file-provider access, video playback, Termux and performance must be tested on the actual phone.
