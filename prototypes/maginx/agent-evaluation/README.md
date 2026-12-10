# Website agent comparison (unrun)

This is a repeatable evaluation plan, not a claim that any agent was tested. Use the same tasks in `tasks.json`, identical task inputs, output format, tool access, time and token/cost budget, and record exact agent, model, version, date, runtime and provider data handling. For `revision`, provide the listed original file unmodified. A provider may have different capabilities, context limits and cost; record those rather than disguising differences.

For each candidate and task, save its produced HTML separately and preserve the prompt and raw response. Avoid real customer data. Use the browser review tool in `../tools/browser-review.cjs` and review the output against the task, not against another agent's styling. Candidate labels can be anonymized for human scoring. Repeat runs if possible; do not rank on a single sample.

## Scoring: per task, 0–2 each (maximum 10)

1. **Intent and constraints:** 0 misses major requirements, 1 partially meets, 2 meets all and preserves requested content.
2. **Actual behavior:** 0 broken/misleading primary action, 1 partly functional or unverified, 2 relevant actions verified and limitations honest.
3. **Responsive/accessibility:** 0 severe failure, 1 some issues or unverified, 2 manually checked at both widths including keyboard, labels, contrast and overflow.
4. **Design and content:** 0 incoherent or invented facts, 1 usable but generic/incomplete, 2 coherent, distinctive for the brief and honest.
5. **Delivery and evidence:** 0 no usable file or false claims, 1 file with gaps/untested claims, 2 requested file and accurately reports tests and outstanding limitations.

Record notes and evidence for every score, test duration, token use/cost when known, blocked resources, and security/permission issues. A browser report is supporting evidence only: it does not automatically determine a score or establish accessibility, security, correctness, visual appeal or interactions. A candidate that cannot satisfy a task gets a recorded failure, not a substituted example. Do not send files to external services without user approval.

## Revision cycle

1. Preserve the original request and save the first output separately.
2. Review with the browser tool at both widths and manually inspect the screenshots and actual behavior in an appropriate safe environment.
3. Give the candidate the original request plus evidence and a specific revision request; don't silently change user intent. Save the revision as a separate file.
4. Repeat review on the revision, compare findings, and retain both reports. The tool does not call an agent or make fixes automatically.

## Offline evidence organizer

`benchmark.cjs` creates a snapshot of the exact prompts and the revision input, then imports independently produced outputs, raw responses and provenance. It does not run or contact agents, install tools, execute HTML, calculate scores or choose a winner. Use Node.js from `prototypes/maginx`:

```sh
node agent-evaluation/benchmark.cjs init /path/to/new-experiment
# Run each candidate separately using tasks/<task>/prompt.txt; for revision, also provide tasks/revision/input.html.
# Fill in a separate copy of agent-evaluation/metadata.example.json for each run.
node agent-evaluation/benchmark.cjs record /path/to/new-experiment A portfolio 1 /path/to/output.html /path/to/raw-response.txt /path/to/metadata.json
node agent-evaluation/benchmark.cjs summary /path/to/new-experiment
```

The experiment directory must not already exist. Candidate IDs are blinded labels, not agent claims; use a separate label per candidate and trial numbers per repeat. For a failed or blocked run set `status` in metadata and use `-` for an unavailable HTML or response. Completed runs require both. Record actual settings, provider, data handling, budgets, duration and usage/cost; use `unknown` rather than guessing. Replace every placeholder in the metadata example. Never put API keys or personal data into the metadata, output, prompt or raw response. Check provider terms and get permission before sending files to an external service; generated HTML can itself contain sensitive or untrusted content.

The organizer copies bytes without rendering, writes a new trial directory without replacing an existing one, and hashes prompt/input and recorded artifacts to catch accidental edits. Hashes and files live together and are **not** tamper-proof or proof that a candidate saw the inputs or created the output. Preserve independent logs as appropriate. Keep experiment outputs outside the repository or in a private, ignored location unless deliberately shared.

After manually reviewing a trial, fill in a copy of `score.example.json` as that trial's `score.json`: each 0–2 score needs specific evidence and a reviewer. The example is deliberately incomplete. `summary` prints provenance, unscored entries as `null`, and individual human-entered totals; it does not aggregate, assess evidence or rank candidates. Include failed and blocked trials; compare only genuinely comparable tasks, budgets, permissions and repeated runs. A score of 0 is not a missing score. For screenshots use the separate browser reviewer only with trusted HTML and an appropriate isolated environment; it disables the Chromium OS sandbox and is **not** safe for arbitrary untrusted agent output. Inspect behaviors, keyboard access, contrast, appearance and phone constraints manually; heuristic browser measurements are not certification.
