const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { JSDOM, VirtualConsole } = require('jsdom');

const html = fs.readFileSync(path.join(__dirname, '../../../site/public/admin.html'), 'utf8');
function setup(handler) {
  const errors = [];
  const virtualConsole = new VirtualConsole();
  virtualConsole.on('jsdomError', e => errors.push(e));
  const dom = new JSDOM(html, { url: 'https://example.test/admin.html', runScripts: 'dangerously', virtualConsole,
    beforeParse(w) { w.confirm = () => true; w.fetch = async (url, opts) => ({ ok: true, status: 200, json: async () => handler(JSON.parse(opts.body)), text: async () => '{}' }); }
  });
  assert.deepEqual(errors, []);
  return dom;
}
async function click(w, id) { const el = w.document.getElementById(id); await el.onclick({ currentTarget: el }); }
const get = (w, id) => w.document.getElementById(id);

test('skill creator asks, drafts for review, preserves draft media and requires a publish click', async () => {
  const calls = [];
  const draft = { id: 'resume', name: 'Resume', category: 'Writing', icon: '✏️', description: 'Resume help', instruction: 'RESUME: Write a clear tailored resume.', triggers: ['resume'], personas: [], default_on: false };
  const dom = setup(b => { calls.push(b); if (b.action === 'skill_questions') return { ok: true, questions: ['Who is the audience?', '<img src=x onerror=alert(1)>'] }; if (b.action === 'skill_write') return { ok: true, skill: draft }; return {ok:true}; });
  const w = dom.window;
  get(w, 'skIdea').value = 'Help people write better resumes';
  await click(w, 'skAsk');
  assert.match(get(w, 'skQuestionList').textContent, /Who is the audience/);
  assert.equal(get(w, 'skQuestionList').children.length, 0);
  get(w, 'skAnswers').value = '1. New graduates';
  await click(w, 'skWrite');
  assert.equal(get(w, 'skInstr').value, draft.instruction);
  assert.equal(get(w, 'skOn').checked, false);
  assert.match(calls.find(x => x.action === 'skill_write').answers, /New graduates/);
  assert.equal(calls.filter(x => x.action === 'skill_write').length, 1);
  assert.equal(calls.some(x => !x.action), false, 'drafting must not publish');
  get(w, 'skId').value = 'existing_id';
  get(w, 'skDrawRule').value = 'Keep this unsaved rule';
  get(w, 'skIdea').value = 'Improve this skill for new graduates';
  await click(w, 'skWrite');
  assert.equal(get(w, 'skId').value, 'existing_id');
  assert.equal(get(w, 'skDrawRule').value, 'Keep this unsaved rule');
  assert.match(calls.at(-1).current, /existing_id/);
  dom.window.close();
});

test('changing a draft during generation never overwrites user input', async () => {
  let resolve;
  const dom = setup(b => b.action === 'skill_write' ? new Promise(r => { resolve = r; }) : {ok:true});
  const w = dom.window;
  get(w, 'skIdea').value = 'Build a helpful writing skill';
  await click(w, 'skBlank');
  get(w, 'skInstr').value = 'Original instruction';
  const pending = click(w, 'skWrite');
  await new Promise(r => setImmediate(r));
  get(w, 'skInstr').value = 'User updated instruction';
  resolve({ok:true, skill:{name:'AI', instruction:'Overwritten'}});
  await pending;
  assert.equal(get(w, 'skInstr').value, 'User updated instruction');
  assert.match(get(w, 'skErr').textContent, /not applied/);
  dom.window.close();
});

test('edge function questions, denied vision and manual upload with mocked providers', () => {
  const { spawnSync } = require('node:child_process');
  const root = path.join(__dirname, '../../..');
  const r = spawnSync(process.execPath, ['--experimental-strip-types', path.join(__dirname, 'admin-edge-check.mjs')], {cwd:root, encoding:'utf8'});
  assert.equal(r.status, 0, r.stdout + r.stderr);
});
