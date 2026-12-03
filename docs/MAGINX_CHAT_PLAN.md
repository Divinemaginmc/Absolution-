# MAGIN-X chat: Google-style redesign with threads (v-2:2)

**Status: plan only, nothing built yet.** The reference is the owner's screenshot of Google's AI chat (3 Dec).
This expands the "MAGIN-X Google-style redesign" item in `ABSOLUTEMAGIN_PLAN.md` (§2 and §8). That item only said "liquid-glass panel, thinking orb, streamed answers, tool chips". The threads part was never written down, and this file fixes that.

## Where it stands today
- **The panel:** MAGIN-X opens as a full-screen neon panel: `ui/components/AiAssistantSheet.kt`, shown from `RecallHomeScreen`.
- **One conversation only:** a single list in `RecallViewModel.assistantMessages`. "Reset" wipes it.
- **No threads:** there is no history, no titles and no way to go back to an old chat.

## New look (follows the screenshot)

### Empty screen
- Calm dark canvas (graphite `#1F2125`) with soft gradient glows in the theme colour.
- Liquid-glass panels throughout.
- **Top bar:**
  - **Left, ≡✦:** opens the threads drawer.
  - **Centre:** the MAGIN-X glass orb logo in a 4-colour gradient (our own mark, not Google's G).
  - **Right, ⌄:** minimises MAGIN-X back to the app.
- **Middle:** a big "What's on your mind?". It's personalised sometimes ("Evening, Jevi, what's on your mind?") and fades in letter by letter.
- **Suggestions:** 4 chips above the composer, taken from your recent memories and chats. For example: "Summarise today's chat", "Find that meme", "Plan my reminders".
- **Composer**, a rounded glass box like the screenshot:
  - "Ask anything" on the first line.
  - **＋:** a sheet to attach a photo, file, memory, board or chat.
  - **🎤 Mic:** speech to text, with a live waveform in the box.
  - **Lens:** opens the camera, and MaginVision reads the photo.
  - **↑ Send:** a blue circle that lights up when there's text.
  - It rides above the keyboard smoothly, with no jump.

### Threads drawer (≡✦)
- **New chat** button on top.
- **Search** through all threads.
- **Pinned** threads first, then **Today / Yesterday / Previous 7 days / Older**.
- **Titles:** each thread gets an automatic short title, written by Groq from the first question. Groq is free, and it's a tiny call.
- **Long-press a thread:** Rename · Pin · Share · Delete. Swipe to delete, with Undo.
- **Opening:** threads open instantly, showing the last 50 messages straight away and loading older ones as you scroll up.

### Inside a thread
- **Your messages:** right-aligned glass bubbles.
- **MAGIN-X answers:** full width, no bubble (like Google), with headings, lists, code and tables rendered properly.
- **Thinking orb:** pulses while MAGIN-X thinks. The answer then streams in word by word, with a soft fade on each new word.
- **Tool chips** show what MAGIN-X used: 🔎 Search · 🖼 Image · 🧠 Memory · 👁 Vision · 🎞 GIF. Tap a chip to see the sources.
- **Under each answer:** Copy · Share to chat · Save to memory · Regenerate · 👍 / 👎.
- **Media:** images, GIFs from the new KLIPY/GIPHY picker and videos show inline, and MAGIN-X can see them.
- **Kept features:** save image to memory, undo of auto-saved memories, "save idea as memory", the search engine choice and the model label all stay. They move into the new layout.

### Motion (Animation and Transition engines)
- MAGIN-X opens with the Deluxe transition (editable in Transition Studio).
- The drawer slides in with a spring.
- Moving from the empty screen to the first message is one smooth move: the greeting lifts away and the composer slides down.
- Everything is editable in the Director: each part gets an `absEditable` id (`maginx.topbar`, `maginx.greeting`, `maginx.composer`, `maginx.drawer`, `maginx.answer`, `maginx.chips`).

## Storage (Storage engine)
- **Engine:** a new `ai/magin/MaginThreads.kt` (⚑ LANDMARK):
  - One small JSON file per thread in app storage, plus an index file, so it opens fast.
  - Holds the thread id, title, pinned flag, created and updated times, and messages.
  - Up to 200 threads. The oldest unpinned ones are archived first, and the Storage engine's cleanup can clear them.
- **Cloud backup (optional):** a toggle in MAGIN-X settings that syncs threads to the Supabase memory vault (`memory_vault_put/get`), so they survive a reinstall.
- **ViewModel:** `RecallViewModel` changes from one `assistantMessages` list to `currentThreadId`, `threads`, and messages per thread. The old single chat is moved into the first thread automatically.

## Files
| Piece | File |
| --- | --- |
| Thread store and auto titles | `ai/magin/MaginThreads.kt` (new) |
| New panel: empty screen, thread view and composer | `ui/components/AiAssistantSheet.kt` (rebuilt), split into `ui/maginx/MaginXScreen.kt`, `MaginXDrawer.kt`, `MaginXComposer.kt` |
| Wiring | `ui/RecallViewModel.kt` (`askAssistant`, `resetAssistantChat` becomes `newThread`) |
| Landmarks | `docs/LANDMARKS.md` |

## Checks
- **Unit tests:**
  - Saving and loading a thread round-trips correctly.
  - Date grouping (Today, Yesterday and so on).
  - Title fallback when offline (first 6 words).
  - The old single chat moves into a thread.
  - Archiving removes the oldest unpinned threads first.
- **Release:** the cloud build is green and the preview renders before release.
