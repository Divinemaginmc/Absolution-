# MAGIN X workspace redesign — first slice

MAGIN X remains a separate Android app. MAGIN CUT is paused; no assistant has been embedded in it.

## For review

- [ ] An emerald assistant workspace inspired by the supplied reference, with a coding-task focus.
- [ ] Task suggestions put editable text into the composer; they do not run a job automatically.
- [ ] Existing chat, agent mode, attachments, persona selection, tool confirmations, history and status panel remain connected to their existing implementations.
- [ ] Settings → Developer tools → Termux workspace opens the preserved interactive Termux UI, including its existing tabs, plugins and themes. The existing status shortcuts are also retained.
- [ ] The assistant opens on app startup; an old persisted terminal-mode choice no longer bypasses it. Opening and leaving the terminal does not intentionally end PTY sessions.

This is a visual/navigation first slice, not feature parity with Claude Code or proof that every existing integration works. No Claude model was added, and no capabilities were copied from Claude Code. Local build/emulator testing depends on Android tooling; CI results and physical-device verification should be recorded separately.

## Next work

Audit the existing model, repository, file, terminal, MCP, skills and approval flows individually. Define testable parity targets, improve them in small reversible stages, and report provider, privacy, safety and reliability limits accurately. Keep MAGIN CUT separate until its integration is explicitly scoped and approved.
