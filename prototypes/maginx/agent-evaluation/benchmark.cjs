#!/usr/bin/env node
// Offline evidence organizer. It does not run candidates, inspect HTML or connect to a provider.
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');

const here = __dirname;
const hash = bytes => crypto.createHash('sha256').update(bytes).digest('hex');
const read = p => fs.readFileSync(p);
const json = p => JSON.parse(read(p).toString('utf8'));
const write = (p, value) => fs.writeFileSync(p, value, { flag: 'wx' });
const writeJson = (p, value) => write(p, JSON.stringify(value, null, 2) + '\n');
const validId = s => typeof s === 'string' && /^[a-zA-Z0-9][a-zA-Z0-9_-]{0,39}$/.test(s);
const categories = ['intent', 'behavior', 'responsive_accessibility', 'design_content', 'delivery_evidence'];
function need(value, message) { if (!value) throw Error(message); }
function fileBytes(file, max, name) {
  need(fs.statSync(file).isFile(), `${name} must be a file`);
  const bytes = read(file);
  need(bytes.length > 0 && bytes.length <= max, `${name} must be nonempty and at most ${max} bytes`);
  return bytes;
}
function verify(dir) {
  const m = json(path.join(dir, 'manifest.json'));
  need(m.format === 1 && Array.isArray(m.tasks), 'Invalid benchmark manifest');
  for (const t of m.tasks) {
    need(validId(t.id), 'Invalid task id');
    need(hash(read(path.join(dir, 'tasks', t.id, 'prompt.txt'))) === t.promptSha256, `Prompt changed: ${t.id}`);
    if (t.inputSha256) need(hash(read(path.join(dir, 'tasks', t.id, 'input.html'))) === t.inputSha256, `Task input changed: ${t.id}`);
  }
  return m;
}
function init(dir) {
  // The whole experiment must be new; preserve any prior evidence.
  fs.mkdirSync(dir);
  const tasks = json(path.join(here, 'tasks.json')).tasks;
  fs.mkdirSync(path.join(dir, 'tasks'));
  fs.mkdirSync(path.join(dir, 'runs'));
  const manifest = {format: 1, createdUtc: new Date().toISOString(), taskSourceSha256: hash(read(path.join(here, 'tasks.json'))), tasks: []};
  for (const t of tasks) {
    need(validId(t.id), 'Invalid task id');
    const taskDir = path.join(dir, 'tasks', t.id);
    fs.mkdirSync(taskDir);
    // Exact prompt bytes, with no added newline or rewrite.
    const prompt = Buffer.from(t.prompt, 'utf8');
    write(path.join(taskDir, 'prompt.txt'), prompt);
    const item = {id: t.id, promptSha256: hash(prompt), must: t.must};
    if (t.input) {
      const input = read(path.resolve(here, t.input));
      write(path.join(taskDir, 'input.html'), input);
      item.inputSha256 = hash(input);
    }
    manifest.tasks.push(item);
  }
  writeJson(path.join(dir, 'manifest.json'), manifest);
  console.log(`Created ${dir}. No candidates were run.`);
}
function record(dir, candidate, taskId, trial, htmlFile, responseFile, metaFile) {
  need(validId(candidate), 'Candidate must use 1–40 letters, digits, underscores or hyphens');
  need(validId(taskId), 'Invalid task id');
  need(/^[1-9][0-9]{0,3}$/.test(trial), 'Trial must be an integer from 1 to 9999');
  const m = verify(dir);
  const task = m.tasks.find(t => t.id === taskId);
  need(task, 'Task is not in this benchmark');
  const metaBytes = fileBytes(metaFile, 128 * 1024, 'Metadata');
  const meta = JSON.parse(metaBytes.toString('utf8'));
  const required = ['agent', 'model', 'version', 'date', 'environment', 'toolAccess', 'settings', 'providerDataHandling', 'budget', 'duration', 'usageCost', 'notes'];
  for (const key of required) need(typeof meta[key] === 'string' && meta[key].trim() && !meta[key].startsWith('Record '), `Metadata requires a nonempty string: ${key} (use unknown if needed)`);
  need(['completed', 'failed', 'blocked'].includes(meta.status), 'Metadata status must be completed, failed or blocked');
  need(meta.status !== 'completed' || (htmlFile !== '-' && responseFile !== '-'), 'Completed runs require both HTML and raw response files');
  const html = htmlFile === '-' ? null : fileBytes(htmlFile, 2 * 1024 * 1024, 'HTML');
  const response = responseFile === '-' ? null : fileBytes(responseFile, 4 * 1024 * 1024, 'Raw response');
  const parent = path.join(dir, 'runs', candidate, taskId);
  fs.mkdirSync(parent, {recursive: true});
  const output = path.join(parent, trial);
  fs.mkdirSync(output); // exclusive: never overwrite an existing trial
  try {
    if (html) write(path.join(output, 'output.html'), html);
    if (response) write(path.join(output, 'response.txt'), response);
    write(path.join(output, 'metadata.json'), metaBytes);
    writeJson(path.join(output, 'record.json'), {
      candidate, task: taskId, trial: Number(trial), status: meta.status,
      recordedUtc: new Date().toISOString(), promptSha256: task.promptSha256,
      inputSha256: task.inputSha256 || null, outputSha256: html ? hash(html) : null,
      responseSha256: response ? hash(response) : null, metadataSha256: hash(metaBytes)
    });
  } catch (err) {
    fs.rmSync(output, {recursive: true, force: true}); // only this invocation's new directory
    throw err;
  }
  console.log(`Recorded ${candidate}/${taskId}/${trial}. This is not an evaluation or ranking.`);
}
function scoreFile(p) {
  if (!fs.existsSync(p)) return null;
  const score = json(p);
  need(typeof score.reviewer === 'string' && score.reviewer.trim(), `Missing reviewer in ${p}`);
  need(score.categories && typeof score.categories === 'object', `Missing categories in ${p}`);
  let total = 0;
  for (const key of categories) {
    const item = score.categories[key];
    need(item && Number.isInteger(item.score) && item.score >= 0 && item.score <= 2 && typeof item.evidence === 'string' && item.evidence.trim(), `Invalid score/evidence for ${key} in ${p}`);
    total += item.score;
  }
  return {reviewer: score.reviewer, totalOutOf10: total, categories: score.categories};
}
function summary(dir) {
  const m = verify(dir);
  const runs = [];
  const root = path.join(dir, 'runs');
  for (const candidate of fs.readdirSync(root).sort()) {
    need(validId(candidate), 'Invalid candidate directory');
    for (const taskId of fs.readdirSync(path.join(root, candidate)).sort()) {
      need(validId(taskId) && m.tasks.some(t => t.id === taskId), 'Invalid task directory');
      for (const trial of fs.readdirSync(path.join(root, candidate, taskId)).sort((a,b) => Number(a)-Number(b))) {
        need(/^[1-9][0-9]{0,3}$/.test(trial), 'Invalid trial directory');
        const folder = path.join(root, candidate, taskId, trial);
        const r = json(path.join(folder, 'record.json'));
        need(r.candidate === candidate && r.task === taskId && r.trial === Number(trial), 'Record identity mismatch');
        const task = m.tasks.find(t => t.id === taskId);
        need(r.promptSha256 === task.promptSha256 && r.inputSha256 === (task.inputSha256 || null), 'Task snapshot mismatch');
        for (const [name, expected] of [['metadata.json', r.metadataSha256], ['output.html', r.outputSha256], ['response.txt', r.responseSha256]]) {
          if (expected) need(hash(read(path.join(folder, name))) === expected, `Evidence changed: ${candidate}/${taskId}/${trial}/${name}`);
        }
        const meta = json(path.join(folder, 'metadata.json'));
        const score = scoreFile(path.join(folder, 'score.json'));
        runs.push({candidate, task: taskId, trial: Number(trial), status: meta.status, agent: meta.agent, model: meta.model, version: meta.version, budget: meta.budget, toolAccess: meta.toolAccess, usageCost: meta.usageCost, score});
      }
    }
  }
  console.log(JSON.stringify({disclaimer: 'Human-entered scores; unscored is not zero. No automatic ranking or candidate execution. Check comparability, evidence and repeated trials.', runs}, null, 2));
}
try {
  const [cmd, ...args] = process.argv.slice(2);
  if (cmd === 'init' && args.length === 1) init(...args);
  else if (cmd === 'record' && args.length === 7) record(...args);
  else if (cmd === 'summary' && args.length === 1) summary(...args);
  else throw Error('Usage:\n  node benchmark.cjs init NEW_DIR\n  node benchmark.cjs record DIR CANDIDATE TASK TRIAL HTML|- RESPONSE|- METADATA.json\n  node benchmark.cjs summary DIR');
} catch (err) { console.error(err.message); process.exitCode = 1; }
