# MAGIN CUT — engineering plan

## Existing repository

The root Gradle build already contains independent Android applications (`:app`, `:maginx`, `:admin`) using Kotlin, Compose and Material 3. The version catalog provides Room, KSP, lifecycle and coroutine dependencies. The existing release pipeline and website know only those apps. MAGIN CUT must not alter their behavior or signing.

## Product goal and delivery strategy

A native, professional multitrack Android editor, with AI-assisted editing as a later layer. This cannot responsibly be delivered as a single untested change: real-time compositing, synchronization, device codec compatibility and robust exports need substantial implementation and device validation. Ship verifiable vertical slices and keep unavailable controls out of the UI.

## First slice (this change)

- Introduce a standalone `:magincut` Android application (API 26+) and separate source packages for timeline, data and UI.
- Create/list projects with Room persistence; import multiple video documents through SAF, persist URI access and read duration off the UI thread.
- Represent source ranges and timeline positions as integer microseconds; implement and test independent trim and split operations.
- Show the selected clip using Media3, bounded to its edited source range. Save timeline edits immediately. This is a **selected-clip preview**, not a multitrack composition.
- A minimal usable UI, with unsupported features absent rather than nonfunctional buttons.

## Motion inspiration

The [Jack Roberts reel](https://www.instagram.com/reel/DePLcw_Dbwo/) discusses GSAP, Lenis and React Bits for polished **website** motion. Those are web tools, not a drop-in Android video renderer. For MAGIN CUT, translate the principles—deliberate easing, rhythm, staggered entrances and polished animated elements—into native, exportable motion graphics. Do not replace the native editor with a WebView or claim these tools are integrated.

## Motion title slice

- Multiple clip-bound text layers are stored in Room with a schema migration. Rise, Pop, Fade and Typewriter presets evaluate from source-media microseconds; top, center and bottom placement is relative to the fitted video viewport.
- During split, the right-hand clip receives copies with unchanged source-relative timing, preserving their animation phase. Editing a copied layer affects that half only.
- Native Compose overlays are synced to player position in selected-clip preview (roughly 33 ms while playing, 150 ms while paused). This is not frame-accurate GPU compositing or title export.
- Text, preset and position are editable; duration is the original clip range at creation. Drag-to-position, per-property keyframes, individual timing and text styling controls are not yet implemented.
- GitHub Actions compiled the debug app and Android test APK; 10 unit tests and 3 API 29 emulator tests passed, including launch, project reopening and database migration. Playback, title rendering and physical devices remain unverified. KSP 2.3.5 emitted a known non-fatal upstream AWT exception during CI; its shared version has not been changed.

## Subsequent milestones

1. Harden storage: versioned project schema, migrations, atomic durable undo/redo, permissions recovery, thumbnails and instrumented recovery tests. Support images and audio with codec and provider validation.
2. Timeline interaction: multitrack positioning, overlap, gestures, snapping, locking, frame-aware playhead and synchronized preview. Independent deterministic timeline model and tests.
3. Media engine: managed decoders, SurfaceTexture/EGL/OpenGL layer compositor, GPU effect stack, text rendering, transitions and keyframe interpolation. Preview and export must use the same composition semantics.
4. Audio: decode/mix/resample tracks on a consistent timeline, waveforms, volume automation, fades and synchronization tests.
5. Export: capability-aware MediaCodec encoder and muxer, H.264/AAC, MediaStore pending files, foreground queue, progress, cancellation, cleanup and output validation. Use Media3 Transformer only where appropriate; do not substitute it for multitrack compositing.
6. AI editing: optional transcription, cut suggestions, captions and prompt-driven edits; reviewable and reversible, with clear model, privacy and compute requirements.
7. Device test matrix across API levels, codec types, sizes, lifecycle, low-memory cases and actual exported output. Add release and website integration only when tested and ready.

## Explicit limitations

The current slices are not CapCut-comparable; the basic single-clip exporter does not include titles or other clips, and the app does not support audio editing, image layers, GPU effects, transitions, editable keyframes or multitrack preview. Basic motion text is preview-only. There is no claim of device validation. SAF providers and codecs vary; inaccessible or unsupported files must surface an error. No guarantee of zero data loss can be made; storage failures must be reported.
