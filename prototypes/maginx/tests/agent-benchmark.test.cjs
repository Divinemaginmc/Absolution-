const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const cli = path.join(root, 'agent-evaluation/benchmark.cjs');
const example = path.join(root, 'agent-evaluation/metadata.example.json');
const sampleScore = path.join(root, 'agent-evaluation/score.example.json');
const syntheticMeta = temp => {
  const meta = JSON.parse(fs.readFileSync(example));
  for (const k of Object.keys(meta)) if (k !== 'status') meta[k] = 'synthetic ' + k;
  const p = path.join(temp, 'meta.json'); fs.writeFileSync(p, JSON.stringify(meta)); return p;
};
const run = (...args) => spawnSync(process.execPath, [cli, ...args], {encoding:'utf8'});

test('snapshots tasks, records separate trial evidence and reports only reviewed scores', t => {
  const temp = fs.mkdtempSync(path.join(os.tmpdir(), 'mx-benchmark-'));
  t.after(() => fs.rmSync(temp, {recursive:true, force:true}));
  const dir = path.join(temp, 'experiment');
  assert.equal(run('init', dir).status, 0);
  assert.notEqual(run('init', dir).status, 0); // never overwrite an experiment
  const tasks = JSON.parse(fs.readFileSync(path.join(root, 'agent-evaluation/tasks.json'))).tasks;
  assert.equal(fs.readFileSync(path.join(dir, 'tasks/portfolio/prompt.txt'), 'utf8'), tasks[0].prompt);
  assert.deepEqual(fs.readFileSync(path.join(dir, 'tasks/revision/input.html')), fs.readFileSync(path.join(root, 'templates/portfolio.html')));
  const html = path.join(temp, 'output.html');
  const response = path.join(temp, 'response.txt');
  fs.writeFileSync(html, '<!doctype html><title>Example</title>');
  fs.writeFileSync(response, 'Synthetic example response.');
  const original = fs.readFileSync(html);
  const metadata = syntheticMeta(temp);
  assert.equal(run('record', dir, 'A', 'portfolio', '1', html, response, metadata).status, 0);
  assert.notEqual(run('record', dir, 'A', 'portfolio', '1', html, response, metadata).status, 0);
  assert.equal(run('record', dir, 'B', 'revision', '1', html, response, metadata).status, 0);
  assert.deepEqual(fs.readFileSync(path.join(dir, 'runs/A/portfolio/1/output.html')), original);
  assert.deepEqual(fs.readFileSync(html), original);
  let report = JSON.parse(run('summary', dir).stdout);
  assert.equal(report.runs.length, 2);
  assert.equal(report.runs[0].score, null);
  const score = JSON.parse(fs.readFileSync(sampleScore)); score.reviewer = 'synthetic reviewer';
  for (const item of Object.values(score.categories)) { item.score = 0; item.evidence = 'synthetic evidence'; }
  fs.writeFileSync(path.join(dir, 'runs/A/portfolio/1/score.json'), JSON.stringify(score));
  report = JSON.parse(run('summary', dir).stdout);
  assert.equal(report.runs[0].score.totalOutOf10, 0);
  assert.equal(report.runs[1].score, null); // unscored is not zero
  fs.writeFileSync(path.join(dir, 'runs/A/portfolio/1/output.html'), 'changed');
  assert.match(run('summary', dir).stderr, /Evidence changed/);
});

test('validates outcomes, scores, IDs and task snapshot integrity', t => {
  const temp = fs.mkdtempSync(path.join(os.tmpdir(), 'mx-benchmark-'));
  t.after(() => fs.rmSync(temp, {recursive:true, force:true}));
  const dir = path.join(temp, 'run');
  assert.equal(run('init', dir).status, 0);
  assert.match(run('record', dir, '../escape', 'portfolio', '1', '-', '-', example).stderr, /Candidate/);
  assert.match(run('record', dir, 'A', 'portfolio', '1', '-', '-', example).stderr, /Metadata requires/);
  const metadata = syntheticMeta(temp);
  assert.match(run('record', dir, 'A', 'portfolio', '1', '-', '-', metadata).stderr, /Completed runs require/);
  const meta = JSON.parse(fs.readFileSync(metadata)); meta.status = 'blocked';
  const metaPath = path.join(temp, 'blocked.json'); fs.writeFileSync(metaPath, JSON.stringify(meta));
  assert.equal(run('record', dir, 'A', 'portfolio', '1', '-', '-', metaPath).status, 0);
  assert.equal(JSON.parse(run('summary', dir).stdout).runs[0].status, 'blocked');
  fs.writeFileSync(path.join(dir, 'runs/A/portfolio/1/score.json'), '{"reviewer":"X","categories":{}}');
  assert.match(run('summary', dir).stderr, /Invalid score/);
  fs.writeFileSync(path.join(dir, 'tasks/revision/input.html'), 'changed');
  assert.match(run('summary', dir).stderr, /Task input changed/);
});
