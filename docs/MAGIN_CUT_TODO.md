# MAGIN CUT — prioritized product to-do list

Research and planning snapshot: 29 November 2026. Checked items describe verified work; unchecked items remain. The order emphasizes a usable, exportable creator workflow before the larger CapCut-comparable product.

## Where we are now

The repository has an **unreleased foundation**: native project screens, Room storage, video document import, selected-clip Media3 preview, basic split/trim operations and four animated-title preview presets. Motion text is only a Compose preview overlay; it is **not exported**. GitHub Actions built the debug and instrumentation APKs, passed 10 unit tests and three API 29 emulator tests covering launch/project reopening and database recovery/migration ([run 48097942384](https://github.com/Divinemaginmc/Absolution-/actions/runs/48097942384)). A separate API 29 emulator test exported a trimmed H.264/AAC MP4 and verified its tracks and duration ([run 48115245076](https://github.com/Divinemaginmc/Absolution-/actions/runs/48115245076)). Export, import, playback and editing need broader physical-device verification; the user reported that text preview works on their phone. An early debug APK is available as a prerelease; no production MAGIN CUT APK exists yet.

## Phase 0 — Make the foundation trustworthy

**Goal:** get a build that runs on a real phone before adding more unverified features.

- [x] Run the dedicated MAGIN CUT CI workflow and build the debug and instrumentation APKs.
- [x] Run timeline and motion-engine unit tests (10 passed).
- [x] Test launch, project create/reopen, Room close/reopen and migration on an API 29 emulator (3 passed).
- [ ] Investigate the known non-fatal KSP 2.3.5 AWT exception without breaking the existing apps; see [upstream issue](https://github.com/google/ksp/issues/2763).
- [ ] Test multiple video imports, clip preview, trim, split, motion titles and process recreation on emulators and physical devices.
- [ ] Test portrait/landscape, missing media, revoked URI access, unsupported codecs, low storage and app backgrounding; show actionable errors.
- [ ] Preserve existing apps and keep MAGIN CUT isolated. Publish a clearly labeled test APK only after the checks pass.

## Phase 1 — First usable motion-graphics editor

**Goal:** import a clip, make a polished animated title, save the project and export a playable video with the title visible.

### Motion graphics

- [ ] Replace preview-only overlays with a shared, time-based rendering pipeline so **preview and export use the same scene data, timing and styling**.
- [ ] Build a GPU-backed text and shape compositor with correct video fit, rotation, color and clipping. Make preview/export differences visible in tests.
- [ ] Add title-layer duration handles; move, scale and rotate on canvas; support layer ordering and duplication.
- [ ] Add font family/size, color, alignment, stroke, shadow and background controls; bundle or import only properly licensed assets.
- [ ] Turn the existing Rise, Pop, Fade and Typewriter concepts into exportable presets; add kinetic words, lower thirds, counters and callouts.
- [ ] Add position, scale, rotation and opacity keyframes with linear and eased interpolation, a keyframe timeline and editable curves.
- [ ] Add safe-area guides for vertical video and reusable brand colors, fonts and title styles.

### First real export

- [x] First single-clip MP4 export, with H.264 and source AAC audio where supported, and a passing emulator export test.
- [ ] Add 9:16 output and resolution/frame-rate choices (720p/30, 1080p/30) with capability checks.
- [ ] Export the edited clip **including motion graphics**, preserve audio synchronization and write to Android media storage.
- [ ] Harden progress, cancellation, cleanup, validation and error handling, and add the applicable Android foreground-service behavior and timeout. The initial exporter runs while the app is open and may leave an empty or incomplete destination if cancelled or interrupted.
- [ ] Verify the exported file plays in a different Android app and matches the preview at representative frames.
- [ ] Save/reopen a project and successfully export it after the app has been closed.

**Phase 1 acceptance:** a real-device test produces a playable MP4 with the correct video, sound and animated title; no success message without a validated output file.

## Phase 2 — A real mobile timeline

**Goal:** make edits with touch, not fixed buttons.

- [ ] Frame-aware playhead, scrub and seek; pinch zoom, horizontal scrolling, snapping, and timeline thumbnails.
- [ ] Drag clips; trim both ends; split at the playhead; delete, duplicate and reorder. Keep all authoritative timeline times in integer microseconds.
- [ ] Multiple video, image, text and audio tracks with overlapping clips, visibility and locking.
- [ ] Robust undo/redo, transactional autosave, recovery, project duplication/deletion and media relinking.
- [ ] True composition playback across clips and tracks; do not label a selected-clip preview as a complete timeline preview.
- [ ] Add Android Photo Picker for visual media and SAF for documents/audio; handle persisted access and device-dependent formats.

**Phase 2 acceptance:** reopen a multi-clip project, make and undo edits, preview its composition and export the same arrangement.

## Phase 3 — Effects, transitions and sound

**Goal:** build creative control on a reliable compositor.

- [ ] GPU color controls: brightness, contrast, saturation, exposure, temperature and tint; stack, adjust and remove effects.
- [ ] Add blur, sharpen, vignette, glow, grain, RGB split and glitch; verify each shader on representative GPUs.
- [ ] Implement fade/dissolve, slide, zoom, spin, wipe and blur transitions **between real adjacent clips**, with the same result in preview and export.
- [ ] Multiple audio tracks, waveforms, trim/split, volume, mute, fades, basic mixing and clipping prevention.
- [ ] Keyframe volume and effect parameters; keep sound and picture synchronized through edits and export.
- [ ] Add visual/audio assets only with verified licenses and clear offline/online availability.

**Phase 3 acceptance:** an edited multi-track video with transitions, effects and mixed audio exports and plays correctly, with a preview/export comparison.

## Phase 4 — The reel's AI workflow

**Goal:** turn raw talking-head footage into an editable first cut with the user's approval, not an opaque one-click promise.

- [ ] Decode audio, detect speech/silence and propose removable pauses and retakes; let the user review and reverse every cut.
- [ ] Investigate on-device `whisper.cpp` for transcription and word timestamps; benchmark model download size, RAM, speed and accuracy per device and language. Offer smaller models and manual correction.
- [ ] Build editable, word-timed captions: punctuation, names, timing, text styling, safe-area placement and SRT/VTT import/export where practical.
- [ ] Build a storyboard with short beat previews and **Keep / Change / Drop** plus notes.
- [ ] Add an optional prompt/voice assistant that converts requests into inspectable timeline operations; preview and confirm before changes, and make them undoable.
- [ ] Add brand-sheet presets for colors, typography and recurring graphics; retain user control of media and edits.
- [ ] Investigate subject segmentation for titles behind a person, including temporal stability, edge quality and device performance; provide a manual fallback.
- [ ] Offer optional cloud processing only with explicit consent, clear privacy/retention terms and visible costs. Do not promise free unlimited hosted AI.

**Phase 4 acceptance:** a user imports talking footage, reviews suggested cuts and captions, modifies them, adds motion graphics and exports the result.

## Phase 5 — Professional polish and release

- [ ] 24/30/60 fps and 4K options only where encoder, memory and thermal capability permit; offer suitable fallbacks.
- [ ] Thumbnail and waveform caches, preview-quality controls, proxy media, decoder limits, low-memory recovery and background export.
- [ ] Improve audio cleanup, motion tracking, masks, background removal, speed curves and color grading after the fundamentals are reliable.
- [ ] Design a polished, accessible phone/tablet editor: thumb-friendly controls, context-aware panels, responsive timeline and clear touch targets.
- [ ] Device matrix across Android API levels and GPU/codec vendors; tests for rotations, frame rates, variable frame rate, HDR/SDR, odd aspect ratios, long exports and failure recovery.
- [ ] Add privacy policy, third-party notices, asset/model licenses, reproducible signing and 16 KB page compatibility checks; integrate release and download site only when ready.

## Research findings and engineering decisions

1. **CapCut's benchmark is more than effects.** Its published product material highlights multitrack editing, customizable keyframes, captions and a touch-focused workflow. Treat these as competitive goals, not proof that MAGIN CUT already has them. [1](https://www.capcut.com/tools/capcut-for-ipad)
2. **Media3 is a useful foundation, not a complete editor.** Its CompositionPlayer can preview supported compositions and a shared composition can be exported; Google's documentation says multi-video-sequence preview is still in active development. Media3 also documents custom video-compositor settings, so evaluate its actual capabilities before writing or replacing parts of the pipeline. We must supply and test missing timeline, effects, audio and rendering behavior. [2](https://developer.android.com/media/media3/transformer/compositionplayer) [3](https://developer.android.com/media/media3/transformer/videocompositorsettings)
3. **Codec and background limits are real.** Query actual codec capabilities instead of promising 4K or 60 fps on every phone. Android has foreground-service types and time limits for media processing; implement the correct behavior for each OS version. [4](https://developer.android.com/reference/android/media/MediaCodecInfo.CodecCapabilities) [5](https://developer.android.com/about/versions/15/changes/foreground-service-types)
4. **Local speech-to-text is worth testing.** `whisper.cpp` supports Android, quantized models and word-timestamp options, but timestamps and transcription are not guaranteed correct. Benchmark and give users correction tools. [6](https://github.com/ggml-org/whisper.cpp)
5. **Behind-the-head titles require a real mask.** Google's selfie segmentation can produce a foreground mask on Android and supports video streams; this is an option to evaluate, not a guarantee of perfect edges or real-time performance on every device. [7](https://developers.google.com/ml-kit/vision/selfie-segmentation/android)
6. **Remotion is inspiration, not a native Android editor dependency.** The creator's [Claude × Remotion guide](https://milleemd.com/guides/claude-x-remotion/) describes a desktop workflow. MAGIN CUT's UI and primary editing must remain native. If an optional external renderer is ever considered, check its current license and hosting costs; Remotion's free eligibility and paid terms depend on the user's circumstances. [8](https://www.remotion.dev/docs/license/faq)
7. **Avoid relying blindly on abandoned binaries.** The original FFmpegKit repository says it is retired and points to its source-based continuation. If FFmpeg is needed, audit maintenance, build provenance, security, supported ABIs and LGPL/GPL obligations before distribution. [9](https://github.com/arthenica/ffmpeg-kit)
8. **Use scoped media access.** Android's photo picker gives access to selected items and can fall back to the document picker. Test URI permission persistence, revocation and cloud providers rather than assuming every file stays available. [10](https://developer.android.com/training/data-storage/shared/photopicker)

## Next recommended work

**Test the single-clip exporter on a physical phone, then add animated titles to export and verify preview/export consistency.** A phone-playable, preview-matching output is the foundation on which the advanced features can safely grow.
