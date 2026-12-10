/* Local, deliberately limited source review. No code execution or network requests. */
(() => {
  const fileInput = document.querySelector('#review-file');
  const status = document.querySelector('#review-status');
  const content = document.querySelector('#review-content');
  const list = document.querySelector('#review-results');
  const frame = document.querySelector('#review-frame');
  const brief = document.querySelector('#build-brief');
  let selected = null;
  let generation = 0;
  const MAX_BYTES = 2 * 1024 * 1024;

  function inspect(source, root) {
    const findings = [];
    const note = text => findings.push(text);
    if (!/^\s*<!doctype\s+html\s*>/i.test(source)) note('No HTML5 doctype found.');
    if (!/<html\b[^>]*\blang\s*=\s*["'][^"']+["']/i.test(source)) note('Check that the html element has a language attribute.');
    const title = root.querySelector('title');
    if (!title || !title.textContent.trim()) note('Add a descriptive page title.');
    if (!root.querySelector('meta[name="viewport" i]')) note('No viewport meta tag found; check phone layout.');
    if (!root.querySelector('h1')) note('No H1 found; check the page’s primary heading.');
    const noAlt = [...root.querySelectorAll('img')].filter(img => !img.hasAttribute('alt')).length;
    if (noAlt) note(`${noAlt} image(s) have no alt attribute. Use meaningful text or empty alt for decoration.`);
    const unlabeled = [...root.querySelectorAll('input:not([type="hidden"]):not([type="submit"]):not([type="button"]):not([type="reset"]), select, textarea')].filter(el => {
      return !el.getAttribute('aria-label')?.trim() && !el.getAttribute('aria-labelledby')?.trim() && !el.closest('label') && !(el.id && [...root.querySelectorAll('label[for]')].some(label => label.htmlFor === el.id));
    }).length;
    if (unlabeled) note(`${unlabeled} form field(s) may lack an accessible label; verify manually.`);
    const emptyButtons = [...root.querySelectorAll('button')].filter(button => !button.textContent.trim() && !button.getAttribute('aria-label')?.trim() && !button.getAttribute('aria-labelledby')?.trim()).length;
    if (emptyButtons) note(`${emptyButtons} button(s) may lack an accessible name; verify manually.`);
    if (root.querySelector('form')) note('Form detected: verify submission, validation, errors and whether a real backend exists.');
    if (root.querySelector('script, [onclick], [onsubmit]')) note('Script or event handler detected: behavior is not executed or tested in this preview.');
    if (/(?:https?:)?\/\//i.test(source)) note('Possible external URL detected. Check dependencies, privacy and offline behavior.');
    note('Manually check contrast, focus, keyboard navigation, responsive layout, copy, links and every intended action.');
    return findings;
  }

  function makeSafePreview(root) {
    const safe = root.cloneNode(true);
    safe.querySelectorAll('script, iframe, frame, object, embed, base, meta[http-equiv], link, animate, set, animateMotion, animateTransform').forEach(el => el.remove());
    safe.querySelectorAll('*').forEach(el => {
      for (const attr of [...el.attributes]) {
        if (/^on/i.test(attr.name) || attr.localName.toLowerCase() === 'href' || ['action', 'formaction', 'srcset', 'poster'].includes(attr.name.toLowerCase())) el.removeAttribute(attr.name);
        if (attr.name.toLowerCase() === 'src' && !/^data:image\/(?:png|jpeg|gif|webp);base64,/i.test(attr.value)) el.removeAttribute(attr.name);
      }
    });
    const container = document.createElement('div');
    container.append(safe);
    return '<!doctype html><html><head><meta http-equiv="Content-Security-Policy" content="default-src \'none\'; img-src data:; style-src \'unsafe-inline\'; font-src data:; form-action \'none\'; base-uri \'none\'"><meta name="viewport" content="width=device-width, initial-scale=1"></head><body>' + container.innerHTML + '</body></html>';
  }

  fileInput.addEventListener('change', async () => {
    const id = ++generation;
    selected = null;
    document.querySelectorAll('[data-review-check]').forEach(select => { select.selectedIndex = 0; });
    document.querySelector('#revision-request').value = '';
    content.hidden = true;
    frame.removeAttribute('srcdoc');
    const file = fileInput.files[0];
    if (!file) { status.textContent = 'No file selected yet.'; return; }
    if (!/\.html?$/i.test(file.name) || file.size > MAX_BYTES || file.size === 0) {
      status.textContent = 'Choose a non-empty .html or .htm file up to 2 MB.';
      return;
    }
    status.textContent = 'Reading file locally…';
    try {
      const source = await file.text();
      if (id !== generation) return;
      const template = document.createElement('template');
      template.innerHTML = source;
      const findings = inspect(source, template.content);
      list.replaceChildren(...findings.map(text => {
        const item = document.createElement('li');
        item.textContent = text;
        return item;
      }));
      document.querySelector('#review-count').textContent = `${findings.length} review note${findings.length === 1 ? '' : 's'}`;
      frame.srcdoc = makeSafePreview(template.content);
      selected = { name: file.name, findings };
      status.textContent = `Reviewing ${file.name} locally. No file was uploaded.`;
      content.hidden = false;
    } catch (_) {
      if (id === generation) status.textContent = 'Could not read the file. Please choose it again.';
    }
  });

  document.querySelectorAll('[data-width]').forEach(button => button.addEventListener('click', () => {
    document.querySelectorAll('[data-width]').forEach(other => other.setAttribute('aria-pressed', String(other === button)));
    const width = button.dataset.width === '1280' ? 1280 : 390;
    frame.style.width = `${width}px`;
    document.querySelector('#review-width-label').textContent = width === 390 ? 'Phone · 390 CSS pixels' : 'Desktop · 1280 CSS pixels';
  }));

  document.querySelector('#download-review').addEventListener('click', () => {
    if (!selected) return;
    const assessments = [...document.querySelectorAll('[data-review-check]')].map(select => `- ${select.dataset.reviewCheck}: ${select.value}`);
    const text = ['MAGIN X — LOCAL WEBSITE REVIEW', '', `File: ${selected.name}`, '', 'ORIGINAL BRIEF (unchanged):', brief.value || '(No brief entered)', '', 'STATIC REVIEW NOTES:', ...selected.findings.map(item => `- ${item}`), '', 'MANUAL REVIEW (user-reported, not verified):', ...assessments, '', 'REQUESTED CHANGES (unchanged):', document.querySelector('#revision-request').value || '(No changes specified)', '', 'LIMITATIONS: Scripts, forms, links and external resources were disabled in the layout preview. The notes are not proof of functionality, safety, accessibility, visual quality or device compatibility. No automatic revisions were made.', ''].join('\n');
    const url = URL.createObjectURL(new Blob([text], {type: 'text/plain;charset=utf-8'}));
    const link = document.createElement('a');
    link.href = url;
    link.download = 'website-review.txt';
    document.body.append(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  });
})();
