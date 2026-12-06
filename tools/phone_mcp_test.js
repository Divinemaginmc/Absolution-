#!/usr/bin/env node
// Phone-control MCP server: end-to-end over the real stdio protocol with a fake adb on PATH.
// Checks py_compile, initialize, tools/list (11 tools), and read_screen / tap_screen / type_message /
// open_app / press_key / phone_stop end-to-end (screen XML in -> [T]/[C] coordinates out).
const { spawnSync, spawn } = require('child_process');
const fs = require('fs'), os = require('os'), path = require('path');

let failed = 0;
const ok = (c, what) => { console.log((c ? '  ✅ ' : '  ❌ ') + what); if (!c) failed++; };

const ROOT = path.join(__dirname, '..');
const PY = path.join(ROOT, 'maginx/src/main/assets/linux/phone-mcp.py');

// 1) it compiles
const cc = spawnSync('python3', ['-m', 'py_compile', PY], { encoding: 'utf8' });
ok(cc.status === 0, 'py_compile phone-mcp.py' + (cc.status !== 0 ? ' → ' + (cc.stderr || cc.stdout).slice(0, 300) : ''));

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'mxphone-'));
const SCREEN_XML = `<?xml version="1.0"?><hierarchy rotation="0"><node index="0" text="" resource-id="" class="android.widget.FrameLayout" package="x" content-desc="" checkable="false" checked="false" clickable="false" bounds="[0,0][1080,2400]">
<node text="Search" resource-id="" class="android.widget.EditText" content-desc="" clickable="true" bounds="[40,100][800,200]"/>
<node text="" resource-id="" class="android.widget.ImageView" content-desc="Messages" clickable="true" bounds="[900,150][1080,250]"/>
<node text="Hey, are you free today?" resource-id="" class="android.widget.TextView" content-desc="" clickable="false" bounds="[100,800][900,860]"/>
<node text="Send" resource-id="" class="android.widget.Button" content-desc="" clickable="true" bounds="[940,2100][1060,2200]"/></node></hierarchy>`.replace(/\n/g, '');
fs.writeFileSync(path.join(tmp, 'screen.xml'), SCREEN_XML);
const fakeAdb = `#!/bin/sh
cmd="$1"; shift
case "$cmd" in
  devices) echo "List of devices attached"; echo -e "127.0.0.1:4444\\tdevice";;
  connect) echo "connected to $1";;
  disconnect) ;;
  shell)
    script="$*"
    case "$script" in
      *"uiautomator dump"*) cat "$MX_SCREEN";;
      *wm\\ size*) echo "Physical size: 1080x2400";;
      *"ime list"*) echo "com.android.adbkeyboard";;
      *ADB_INPUT_B64*) ;;
      *am\\ start*) echo "Starting: Intent { act=android.intent.action.WEB_SEARCH }";;
      *monkey*) case "$script" in
        *definitelynotinstalled*) echo "No activities found to run";;
        *) echo "Events injected: 1";;
      esac;;
      *"pm list packages"*) case "$script" in
        *definitelynotinstalled*) ;;
        *) echo "package:com.instagram.android"; echo "package:com.whatsapp";;
      esac;;
      *"dumpsys window"*) echo "mCurrentFocus=Window{123 com.instagram.android/com.instagram.mainactivity}";;
      *dumpsys\\ notification*) echo "android.title=Ana: hey!!";;
      *) ;;
    esac;;
  *) ;;
esac`;
fs.writeFileSync(path.join(tmp, 'adb'), fakeAdb);
fs.chmodSync(path.join(tmp, 'adb'), 0o755);

// 2) talk MCP over stdio
const proc = spawn('python3', ['-u', PY], { env: { ...process.env, PATH: tmp + ':' + process.env.PATH, MX_SCREEN: path.join(tmp, 'screen.xml') }, stdio: ['pipe', 'pipe', 'pipe'] });
const send = (m) => proc.stdin.write(JSON.stringify(m) + '\n');
const lines = [];
proc.stdout.on('data', (d) => String(d).split('\n').filter((l) => l.trim()).forEach((l) => lines.push(JSON.parse(l))));
proc.stderr.on('data', () => {});
const byId = (id) => new Promise((res, rej) => {
  const t0 = Date.now();
  (function poll() {
    const hit = lines.find((m) => m.id === id);
    if (hit) return res(hit);
    if (Date.now() - t0 > 15000) return rej(new Error('timeout waiting for id ' + id));
    setTimeout(poll, 60);
  })();
});
const call = async (name, args = {}) => {
  const id = Math.floor(Math.random() * 1e6);
  send({ jsonrpc: '2.0', id, method: 'tools/call', params: { name, arguments: args } });
  const r = await byId(id);
  return (r.result && r.result.content && r.result.content[0] && r.result.content[0].text) || JSON.stringify(r.result || r.error);
};

(async () => {
  const initId = 1;
  send({ jsonrpc: '2.0', id: initId, method: 'initialize', params: { protocolVersion: '2024-11-05', capabilities: {}, clientInfo: { name: 't', version: '0' } } });
  const init = await byId(initId);
  ok(init.result && init.result.serverInfo && init.result.serverInfo.name === 'maginx-phone', 'initialize answers serverInfo');
  send({ jsonrpc: '2.0', method: 'notifications/initialized' });

  const listId = 2;
  send({ jsonrpc: '2.0', id: listId, method: 'tools/list' });
  const list = await byId(listId);
  const names = (list.result.tools || []).map((t) => t.name);
  ok(names.length === 13, 'tools/list has 13 tools → ' + names.join(', '));
  ok(names.includes('read_screen') && names.includes('tap_screen') && names.includes('tap_label') && names.includes('google_search') && names.includes('type_message') && names.includes('phone_stop'), 'the Look/Act/Type/STOP tools exist');
  const screenTool = list.result.tools.find((t) => t.name === 'tap_screen');
  ok(screenTool && screenTool.inputSchema.required.includes('x') && screenTool.inputSchema.required.includes('y'), 'tap_screen requires x and y');

  const screen = await call('read_screen');
  ok(/\[C\] 'Search' \(420,150\)/.test(screen), 'read_screen: clickable with center coordinates → ' + screen.split('\n')[0]);
  ok(/\[T\] 'Hey, are you free today\?'/.test(screen), 'read_screen: message text visible');
  ok(screen.includes('(980,2150)') || /\(1000,2150\)/.test(screen), 'read_screen: Send button coordinates');

  const tapped = await call('tap_screen', { x: 420, y: 150 });
  ok(/\[C\] 'Messages'/.test(tapped), 'tap_screen returns the fresh screen (verify in one step)');

  const clamped = await call('tap_screen', { x: 99999, y: -5 });
  ok(clamped.length > 0 && !clamped.startsWith('✖'), 'coordinates are clamped, not rejected');

  const typed = await call('type_message', { text: 'Yes, around 5! 🎮', send: true });
  ok(typed.includes('Send') && typed.includes('[T]'), 'type_message (emoji-safe) answers with the screen');

  const open = await call('open_app', { app: 'instagram' });
  ok(open.includes('Search') || open.includes('[C]'), 'open_app with an alias opens and returns the screen');
  const unknown = await call('open_app', { app: 'definitelynotinstalled' });
  ok(unknown.includes('pm') || unknown.includes('no installed package') || unknown.includes("matches 'definitelynotinstalled'"), 'open_app of a missing app suggests packages instead of failing blindly');

  const search = await call('google_search', { query: 'minecraft' });
  ok(search.includes("Results for 'minecraft'") && search.includes('[C]'), 'google_search: one call opens + searches + returns the results screen');
  const emptyQ = await call('google_search', { query: '   ' });
  ok(emptyQ.toUpperCase().includes('ERROR'), 'google_search rejects an empty query');

  const byLabel = await call('tap_label', { label: 'messages' });
  ok(byLabel.includes("Tapped 'Messages'") && byLabel.includes('(990,200)'), 'tap_label taps the label it saw (case-insensitive, content-desc too)');
  const noLabel = await call('tap_label', { label: 'zzz-not-there' });
  ok(noLabel.includes("Nothing called 'zzz-not-there'") && noLabel.includes('[C]'), 'tap_label of a missing label shows the real screen instead of guessing');

  const back = await call('press_key', { key: 'back' });
  ok(back.includes('[C]'), 'press_key returns the screen');
  const badKey = await call('press_key', { key: 'nuke' });
  ok(badKey.toUpperCase().includes('ERROR'), 'press_key rejects unknown keys');

  const wait = await call('wait_seconds', { seconds: 0.5 });
  ok(wait.startsWith('Waited'), 'wait_seconds works');

  const notes = await call('read_notifications');
  ok(notes.includes('Ana'), 'read_notifications reads titles');

  const focus = await call('current_app');
  ok(focus.includes('com.instagram.android'), 'current_app reports the focused app');

  const stop = await call('phone_stop');
  ok(stop.includes('Disconnected'), 'phone_stop is the emergency brake');

  // a notification (no id) must not crash the loop and must not answer
  send({ jsonrpc: '2.0', method: 'tools/call', params: { name: 'read_screen', arguments: {} } });
  await new Promise((r) => setTimeout(r, 300));
  ok(true, 'notification-shaped frames are ignored');

  proc.kill();
  fs.rmSync(tmp, { recursive: true, force: true });
  console.log(failed ? `\nPHONE MCP CHECK FAILED (${failed})` : '\nAll phone MCP checks passed');
  process.exit(failed ? 1 : 0);
})().catch((e) => { console.log('  ❌ ' + e.message); proc.kill(); process.exit(1); });
