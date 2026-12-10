# MAGIN X HTML interface preview

A standalone, mobile-friendly prototype for reviewing the interface before implementing approved changes in the Android app. Open `index.html` in a browser, or run `python3 -m http.server 8000` in this directory.

The chat, Termux, Google sign-in, owner data, Brain and feedback form are **not connected** to real services. Owner and Brain content is illustrative sample data. The feedback form only demonstrates interaction; it does not save or send text. Navigation, starter prompts and the settings switch work locally in the page. Nothing here changes the Android application or its configuration.

After the design is approved, translate the chosen changes into the existing native Compose screens and connect them to real app functionality. A browser preview does not validate Android-specific behavior such as keyboards, Google Credential Manager or Termux PTY input.

The Website Studio page adds three real, self-contained starter files in `templates/`. The preview and Save HTML links open/download those sample files. The brief box is visual only: it is **not** connected to an AI model and does not generate or modify the starter files.

## Local review lab

Choose a non-empty single HTML file (up to 2 MB) to run basic local source checks and see a script-disabled layout preview at 390 or 1280 CSS pixels. Nothing is uploaded. The preview intentionally blocks scripts, links, forms and external assets, so it can differ from the real website. Optionally record your own checklist assessments and requested changes. The review note download contains the exact text currently in the brief and changes fields, static findings and clearly labeled self-reported assessments; selecting a new file clears the checklist and changes. It is a handoff, not an AI revision. Checks are heuristics: they cannot certify safety, accessibility, appearance or functioning interactions. A width setting is not an actual device or automated visual comparison.

`skills/website-craft/SKILL.md` is a portable reference playbook, not automatically installed or connected to the prototype. Android has a separate switchable built-in Website Craft instruction inspired by it. Neither is a separate rewriting agent or a guarantee of output quality.

Review lab unit tests: run `npm ci && npm test` from this directory (Node.js required). These use a DOM simulator, not a real browser or Android device.

## Real-browser review (developer tool)

`agent-evaluation/` has three repeatable website tasks, a candidate shortlist, a scoring rubric and an offline evidence organizer; no agents have been benchmarked or ranked yet. The separately run `tools/browser-review.cjs` uses headless Chromium to capture screenshots at 390 and 1280 CSS pixels, measure overflow, count missing image alt attributes and potentially unlabeled fields, and write a report and revision handoff. It doesn't compare designs automatically or fix the site. For a trusted, self-contained file on supported Linux x86-64 with Node 22 and Chromium's system libraries installed:

```
npm ci
node tools/browser-review.cjs templates/portfolio.html --out ./review-output --trusted
```

The output directory must not already exist. Optionally provide `--brief path/to/brief.txt` to include the exact brief in the handoff. JavaScript is disabled by default; `--enable-js` explicitly runs the trusted file and may have side effects. The browser is run without its OS sandbox; request interception, offline mode and CSP reduce ordinary network activity but are **not a security boundary**. Never use untrusted files or sensitive environments. External assets and navigation are blocked, so screenshots can differ from normal use. This is a developer tool, not connected to the HTML preview or MAGIN X Android. Browser integration test: `node tests/browser-integration.cjs`.

The MAGIN X Terminal page previews larger 44-pixel toolbar buttons and the new name. The controls do not connect to Termux or change the Android interface; Android UI changes should follow design approval.
