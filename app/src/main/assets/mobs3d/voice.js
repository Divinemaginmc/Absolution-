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
 */
(function () {
  'use strict';
  var ctx = null, bus = null, limiter = null, analyser = null, bins = null;
  var cur = null, irCache = {}, seq = 0;
  var V = window.MaginNeuralVoice = { speaking: false, who: null, text: '', startedAt: 0, locate: null };
  window.activeSpeakerId = null;

  function bridge(kind, id) { try { if (window.MobBridge) MobBridge.cue(kind, id || ''); } catch (e) {} }
  function clamp(v, a, b) { return v < a ? a : v > b ? b : v; }

  function ac() {
    if (ctx) { if (ctx.state === 'suspended') { try { ctx.resume(); } catch (e) {} } return ctx; }
    var C = window.AudioContext || window.webkitAudioContext; if (!C) return null;
    ctx = new C();
    bus = ctx.createGain(); bus.gain.value = 1;
    limiter = ctx.createDynamicsCompressor();
    limiter.threshold.value = -3; limiter.knee.value = 0; limiter.ratio.value = 20; limiter.attack.value = 0.002; limiter.release.value = 0.08;
    analyser = ctx.createAnalyser(); analyser.fftSize = 256; analyser.smoothingTimeConstant = 0.65;
    bins = new Uint8Array(analyser.frequencyBinCount);
    bus.connect(limiter); limiter.connect(analyser); analyser.connect(ctx.destination);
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
    bone: { presence: 4.5, air: 2 },
    cavern: { verb: 0.26, verbSec: 2.8, sub: 0.42 },
    abyss: { verb: 0.38, verbSec: 3.6, sub: 0.6, rumble: true },
    glitch: { presence: 5, presenceF: 4000, slap: 0.34 },
    shimmer: { chorus: 0.38, shimmer: 0.22, verb: 0.14, verbSec: 2.2 },
    dragon: { chorus: 0.3, shimmer: 0.16, verb: 0.3, verbSec: 3.2, sub: 0.28 },
    // 🎭 Groq Orpheus filters — acted voices need no octave layers (those made MAGIN robotic).
    cave: { bass: 8, bassF: 130, verb: 0.3, verbSec: 3.0, verbTone: 'dark', presence: 1.5, air: -2 },
    hollow: { hollow: 7, verb: 0.36, verbSec: 3.6, verbTone: 'hollow', preDelay: 0.045, air: 2 },
    metal: { comb: 0.42, combMs: 4.2, drive: 2.2, presence: 5, presenceF: 4200, slap: 0.18, stutter: true },
    drama: { comp: { t: -30, k: 6, r: 6, a: 0.002, rel: 0.12 }, presence: 4, bass: 2.5, bassF: 160, verb: 0.08, verbSec: 1.1 },
    cathedral: { bass: 7, bassF: 120, verb: 0.4, verbSec: 5.2, verbTone: 'neutral', preDelay: 0.06, chorus: 0.12 },
    highpass: { hp: 320, presence: 3.5, air: 2.5 },
    treble: { treble: 6.5, presence: 3.5, air: 3 },
    bouncy: { mid: 5.5, presence: 2.5, slap: 0.1, slapTime: 0.07 },
    echo: { slap: 0.2, slapTime: 0.19, slapFb: 0.18, slapHp: 300, verb: 0.08, verbSec: 1.4 }
  };

  function build(buf, fxName, pan) {
    var P = FX[fxName] || FX.studio, nodes = [], srcs = [];
    var main = ctx.createBufferSource(); main.buffer = buf; srcs.push(main);
    var hp = biquad('highpass', P.hp || 80, 0.7);
    var warm = biquad('peaking', 170, 0.9, 2.5);
    var pres = biquad('peaking', P.presenceF || 3500, 1.1, P.presence != null ? P.presence : 3);
    var air = biquad('highshelf', 9000, null, P.air != null ? P.air : 1);
    var deEss = biquad('peaking', 6800, 3.2, -4.5);
    var comp = ctx.createDynamicsCompressor();
    var C = P.comp || { t: -20, k: 8, r: 3.5, a: 0.004, rel: 0.14 };
    comp.threshold.value = C.t; comp.knee.value = C.k; comp.ratio.value = C.r; comp.attack.value = C.a; comp.release.value = C.rel;
    var eq = [hp, warm, pres, air];
    if (P.bass) eq.push(biquad('lowshelf', P.bassF || 140, null, P.bass));
    if (P.hollow) { eq.push(biquad('peaking', 850, 1.3, -P.hollow)); eq.push(biquad('peaking', 2600, 2.2, P.hollow * 0.45)); }
    if (P.mid) eq.push(biquad('peaking', 1250, 0.8, P.mid));
    if (P.treble) eq.push(biquad('highshelf', 4800, null, P.treble));
    if (P.drive) {
      var drv = ctx.createWaveShaper(), dc = new Float32Array(512);
      for (var q = 0; q < 512; q++) { var xx = q / 256 - 1; dc[q] = Math.tanh(xx * P.drive) / Math.tanh(P.drive); }
      drv.curve = dc; drv.oversample = '2x'; eq.push(drv);
    }
    eq.push(deEss);
    var level = ctx.createGain();
    var r = rms(buf.getChannelData(0));
    level.gain.value = clamp(0.13 / Math.max(0.005, r), 0.5, 4.5); // ≈ loudness normalisation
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
      var cf = ctx.createGain(); cf.gain.value = 0.62; var cg = ctx.createGain(); cg.gain.value = P.comb;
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
      var cv2 = ctx.createConvolver(); cv2.buffer = impulse(P.verbSec || 2.6, 3.2, tone === 'hollow' ? 'bright' : tone);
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
    if (P.shimmer) {
      var up = ctx.createBufferSource(); up.buffer = layer(buf, pitchShift(dry, 2)); srcs.push(up);
      var uh = biquad('highpass', 1400, 0.7), uv = ctx.createConvolver(); uv.buffer = impulse(3.4, 2.4, 'bright');
      var ug = ctx.createGain(); ug.gain.value = P.shimmer; up.connect(uh); uh.connect(uv); uv.connect(ug); ug.connect(out); nodes.push(uh, uv, ug);
    }
    return { main: main, srcs: srcs, nodes: nodes, out: out, level: level, P: P };
  }

  /** Entity 303 glitch: a few tiny digital dropouts scheduled across the line. */
  function stutter(g, t0, dur) {
    var gain = g.level.gain, base = gain.value, n = Math.max(1, Math.floor(dur * 0.7));
    for (var i = 0; i < n; i++) {
      var at = t0 + 0.25 + Math.random() * Math.max(0.1, dur - 0.5), len = 0.025 + Math.random() * 0.03;
      gain.setValueAtTime(base, at); gain.setValueAtTime(base * 0.06, at + 0.004); gain.setValueAtTime(base, at + len);
    }
  }

  function teardown(c) {
    if (!c) return;
    c.srcs.forEach(function (s) { try { s.onended = null; s.stop(); } catch (e) {} try { s.disconnect(); } catch (e) {} });
    c.nodes.forEach(function (n) { try { n.disconnect(); } catch (e) {} });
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
      var rate = clamp(+o.rate || 1, 0.5, 2);
      if (rate !== 1) c.graph.srcs.forEach(function (s) { if (s.buffer && s.playbackRate) s.playbackRate.value = rate; });
      c.graph.main.onended = function () { setTimeout(function () { finish(c, 'voiceEnd'); }, 260); };
      V.speaking = true; V.who = o.who; V.text = o.text || ''; V.startedAt = performance.now();
      window.activeSpeakerId = o.who;
      try { if (window.Mobs && Mobs._duck) Mobs._duck(true); } catch (e) {}
      try { if (window.Mobs && Mobs._speak) Mobs._speak(o.who, o.text || ''); } catch (e) {}
      var t = ctx.currentTime + 0.03;
      c.graph.srcs.forEach(function (s) { if (s.buffer) s.start(t); });
      if (c.graph.P.stutter) { try { stutter(c.graph, t, buf.duration / rate); } catch (e) {} }
      bridge('voiceStart', o.id);
    }).catch(function (e) { try { if (window.MobBridge) MobBridge.log('voice decode: ' + e); } catch (x) {} finish(c, 'voiceErr'); });
  };

  V.stop = function () { if (cur) finish(cur, 'voiceEnd'); };
  V.unlock = function () { ac(); };
})();
