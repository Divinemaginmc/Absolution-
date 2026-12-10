const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
function setup() {
  const html = fs.readFileSync(path.join(root, 'index.html'), 'utf8');
  const dom = new JSDOM(html, {runScripts:'outside-only', url:'http://localhost/'});
  dom.window.eval(fs.readFileSync(path.join(root, 'review.js'), 'utf8'));
  return dom;
}
async function choose(dom, name, source, size = Buffer.byteLength(source)) {
  const input = dom.window.document.querySelector('#review-file');
  Object.defineProperty(input, 'files', {configurable:true, value:[{name, size, text: async () => source}]});
  input.dispatchEvent(new dom.window.Event('change'));
  await new Promise(resolve => setTimeout(resolve, 0));
}
test('reviews HTML locally, blocks active preview content, switches viewport, preserves brief in report', async () => {
  const dom = setup();
  const {document, URL, HTMLAnchorElement} = dom.window;
  document.querySelector('#build-brief').value = 'Exactly my original brief.';
  await choose(dom, 'site.html', '<!doctype html><html lang="en"><head><title>Test</title><meta name="viewport" content="width=device-width"></head><body><h1>Test</h1><img src="https://example.com/a" ><form action="https://example.com"><input><button onclick="alert(1)">Go</button></form><script>alert(1)</script><a href="https://example.com">link</a></body></html>');
  assert.equal(document.querySelector('#review-content').hidden, false);
  assert.match(document.querySelector('#review-results').textContent, /no alt attribute/);
  assert.match(document.querySelector('#review-results').textContent, /lack an accessible label/);
  const frame = document.querySelector('#review-frame');
  assert.equal(frame.getAttribute('sandbox'), '');
  const preview = frame.getAttribute('srcdoc');
  assert.match(preview, /default-src 'none'/);
  assert.doesNotMatch(preview, /<script|onclick=|href=|action=|src="https:/i);
  document.querySelector('[data-width="1280"]').click();
  assert.equal(frame.style.width, '1280px');
  assert.equal(document.querySelector('[data-width="1280"]').getAttribute('aria-pressed'), 'true');
  document.querySelector('[data-review-check="Design and original brief"]').value = 'Needs work (my assessment)';
  document.querySelector('#revision-request').value = 'Keep my colours.\n  Make the menu easier.';
  let captured;
  URL.createObjectURL = blob => { captured = blob; return 'blob:test'; };
  URL.revokeObjectURL = () => {};
  HTMLAnchorElement.prototype.click = function() {};
  document.querySelector('#download-review').click();
  const text = await new Promise((resolve, reject) => {
    const reader = new dom.window.FileReader(); reader.onload = () => resolve(reader.result); reader.onerror = reject; reader.readAsText(captured);
  });
  assert.match(text, /Exactly my original brief\./);
  assert.match(text, /Design and original brief: Needs work \(my assessment\)/);
  assert.match(text, /REQUESTED CHANGES \(unchanged\):\nKeep my colours\.\n  Make the menu easier\./);
  assert.match(text, /user-reported, not verified/);
  assert.match(text, /No automatic revisions were made/);
  dom.window.close();
});
test('rejects oversized and non-html files and clears the old review', async () => {
  const dom = setup();
  await choose(dom, 'ok.html', '<h1>Hi</h1>');
  await choose(dom, 'bad.html', 'x', 2097153);
  assert.equal(dom.window.document.querySelector('#review-content').hidden, true);
  assert.match(dom.window.document.querySelector('#review-status').textContent, /up to 2 MB/);
  assert.equal(dom.window.document.querySelector('#review-frame').hasAttribute('srcdoc'), false);
  await choose(dom, 'file.txt', 'hello');
  assert.match(dom.window.document.querySelector('#review-status').textContent, /\.html/);
  dom.window.close();
});
test('a complete labeled input is not flagged as unlabeled', async () => {
  const dom = setup();
  await choose(dom, 'site.htm', '<!doctype html><html lang="en"><title>Title</title><meta name="viewport" content="width=device-width"><h1>Heading</h1><label for="email">Email</label><input id="email"><img alt=""></html>');
  const result = dom.window.document.querySelector('#review-results').textContent;
  assert.doesNotMatch(result, /lack an accessible label|no alt attribute/);
  assert.match(result, /Manually check/);
  dom.window.close();
});
test('new selection wins when an earlier read finishes late', async () => {
  const dom = setup();
  const input = dom.window.document.querySelector('#review-file');
  let finish;
  Object.defineProperty(input, 'files', {configurable:true, value:[{name:'old.html', size:10, text:() => new Promise(resolve => {finish = resolve;})}]});
  input.dispatchEvent(new dom.window.Event('change'));
  await choose(dom, 'new.html', '<h1>New</h1>');
  finish('<h1>Old</h1>');
  await new Promise(resolve => setTimeout(resolve, 0));
  assert.match(dom.window.document.querySelector('#review-status').textContent, /new\.html/);
  assert.match(dom.window.document.querySelector('#review-frame').srcdoc, /New/);
  dom.window.close();
});
test('removes svg link attributes and animation from the sandbox preview', async () => {
  const dom = setup();
  await choose(dom, 'svg.html', '<h1>Test</h1><svg><a xlink:href="https://example.com"><text>Go</text></a><animate attributeName="href" to="https://example.com" /></svg>');
  const result = dom.window.document.querySelector('#review-frame').srcdoc;
  assert.doesNotMatch(result, /xlink:href|<animate/i);
  dom.window.close();
});

test('changing files clears manual review without altering the original brief', async () => {
  const dom = setup();
  const doc = dom.window.document;
  doc.querySelector('#build-brief').value = 'My exact brief';
  await choose(dom, 'first.html', '<h1>First</h1>');
  doc.querySelector('[data-review-check]').selectedIndex = 2;
  doc.querySelector('#revision-request').value = 'Changes for first only';
  await choose(dom, 'second.html', '<h1>Second</h1>');
  assert.equal(doc.querySelector('[data-review-check]').value, 'Not reviewed');
  assert.equal(doc.querySelector('#revision-request').value, '');
  assert.equal(doc.querySelector('#build-brief').value, 'My exact brief');
  dom.window.close();
});
