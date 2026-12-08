# MAGIN CUT — feature checklist for your review

This is the proposed full scope, grouped in the order we can build and test it. **Done** means the feature exists in the test app; it does not mean every device has been tested. **In progress** and **Planned** are not finished. Please review the list and tell us what to add, remove or prioritize.

## 1. Foundation and familiar editor

- **Done, early test:** native Android app, projects, saving/reopening, familiar preview and clip strip, play/seek, split at playhead, one-second end trim, on-screen help.
- **Done, early test:** preview-only animated text with Rise, Pop, Fade and Typewriter presets. You confirmed that text graphics work on your phone.
- **In progress:** test import, playback, editing, project recovery and error handling on more phones. Automated unit and emulator checks do not replace device testing.
- **Planned:** full touch timeline, dragging clips, adjustable trim handles, undo/redo, deletion, duplication, thumbnails and faster navigation.

## 2. Export — build this before claiming a complete editor

- **Done, early test:** export one selected clip to a chosen MP4 destination, including source audio when supported. Output is validated before success. An API 29 emulator exported and inspected a trimmed H.264/AAC sample; a physical-phone test is still needed.
- **Planned:** include all clips and motion text, make export match preview, add audio mixing, progress/cancel, background execution and recovery.
- **Planned:** resolution and frame-rate choices, codec checks, 720p, 1080p and 4K on capable devices.

## 3. Motion graphics and text

- **Planned:** drag/scale/rotate text on the preview; adjust timing, font, size, color, outline, shadow and background.
- **Planned:** animated shapes, lower thirds, callouts, counters, charts, kinetic typography and reusable motion presets.
- **Planned:** keyframes and easing curves for position, scale, rotation, opacity, volume and effects.
- **Planned:** branding kit with colors and fonts, safe-area guides, and render all motion into the final video.

## 4. Multitrack video and effects

- **Planned:** multiple video, photo, text and audio tracks with overlays, visibility, locking, snapping and timeline zoom.
- **Planned:** color adjustments; blur, sharpen, vignette, glow, grain, RGB split and glitch.
- **Planned:** real transitions between clips, including fade, dissolve, slide, zoom, spin, wipe and blur.
- **Planned:** masking, subject cutout, behind-the-head text, motion tracking and speed curves.

## 5. Audio and captions

- **Planned:** import audio, waveform display, trim/split, volume, mute, fades, effects and mixing.
- **Planned:** speech transcription, editable word-synced captions, animated caption styles and SRT/VTT support.
- **Planned:** test offline transcription on real devices; make optional cloud services and any costs explicit.

## 6. AI editing workflow

- **Planned:** suggest silence/retake cuts, prompt or voice instructions, brand-aware graphics and an editable first cut.
- **Planned:** storyboard preview with Keep / Change / Drop and notes; every AI suggestion must be reviewable and reversible.
- **Planned:** optional screen recording/reframing and other creator tools after the core editor works.

## 7. Reliability, privacy and release

- **Planned:** safe autosave/recovery, missing-media relinking, background export, storage cleanup and device capability checks.
- **Planned:** performance and real-device tests for codecs, orientation, low memory, long exports and preview/export consistency.
- **Planned:** asset and model license review, privacy information, stable production signing and a release APK.

**Current priority:** test single-clip export on your phone, then make motion text render into that export. The full scope is not yet complete.
