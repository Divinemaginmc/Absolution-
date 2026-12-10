# MAGIN X website studio

Coding builds focus on websites rather than native Android/iOS apps. Start with a website request or `/vibe` and optionally tap a portfolio, business or landing-page starter to prefill the composer. Starters are editable and do not send themselves. Chat and other MAGIN X features remain separate.

The website builder asks the model for a complete single `index.html` with inline CSS and JavaScript. The existing Studio protocol receives model output as named fenced files internally and hides the file blocks from the build chat. After a complete, non-error reply appears in the project card, the app validates the basic structure and writes a real `index.html` in private app storage. **Save HTML** opens Android's document picker to export a copy wherever the user chooses. Preview is optional and uses the existing in-app WebView; it is not a localhost server. Publishing and GitHub actions are separate, user-initiated actions.

The checks detect missing HTML boundaries, oversized content, additional files and some local resource references. They do not prove HTML correctness, accessibility, functionality, security, or absence of every external request. Model output can be wrong. Older multi-file project versions remain viewable in Studio, but single-file export refuses them rather than silently producing a broken file. External HTTPS resources, if present, may require connectivity. Backups and chat sync preserve chat contents; exported HTML is separate. Private copies are removed when the related chat is deleted, but user-exported files remain. Background completion and the visible project card can both save the same version; private writes use separate temporary files and are serialized to prevent collisions.

## How the brief skill works

**Website Brief** is a built-in, switchable MAGIN X skill. Like other built-ins, it is Kotlin `Skill` metadata plus a plain-language instruction. Imported skills use `SKILL.md`: optional simple YAML front matter (`name`, `description`) followed by Markdown instructions; the existing parser is intentionally a limited front-matter parser, not a full YAML implementation.

For website builds only, the enabled Website Brief instruction is added to the system context **before** the model receives the user's normal message. It asks the model to organize purpose, audience, style, constraints and acceptance criteria without changing the user's intent. It does **not** run a separate rewriting model, modify the user's saved message, or guarantee the model will obey. It doesn't send the prompt to an extra provider. Higher-priority safety and user instructions remain in force. No blanket automation or deployment is authorized by the skill.

Real model behavior, SAF export and rendering on an actual phone still need device tests. HTML/CSS/JS is not a native Android app, a backend or a deployed service; a standalone HTML file is not proof those capabilities exist.

## Website Craft

Website Craft is a separate default-on, switchable built-in instruction skill for website build turns, including follow-ups. It emphasizes brief-specific visual design, honest working actions, accessibility, and reviewing only with tools actually available. Disabling it leaves Website Brief independently controllable. It does not add a model, browser automation, guaranteed tests or autonomous revision, and the original user message remains unchanged. The portable `prototypes/maginx/skills/website-craft/SKILL.md` remains a separate reference; it is not installed by the HTML prototype.

If the current project exceeds the prompt budget, the Studio instruction now tells the model not to invent a rewrite of an unseen file. This is advisory, not enforcement: the model can still make mistakes, so review changes and retain the prior version. Large-file revision remains limited.


## Existing Android browser tools

The optional DevTools/WebInspect plugin can run an off-screen Android WebView check when enabled and available. It executes page scripts and may make network requests; only inspect content you trust. It is separate from the HTML-first review lab and is not an automatic Website Studio review/revision loop. Its findings are limited observations, not verification of all interactions, security or accessibility. A failed, incomplete or timed-out probe is now reported as unavailable rather than a successful live check. The interactive preview also runs page scripts and can make network requests; do not preview untrusted HTML or enter sensitive data. Real-device behavior remains unverified.

## Missing website response recovery

The chat rebuilds website versions from completed, non-error messages. Its Compose cache must update when a reply changes from pending to completed even if the number of messages stays the same. If no project version is available after a website reply, the UI now says so instead of silently hiding everything; fenced original text can be inspected without presenting it as a saved or verified website. This does not complete a truncated response or guarantee a model will return code. If the model sent only a description or incomplete HTML, retry or ask for a complete index.html. A real device and live model still need testing.

## First website completion retry

If a plain, tool-free first website attempt appears to contain unfinished HTML, MAGIN X makes at most one additional model request, using the original conversation and up to 18,000 characters of the draft. It asks to keep the requested direction and the draft's visual choices where possible. The extra request can go through the configured provider chain and may use additional quota. Only a non-partial, fenced standalone file accepted by the existing HTML saver is chosen; otherwise the original response remains available. Agent/tool turns, image turns and edits to an existing project are not automatically retried by this rule. A closed fence with an HTML document that lacks its closing html element cannot become a new project version. These are structural checks, not proof of correctness, completeness, security or working interactions; a retry may alter a design and a model may still fail.
