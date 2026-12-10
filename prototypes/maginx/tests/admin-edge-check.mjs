import assert from 'node:assert/strict';
import { pathToFileURL } from 'node:url';
import path from 'node:path';
let serve;
const env = { SUPABASE_URL: 'https://mock.test', SUPABASE_ANON_KEY: 'anon', SUPABASE_SERVICE_ROLE_KEY: 'service', MX_FN_SECRET: 'secret', NVIDIA_API_KEY: 'key' };
globalThis.Deno = { env: { get: k => env[k] }, serve: fn => { serve = fn; } };
let modelMode = 'questions', storageWrites = 0;
const ok = data => new Response(JSON.stringify(data), { status: 200, headers: {'Content-Type':'application/json'} });
globalThis.fetch = async (url, options = {}) => {
  url = String(url);
  if (url.includes('/rpc/admin_check')) return ok({ok:true});
  if (url.includes('/rpc/mx_fn_models')) return ok({models:[]});
  if (url.includes('/storage/v1/object/')) { storageWrites++; return ok({}); }
  if (url.includes('/chat/completions')) {
    if (modelMode === 'denied') return new Response('denied', {status:403});
    const body = JSON.parse(options.body);
    let result;
    if (modelMode === 'questions') {
      const user = JSON.parse(body.messages[1].content);
      assert.match(user.idea, /resume/);
      assert.match(user.previous_questions_and_answers, /graduates/);
      result = {questions:['Who is the audience?', '<b>Text</b>', 'What format?', 'Extra question']};
    } else if (modelMode === 'write' || modelMode === 'codex') {
      assert.match(body.messages[1].content, /graduates/);
      assert.match(body.messages[1].content, /existing_id/);
      result = { id: 'updated', name: 'Resume', category: 'Writing', instruction: modelMode === 'codex' ? 'Instructions. '.repeat(250) : 'RESUME: Help graduates write a tailored resume.', triggers: ['RESUME'], personas: ['coder', 'not-real'], default_on: false };
    } else throw new Error('unexpected model call');
    return ok({choices:[{message:{content:JSON.stringify(result)}}]});
  }
  throw new Error('Unexpected mock request: ' + url);
};
await import(pathToFileURL(path.resolve('supabase/functions/maginx-admin/index.ts')));
const call = async data => (await serve(new Request('https://mock.test', {method:'POST', body:JSON.stringify({key:'owner', ...data})}))).json();
let r = await call({action:'skill_questions', idea:'Create a resume skill', answers:'audience: graduates'});
assert.equal(r.ok, true); assert.equal(r.questions.length, 3);
r = await call({action:'skill_questions', idea:'short'}); assert.equal(r.ok, false);
modelMode = 'write';
r = await call({action:'skill_write', idea:'Improve the resume skill', current:'existing_id', answers:'graduates'});
assert.equal(r.ok, true); assert.deepEqual(r.skill.triggers, ['resume']); assert.deepEqual(r.skill.personas, ['coder']); assert.equal(r.skill.default_on, false);
modelMode = 'codex';
r = await call({action:'skill_write', idea:'Improve the resume skill', current:'existing_id', answers:'graduates', codex:JSON.stringify({codex_version:2,codex_scope:'both'})});
assert.equal(r.ok, true); assert.ok(r.skill.instruction.length > 2000);
modelMode = 'denied';
r = await call({action:'template_image', b64:'A'.repeat(400), mime:'image/jpeg'});
assert.equal(r.ok, false); assert.match(r.error, /403.*denied access/); assert.equal(storageWrites, 0, 'failed vision must not upload a preview');
r = await call({action:'upload', b64:'A'.repeat(400), mime:'image/jpeg', folder:'tpl'});
assert.equal(r.ok, true); assert.equal(storageWrites, 1, 'manual upload works independently of vision');
console.log('Mocked edge function checks passed');
