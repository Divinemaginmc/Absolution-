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
