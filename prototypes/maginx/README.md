# MAGIN X HTML interface preview

A standalone, mobile-friendly prototype for reviewing the interface before implementing approved changes in the Android app. Open `index.html` in a browser, or run `python3 -m http.server 8000` in this directory.

The chat, Termux, Google sign-in, owner data, Brain and feedback form are **not connected** to real services. Owner and Brain content is illustrative sample data. The feedback form only demonstrates interaction; it does not save or send text. Navigation, starter prompts and the settings switch work locally in the page. Nothing here changes the Android application or its configuration.

After the design is approved, translate the chosen changes into the existing native Compose screens and connect them to real app functionality. A browser preview does not validate Android-specific behavior such as keyboards, Google Credential Manager or Termux PTY input.

The Website Studio page adds three real, self-contained starter files in `templates/`. The preview and Save HTML links open/download those sample files. The brief box is visual only: it is **not** connected to an AI model and does not generate or modify the starter files.

## Local review lab

Choose a non-empty single HTML file (up to 2 MB) to run basic local source checks and see a script-disabled layout preview at 390 or 1280 CSS pixels. Nothing is uploaded. The preview intentionally blocks scripts, links, forms and external assets, so it can differ from the real website. Optionally record your own checklist assessments and requested changes. The review note download contains the exact text currently in the brief and changes fields, static findings and clearly labeled self-reported assessments; selecting a new file clears the checklist and changes. It is a handoff, not an AI revision. Checks are heuristics: they cannot certify safety, accessibility, appearance or functioning interactions. A width setting is not an actual device or automated visual comparison.

## Design Guide → approval → Coder (design prototype)

Enter a website description, prepare the Design Guide prompt, and copy it to an AI yourself. Paste its direction back, review and optionally edit it, then explicitly approve it to prepare the Coder prompt. A brief or direction edit clears approval and the old coder handoff; the direction is retained so you can revise it. A changed brief also clears the old guide prompt. Both handoffs preserve the exact input as JSON task data. The two roles are prompts, not connected agents; they can be used with the same or different compatible models. No model is selected, no request is made, and no guarantee of instruction-following is implied.

For a visual preview you may ask the guide for a standalone HTML mockup, save it and open it in the Review Lab. The prototype does not generate or render a design from text automatically. The lab preview blocks active content and external assets, so it does not verify interactive behavior. Copying or downloading shares data only when you choose to send the resulting text; the recipient's provider will see the contents.

## Prompt and polish handoff (design prototype)

The **Super Prompt** tool assembles a reusable prompt for code or other tasks from your exact request and optional context/constraints. It does not use an AI to improve or interpret your words; check the result before sharing. Within Local review lab, **Prepare polish prompt** includes the full selected HTML, original brief, requested changes, static hints and self-reported checklist. Copy it to an AI of your choice yourself; this page does not send data to any service. Anyone receiving the prompt can see the entire source and all entered information. Treat the generated prompt as guidance, not a guarantee that another model will preserve behavior or ignore instructions in the page.

You can select a returned revised HTML file (non-empty, up to 2 MB), switch the same disabled-script preview between original and revised, inspect each file's basic hints and download the revised file as a separate copy. This does not automatically compare, apply or validate changes. The copy is the selected file's original bytes; neither source file is modified. Test the actual website separately, including its real dependencies and interactions. Changing the original clears the selected revision and the old prompt.

This human-directed polish workflow is inspired by [Unslop](https://github.com/heydamir/unslop), by Damir Sokolovsky (@heydamir), licensed [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). It is a separate, simplified local handoff and does not include Unslop's agent skill, browser tooling or automated design audit.

`skills/website-craft/SKILL.md` is a portable reference playbook, not automatically installed or connected to the prototype. Android has a separate switchable built-in Website Craft instruction inspired by it. Neither is a separate rewriting agent or a guarantee of output quality.

Review lab unit tests: run `npm ci && npm test` from this directory (Node.js required). These use a DOM simulator, not a real browser or Android device.

## Real-browser review (developer tool)

`agent-evaluation/` has three repeatable website tasks, a candidate shortlist, a scoring rubric and an offline evidence organizer; no agents have been benchmarked or ranked yet. The separately run `tools/browser-review.cjs` uses headless Chromium to capture screenshots at 390 and 1280 CSS pixels, measure overflow, count missing image alt attributes and potentially unlabeled fields, and write a report and revision handoff. It doesn't compare designs automatically or fix the site. For a trusted, self-contained file on supported Linux x86-64 with Node 22 and Chromium's system libraries installed:

```
npm ci
node tools/browser-review.cjs templates/portfolio.html --out ./review-output --trusted
```

The output directory must not already exist. Optionally provide `--brief path/to/brief.txt` to include the exact brief in the handoff. JavaScript is disabled by default; `--enable-js` explicitly runs the trusted file and may have side effects. The browser is run without its OS sandbox; request interception, offline mode and CSP reduce ordinary network activity but are **not a security boundary**. Never use untrusted files or sensitive environments. External assets and navigation are blocked, so screenshots can differ from normal use. This is a developer tool, not connected to the HTML preview or MAGIN X Android. Browser integration tests: `node tests/browser-integration.cjs` and `node tests/review-ui-integration.cjs` (the latter exercises the 390px prototype UI).

The MAGIN X Terminal page previews larger 44-pixel toolbar buttons and the new name. The controls do not connect to Termux or change the Android interface; Android UI changes should follow design approval.
