// AbsoluteMagin quality tier → 3D stage: tiers switch, Battery caps the stage at ~30 fps, cutscenes still run.
// Usage: node tools/mobs3d-harness/quality-test.js
const H = require('./cinema-run');
const { M, C, step, logs, window } = H;
let fails = 0;
const ok = (c, m) => { console.log((c ? '  ok   ' : '  FAIL ') + m); if (!c) fails++; };

M.layout({ w: 360, h: 760, header: 90, input: 680, sound: false, residents: true, bubbles: [] });
step(300);

// Count frames that actually run the stage body (Siege.step is called once per executed frame).
let ran = 0;
const realStep = window.Siege.step;
window.Siege.step = function () { ran++; return realStep.apply(this, arguments); };
function fpsOver(ms) {
  ran = 0;
  window.Siege.busy = () => true; // keep the loop alive
  M.kick ? M.kick() : M.layout({});
  step(ms, 60);
  window.Siege.busy = () => false;
  return ran * 1000 / ms;
}

ok(M.quality('ultra') === true, 'ultra accepted');
ok(M.quality('ultra') === false, 'same tier again is a no-op');
const fUltra = fpsOver(2000);
ok(fUltra > 55, `ultra runs every vsync (${fUltra.toFixed(1)} fps of 60)`);

ok(M.quality('battery') === true, 'battery accepted');
const fBat = fpsOver(2000);
ok(fBat > 26 && fBat < 34, `battery holds ~30 fps (${fBat.toFixed(1)})`);

M.layout({ tier: 'balanced' });
const fBal = fpsOver(1000);
ok(fBal > 55, `layout({tier}) switches too: balanced back to full rate (${fBal.toFixed(1)})`);
ok(M.quality('bogus') === false, 'unknown tier ignored');
ok(logs.some(l => /quality balanced pr 1\.25/.test(l)), 'balanced caps pixel ratio at 1.25 (dpr 2)');

// Director ▸ Motion Lab stage frame cap rides on layout({fps}); 0 = follow the tier.
M.layout({ fps: 30 });
const fCap = fpsOver(2000);
ok(fCap > 26 && fCap < 34, `Motion Lab fps:30 caps the stage (${fCap.toFixed(1)})`);
M.layout({ fps: 120 });
const fHi = fpsOver(1000);
ok(fHi > 55, `fps:120 on a 60 Hz panel is a no-op (${fHi.toFixed(1)})`);
M.layout({ fps: 0 });
const fOff = fpsOver(1000);
ok(fOff > 55, `fps:0 returns to the tier rate (${fOff.toFixed(1)})`);

// A cutscene still plays start → end on the Battery tier.
M.quality('battery');
const before = H.cues.length;
C.cmd(JSON.stringify({ op: 'play', kind: 'golem', seed: 3, tok: 9 }));
let n = 0; while (C.active() && n < 400) { step(100); n++; }
const cc = H.cues.slice(before).map(c => c[0] + ' ' + c[1]);
ok(cc.includes('cinemaStart golem#9') && cc.includes('cinemaEnd golem#9'), 'cutscene start + end on battery (' + cc.filter(c => /cinema/.test(c)).join(', ') + ')');
ok(!logs.some(l => /quality:|cinema:|task:|residents:/.test(l)), 'no engine errors');

console.log(fails ? `${fails} FAILED` : 'ALL PASS');
process.exit(fails ? 1 : 0);
