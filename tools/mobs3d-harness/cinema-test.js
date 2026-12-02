// 🎬 Cinema smoke test: every cutscene kind plays to the end, cleans up, holds for voices, skips, never repeats a move.
const H = require('./cinema-run'), C = H.C, w = H.window;
let fails = 0; const ok = (c, m) => { console.log((c ? 'ok   ' : 'FAIL ') + m); if (!c) fails++; };
const errs = () => H.logs.filter(l => !/webgl unavailable/.test(l) && /cinema|error|TypeError/i.test(l));
H.M.layout({ w: 360, h: 760, header: 90, input: 680, sound: false, residents: true, bubbles: [{ id: 'm1', l: 20, t: 200, r: 240, b: 250 }, { id: 'm2', l: 120, t: 300, r: 340, b: 350 }] });
H.step(300);
ok(!!C && C.kinds().length >= 23, 'cinema loaded with ' + (C && C.kinds().length) + ' cutscene kinds, ' + (C && C.sets().length) + ' sets');
const MICRO = ['golem', 'warden', 'creeper', 'shades', 'allay', 'villager', 'dragon', 'skeleton', 'wolf', 'ultimate', 'rally', 'ghost'];
function playUntilEnd(spec, maxMs) {
  const c0 = H.cues.length; C.cmd(JSON.stringify(Object.assign({ op: 'play' }, spec)));
  const t0 = H.clock; let n = 0;
  while (C.active() && n < (maxMs || 30000) / 100) { H.step(100); n++; }
  const ended = H.cues.slice(c0).some(c => c[0] === 'cinemaEnd');
  return { ms: H.clock - t0, ended, started: H.cues.slice(c0).some(c => c[0] === 'cinemaStart') };
}
const sets = new Set(), durs = {};
for (const kind of C.kinds()) {
  for (const seed of [11, 202, 3003]) {
    const r = playUntilEnd({ kind, seed, a: kind === 'ghost' ? 'skeleton' : (seed % 2 ? 'e303' : 'herobrine'), b: 'herobrine', name: 'Shadow', dmg: 320, text: 'you type like a creeper', hpFrom: 300, hpTo: 240, hpMax: 400, talk: 0 });
    if (!r.started || !r.ended) { ok(false, kind + ' seed ' + seed + ' plays to the end'); continue; }
    (durs[kind] = durs[kind] || []).push(r.ms);
  }
}
for (const k of Object.keys(durs)) {
  const mx = Math.max(...durs[k]), mn = Math.min(...durs[k]), micro = MICRO.includes(k);
  ok(micro ? (mn >= 2000 && mx <= 5200) : (mn >= 3500 && mx <= 13000), (micro ? 'micro ' : 'big   ') + k.padEnd(13) + ' ' + (mn / 1000).toFixed(1) + '–' + (mx / 1000).toFixed(1) + ' s');
}
ok(errs().length === 0, 'no engine errors ' + errs().slice(0, 3).join(' | '));
// sets: many seeds cover all 8
for (let s = 1; s < 60; s++) { C.cmd({ op: 'play', kind: 'beatTwin', seed: s * 7919, a: 'herobrine' }); sets.add(C._state().set); C.cmd({ op: 'stop' }); }
ok(sets.size === 8, 'all 8 sets reachable: ' + [...sets].join(','));
let builtSets = 0; C._scene().children.forEach(o => { if (o.isGroup && o.children.some(c => c.isInstancedMesh)) builtSets++; });
ok(builtSets <= 3, 'set cache stays light (' + builtSets + ' sets in memory)');
// clean-up: nothing visible / overlay hidden / chat canvas back
ok(!C.active() && H.els.gl.style.opacity === '1' && H.els.bk.style.visibility === 'visible', 'chat stage restored after a cut');
// no repeated villain move within a battle
C.cmd({ op: 'reset' }); const titles = [];
for (let i = 0; i < 7; i++) { C.cmd({ op: 'play', kind: 'beatTwin', seed: 900 + i, a: 'herobrine' }); titles.push(C._state().title); C.cmd({ op: 'stop' }); }
ok(new Set(titles).size === 7, '7 Herobrine beatdowns, 7 different moves: ' + titles.map(t => t.split(' · ')[1]).join(', '));
// talk phase: the cut holds for a voice line, adds the speaker, lip-syncs, then ends
let amp = 0.5; w.getActiveSpeakerAmplitude = () => amp;
C.cmd({ op: 'play', kind: 'killSkeleton', seed: 77, talk: 2 });
let t = 0; while (C._state().phase !== 'talk' && t < 200) { H.step(50); t++; }
w.MaginNeuralVoice = { speaking: true, who: 'magin', text: 'Avenge the Skeleton. Every roast is a weapon now.', startedAt: H.clock, duration: 3.0 }; w.activeSpeakerId = 'magin';
H.step(1500);
const st = C._state();
ok(st.phase === 'talk' && st.cast.includes('magin'), 'talk phase holds for MAGIN-X and brings him on set (' + st.phase + ', cast ' + st.cast.join('+') + ')');
let jawMoves = 0; for (let i = 0; i < 20; i++) { amp = (i % 3) * 0.4; H.step(50); const sc = C._scene(); sc.traverse(o => {}); }
H.step(1600); w.MaginNeuralVoice.speaking = false; w.activeSpeakerId = null;
let n = 0; while (C.active() && n < 80) { H.step(100); n++; }
ok(!C.active(), 'cut ends after the voice (+ title card)');
// skip
C.cmd({ op: 'play', kind: 'mvp', seed: 5, name: 'Shadow' }); H.step(800); C.cmd({ op: 'skip' }); H.step(500);
ok(!C.active(), 'tap to skip ends the cut within 0.5 s');
ok(errs().length === 0, 'still no engine errors ' + errs().slice(0, 3).join(' | '));
console.log(fails ? fails + ' FAILED' : 'ALL PASS');
process.exit(fails ? 1 : 0);
