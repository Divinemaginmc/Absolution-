# MAGIN X Terminal stability work

The existing external Termux connection remains in place. The name and larger toolbar buttons are currently an HTML design concept, not yet applied to Android. No Termux import, embedded distribution or APK release is included.

## Fixes in the Android/bridge source

- Opening settings or the terminal no longer automatically hot-restarts a healthy, older bridge, which could terminate live shells. It shows an update message instead. The wake path also reuses a bridge that recovered during a health check instead of launching the restart script against it.
- Starting a terminal no longer automatically repeats a request after a timeout or lost response: the first request could already have created a session. Only a definite old-bridge missing-endpoint response can fall back to limited line mode. Queued input is not replayed after uncertain delivery. Line mode is not a full PTY.
- Connection freshness is tied to the actual bridge link and monotonic time. A response from an old link cannot mark a newly selected one fresh.
- The bridge incrementally decodes UTF-8 from PTY streams so a multibyte character split between output chunks doesn't become replacement characters. A bridge test sends a character in separate writes.
- At the maximum session count, a command is no longer silently sent into an unrelated existing shell. Operational failures and limited line mode are displayed instead of remaining hidden.
- Terminal output no longer forcibly scrolls to the bottom while the user is reading older lines.
- Size changes now wait for PTY startup, run in order, and keep only the newest pending dimensions. The bridge sends resize messages on a separate control pipe instead of mixing them with keystrokes. Older bridges and bridges without Python report resizing as unavailable rather than sending potentially unsafe control bytes. The shell remains open at its original size.
- The bridge reclaims exited sessions at its limit, or rejects a new shell if all slots are live, instead of terminating another live shell. The Python PTY helper buffers partial writes and delivers input in chunks; pipe errors are reported rather than crashing the entire bridge. An accepted request only means it was queued, not that the shell consumed it; delivery or resize can still fail asynchronously.

A running older bridge remains in place until the user deliberately updates it. Updating or restarting a bridge can end terminal sessions: finish work first. Bridge and code fixes are not yet verified on the user's real Samsung device, keyboard, Termux installation or network conditions. The built-in VT renderer has limitations and these changes cannot guarantee all visual glitches are fixed. Do not uninstall Termux or delete its files to apply the update.
