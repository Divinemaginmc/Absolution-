/*
 * MaginNeuralVoice — studio mastering + jaw-sync analyser for the 12-voice cast.
 *
 * Kotlin renders each line (Groq Orpheus / Edge neural / Kokoro offline / Polly) and hands the bytes here:
 *   MaginNeuralVoice.play({ id, who, b64, mime, fx, rate, text })   (rate = per-mob playback speed)
 * Chain:  source ─ HP 80 Hz ─ warmth 170 Hz ─ presence 3.5 kHz ─ de-esser ─ comp ─ loudness gain ─ pan ─┐
 *         (+ character FX: cavern reverb, −1 octave sub, slapback, chorus, shimmer)                     │
 *         voice bus ─ limiter ─ AnalyserNode(fft 256, smoothing 0.65) ─ destination  ◄───────────────────┘
 * window.getActiveSpeakerAmplitude() → 0..1 from bins 4–32, window.activeSpeakerId → who is talking.
 * Pitch layers (sub / shimmer) are rendered OFFLINE on the decoded buffer (granular OLA), so they
 * stay sample-locked to the voice with zero AudioWorklet cost on weak phones.
 *
 * 🔊 Anti-crackle mastering (v2):
 *  - AudioContext opened with latencyHint 'playback' → bigger audio buffers, so the 3D stage
 *    rendering at 60 fps can't starve the audio thread (the "crackle like lag" on weak phones).
 *  - Reverb tails capped (shorter convolutions) and one convolver per line on weak devices.
 *  - Gain staging: lower loudness target + headroom trim, soft knee limiter, then a gentle tanh
 *    safety clipper (4× oversampled) instead of hard digital clipping.
 *  - 6 ms fade-in / 18 ms fade-out on every line (no clicks on start / interrupt), smooth ramps in
 *    the Entity 303 glitch, milder metal drive + comb feedback.
 *
 * 🎙️ Human-first mastering (v3, "laggy / scratchy / robot" fix):
 *  - NO granular octave layers any more (sub / shimmer pitchShift = the robot sound). Depth now comes
 *    from EQ shelves and short dark rooms instead.
 *  - playbackRate (moves pitch AND speed together) is clamped to 0.92..1.08, so 0.85 / 1.25 can never
 *    make Herobrine slur or Entity 303 chipmunk again. Smooth mode plays at exactly 1.0.
 *  - Entity 303's gain-dropout stutter is gone (it sounded like network lag), and its comb is softer.
 *  - Herobrine's HOLLOW no longer boosts 2.6 kHz (the scratch / squeak) and its tail is short + dark.
 *  - Reverb tails capped at 2.0 s (1.4 s on weak phones); impulse responses cached per shape.
 *  - V.smooth (Voice Lab → Smooth mode): studio EQ + light room only, no comb / drive / slap / chorus.
 */
(function () {
  'use strict';
  var ctx = null, bus = null, limiter = null, analyser = null, bins = null, safety = null;
  var WEAK = (navigator.hardwareConcurrency || 4) <= 4 || (navigator.deviceMemory || 4) <= 3;
  var cur = null, irCache = {}, seq = 0;
  var V = window.MaginNeuralVoice = { speaking: false, who: null, text: '', startedAt: 0, locate: null };
  window.activeSpeakerId = null;

  function bridge(kind, id) { try { if (window.MobBridge) MobBridge.cue(kind, id || ''); } catch (e) {} }
  function clamp(v, a, b) { return v < a ? a : v > b ? b : v; }

  function ac() {
    if (ctx) { if (ctx.state === 'suspended') { try { ctx.resume(); } catch (e) {} } return ctx; }
    var C = window.AudioContext || window.webkitAudioContext; if (!C) return null;
    try { ctx = new C({ latencyHint: 'playback' }); } catch (e) { ctx = new C(); }
    bus = ctx.createGain(); bus.gain.value = 0.72; // headroom: the FX sends sum on top of the dry voice
    limiter = ctx.createDynamicsCompressor();
    limiter.threshold.value = -6; limiter.knee.value = 6; limiter.ratio.value = 12; limiter.attack.value = 0.003; limiter.release.value = 0.22;
    // Safety clipper: rounds off anything the limiter's look-ahead misses (no hard digital clip = no crackle).
    safety = ctx.createWaveShaper();
    var sc = new Float32Array(2048); for (var i = 0; i < 2048; i++) { var x = i / 1024 - 1; sc[i] = Math.abs(x) < 0.7 ? x : Math.sign(x) * (0.7 + 0.3 * Math.tanh((Math.abs(x) - 0.7) / 0.3)); }
    safety.curve = sc; safety.oversample = '4x';
    analyser = ctx.createAnalyser(); analyser.fftSize = 256; analyser.smoothingTimeConstant = 0.65;
    bins = new Uint8Array(analyser.frequencyBinCount);
    bus.connect(limiter); limiter.connect(safety); safety.connect(analyser); analyser.connect(ctx.destination);
    return ctx;
  }

  // ------------------------------------------------------------------ amplitude for the jaw engine
  window.getActiveSpeakerAmplitude = function () {
    if (!analyser || !V.speaking) return 0;
    analyser.getByteFrequencyData(bins);
    var s = 0, n = 0;
    for (var i = 4; i <= 32 && i < bins.length; i++) { s += bins[i]; n++; }
    var avg = n ? s / n / 255 : 0;
    return clamp((avg - 0.06) / 0.55, 0, 1);
  };

  // ------------------------------------------------------------------ helpers
  function b64ToBuf(b64) {
    var bin = atob(b64), len = bin.length, u = new Uint8Array(len);
    for (var i = 0; i < len; i++) u[i] = bin.charCodeAt(i);
    return u.buffer;
  }
  function decode(ab) {
    return new Promise(function (res, rej) {
      try {
        var p = ctx.decodeAudioData(ab, res, rej);
        if (p && p.then) p.then(res, rej);
      } catch (e) { rej(e); }
    });
  }
  function biquad(type, f, q, g) { var b = ctx.createBiquadFilter(); b.type = type; b.frequency.value = f; if (q != null) b.Q.value = q; if (g != null) b.gain.value = g; return b; }

  /** Procedural impulse response: exponential noise tail, optionally dark (cavern) or bright (shimmer). */
  function impulse(sec, decay, tone) {
    var key = sec + '|' + decay + '|' + tone; if (irCache[key]) return irCache[key];
    var rate = ctx.sampleRate, n = Math.floor(rate * sec), buf = ctx.createBuffer(2, n, rate);
    for (var c = 0; c < 2; c++) {
      var d = buf.getChannelData(c), lp = 0;
      for (var i = 0; i < n; i++) {
        var w = (Math.random() * 2 - 1) * Math.pow(1 - i / n, decay);
        lp += (w - lp) * (tone === 'dark' ? 0.18 : tone === 'bright' ? 0.9 : 0.5);
        d[i] = tone === 'bright' ? w - lp * 0.6 : lp;
        if (i < rate * 0.012 && tone === 'dark') d[i] *= i / (rate * 0.012); // pre-delay softness
      }
    }
    irCache[key] = buf; return buf;
  }

  /** Granular overlap-add pitch shift by [ratio] (0.5 = −1 octave, 2 = +1 octave). Same length out. */
  function pitchShift(src, ratio) {
    var n = src.length, out = new Float32Array(n), G = 1024, hop = G / 2, win = new Float32Array(G);
    for (var i = 0; i < G; i++) win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (G - 1));
    for (var start = 0; start < n; start += hop) {
      for (var j = 0; j < G; j++) {
        var o = start + j; if (o >= n) break;
        var pos = start + j * ratio;
        // Keep the read head inside the grain's neighbourhood for ratio > 1.
        if (ratio > 1) pos = start + ((j * ratio) % G);
        var p0 = Math.floor(pos), fr = pos - p0;
        var a = src[p0] || 0, b = src[p0 + 1] || 0;
        out[o] += (a + (b - a) * fr) * win[j];
      }
    }
    return out;
  }
  function rms(d) { var s = 0, step = Math.max(1, Math.floor(d.length / 6000)), n = 0; for (var i = 0; i < d.length; i += step) { s += d[i] * d[i]; n++; } return Math.sqrt(s / Math.max(1, n)); }
  function layer(buf, data) { var b = ctx.createBuffer(1, data.length, buf.sampleRate); b.getChannelData(0).set(data); return b; }

  // ------------------------------------------------------------------ the per-character chain
  var FX = {
    studio: {},
    bone: { presence: 4, air: 1.5 },
    // Edge / Kokoro presets (fallback engines): EQ depth, no octave layers.
    cavern: { bass: 4.5, bassF: 140, verb: 0.16, verbSec: 1.6, verbTone: 'dark' },
    abyss: { bass: 7, bassF: 120, verb: 0.22, verbSec: 2.0, verbTone: 'dark', air: -2 },
    glitch: { presence: 4, presenceF: 4000, slap: 0.18 },
    shimmer: { chorus: 0.22, verb: 0.12, verbSec: 1.5, verbTone: 'bright', air: 2 },
    dragon: { chorus: 0.16, verb: 0.2, verbSec: 2.0, bass: 4, bassF: 130, verbTone: 'dark' },
    // 🎭 Groq Orpheus filters — acted voices: keep them human, add only colour.
    cave: { bass: 6, bassF: 130, verb: 0.2, verbSec: 1.8, verbTone: 'dark', presence: 1.5, air: -2 },
    hollow: { hollow: 3, verb: 0.16, verbSec: 1.5, verbTone: 'dark', preDelay: 0.03, bass: 2, bassF: 150, air: -1 },
    metal: { comb: 0.1, combMs: 3.4, combFb: 0.22, drive: 1.12, presence: 3, presenceF: 4000, slap: 0.1 },
    drama: { comp: { t: -26, k: 6, r: 4, a: 0.003, rel: 0.14 }, presence: 3, bass: 2, bassF: 160, verb: 0.06, verbSec: 0.9 },
    cathedral: { bass: 5, bassF: 120, verb: 0.24, verbSec: 2.0, verbTone: 'dark', preDelay: 0.04, chorus: 0.08 },
    highpass: { hp: 220, presence: 2.5, air: 1.5 },
    treble: { treble: 4, presence: 2.5, air: 2 },
    bouncy: { mid: 4, presence: 2, slap: 0.08, slapTime: 0.07 },
    echo: { slap: 0.16, slapTime: 0.17, slapFb: 0.14, slapHp: 300, verb: 0.06, verbSec: 1.0 }
  };
  /** Smooth mode: the same character EQ, but no comb / drive / slap / chorus and a very light room. */
  function smoothed(P) {
    return { hp: P.hp, bass: P.bass, bassF: P.bassF, presence: P.presence, presenceF: P.presenceF, air: P.air,
      treble: P.treble, mid: P.mid, hollow: P.hollow, comp: P.comp,
      verb: P.verb ? Math.min(P.verb, 0.08) : 0, verbSec: 1.0, verbTone: 'dark' };
  }

  function build(buf, fxName, pan) {
    var P = FX[fxName] || FX.studio, nodes = [], srcs = [];
    if (V.smooth) P = smoothed(P);
    var main = ctx.createBufferSource(); main.buffer = buf; srcs.push(main);
    var hp = biquad('highpass', P.hp || 80, 0.7);
    var warm = biquad('peaking', 170, 0.9, 2.5);
    var pres = biquad('peaking', P.presenceF || 3500, 1.1, P.presence != null ? P.presence : 3);
    var air = biquad('highshelf', 9000, null, P.air != null ? P.air : 1);
    var deEss = biquad('peaking', 6800, 3.2, -4.5);
    var comp = ctx.createDynamicsCompressor();
    var C = P.comp || { t: -20, k: 8, r: 3, a: 0.005, rel: 0.16 };
    comp.threshold.value = C.t; comp.knee.value = C.k; comp.ratio.value = C.r; comp.attack.value = C.a; comp.release.value = C.rel;
    var eq = [hp, warm, pres, air];
    if (P.bass) eq.push(biquad('lowshelf', P.bassF || 140, null, P.bass));
    if (P.hollow) eq.push(biquad('peaking', 900, 1.0, -P.hollow)); // scooped mids only; NO 2.6 kHz boost (that was the scratch)
    if (P.mid) eq.push(biquad('peaking', 1250, 0.8, P.mid));
    if (P.treble) eq.push(biquad('highshelf', 4800, null, P.treble));
    if (P.drive) {
      var drv = ctx.createWaveShaper(), dc = new Float32Array(512);
      for (var q = 0; q < 512; q++) { var xx = q / 256 - 1; dc[q] = Math.tanh(xx * P.drive) / Math.tanh(P.drive); }
      drv.curve = dc; drv.oversample = '4x'; eq.push(drv);
    }
    eq.push(deEss);
    var level = ctx.createGain();
    var r = rms(buf.getChannelData(0));
    var norm = clamp(0.1 / Math.max(0.005, r), 0.5, 3.2); // ≈ loudness normalisation (with headroom)
    level.gain.value = 0;
    var out = ctx.createStereoPanner ? ctx.createStereoPanner() : ctx.createGain();
    if (out.pan) out.pan.value = pan;
    main.connect(eq[0]);
    for (var e = 0; e < eq.length - 1; e++) eq[e].connect(eq[e + 1]);
    eq[eq.length - 1].connect(comp);
    comp.connect(level); level.connect(out); out.connect(bus);
    nodes.push.apply(nodes, eq); nodes.push(comp, level, out);
    if (P.comb) {
      // Metallic resonance: a very short feedback delay (comb filter) blended in parallel.
      var cd = ctx.createDelay(0.05); cd.delayTime.value = (P.combMs || 4) / 1000;
      var cf = ctx.createGain(); cf.gain.value = P.combFb != null ? P.combFb : 0.5; var cg = ctx.createGain(); cg.gain.value = P.comb;
      level.connect(cd); cd.connect(cf); cf.connect(cd); cd.connect(cg); cg.connect(out); nodes.push(cd, cf, cg);
    }
    var dry = buf.getChannelData(0);
    if (P.sub) {
      var sub = ctx.createBufferSource(); sub.buffer = layer(buf, pitchShift(dry, 0.5)); srcs.push(sub);
      var lp = biquad('lowpass', 260, 0.8), sg = ctx.createGain(); sg.gain.value = P.sub;
      sub.connect(lp); lp.connect(sg); sg.connect(comp); nodes.push(lp, sg);
      if (P.rumble) { var ws = ctx.createWaveShaper(), cv = new Float32Array(256); for (var k = 0; k < 256; k++) { var x = k / 128 - 1; cv[k] = Math.tanh(x * 2.4); } ws.curve = cv; sg.connect(ws); var rg = ctx.createGain(); rg.gain.value = 0.25; ws.connect(rg); rg.connect(comp); nodes.push(ws, rg); }
    }
    if (P.verb) {
      var tone = P.verbTone || (fxName === 'shimmer' ? 'bright' : 'dark');
      var cv2 = ctx.createConvolver(); cv2.buffer = impulse(Math.min(P.verbSec || 1.6, WEAK ? 1.4 : 2.0), 3.6, tone === 'hollow' ? 'dark' : tone);
      var vs = ctx.createGain(); vs.gain.value = P.verb; level.connect(vs);
      var vin = vs;
      if (P.preDelay) { var pd = ctx.createDelay(0.2); pd.delayTime.value = P.preDelay; vs.connect(pd); vin = pd; nodes.push(pd); }
      if (tone === 'hollow') { var hb = biquad('bandpass', 1100, 0.6); vin.connect(hb); vin = hb; nodes.push(hb); }
      vin.connect(cv2); cv2.connect(out); nodes.push(cv2, vs);
    }
    if (P.slap) {
      var dl = ctx.createDelay(0.5); dl.delayTime.value = P.slapTime || 0.105;
      var fb = ctx.createGain(); fb.gain.value = P.slapFb != null ? P.slapFb : 0.22; var sl = ctx.createGain(); sl.gain.value = P.slap; var shp = biquad('highpass', P.slapHp || 700, 0.7);
      level.connect(shp); shp.connect(dl); dl.connect(fb); fb.connect(dl); dl.connect(sl); sl.connect(out); nodes.push(dl, fb, sl, shp);
    }
    if (P.chorus) {
      [0.017, 0.023].forEach(function (base, i) {
        var d = ctx.createDelay(0.1); d.delayTime.value = base;
        var lfo = ctx.createOscillator(); lfo.frequency.value = i ? 1.13 : 0.79;
        var depth = ctx.createGain(); depth.gain.value = 0.0028; lfo.connect(depth); depth.connect(d.delayTime);
        var g = ctx.createGain(); g.gain.value = P.chorus;
        var pn = ctx.createStereoPanner ? ctx.createStereoPanner() : ctx.createGain(); if (pn.pan) pn.pan.value = i ? 0.5 : -0.5;
        level.connect(d); d.connect(g); g.connect(pn); pn.connect(bus); lfo.start(); srcs.push(lfo); nodes.push(d, depth, g, pn);
      });
    }
    if (P.shimmer && !(WEAK && P.verb)) { // weak phones: one convolver per line, max
      var up = ctx.createBufferSource(); up.buffer = layer(buf, pitchShift(dry, 2)); srcs.push(up);
      var uh = biquad('highpass', 1400, 0.7), uv = ctx.createConvolver(); uv.buffer = impulse(WEAK ? 2.0 : 2.8, 2.4, 'bright');
      var ug = ctx.createGain(); ug.gain.value = P.shimmer; up.connect(uh); uh.connect(uv); uv.connect(ug); ug.connect(out); nodes.push(uh, uv, ug);
    }
    return { main: main, srcs: srcs, nodes: nodes, out: out, level: level, P: P, norm: norm };
  }

  /** Entity 303 glitch: a few tiny digital dropouts scheduled across the line. */
  function stutter(g, t0, dur) {
    var gain = g.level.gain, base = g.norm, n = Math.max(1, Math.floor(dur * 0.6)), ats = [];
    for (var i = 0; i < n; i++) ats.push(t0 + 0.3 + Math.random() * Math.max(0.1, dur - 0.6));
    ats.sort(function (a, b) { return a - b; });
    var last = 0;
    ats.forEach(function (at) {
      if (at - last < 0.12) return; last = at;
      var len = 0.03 + Math.random() * 0.03;
      // short ramps (4 ms) instead of instant steps → a digital "glitch", not a click
      gain.setValueAtTime(base, at); gain.linearRampToValueAtTime(base * 0.1, at + 0.004);
      gain.setValueAtTime(base * 0.1, at + len); gain.linearRampToValueAtTime(base, at + len + 0.004);
    });
  }

  function teardown(c) {
    if (!c) return;
    // 18 ms fade-out before stopping (cutting a waveform mid-cycle = an audible click).
    var t = ctx ? ctx.currentTime : 0, fadeEnd = t + 0.018;
    try { var g = c.level.gain; g.cancelScheduledValues(t); g.setValueAtTime(g.value, t); g.linearRampToValueAtTime(0, fadeEnd); } catch (e) {}
    try { var og = c.out.gain || null; if (og) { og.cancelScheduledValues(t); og.setValueAtTime(og.value, t); og.linearRampToValueAtTime(0, fadeEnd); } } catch (e) {}
    c.srcs.forEach(function (s) { try { s.onended = null; s.stop(fadeEnd + 0.004); } catch (e) {} });
    setTimeout(function () {
      c.srcs.forEach(function (s) { try { s.disconnect(); } catch (e) {} });
      c.nodes.forEach(function (n) { try { n.disconnect(); } catch (e) {} });
    }, 60);
  }

  function finish(c, kind) {
    if (!c || c.done) return; c.done = true;
    teardown(c.graph);
    if (cur === c) {
      cur = null; V.speaking = false; V.who = null; window.activeSpeakerId = null;
      try { if (window.Mobs && Mobs._duck) Mobs._duck(false); } catch (e) {}
    }
    bridge(kind || 'voiceEnd', c.id);
  }

  V.play = function (raw) {
    var o; try { o = typeof raw === 'string' ? JSON.parse(raw) : raw; } catch (e) { return; }
    if (!ac()) { bridge('voiceErr', o && o.id); return; }
    if (cur) finish(cur, 'voiceEnd');
    var c = { id: o.id, who: o.who, done: false, n: ++seq };
    cur = c;
    decode(b64ToBuf(o.b64)).then(function (buf) {
      if (c.done || cur !== c) return;
      var pan = 0;
      try { var x = V.locate ? V.locate(o.who) : null; if (x != null) pan = clamp((x / (window.innerWidth || 400)) * 2 - 1, -1, 1) * 0.55; } catch (e) {}
      c.graph = build(buf, o.fx, pan);
      if (o.smooth != null) V.smooth = !!o.smooth;
      // Gentle only: playbackRate moves pitch AND speed (0.85 = slurred lag, 1.25 = chipmunk).
      var rate = V.smooth ? 1 : clamp(+o.rate || 1, 0.92, 1.08);
      if (rate !== 1) c.graph.srcs.forEach(function (s) { if (s.buffer && s.playbackRate) s.playbackRate.value = rate; });
      c.graph.main.onended = function () { setTimeout(function () { finish(c, 'voiceEnd'); }, 260); };
      V.speaking = true; V.who = o.who; V.text = o.text || ''; V.startedAt = performance.now(); V.duration = buf.duration / rate; // 🎬 cinema lip-sync + subtitles
      window.activeSpeakerId = o.who;
      try { if (window.Mobs && Mobs._duck) Mobs._duck(true); } catch (e) {}
      try { if (window.Mobs && Mobs._speak) Mobs._speak(o.who, o.text || ''); } catch (e) {}
      var t = ctx.currentTime + 0.04;
      // 6 ms fade-in (MP3 decoders can start mid-waveform)
      var lg = c.graph.level.gain; lg.setValueAtTime(0, t); lg.linearRampToValueAtTime(c.graph.norm, t + 0.006);
      c.graph.srcs.forEach(function (s) { if (s.buffer) s.start(t); });
      if (c.graph.P.stutter) { try { stutter(c.graph, t, buf.duration / rate); } catch (e) {} }
      bridge('voiceStart', o.id);
    }).catch(function (e) { try { if (window.MobBridge) MobBridge.log('voice decode: ' + e); } catch (x) {} finish(c, 'voiceErr'); });
  };

  V.stop = function () { if (cur) finish(cur, 'voiceEnd'); };
  V.unlock = function () { ac(); };
})();
