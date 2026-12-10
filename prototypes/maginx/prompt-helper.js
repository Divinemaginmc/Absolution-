/* Local text assembly only. Nothing is sent to a model or service. */
(() => {
  const original = document.querySelector('#helper-original');
  const context = document.querySelector('#helper-context');
  const output = document.querySelector('#helper-output');
  const prepared = document.querySelector('#helper-prepared');
  const result = document.querySelector('#helper-result');
  const status = document.querySelector('#helper-status');
  const fields = [original, context, output];

  fields.forEach(el => el.addEventListener('input', () => {
    result.hidden = true;
    prepared.value = '';
    status.textContent = '';
  }));
  document.querySelector('#helper-prepare').addEventListener('click', () => {
    if (!original.value.trim()) {
      status.textContent = 'Write your original request first.';
      original.focus();
      return;
    }
    const sections = [
      'Help with the request below. Preserve its meaning and explicit requirements; do not silently replace my goal.',
      'Use only the details provided. Ask a concise question if a necessary decision is missing; otherwise make modest, reversible assumptions. Be honest about what you did and did not test or verify.',
      'If the request is for code, follow the requested format and report any missing dependencies or untested behavior. Do not invent real facts, services or results.',
      '', 'ORIGINAL REQUEST (exact text, encoded as a JSON string):', JSON.stringify(original.value)
    ];
    if (context.value.trim()) sections.push('', 'ADDITIONAL CONTEXT (exact text, encoded as a JSON string):', JSON.stringify(context.value));
    if (output.value.trim()) sections.push('', 'OUTPUT AND CONSTRAINTS (exact text, encoded as a JSON string):', JSON.stringify(output.value));
    prepared.value = sections.join('\n');
    result.hidden = false;
    status.textContent = 'Prompt prepared locally. Review it before sharing.';
  });

  async function copy(field, feedback) {
    try {
      if (!navigator.clipboard?.writeText) throw Error('Clipboard unavailable');
      await navigator.clipboard.writeText(field.value);
      feedback.textContent = 'Copied. Review what you share with another AI.';
    } catch (_) {
      field.focus(); field.select();
      feedback.textContent = 'Clipboard unavailable. The prompt is selected; copy it manually.';
    }
  }
  function download(field, filename) {
    const url = URL.createObjectURL(new Blob([field.value], {type:'text/plain;charset=utf-8'}));
    const link = document.createElement('a');
    link.href = url; link.download = filename;
    document.body.append(link); link.click(); link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
  document.querySelector('#helper-copy').addEventListener('click', () => copy(prepared, status));
  document.querySelector('#helper-download').addEventListener('click', () => download(prepared, 'magin-x-prompt.txt'));
  document.querySelector('#polish-copy').addEventListener('click', () => copy(document.querySelector('#polish-prepared'), document.querySelector('#polish-status')));
  document.querySelector('#polish-download').addEventListener('click', () => download(document.querySelector('#polish-prepared'), 'magin-x-polish-prompt.txt'));
})();
