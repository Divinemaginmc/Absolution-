#!/usr/bin/env node
'use strict';
/*
 * Termux paste mode (Google Play Termux, no RUN_COMMAND) end to end on this machine: serves apps-site/api/linux.js
 * locally, runs the exact line MAGIN X shows (curl … | bash -s <secret> <base>) with a temporary HOME, and checks that
 * the bridge answers with the key, the shell start files are hooked once, autostart brings a stopped bridge back,
 * running the line again is safe, and a bad line is refused. Node is already installed here, so `pkg` never runs.
 * Run: node tools/linux_termux_paste_test.js
 */
const http = require('http');
const fs = require('fs');
const os = require('os');
const path = require('path');
const { execSync, spawn } = require('child_process');
const api = require('../apps-site/api/linux.js');

let failures = 0;
const ok = (c, what) => { console.log((c ? '  ✅ ' : '  ❌ ') + what); if (!c) failures++; };
const SECRET = 'ab'.repeat(24);
const HOME = fs.mkdtempSync(path.join(os.tmpdir(), 'mxtermux-'));
const kill = () => { try { execSync("pkill -f '^node .*mxtermux-.*mx-bridge[.]js'"); } catch (_) { /* none running */ } };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function get(url, headers) {
  return new Promise((resolve) => {
    const req = http.get(url, { headers: headers || {} }, (res) => {
      let b = ''; res.on('data', (d) => (b += d)); res.on('end', () => resolve({ code: res.statusCode, body: b }));
    });
    req.on('error', () => resolve({ code: 0, body: '' }));
    req.setTimeout(3000, () => { req.destroy(); resolve({ code: 0, body: '' }); });
  });
}

function paste(secret, base) {
  // The line LinuxController.pasteLine() builds, pointed at the local server.
  const line = `curl -fsSL '${base}termux-paste.sh' | bash -s ${secret} '${base}'`;
  return sh(line, 90000);
}

/** Runs a bash line without blocking this process (it also serves the API that curl downloads from). */
function sh(line, timeout) {
  return new Promise((resolve) => {
    const c = spawn('bash', ['-c', line], { env: Object.assign({}, process.env, { HOME }) });
    let stdout = '', stderr = '';
    c.stdout.on('data', (d) => (stdout += d)); c.stderr.on('data', (d) => (stderr += d));
    const t = setTimeout(() => c.kill('SIGKILL'), timeout);
    c.on('close', (status) => { clearTimeout(t); resolve({ status, stdout, stderr }); });
  });
}

(async () => {
  const srv = http.createServer((req, res) => api(req, res)).listen(0, '127.0.0.1');
  await new Promise((r) => srv.once('listening', r));
  const base = `http://127.0.0.1:${srv.address().port}/api/linux?get=`;
  try {
    console.log('API serves the public files only');
    const script = await get(base + 'termux-paste.sh');
    ok(script.code === 200 && script.body.startsWith('# MAGIN X'), 'GET ?get=termux-paste.sh → the script');
    const br = await get(base + 'mx-bridge.js');
    ok(br.code === 200 && br.body === fs.readFileSync(path.join(__dirname, '..', 'maginx/src/main/assets/linux/mx-bridge.js'), 'utf8'), 'GET ?get=mx-bridge.js → byte-identical to the app copy');
    ok((await get(base + '../api/linux.js')).code === 404 && (await get(base + 'package.json')).code === 404, 'other names → 404 (no path tricks)');
    ok(JSON.parse((await get(base.replace('?get=', ''))).body).ok === true, 'plain GET is still the health check');

    console.log('Paste line (first time)');
    kill();
    let r = await paste(SECRET, base);
    ok(r.status === 0 && /Done ✓/.test(r.stdout), 'setup prints Done ✓ (exit ' + r.status + ')' + (r.status ? '\n' + r.stdout + r.stderr : ''));
    const conf = (() => { try { return JSON.parse(fs.readFileSync(path.join(HOME, '.maginx/bridge.json'), 'utf8')); } catch (_) { return {}; } })();
    ok(conf.secret === SECRET && conf.host === '127.0.0.1' && conf.port === 8765, 'bridge.json: key, 127.0.0.1, port 8765');
    ok((fs.statSync(path.join(HOME, '.maginx/bridge.json')).mode & 0o077) === 0, 'bridge.json is private (600)');
    let h = await get('http://127.0.0.1:8765/health', { Authorization: 'Bearer ' + SECRET });
    ok(h.code === 200 && JSON.parse(h.body).ok === true, 'bridge answers /health with the key');
    ok((await get('http://127.0.0.1:8765/health', { Authorization: 'Bearer wrong' + SECRET })).code === 401, 'wrong key → 401');
    const hooks = (f) => (fs.existsSync(path.join(HOME, f)) ? fs.readFileSync(path.join(HOME, f), 'utf8').split('# MAGIN X').length - 1 : 0);
    ok(hooks('.bashrc') === 1 && hooks('.profile') === 1, '~/.bashrc and ~/.profile hooked once');
    ok(!fs.existsSync(path.join(HOME, '.bash_profile')), 'no ~/.bash_profile created (it would hide ~/.profile)');

    console.log('Autostart (a new Termux session after Android stopped the bridge)');
    kill(); await sleep(500);
    ok((await get('http://127.0.0.1:8765/')).code === 0, 'bridge stopped');
    const s = await sh('. "$HOME/.bashrc"', 20000);
    ok(/Linux bridge started/.test(s.stdout), 'opening a shell starts it and says so');
    let up = false;
    for (let i = 0; i < 20 && !up; i++) { await sleep(300); up = (await get('http://127.0.0.1:8765/')).code === 200; }
    ok(up, 'bridge is back');
    const s2 = await sh('. "$HOME/.bashrc"', 20000);
    ok(!/started/.test(s2.stdout), 'another shell while it runs → no second bridge');

    console.log('Paste again (update) and bad lines');
    fs.writeFileSync(path.join(HOME, '.bash_profile'), '# user file\n');
    r = await paste(SECRET, base);
    ok(r.status === 0 && /Done ✓/.test(r.stdout), 'second paste works');
    ok(hooks('.bashrc') === 1 && hooks('.profile') === 1 && hooks('.bash_profile') === 1, 'still one hook per file (+ existing ~/.bash_profile)');
    h = await get('http://127.0.0.1:8765/health', { Authorization: 'Bearer ' + SECRET });
    ok(h.code === 200, 'bridge answers after the update');
    for (const bad of ['', 'abc', 'ZZ'.repeat(20), 'ab'.repeat(20) + 'g']) {
      const b = await paste(bad, base);
      ok(b.status !== 0 && /incomplete/.test(b.stdout), `bad key ${JSON.stringify(bad.slice(0, 12))} refused`);
    }
  } finally {
    kill();
    srv.close();
    fs.rmSync(HOME, { recursive: true, force: true });
  }
  console.log(failures ? `\n${failures} FAILED` : '\nAll Termux paste-mode checks passed');
  process.exit(failures ? 1 : 0);
})();
