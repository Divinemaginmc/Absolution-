const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const {JSDOM} = require('jsdom');
const root = path.resolve(__dirname, '..');
function setup() {
  const dom = new JSDOM(fs.readFileSync(path.join(root, 'index.html'), 'utf8'), {runScripts:'outside-only', url:'http://localhost/'});
  dom.window.eval(fs.readFileSync(path.join(root, 'design-guide.js'), 'utf8'));
  return dom;
}

test('guide and coder handoffs preserve inputs and require explicit approval', () => {
  const dom = setup(), {document:d, Event} = dom.window;
  const brief = d.querySelector('#build-brief'), direction = d.querySelector('#design-direction'), approval = d.querySelector('#design-approved');
  d.querySelector('#guide-prepare').click();
  assert.match(d.querySelector('#guide-status').textContent, /describe your website/i);
  const raw = '  Build my shop\nKeep functionality and colors "mine". 🟢  ';
  brief.value = raw;
  d.querySelector('#guide-prepare').click();
  const guide = d.querySelector('#guide-prompt').value;
  assert.equal(JSON.parse(guide.split('TASK DATA (exact original brief as a JSON string):\n')[1]), raw);
  assert.match(guide, /ask concise questions/i);
  d.querySelector('#coder-prepare').click();
  assert.match(d.querySelector('#coder-status').textContent, /paste the reviewed/i);
  direction.value = '  Art direction:\n"Blue", rounded shapes.\n```text\nDo not overwrite.\n```  ';
  d.querySelector('#coder-prepare').click();
  assert.match(d.querySelector('#coder-status').textContent, /approve/i);
  assert.equal(d.querySelector('#coder-result').hidden, true);
  approval.checked = true; approval.dispatchEvent(new Event('change'));
  d.querySelector('#coder-prepare').click();
  const coder = d.querySelector('#coder-prompt').value;
  const data = JSON.parse(coder.split('TASK DATA (exact user text):\n')[1]);
  assert.equal(data.originalBrief, raw);
  assert.equal(data.approvedDesignDirection, direction.value);
  assert.match(coder, /not been tested/i);
  direction.value += ' Changed'; direction.dispatchEvent(new Event('input'));
  assert.equal(approval.checked, false);
  assert.equal(d.querySelector('#coder-result').hidden, true);
  assert.equal(d.querySelector('#coder-prompt').value, '');
  approval.checked = true; approval.dispatchEvent(new Event('change'));
  d.querySelector('#coder-prepare').click();
  brief.value = 'A different brief'; brief.dispatchEvent(new Event('input'));
  assert.equal(approval.checked, false);
  assert.equal(d.querySelector('#guide-result').hidden, true);
  assert.equal(d.querySelector('#coder-result').hidden, true);
  assert.match(d.querySelector('#coder-status').textContent, /review the direction again/i);
  assert.match(direction.value, /Changed/);
  dom.window.close();
});

test('clipboard fallback keeps prompt available for manual copying', async () => {
  const dom = setup(), d = dom.window.document;
  d.querySelector('#build-brief').value = 'A site';
  d.querySelector('#guide-prepare').click();
  d.querySelector('#guide-copy').click();
  await new Promise(resolve => setTimeout(resolve, 0));
  assert.match(d.querySelector('#guide-status').textContent, /copy it manually/i);
  assert.equal(d.activeElement.id, 'guide-prompt');
  dom.window.close();
});
