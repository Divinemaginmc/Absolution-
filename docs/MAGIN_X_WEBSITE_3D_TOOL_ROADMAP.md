# MAGIN X: website and 3D tool roadmap

The user wants polished, usable single-file websites first, then a separate AI-assisted 3D experience inspired by forma3d.dev, with the other research and automation ideas later. Preserve the user's original intent, the existing external Termux integration and protected prompt constants. HTML-first design review precedes Android UI integration. This document is a plan and source review, not proof that any third-party integration works on Android.

## Website phase — current priority

The repository already contains a switchable Website Brief and Website Craft instruction, downloadable HTML starters, a script-disabled local review lab, a developer-only Chromium screenshot/heuristic tool, and a repeatable benchmark. Android website generation, saving/export and real phone behavior still need end-to-end verification. The separate Chromium reviewer is **not** wired into the Android app or an AI revision loop, and is for trusted files only because its OS sandbox is disabled. No candidate agents or skills have been benchmarked yet.

| Candidate | Intended use | Integration constraints / next step |
| --- | --- | --- |
| [Hallmark](https://github.com/Nutlope/hallmark) | Website design direction, anti-generic checks and review. | Compare its actual results against the existing Website Craft skill on the same briefs. Do not force its presets or rules over the user's explicit style. Inspect dependencies and licensing before reuse. |
| [Astryx](https://github.com/meta/astryx) | Design-system patterns, particularly dashboards and tools. | Investigate the actual components and their dependencies. A React-based design system is not automatically compatible with single-file, dependency-free HTML; use only compatible concepts or adapt with permission and proper licenses. |
| [Hairline](https://github.com/lucasmarkes/hairline) | Optional pointer-responsive isometric line illustrations. | Illustrations are not 3D modeling. Consider touch, reduced-motion and performance; do not impose animation on every brief. Verify any reused code/assets and license. |
| [21st](https://github.com/21st-dev/magic-mcp) | A component library/MCP service for finding UI components. | React/Tailwind components may need adaptation for single-file HTML. Review each component's license and service terms, permissions, credentials and costs before connecting. Do not send project content to it without consent. |
| [Unslop](https://github.com/heydamir/unslop) | Audit and iterative visual polish. | Its redesign can affect copy and style: preserve the user's actual request and approved brand. The project lists CC BY 4.0; review attribution and terms before copying. Use audit findings as suggestions, not automatic judgments. |

### Finish website milestone

1. Test real build → saved HTML → optional preview → user-requested revision on an actual device/model, with the original brief and version history preserved. No phone install is implied by this plan.
2. For a fair skill comparison, run the **same agent/model/version** on the same synthetic tasks, once with Website Craft alone and once with one candidate skill at a time. Record the exact instructions, permissions, budget, cost, inputs and failures. Preserve every resulting HTML file and raw response; repeat runs before drawing conclusions.
3. Inspect mobile and desktop screenshots and test keyboard, links, forms, contrast, responsiveness and actual behavior in an appropriately isolated environment. Do not treat static findings or screenshots as proof of safety or functionality. Compare adherence to intent and working results, not just appearance.
4. Add a safe review-and-revise flow only after determining where a real browser and the agent can run. Preserve the original version, review evidence and user's intent; clearly disclose what actually ran and allow the user to accept changes. Never silently publish or use paid services.

## Next phase — AI-assisted 3D workbench

[forma3d.dev](https://forma3d.dev/) describes an independent browser workbench using the Forma engine: prompt/preset or editable code → local WASM geometry → preview/inspection → downloadable model. The page identifies `wrong-nebula/forma` as its engine. The [Sculta repository](https://github.com/wrong-nebula/sculta) describes a related headless modeling engine with a CLI, WASM and MCP. Confirm the exact package, release and compatibility before choosing a version; sites and APIs can change.

The sites' small binary and performance numbers are **project claims**, not our measurements. Binary/WASM download size is not the total app size, memory usage, model output size or download cost. This is not full Blender: focus initially on simple parametric hard-surface parts, not sculpting, character animation, rigging or professional rendering. A mesh passing basic checks is not necessarily safe to manufacture or print. The project identifies a GPL-family license; obtain a distribution/license review for the specific version before embedding or shipping code.

### Proposed product flow, after the website milestone

1. Produce an HTML-first, mobile-sized design concept for a 3D workbench and obtain approval before Android UI integration. Show an editable prompt and model instructions, a viewport, presets, inspection and explicit local save/export. Mark anything not connected as a mockup.
2. In a disposable isolated developer environment, pin and evaluate a specific compatible engine release. Test a simple part, geometry validation, editable source, preview and actual GLB/STL export; record precise software versions, size, reliability and licensing. Do not install into or change the user's Termux.
3. If viable, design a local-first pipeline: user's request → AI-proposed editable modeling code → explicit build → isolated geometry worker → preview and diagnostics → saved source plus exported file. Keep the model output and earlier version for review. Sending a prompt to a hosted AI is separate from local geometry generation; identify provider and obtain consent. Support a no-AI manual path if practical.
4. Bound input length, computation time, memory, file sizes and mesh complexity; catch errors and cancellation. Do not execute arbitrary shell or untrusted JavaScript from generated instructions. A Web Worker by itself is not a security boundary. Protect workspace paths and get explicit permission before any external write or account access. Test on the user's Samsung and WebView only when the complete feature is ready.

## Later: software control and research

- [CLI-Anything](https://github.com/HKUDS/CLI-Anything) is a way to build CLI harnesses around software, not the software itself. Its [Blender harness](https://github.com/HKUDS/CLI-Anything/tree/main/blender/agent-harness/cli_anything/blender) describes JSON scene editing and generated Blender scripts; real rendering requires a Blender backend. Do not assume desktop Blender runs in Android/Termux, and do not replace the user's environment.
- [Agent Reach](https://github.com/Panniantong/Agent-Reach/blob/main/docs/README_en.md) is a research connector/CLI, not a 3D engine. Its documentation says some channels use existing browser login sessions and calls Instagram experimental. Evaluate privacy, account permissions, service terms, platform compatibility and prompt-injection risks before any use; never copy cookies or access accounts without explicit permission. No tool is installed by this roadmap.
- The supplied Instagram reel's accessible caption promotes a list of plugins but does not itself provide the full list. It asks viewers to comment and follow for the list; MAGIN X has not commented, followed or accessed an account.

## Android-first selection

Start with the existing Android Website Brief/Craft instructions and the HTML-first browser review concept: they do not require a desktop agent, React component service, or a new Termux package. The prototype's optional checklist records the user's own assessments and exact requested changes in a downloadable handoff; it is not AI review, does not modify the page, and is not yet an Android feature. Android model output, saving/export and device behavior are still unverified. Use Hallmark/Unslop-style quality goals only where they fit the brief; neither is installed. Set aside Astryx, 21st, Hairline, Agent Reach and CLI-Anything integrations unless a specific future need justifies them; no blanket dependency or claim of compatibility.

For later 3D research, the npm registry metadata for `sculta-3d` version `0.4.6` reports an unpacked package size of 1,586,416 bytes and license `GPL-3.0-or-later`. This is registry metadata, not a measured Android application size, memory usage, installed feature, license clearance, or proof of Android/WebView support. The npm package was not installed or executed for this check. An isolated device-compatible test and license review are required before selecting or embedding any 3D runtime.
