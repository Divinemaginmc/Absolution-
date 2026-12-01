/*
 * Absolution — MOBS-3D stage.
 * A transparent, touch-through three.js layer that sits on top of the chat. Box-built,
 * procedurally textured blocky mobs (no game files are copied) act out MAGIN-X's reactions with
 * anticipation, spring overshoot, particles, environmental lighting, camera shake and a layered
 * Web Audio synth. Kotlin drives it through window.Mobs.play(json) and listens on window.MobBridge.
 */
(function () {
  'use strict';
  var ArrowGlow = { m: null, hex: '#8ff7ff' };

  // ------------------------------------------------------------------ bridge + utils
  var Bridge = window.MobBridge || { cue: function () {}, idle: function () {}, ready: function () {}, log: function () {} };
  function cue(kind, id) { try { Bridge.cue(String(kind), String(id || '')); } catch (e) {} }
  function log(m) { try { Bridge.log(String(m)); } catch (e) {} }

  var PI = Math.PI, TAU = PI * 2;
  function clamp(v, a, b) { return v < a ? a : (v > b ? b : v); }
  function lerp(a, b, t) { return a + (b - a) * t; }
  function now() { return performance.now(); }
  function rand(a, b) { return a + Math.random() * (b - a); }
  function pick(arr) { return arr[(Math.random() * arr.length) | 0]; }

  /** Exact CSS cubic-bezier solver — used for the cubic-bezier(0.34,1.56,0.64,1) spring overshoot. */
  function bezier(x1, y1, x2, y2) {
    function a(p1, p2) { return 1 - 3 * p2 + 3 * p1; }
    function b(p1, p2) { return 3 * p2 - 6 * p1; }
    function c(p1) { return 3 * p1; }
    function calc(t, p1, p2) { return ((a(p1, p2) * t + b(p1, p2)) * t + c(p1)) * t; }
    function slope(t, p1, p2) { return 3 * a(p1, p2) * t * t + 2 * b(p1, p2) * t + c(p1); }
    return function (x) {
      if (x <= 0) return 0; if (x >= 1) return 1;
      var t = x;
      for (var i = 0; i < 8; i++) {
        var s = slope(t, x1, x2); if (Math.abs(s) < 1e-6) break;
        t -= (calc(t, x1, x2) - x) / s;
      }
      t = clamp(t, 0, 1);
      return calc(t, y1, y2);
    };
  }
  var E = {
    spring: bezier(0.34, 1.56, 0.64, 1),
    outCubic: function (t) { return 1 - Math.pow(1 - t, 3); },
    inCubic: function (t) { return t * t * t; },
    inOut: function (t) { return t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2; },
    outBack: function (t) { var c1 = 1.9, c3 = c1 + 1; return 1 + c3 * Math.pow(t - 1, 3) + c1 * Math.pow(t - 1, 2); },
    inBack: function (t) { var c1 = 1.7, c3 = c1 + 1; return c3 * t * t * t - c1 * t * t; },
    outElastic: function (t) { if (t === 0 || t === 1) return t; return Math.pow(2, -10 * t) * Math.sin((t * 10 - 0.75) * (TAU / 3)) + 1; },
    sine: function (t) { return -(Math.cos(PI * t) - 1) / 2; },
    bump: function (t) { return Math.sin(clamp(t, 0, 1) * PI); }
  };
  function rng(seed) {
    var s = (seed >>> 0) || 1;
    return function () { s ^= s << 13; s >>>= 0; s ^= s >>> 17; s ^= s << 5; s >>>= 0; return (s % 100000) / 100000; };
  }

  var W = window.innerWidth || 360, H = window.innerHeight || 720;
  var LOW_END = (navigator.hardwareConcurrency || 4) < 6;

  // ------------------------------------------------------------------ audio (layered Web Audio synth)
  var Audio = (function () {
    var ctx = null, master = null, noiseBuf = null, on = true, shaper = null;
    function ac() {
      if (!ctx) {
        var C = window.AudioContext || window.webkitAudioContext; if (!C) return null;
        ctx = new C();
        var comp = ctx.createDynamicsCompressor();
        comp.threshold.value = -14; comp.knee.value = 18; comp.ratio.value = 5; comp.attack.value = 0.003; comp.release.value = 0.18;
        master = ctx.createGain(); master.gain.value = 0.85;
        master.connect(comp); comp.connect(ctx.destination);
        noiseBuf = ctx.createBuffer(1, ctx.sampleRate * 2, ctx.sampleRate);
        var d = noiseBuf.getChannelData(0); for (var i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1;
        shaper = ctx.createWaveShaper();
        var curve = new Float32Array(1024); for (var k = 0; k < 1024; k++) { var x = k / 512 - 1; curve[k] = Math.tanh(x * 3.2); }
        shaper.curve = curve; shaper.connect(master);
      }
      if (ctx.state === 'suspended') { try { ctx.resume(); } catch (e) {} }
      return ctx;
    }
    function T(dt) { return ctx.currentTime + (dt || 0); }
    function env(g, t, a, peak, dur, curve) {
      g.gain.setValueAtTime(0.0001, t);
      g.gain.linearRampToValueAtTime(peak, t + a);
      g.gain.exponentialRampToValueAtTime(0.0001, t + Math.max(a + 0.01, dur));
    }
    function tone(o) {
      if (!on || !ac()) return;
      var t = T(o.at), osc = ctx.createOscillator(), g = ctx.createGain();
      osc.type = o.type || 'sine';
      osc.frequency.setValueAtTime(o.f0, t);
      if (o.f1) osc.frequency.exponentialRampToValueAtTime(Math.max(1, o.f1), t + (o.glide || o.dur));
      if (o.detune) osc.detune.value = o.detune;
      var node = osc;
      if (o.lp || o.hp || o.bp) {
        var f = ctx.createBiquadFilter(); f.type = o.lp ? 'lowpass' : (o.hp ? 'highpass' : 'bandpass');
        f.frequency.setValueAtTime(o.lp || o.hp || o.bp, t); f.Q.value = o.q || 0.8;
        if (o.lp1) f.frequency.exponentialRampToValueAtTime(o.lp1, t + o.dur);
        node.connect(f); node = f;
      }
      if (o.vib) {
        var l = ctx.createOscillator(), lg = ctx.createGain(); l.frequency.value = o.vib; lg.gain.value = o.vibDepth || 6;
        l.connect(lg); lg.connect(osc.frequency); l.start(t); l.stop(t + o.dur + 0.05);
      }
      node.connect(g); g.connect(o.dirty ? shaper : master);
      env(g, t, o.a || 0.005, o.gain || 0.3, o.dur);
      osc.start(t); osc.stop(t + o.dur + 0.05);
    }
    function noise(o) {
      if (!on || !ac()) return;
      var t = T(o.at), src = ctx.createBufferSource(), g = ctx.createGain(), f = ctx.createBiquadFilter();
      src.buffer = noiseBuf; src.loop = true;
      f.type = o.type || 'bandpass'; f.Q.value = o.q || 1;
      f.frequency.setValueAtTime(o.f0 || 1200, t);
      if (o.f1) f.frequency.exponentialRampToValueAtTime(o.f1, t + o.dur);
      src.connect(f); f.connect(g); g.connect(o.dirty ? shaper : master);
      env(g, t, o.a || 0.004, o.gain || 0.2, o.dur);
      src.start(t, Math.random()); src.stop(t + o.dur + 0.05);
    }
    var S = {
      setOn: function (v) { on = !!v; },
      unlock: function () { ac(); },
      sub808: function (at, f0, f1, dur) {
        tone({ at: at, type: 'sine', f0: f0 || 120, f1: f1 || 45, glide: (dur || 0.6) * 0.7, dur: dur || 0.75, gain: 0.95, a: 0.003 });
        tone({ at: at, type: 'triangle', f0: (f0 || 120) * 2, f1: (f1 || 45) * 2, dur: 0.12, gain: 0.35, a: 0.001 });
        noise({ at: at, type: 'lowpass', f0: 900, dur: 0.05, gain: 0.35 });
      },
      shing: function (at) {
        noise({ at: at, type: 'highpass', f0: 5200, f1: 9000, dur: 0.55, gain: 0.32, q: 0.7 });
        tone({ at: at, type: 'sine', f0: 3520, dur: 0.6, gain: 0.07 });
        tone({ at: at + 0.02, type: 'sine', f0: 5274, dur: 0.45, gain: 0.05 });
      },
      chord: function (at, freqs, dur, gain) {
        (freqs || [261.6, 329.6, 392, 493.9, 587.3]).forEach(function (f, i) {
          tone({ at: at + i * 0.012, type: 'sawtooth', f0: f, dur: dur || 1.4, gain: (gain || 0.07), lp: 2400, lp1: 700, detune: (i % 2 ? 7 : -7), a: 0.02 });
          tone({ at: at + i * 0.012, type: 'triangle', f0: f * 2, dur: (dur || 1.4) * 0.8, gain: (gain || 0.07) * 0.5, a: 0.01 });
        });
      },
      chime: function (at, f) {
        var b = f || 1568;
        [1, 2.76, 5.4].forEach(function (m, i) { tone({ at: at, type: 'sine', f0: b * m, dur: 1.1 - i * 0.3, gain: 0.12 / (i + 1), a: 0.002 }); });
      },
      charge: function (at, dur) {
        noise({ at: at, type: 'bandpass', f0: 180, f1: 2600, dur: dur, gain: 0.22, q: 3, a: dur * 0.8 });
        tone({ at: at, type: 'sawtooth', f0: 55, f1: 220, dur: dur, gain: 0.12, lp: 600, lp1: 2200, a: dur * 0.7 });
      },
      boom: function (at) {
        tone({ at: at, type: 'sine', f0: 95, f1: 28, dur: 1.6, gain: 1.0, a: 0.002, dirty: true });
        tone({ at: at, type: 'square', f0: 60, f1: 30, dur: 0.6, gain: 0.25, lp: 400, dirty: true });
        noise({ at: at, type: 'lowpass', f0: 2600, f1: 120, dur: 1.2, gain: 0.55, dirty: true });
        tone({ at: at + 0.01, type: 'sine', f0: 1320, f1: 420, dur: 0.45, gain: 0.12 });
      },
      crackle: function (at, dur) {
        for (var i = 0; i < 18; i++) noise({ at: at + Math.random() * dur, type: 'highpass', f0: rand(2500, 6000), dur: rand(0.012, 0.04), gain: rand(0.08, 0.22) });
      },
      creak: function (at, dur) {
        tone({ at: at, type: 'sawtooth', f0: 70, f1: 140, dur: dur, gain: 0.08, bp: 900, q: 6, vib: 18, vibDepth: 9, a: 0.05 });
      },
      twang: function (at) {
        tone({ at: at, type: 'triangle', f0: 330, f1: 150, glide: 0.18, dur: 0.35, gain: 0.32, a: 0.001 });
        noise({ at: at, type: 'bandpass', f0: 2400, f1: 600, dur: 0.12, gain: 0.25, q: 2 });
      },
      whoosh: function (at, dur) { noise({ at: at, type: 'bandpass', f0: 500, f1: 2400, dur: dur || 0.35, gain: 0.22, q: 1.4, a: (dur || 0.35) * 0.4 }); },
      thud: function (at) {
        tone({ at: at, type: 'sine', f0: 140, f1: 55, dur: 0.22, gain: 0.7, a: 0.001 });
        noise({ at: at, type: 'lowpass', f0: 1100, dur: 0.09, gain: 0.45 });
        noise({ at: at + 0.02, type: 'bandpass', f0: 3000, dur: 0.05, gain: 0.15, q: 3 });
      },
      roar: function (at, dur) {
        var d = dur || 1.8;
        tone({ at: at, type: 'sawtooth', f0: 82, f1: 58, dur: d, gain: 0.32, lp: 900, lp1: 300, vib: 7, vibDepth: 9, a: 0.15, dirty: true });
        tone({ at: at, type: 'sawtooth', f0: 123, f1: 87, dur: d * 0.9, gain: 0.18, lp: 1300, lp1: 400, vib: 11, vibDepth: 14, a: 0.2, dirty: true });
        noise({ at: at, type: 'bandpass', f0: 420, f1: 220, dur: d, gain: 0.35, q: 2.2, a: 0.2, dirty: true });
      },
      flap: function (at) { noise({ at: at, type: 'lowpass', f0: 420, f1: 160, dur: 0.28, gain: 0.32, a: 0.06 }); },
      hrmm: function (at) {
        [0, 0.36, 0.78].forEach(function (o, i) {
          var base = [150, 132, 165][i];
          tone({ at: at + o, type: 'sawtooth', f0: base, f1: base * (i === 2 ? 1.25 : 0.88), dur: 0.32, gain: 0.16, bp: 650, q: 4, vib: 6, vibDepth: 5, a: 0.03 });
          tone({ at: at + o, type: 'sawtooth', f0: base, f1: base * 0.9, dur: 0.32, gain: 0.09, bp: 1250, q: 5, a: 0.03 });
        });
      },
      clank: function (at) {
        tone({ at: at, type: 'square', f0: 180, f1: 90, dur: 0.18, gain: 0.18, lp: 1500 });
        [1, 2.4, 3.9].forEach(function (m, i) { tone({ at: at, type: 'sine', f0: 420 * m, dur: 0.35 - i * 0.08, gain: 0.09 / (i + 1) }); });
      },
      sparkle: function (at) {
        [1046.5, 1318.5, 1568, 2093, 2637].forEach(function (f, i) { tone({ at: at + i * 0.06, type: 'sine', f0: f, dur: 0.5, gain: 0.08, a: 0.003 }); });
      },
      giggle: function (at) {
        for (var i = 0; i < 7; i++) tone({ at: at + i * 0.075, type: 'triangle', f0: 1200 + (i % 3) * 260 + Math.random() * 60, dur: 0.12, gain: 0.08, a: 0.005, vib: 22, vibDepth: 30 });
      },
      xp: function (at) {
        for (var i = 0; i < 4; i++) tone({ at: at + i * 0.07 + Math.random() * 0.03, type: 'sine', f0: rand(1500, 2300), dur: 0.12, gain: 0.07, a: 0.002 });
      },
      heartbeat: function (at) {
        tone({ at: at, type: 'sine', f0: 62, f1: 40, dur: 0.22, gain: 0.85, a: 0.004 });
        tone({ at: at + 0.24, type: 'sine', f0: 55, f1: 38, dur: 0.24, gain: 0.6, a: 0.004 });
      },
      chest: function (at) {
        tone({ at: at, type: 'sawtooth', f0: 90, f1: 160, dur: 0.4, gain: 0.08, bp: 700, q: 5 });
        S.chime(at + 0.25, 1318.5); S.chime(at + 0.33, 1975.5);
      },
      victory: function (at) {
        S.chord(at, [261.6, 329.6, 392, 523.3], 0.5, 0.06);
        S.chord(at + 0.32, [349.2, 440, 523.3, 698.5], 1.4, 0.07);
        S.sub808(at + 0.32, 110, 45, 0.7);
      }
    };
    return S;
  })();

  // ------------------------------------------------------------------ 2D layers (particles, rings, vignettes)
  var stage = document.getElementById('stage');
  var bk = document.getElementById('bk'), fr = document.getElementById('fr');
  var bx = bk.getContext('2d'), fx = fr.getContext('2d');
  var DPR = Math.min(window.devicePixelRatio || 1, 2);
  var parts = [];   // front particles
  var fxs = [];     // back effects (rings, vignettes, flames…)

  function resize2d() {
    [bk, fr].forEach(function (c) { c.width = Math.round(W * DPR); c.height = Math.round(H * DPR); });
    bx.setTransform(DPR, 0, 0, DPR, 0, 0); fx.setTransform(DPR, 0, 0, DPR, 0, 0);
    bx.imageSmoothingEnabled = false; fx.imageSmoothingEnabled = false;
  }

  function addPart(p) { p.born = now(); parts.push(p); kick(); return p; }
  function addFx(f) { f.born = now() + (f.delay || 0); fxs.push(f); kick(); return f; }

  function burstStars(x, y, n, colors, speed) {
    for (var i = 0; i < n; i++) {
      var a = (i / n) * TAU + rand(-0.2, 0.2), v = rand(0.6, 1) * (speed || 260);
      addPart({ k: 'star', x: x, y: y, vx: Math.cos(a) * v, vy: Math.sin(a) * v - 60, g: 260, life: rand(700, 1100), s: rand(5, 9), c: pick(colors), rot: rand(0, TAU), vr: rand(-6, 6) });
    }
  }
  function burstPixels(x, y, n, colors, speed, up) {
    for (var i = 0; i < n; i++) {
      var a = rand(0, TAU), v = rand(0.3, 1) * (speed || 180);
      addPart({ k: 'px', x: x, y: y, vx: Math.cos(a) * v, vy: Math.sin(a) * v - (up || 0), g: 420, life: rand(450, 900), s: rand(3, 6), c: pick(colors) });
    }
  }

  function drawStar(g, x, y, r, rot) {
    g.save(); g.translate(x, y); g.rotate(rot); g.beginPath();
    for (var i = 0; i < 8; i++) { var rr = i % 2 ? r * 0.42 : r; var a = i * PI / 4; g.lineTo(Math.cos(a) * rr, Math.sin(a) * rr); }
    g.closePath(); g.fill(); g.restore();
  }

  function stepParts(t, dt) {
    fx.clearRect(0, 0, W, H);
    for (var i = parts.length - 1; i >= 0; i--) {
      var p = parts[i], age = t - p.born, q = age / p.life;
      if (q >= 1) { parts.splice(i, 1); continue; }
      if (q < 0) continue;
      p.vx *= (p.drag || 0.985); p.vy = p.vy * (p.drag || 0.985) + (p.g || 0) * dt;
      p.x += p.vx * dt; p.y += p.vy * dt; if (p.vr) p.rot += p.vr * dt;
      var a = q < 0.15 ? q / 0.15 : 1 - Math.pow((q - 0.15) / 0.85, 2);
      fx.globalAlpha = clamp(a, 0, 1);
      switch (p.k) {
        case 'star':
          fx.shadowColor = p.c; fx.shadowBlur = 12; fx.fillStyle = p.c; drawStar(fx, p.x, p.y, p.s * (1 - q * 0.4), p.rot); fx.shadowBlur = 0; break;
        case 'px':
          fx.fillStyle = p.c; fx.fillRect(Math.round(p.x), Math.round(p.y), p.s, p.s); break;
        case 'spark':
          fx.fillStyle = p.c; fx.shadowColor = p.c; fx.shadowBlur = 8; fx.fillRect(p.x, p.y, p.s, p.s); fx.shadowBlur = 0; break;
        case 'glyph':
          fx.font = 'bold ' + Math.round(p.s * (0.8 + E.bump(Math.min(1, q * 3)) * 0.3)) + 'px monospace';
          fx.textAlign = 'center'; fx.fillStyle = p.c; fx.strokeStyle = 'rgba(0,0,0,0.7)'; fx.lineWidth = 3;
          fx.strokeText(p.ch, p.x, p.y); fx.fillText(p.ch, p.x, p.y); break;
        case 'orb':
          var r = p.s * (0.8 + Math.sin(age / 60) * 0.15);
          var gr = fx.createRadialGradient(p.x, p.y, 0, p.x, p.y, r * 2.2);
          gr.addColorStop(0, '#fbffb0'); gr.addColorStop(0.35, '#b6ff3b'); gr.addColorStop(1, 'rgba(80,255,60,0)');
          fx.fillStyle = gr; fx.fillRect(p.x - r * 2.2, p.y - r * 2.2, r * 4.4, r * 4.4); break;
        case 'trail':
          fx.fillStyle = p.c; fx.shadowColor = p.c; fx.shadowBlur = 14;
          fx.beginPath(); fx.arc(p.x, p.y, p.s * (1 - q), 0, TAU); fx.fill(); fx.shadowBlur = 0; break;
        case 'aura':
          var sc = E.spring(Math.min(1, age / 420));
          fx.save(); fx.translate(p.x, p.y - q * 46); fx.scale(sc, sc);
          fx.font = '900 26px monospace'; fx.textAlign = 'center';
          fx.lineWidth = 6; fx.strokeStyle = 'rgba(20,4,13,0.85)'; fx.strokeText(p.ch, 0, 0);
          fx.shadowColor = p.c; fx.shadowBlur = 18; fx.fillStyle = p.c; fx.fillText(p.ch, 0, 0);
          fx.shadowBlur = 0; fx.restore(); break;
      }
    }
    fx.globalAlpha = 1;
  }

  function roundRectPath(g, x, y, w, h, r) {
    g.beginPath(); g.moveTo(x + r, y); g.lineTo(x + w - r, y); g.quadraticCurveTo(x + w, y, x + w, y + r);
    g.lineTo(x + w, y + h - r); g.quadraticCurveTo(x + w, y + h, x + w - r, y + h); g.lineTo(x + r, y + h);
    g.quadraticCurveTo(x, y + h, x, y + h - r); g.lineTo(x, y + r); g.quadraticCurveTo(x, y, x + r, y); g.closePath();
  }

  function stepFx(t) {
    bx.clearRect(0, 0, W, H);
    for (var i = fxs.length - 1; i >= 0; i--) {
      var f = fxs[i], age = t - f.born;
      if (age < 0) continue;
      var q = age / f.life;
      if (q >= 1) { fxs.splice(i, 1); continue; }
      bx.save();
      switch (f.k) {
        case 'ring': {
          var r = E.outCubic(q) * f.maxR, a = (1 - q);
          bx.strokeStyle = f.c; bx.globalAlpha = a; bx.lineWidth = f.w * (1 - q * 0.6);
          bx.shadowColor = f.c; bx.shadowBlur = 26;
          bx.beginPath(); bx.arc(f.x, f.y, r, 0, TAU); bx.stroke();
          bx.globalAlpha = a * 0.18; bx.lineWidth = f.w * 3; bx.beginPath(); bx.arc(f.x, f.y, r * 0.97, 0, TAU); bx.stroke();
          break;
        }
        case 'vignette': {
          var inA = Math.min(1, q * 6), outA = q > 0.75 ? 1 - (q - 0.75) / 0.25 : 1, s = inA * outA * (f.a || 0.55);
          var g1 = bx.createRadialGradient(W / 2, H / 2, Math.min(W, H) * 0.35, W / 2, H / 2, Math.max(W, H) * 0.75);
          g1.addColorStop(0, 'rgba(0,0,0,0)'); g1.addColorStop(0.7, f.c1); g1.addColorStop(1, f.c2);
          bx.globalAlpha = s; bx.fillStyle = g1; bx.fillRect(0, 0, W, H);
          if (f.sparkles && Math.random() < 0.35) addPart({ k: 'spark', x: rand(0, W), y: H - rand(0, H * 0.25), vx: rand(-8, 8), vy: rand(-90, -40), g: 0, life: rand(1200, 2000), s: rand(2, 4), c: pick(f.sparkles), drag: 1 });
          break;
        }
        case 'flash': {
          bx.globalAlpha = (1 - q) * (f.a || 0.4); bx.fillStyle = f.c; bx.fillRect(0, 0, W, H); break;
        }
        case 'rectGlow': {
          var r0 = f.r, pad = 6 + E.bump(q) * 8;
          bx.globalAlpha = E.bump(q); bx.strokeStyle = f.c; bx.lineWidth = 3; bx.shadowColor = f.c2 || f.c; bx.shadowBlur = 24;
          roundRectPath(bx, r0.l - pad, r0.t - pad, (r0.r - r0.l) + pad * 2, (r0.b - r0.t) + pad * 2, 18); bx.stroke();
          break;
        }
        case 'spot': {
          var inS = Math.min(1, q * 5), outS = q > 0.82 ? 1 - (q - 0.82) / 0.18 : 1, al = inS * outS * 0.62;
          var rr = f.r, cx = (rr.l + rr.r) / 2, cy = (rr.t + rr.b) / 2, rad = Math.max(rr.r - rr.l, rr.b - rr.t) * 0.75 + 30;
          bx.globalAlpha = al; bx.fillStyle = '#05010a'; bx.fillRect(0, 0, W, H);
          bx.globalCompositeOperation = 'destination-out';
          var sg = bx.createRadialGradient(cx, cy, rad * 0.55, cx, cy, rad * 1.15);
          sg.addColorStop(0, 'rgba(0,0,0,1)'); sg.addColorStop(1, 'rgba(0,0,0,0)');
          bx.globalAlpha = 1; bx.fillStyle = sg; bx.beginPath(); bx.ellipse(cx, cy, rad * 1.35, rad * 1.15, 0, 0, TAU); bx.fill();
          bx.globalCompositeOperation = 'source-over';
          // light cone from above
          var cg = bx.createLinearGradient(cx, 0, cx, cy);
          cg.addColorStop(0, 'rgba(255,240,190,0.0)'); cg.addColorStop(1, 'rgba(255,240,190,0.16)');
          bx.globalAlpha = inS * outS; bx.fillStyle = cg; bx.beginPath();
          bx.moveTo(cx - 22, 0); bx.lineTo(cx + 22, 0); bx.lineTo(cx + rad * 1.1, cy); bx.lineTo(cx - rad * 1.1, cy); bx.closePath(); bx.fill();
          break;
        }
        case 'flames': {
          var rf = f.r, life = 1 - Math.max(0, (q - 0.7) / 0.3);
          if (Math.random() < 0.9 * life) {
            for (var k = 0; k < 2; k++) addPart({ k: 'px', x: rand(rf.l + 8, rf.r - 8), y: rf.t + rand(-2, 6), vx: rand(-12, 12), vy: rand(-120, -60), g: -40, life: rand(380, 700), s: pick([4, 5, 6]), c: pick(['#ffef7a', '#ffb229', '#ff6a1a', '#ff2e2e', '#ffd84d']), drag: 0.97 });
          }
          var fg = bx.createLinearGradient(0, rf.t - 26, 0, rf.t + 6);
          fg.addColorStop(0, 'rgba(255,90,20,0)'); fg.addColorStop(1, 'rgba(255,120,30,0.35)');
          bx.globalAlpha = life; bx.fillStyle = fg; bx.fillRect(rf.l + 4, rf.t - 26, rf.r - rf.l - 8, 32);
          break;
        }
        case 'beam': {
          var grow = E.outCubic(Math.min(1, q / 0.3)), fade = q > 0.45 ? 1 - (q - 0.45) / 0.55 : 1;
          var thick = lerp(f.w, 2, clamp((q - 0.35) / 0.4, 0, 1)) * (0.85 + Math.sin(age / 30) * 0.15);
          var half = W * grow;
          var bg2 = bx.createLinearGradient(0, f.y - thick, 0, f.y + thick);
          bg2.addColorStop(0, 'rgba(176,77,255,0)'); bg2.addColorStop(0.5, 'rgba(240,200,255,1)'); bg2.addColorStop(1, 'rgba(176,77,255,0)');
          bx.globalAlpha = fade; bx.shadowColor = '#c04dff'; bx.shadowBlur = 30; bx.fillStyle = bg2;
          bx.fillRect(f.x - half, f.y - thick, half * 2, thick * 2);
          bx.fillStyle = '#ffffff'; bx.globalAlpha = fade * 0.9; bx.fillRect(f.x - half, f.y - thick * 0.18, half * 2, Math.max(1, thick * 0.36));
          if (Math.random() < 0.7 * fade) addPart({ k: 'px', x: f.x + rand(-half, half), y: f.y + rand(-thick, thick), vx: rand(-20, 20), vy: rand(-50, -10), g: 0, life: rand(400, 800), s: pick([3, 4]), c: pick(['#e7b6ff', '#b04dff', '#ffffff', '#7a2bd8']) });
          break;
        }
        case 'pulse': {
          var pw = Math.pow(Math.max(0, Math.sin((age / f.period) * PI)), 6);
          var vg = bx.createRadialGradient(W / 2, H, 10, W / 2, H, Math.max(W, H));
          vg.addColorStop(0, 'rgba(0,0,0,0)'); vg.addColorStop(0.6, f.c); vg.addColorStop(1, f.c);
          bx.globalAlpha = (0.15 + pw * 0.45) * (q > 0.85 ? 1 - (q - 0.85) / 0.15 : 1); bx.fillStyle = vg; bx.fillRect(0, 0, W, H);
          break;
        }
      }
      bx.restore();
    }
  }

  // camera shake of the overlay itself (the chat is shaken by Kotlin in sync)
  var shakes = [];
  function shake(amp, dur, freq) { shakes.push({ s: now(), d: dur, a: amp, f: freq || 38 }); kick(); }
  function stepShake(t) {
    var dx = 0, dy = 0;
    for (var i = shakes.length - 1; i >= 0; i--) {
      var s = shakes[i], q = (t - s.s) / s.d;
      if (q >= 1) { shakes.splice(i, 1); continue; }
      var damp = Math.pow(1 - q, 2) * s.a, ph = (t - s.s) / 1000 * s.f;
      dx += Math.sin(ph * 6.1) * damp; dy += Math.cos(ph * 7.3) * damp;
    }
    stage.style.transform = (dx || dy) ? 'translate3d(' + dx.toFixed(2) + 'px,' + dy.toFixed(2) + 'px,0)' : '';
  }

  // ------------------------------------------------------------------ three.js stage
  var renderer = null, scene, camera, hemi, key, rim, ok3d = false;
  try {
    renderer = new THREE.WebGLRenderer({ canvas: document.getElementById('gl'), alpha: true, antialias: !LOW_END, powerPreference: 'high-performance', premultipliedAlpha: true });
    renderer.setPixelRatio(DPR);
    renderer.setClearColor(0x000000, 0);
    if ('useLegacyLights' in renderer) renderer.useLegacyLights = true;
    renderer.shadowMap.enabled = !LOW_END;
    renderer.shadowMap.type = THREE.PCFSoftShadowMap;
    ok3d = true;
  } catch (e) { log('webgl unavailable: ' + e); }

  scene = new THREE.Scene();
  camera = new THREE.PerspectiveCamera(30, W / H, 10, 10000);
  hemi = new THREE.HemisphereLight(0xdfe8ff, 0x2a1630, 0.85); scene.add(hemi);
  key = new THREE.DirectionalLight(0xffffff, 0.95);
  key.castShadow = !LOW_END; key.shadow.mapSize.set(1024, 1024); key.shadow.bias = -0.0015; key.shadow.radius = 3;
  scene.add(key); scene.add(key.target);
  rim = new THREE.DirectionalLight(0xff2e9a, 0.0); scene.add(rim); scene.add(rim.target);
  var glow = new THREE.PointLight(0x2ef2ff, 0, 600, 2); scene.add(glow);

  function resize() {
    W = window.innerWidth || W; H = window.innerHeight || H;
    camera.aspect = W / H;
    var d = (H / 2) / Math.tan(THREE.MathUtils.degToRad(camera.fov / 2));
    camera.position.set(0, 0, d); camera.near = d * 0.25; camera.far = d * 4; camera.lookAt(0, 0, 0);
    camera.updateProjectionMatrix();
    key.position.set(-W * 0.35, H * 0.9, d * 0.6); key.target.position.set(0, 0, 0);
    var sc = key.shadow.camera; sc.left = -W / 2 - 100; sc.right = W / 2 + 100; sc.top = H / 2 + 100; sc.bottom = -H / 2 - 100; sc.near = 10; sc.far = d * 3; sc.updateProjectionMatrix();
    rim.position.set(W * 0.4, H * 0.2, -d * 0.6);
    if (renderer) renderer.setSize(W, H, false);
    resize2d();
  }
  function world(x, y, z) { return new THREE.Vector3(x - W / 2, H / 2 - y, z || 0); }
  var _v = new THREE.Vector3();
  function screenOf(obj) {
    obj.getWorldPosition(_v);
    _v.project(camera);
    return { x: (_v.x + 1) / 2 * W, y: (1 - _v.y) / 2 * H };
  }

  // ------------------------------------------------------------------ pixel textures + box builder
  function hex(c) { return c; }
  function noiseFill(g, w, h, pal, r) { for (var y = 0; y < h; y++) for (var x = 0; x < w; x++) { g.fillStyle = pal[(r() * pal.length) | 0]; g.fillRect(x, y, 1, 1); } }
  function px(g, x, y, c, w, h) { g.fillStyle = c; g.fillRect(x, y, w || 1, h || 1); }

  function makeTex(w, h, fn, seed) {
    // sub-pixel faces (bow string, fletching) still need a ≥1×1 texture or WebGL rejects the upload
    w = Math.max(1, Math.round(w)); h = Math.max(1, Math.round(h));
    var c = document.createElement('canvas'); c.width = w; c.height = h;
    var g = c.getContext('2d');
    var e = null, ec = null, used = false;
    var emi = {
      px: function (x, y, col, ww, hh) {
        if (!e) { ec = document.createElement('canvas'); ec.width = w; ec.height = h; e = ec.getContext('2d'); e.fillStyle = '#000'; e.fillRect(0, 0, w, h); }
        used = true; e.fillStyle = col; e.fillRect(x, y, ww || 1, hh || 1);
      }
    };
    fn(g, w, h, rng(seed || (w * 131 + h * 7)), emi);
    function tx(cv) {
      var t = new THREE.CanvasTexture(cv);
      t.magFilter = THREE.NearestFilter; t.minFilter = THREE.NearestFilter; t.generateMipmaps = false;
      if ('colorSpace' in t) t.colorSpace = THREE.SRGBColorSpace;
      return t;
    }
    return { map: tx(c), emi: used ? tx(ec) : null };
  }
  var matCache = {};
  function faceMat(w, h, fn, opt, key) {
    var ck = key ? key + ':' + w + 'x' + h : null;
    if (ck && matCache[ck]) return matCache[ck];
    var tx = makeTex(w, h, fn, opt.seed);
    var m = new THREE.MeshLambertMaterial({
      map: tx.map, transparent: !!opt.transparent, alphaTest: opt.alpha ? 0.5 : 0, side: opt.double ? THREE.DoubleSide : THREE.FrontSide,
      emissive: tx.emi ? 0xffffff : 0x000000, emissiveMap: tx.emi || null, emissiveIntensity: tx.emi ? (opt.glow || 1.2) : 0
    });
    if (opt.opacity != null) { m.transparent = true; m.opacity = opt.opacity; }
    if (ck) { m.userData.cached = true; matCache[ck] = m; }
    return m;
  }
  /** Box in "MC pixels". spec: {front, back, side, left, right, top, bottom, all}: draw(g, w, h, r, emi). */
  function box(w, h, d, spec, opt) {
    opt = opt || {};
    var geo = new THREE.BoxGeometry(w, h, d);
    var dims = [[d, h], [d, h], [w, d], [w, d], [w, h], [w, h]];
    var names = [['right', 'side'], ['left', 'side'], ['top'], ['bottom'], ['front'], ['back']];
    var mats = [];
    for (var i = 0; i < 6; i++) {
      var fn = null, nm = '';
      for (var j = 0; j < names[i].length && !fn; j++) { if (spec[names[i][j]]) { fn = spec[names[i][j]]; nm = names[i][j]; } }
      if (!fn) { fn = spec.all; nm = 'all'; }
      mats.push(faceMat(dims[i][0], dims[i][1], fn, opt, opt.key ? opt.key + ':' + nm : null));
    }
    var m = new THREE.Mesh(geo, mats);
    m.castShadow = true; m.receiveShadow = false;
    return m;
  }
  /** A pivot group at (x,y,z) with [mesh] hung so its top sits at the pivot (limbs). */
  function joint(x, y, z, mesh, oy, oz) {
    var j = new THREE.Group(); j.position.set(x, y, z);
    if (mesh) { mesh.position.set(0, oy == null ? 0 : oy, oz || 0); j.add(mesh); }
    return j;
  }
  function solid(pal) { return function (g, w, h, r) { noiseFill(g, w, h, pal, r); }; }
  function plane(w, h, fn, opt) {
    opt = opt || {};
    var m = new THREE.Mesh(new THREE.PlaneGeometry(w, h), faceMat(w, h, fn, { alpha: true, double: true, glow: opt.glow, seed: opt.seed }, opt.key));
    m.castShadow = true; return m;
  }
  function shadowCatcher(size) {
    var m = new THREE.Mesh(new THREE.PlaneGeometry(size, size * 0.6), new THREE.ShadowMaterial({ opacity: 0.32 }));
    m.rotation.x = -PI / 2; m.receiveShadow = true; m.position.y = 0.05; return m;
  }
  function blobShadow(w) {
    var c = document.createElement('canvas'); c.width = c.height = 64; var g = c.getContext('2d');
    var gr = g.createRadialGradient(32, 32, 2, 32, 32, 32); gr.addColorStop(0, 'rgba(0,0,0,0.55)'); gr.addColorStop(1, 'rgba(0,0,0,0)');
    g.fillStyle = gr; g.fillRect(0, 0, 64, 64);
    var m = new THREE.Mesh(new THREE.PlaneGeometry(w, w * 0.5), new THREE.MeshBasicMaterial({ map: new THREE.CanvasTexture(c), transparent: true, depthWrite: false }));
    m.rotation.x = -PI / 2; m.position.y = 0.2; return m;
  }

  // palettes
  var BONE = ['#d9d9d9', '#cfcfcf', '#c4c4c4', '#e6e6e6', '#bdbdbd'];
  var BONE_D = ['#6b6b6b', '#5a5a5a', '#7a7a7a'];
  var TEAL = ['#0b3a41', '#0a3036', '#0d434b', '#08282d', '#0f4952'];
  var TEAL_D = ['#04171a', '#062024', '#031114'];
  var PALE = ['#b9cbbd', '#a9bdae', '#c6d6c9', '#9fb3a4'];
  var SOUL = ['#29e9f4', '#5ff6ff', '#13c6d6', '#b6fdff'];
  var OBS = ['#17121f', '#1c1527', '#130f1a', '#211a2d', '#191322'];
  var DRAKE = ['#161616', '#1c1c1c', '#121212', '#222222', '#191919'];
  var DRAKE_L = ['#4a4a4a', '#575757', '#3d3d3d'];
  var SKIN = ['#b98d71', '#ae8266', '#c3997d', '#a87b60'];
  var ROBE = ['#6e4b30', '#5f4029', '#7b5537', '#664530'];
  var IRON = ['#dcd5ca', '#cfc7ba', '#c4bbac', '#e6e0d6', '#d4ccbf'];
  var VINE = ['#3f7e2b', '#4f9a36', '#2f6a20', '#5aa83f'];
  var OAK = ['#b8945f', '#ad8a55', '#c4a06a', '#a58250'];
  var ALLAY = ['#63d3ff', '#4cc3f5', '#86e0ff', '#58cbf7'];

  // ------------------------------------------------------------------ mobs
  function mobRoot(S, tilt) {
    var root = new THREE.Group(), body = new THREE.Group();
    root.add(body); root.scale.setScalar(S); body.rotation.x = tilt == null ? 0.16 : tilt;
    root.visible = false; scene.add(root);
    return { root: root, body: body, S: S, parts: {} };
  }

  function buildSkeleton() {
    var m = mobRoot(3.1), b = m.body, P = m.parts;
    var head = box(8, 8, 8, {
      front: function (g, w, h, r) {
        noiseFill(g, w, h, BONE, r);
        px(g, 0, 0, '#efefef', 8, 1);
        px(g, 1, 3, '#151515', 2, 2); px(g, 5, 3, '#151515', 2, 2);
        px(g, 3, 5, '#5a5a5a', 2, 1);
        for (var x = 1; x < 7; x++) px(g, x, 6, x % 2 ? '#3a3a3a' : '#d0d0d0');
        px(g, 1, 7, '#9a9a9a', 6, 1);
      },
      top: function (g, w, h, r) { noiseFill(g, w, h, ['#e9e9e9', '#dcdcdc', '#f2f2f2'], r); },
      all: solid(BONE)
    });
    P.head = joint(0, 24, 0, head, 4); b.add(P.head);
    var ribs = function (g, w, h) {
      g.clearRect(0, 0, w, h);
      px(g, 0, 0, '#cfcfcf', w, 1);
      for (var y = 2; y <= 7; y += 2) px(g, 0, y, y % 4 ? '#d6d6d6' : '#c2c2c2', w, 1);
      px(g, (w >> 1) - 1, 0, '#bdbdbd', 2, h);
      px(g, 0, h - 3, '#c8c8c8', w, 2);
    };
    var torso = box(8, 12, 4, { front: ribs, back: ribs, side: ribs, top: solid(BONE), bottom: solid(BONE) }, { alpha: true, double: true });
    P.torso = joint(0, 24, 0, torso, -6); b.add(P.torso);
    function limb() {
      return box(2, 12, 2, { all: function (g, w, h, r) { noiseFill(g, w, h, BONE, r); px(g, 0, 5, '#9d9d9d', w, 1); px(g, 0, 11, '#8a8a8a', w, 1); } });
    }
    P.armR = joint(-5, 22.5, 0, limb(), -5); b.add(P.armR);
    P.armL = joint(5, 22.5, 0, limb(), -5); b.add(P.armL);
    P.legR = joint(-2, 12, 0, limb(), -6); b.add(P.legR);
    P.legL = joint(2, 12, 0, limb(), -6); b.add(P.legL);
    // bow: arc of little planks + two string halves meeting at a nock point (string really pulls back)
    var bow = new THREE.Group();
    var wood = ['#7a4f25', '#8a5a2b', '#6a431f', '#9a6a36'];
    var arcPts = [];
    for (var i = 0; i <= 8; i++) {
      var a = lerp(-1.15, 1.15, i / 8), x = Math.cos(a) * 7 - 7, y = Math.sin(a) * 9;
      arcPts.push(new THREE.Vector3(x, y, 0));
      var seg = box(1.6, 2.6, 1.6, { all: solid(wood) }, { key: 'bowseg' }); seg.position.set(x, y, 0); seg.rotation.z = a; bow.add(seg);
    }
    var top = arcPts[8], bot = arcPts[0];
    var smat = new THREE.MeshBasicMaterial({ color: 0xeeeeee });
    var s1 = new THREE.Mesh(new THREE.BoxGeometry(0.35, 1, 0.35), smat), s2 = s1.clone();
    bow.add(s1); bow.add(s2);
    var nock = new THREE.Vector3(top.x, 0, 0);
    P.bow = bow; P.bowTop = top; P.bowBot = bot; P.s1 = s1; P.s2 = s2; P.nock = nock;
    P.setDraw = function (k) {
      nock.set(top.x - k * 7.5, 0, 0);
      [[s1, top], [s2, bot]].forEach(function (pr) {
        var s = pr[0], e = pr[1], dx = e.x - nock.x, dy = e.y - nock.y, len = Math.sqrt(dx * dx + dy * dy);
        s.scale.y = len; s.position.set((e.x + nock.x) / 2, (e.y + nock.y) / 2, 0); s.rotation.z = Math.atan2(dy, dx) - PI / 2;
      });
    };
    P.setDraw(0);
    bow.position.set(0, -11, 0); bow.rotation.set(PI / 2, -PI / 2, 0);
    P.armL.add(bow);
    m.root.add(blobShadow(16));
    m.idle = function (t) {
      P.head.rotation.z = Math.sin(t / 700) * 0.04;
      P.torso.position.y = 24 + Math.sin(t / 380) * 0.15;
    };
    m.reset = function () {
      [P.head, P.armR, P.armL, P.legR, P.legL, P.torso].forEach(function (o) { o.rotation.set(0, 0, 0); });
      b.rotation.set(0.16, 0, 0); b.position.set(0, 0, 0); P.setDraw(0); P.bow.visible = true;
    };
    return m;
  }

  function buildWarden() {
    var m = mobRoot(2.7), b = m.body, P = m.parts;
    var mats = [];
    var head = box(16, 16, 10, {
      front: function (g, w, h, r, e) {
        noiseFill(g, w, h, TEAL, r);
        px(g, 2, 8, '#020809', 12, 8); px(g, 3, 7, '#041518', 10, 1);
        px(g, 4, 10, '#0a2b2f', 2, 3); px(g, 10, 11, '#0a2b2f', 2, 3);
        px(g, 1, 2, PALE[0], 3, 2); px(g, 12, 3, PALE[1], 3, 2);
        e.px(6, 12, '#0b5f66', 4, 2);
      },
      top: function (g, w, h, r) { noiseFill(g, w, h, TEAL, r); px(g, 3, 2, PALE[2], 4, 3); px(g, 10, 5, PALE[0], 3, 3); },
      all: solid(TEAL)
    }, { glow: 1.0 });
    P.head = joint(0, 34, 0, head, 8); b.add(P.head);
    function tendril(flip) {
      var p = plane(16, 16, function (g, w, h, r, e) {
        g.clearRect(0, 0, w, h);
        var pts = [[1, 15], [2, 13], [3, 12], [4, 10], [5, 9], [6, 7], [7, 6], [8, 4], [9, 3], [10, 2], [12, 1], [13, 1]];
        pts.forEach(function (p, i) {
          px(g, p[0], p[1], TEAL_D[0], 3, 3); px(g, p[0] + 1, p[1], '#0c4a52', 1, 2);
          if (i % 2 === 0) { px(g, p[0] + 1, p[1] + 1, SOUL[0]); e.px(p[0] + 1, p[1] + 1, SOUL[1]); }
        });
      }, { glow: 2.0, key: 'tendril' });
      p.position.set(flip * 8, 12, 0); p.rotation.y = flip * 1.2; if (flip < 0) p.scale.x = -1;
      return p;
    }
    P.tL = tendril(1); P.tR = tendril(-1); P.head.add(P.tL); P.head.add(P.tR);
    var chest = box(18, 21, 11, {
      front: function (g, w, h, r, e) {
        noiseFill(g, w, h, TEAL, r);
        for (var y = 3; y < 15; y += 3) { px(g, 2, y, PALE[y % 4], 5, 1); px(g, 11, y, PALE[(y + 1) % 4], 5, 1); }
        px(g, 6, 5, '#062a2e', 6, 8);
        var core = [[7, 6], [8, 6], [9, 7], [10, 7], [8, 8], [9, 8], [10, 9], [7, 9], [8, 10], [9, 11], [7, 11], [10, 11]];
        core.forEach(function (c, i) { px(g, c[0], c[1], SOUL[i % 4]); e.px(c[0], c[1], SOUL[(i + 1) % 4]); });
        px(g, 3, 17, PALE[1], 12, 2);
      },
      back: function (g, w, h, r) { noiseFill(g, w, h, TEAL, r); for (var y = 2; y < 18; y += 4) px(g, 8, y, PALE[0], 2, 2); },
      all: solid(TEAL)
    }, { glow: 1.6 });
    P.chest = joint(0, 13, 0, chest, 10.5); b.add(P.chest);
    P.chestMat = chest.material[4];
    function arm(flip) {
      return box(8, 28, 8, {
        all: function (g, w, h, r) { noiseFill(g, w, h, TEAL, r); px(g, 1, 2, PALE[0], 6, 3); px(g, 2, 18, PALE[2], 4, 2); px(g, 0, h - 3, TEAL_D[0], w, 3); }
      }, { key: 'wardenArm' });
    }
    P.armR = joint(-13, 32, 0, arm(-1), -13); b.add(P.armR);
    P.armL = joint(13, 32, 0, arm(1), -13); b.add(P.armL);
    function leg() { return box(6, 13, 6, { all: function (g, w, h, r) { noiseFill(g, w, h, TEAL, r); px(g, 1, 4, PALE[1], 4, 2); } }, { key: 'wardenLeg' }); }
    P.legR = joint(-5, 13, 0, leg(), -6.5); b.add(P.legR);
    P.legL = joint(5, 13, 0, leg(), -6.5); b.add(P.legL);
    m.root.add(blobShadow(30));
    m.idle = function (t) {
      var beat = Math.pow(Math.max(0, Math.sin(t / 1000 * PI * 1.1)), 8);
      P.chestMat.emissiveIntensity = (P.glowBoost || 1) * (1.2 + beat * 1.6);
      P.tL.rotation.y = 1.2 + Math.sin(t / 420) * 0.12; P.tR.rotation.y = -1.2 - Math.sin(t / 420) * 0.12;
      P.armR.rotation.z = Math.sin(t / 900) * 0.03; P.armL.rotation.z = -Math.sin(t / 900) * 0.03;
    };
    m.reset = function () {
      [P.head, P.armR, P.armL, P.legR, P.legL, P.chest].forEach(function (o) { o.rotation.set(0, 0, 0); });
      b.rotation.set(0.16, 0, 0); b.position.set(0, 0, 0); P.glowBoost = 1;
    };
    return m;
  }

  function buildWolf() {
    var m = mobRoot(5.6, 0.12), b = m.body, P = m.parts;
    var circuit = function (g, w, h, r, e) {
      noiseFill(g, w, h, OBS, r);
      for (var i = 0; i < Math.max(2, (w * h) / 14); i++) {
        var x = (r() * w) | 0, y = (r() * h) | 0, c = r() < 0.75 ? '#2ef2ff' : '#ff2e9a';
        px(g, x, y, c); e.px(x, y, c);
        if (r() < 0.5 && x + 1 < w) { px(g, x + 1, y, c); e.px(x + 1, y, c); }
      }
    };
    // sitting pose: torso tilted up, rear legs folded, front legs straight
    var torso = box(6, 6, 9, { all: circuit }, { glow: 1.4, seed: 11 });
    P.torso = joint(0, 7, -1, torso, 0); P.torso.rotation.x = -0.75; b.add(P.torso);
    var mane = box(8, 7, 6, { all: circuit, front: function (g, w, h, r, e) { circuit(g, w, h, r, e); px(g, 1, h - 2, '#ff2e9a', w - 2, 1); e.px(1, h - 2, '#ff2e9a', w - 2, 1); } }, { glow: 1.4, seed: 21 });
    P.mane = joint(0, 10.5, 1.8, mane, 0); P.mane.rotation.x = -0.35; b.add(P.mane);
    var headBox = box(6, 6, 4, {
      front: function (g, w, h, r, e) {
        noiseFill(g, w, h, OBS, r);
        px(g, 1, 2, '#2ef2ff'); px(g, 4, 2, '#2ef2ff'); e.px(1, 2, '#9ffcff'); e.px(4, 2, '#9ffcff');
        px(g, 0, 1, '#2a2236', 6, 1);
      },
      all: circuit
    }, { glow: 2.2, seed: 31 });
    P.head = joint(0, 15, 3, headBox, 0); b.add(P.head);
    var snout = box(3, 3, 4, { front: function (g, w, h, r) { noiseFill(g, w, h, ['#2a2236', '#30283d'], r); px(g, 1, 0, '#05030a'); }, all: solid(['#251d31', '#2c2339']) });
    snout.position.set(0, -1.5, 3.8); P.head.add(snout);
    var ear = function (x) { var e = box(2, 2, 1, { all: solid(['#1c1527', '#ff2e9a']) }, { key: 'wolfEar' }); e.position.set(x, 4, -0.5); return e; };
    P.head.add(ear(-2)); P.head.add(ear(2));
    function leg(k) { return box(2, 8, 2, { all: circuit }, { glow: 1.2, seed: 41 + k, key: 'wolfLeg' }); }
    P.fl = joint(-1.6, 8, 3.2, leg(1), -4); b.add(P.fl);
    P.fr = joint(1.6, 8, 3.2, leg(2), -4); b.add(P.fr);
    var rl = leg(3); rl.rotation.x = -PI / 2; rl.position.set(-3.2, 1, 0); b.add(rl);
    var rr = leg(4); rr.rotation.x = -PI / 2; rr.position.set(3.2, 1, 0); b.add(rr);
    var tail = box(2, 8, 2, { all: circuit }, { glow: 1.6, seed: 61 });
    P.tail = joint(0, 3, -4.5, tail, -3.6); P.tail.rotation.x = -2.2; b.add(P.tail);
    // anchor where the shades sit
    P.face = new THREE.Object3D(); P.face.position.set(0, 0.7, 2.25); P.head.add(P.face);
    m.root.add(blobShadow(14));
    m.idle = function (t) {
      P.tail.rotation.z = Math.sin(t / 110) * 0.55;
      P.head.rotation.z = Math.sin(t / 900) * 0.05;
      P.mane.position.y = 10.5 + Math.sin(t / 420) * 0.12;
    };
    m.reset = function () { P.head.rotation.set(0, 0, 0); b.rotation.set(0.12, -0.45, 0); b.position.set(0, 0, 0); };
    m.reset();
    return m;
  }

  function buildShades() {
    var art = [
      '##################',
      '#ww###ww##ww###ww#',
      '#w###w###.#w###w##',
      '.######....######.'
    ];
    var g = new THREE.Group();
    var p = plane(18, 4, function (gg, w, h) {
      gg.clearRect(0, 0, w, h);
      for (var y = 0; y < art.length; y++) for (var x = 0; x < art[y].length; x++) {
        var ch = art[y][x]; if (ch === '#') px(gg, x, y, '#0a0a0a'); else if (ch === 'w') px(gg, x, y, '#ffffff');
      }
    }, { key: 'shades' });
    g.add(p);
    var glintMat = new THREE.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0, blending: THREE.AdditiveBlending, depthWrite: false });
    var glint = new THREE.Mesh(new THREE.PlaneGeometry(1.4, 6), glintMat);
    glint.rotation.z = -0.6; glint.position.z = 0.1; g.add(glint);
    g.userData.glint = glint;
    g.visible = false; scene.add(g);
    return g;
  }

  function buildDragon() {
    var m = mobRoot(1.15, 0), b = m.body, P = m.parts;
    var scales = function (g, w, h, r) { noiseFill(g, w, h, DRAKE, r); for (var i = 0; i < (w * h) / 22; i++) px(g, (r() * w) | 0, (r() * h) | 0, DRAKE_L[(r() * 3) | 0]); };
    var spike = function () { var s = box(2, 5, 5, { all: solid(DRAKE_L) }, { key: 'spike' }); return s; };
    // body along +z (head forward)
    var torso = box(24, 22, 56, { all: scales }, { seed: 5 });
    P.torso = joint(0, 0, 0, torso, 0); b.add(P.torso);
    for (var i = 0; i < 4; i++) { var s = spike(); s.position.set(0, 13, -20 + i * 13); P.torso.add(s); }
    // neck chain
    var prev = P.torso, z0 = 28; P.neck = [];
    for (var n = 0; n < 5; n++) {
      var seg = box(10, 10, 10, { all: scales }, { key: 'dragonSeg' });
      var j = joint(0, n === 0 ? 4 : 0, n === 0 ? z0 : 10, seg, 0, 5); seg.position.z = 5;
      var sp = spike(); sp.position.set(0, 7, 5); j.add(sp);
      prev.add(j); prev = j; P.neck.push(j);
    }
    var skull = box(16, 14, 16, {
      side: function (g, w, h, r, e) { scales(g, w, h, r); px(g, 9, 4, '#e064ff', 4, 2); px(g, 10, 4, '#ffffff'); e.px(9, 4, '#e064ff', 4, 2); },
      all: scales
    }, { glow: 2.6 });
    P.head = joint(0, 0, 10, skull, 0, 8); prev.add(P.head);
    var snout = box(12, 5, 16, { all: scales, front: function (g, w, h, r) { scales(g, w, h, r); px(g, 2, 1, '#050505', 2, 2); px(g, 8, 1, '#050505', 2, 2); } });
    snout.position.set(0, 1, 23); P.head.add(snout);
    var jaw = box(12, 4, 16, { all: scales, top: function (g, w, h, r, e) { noiseFill(g, w, h, ['#5a1b6e', '#7a2b8f'], r); e.px(0, 0, '#3a0a4a', w, h); } }, { glow: 0.8 });
    P.jaw = joint(0, -3, 15, jaw, -2, 8); P.head.add(P.jaw);
    var hornL = box(2, 4, 6, { all: solid(DRAKE_L) }, { key: 'horn' }); hornL.position.set(-5, 9, 2); hornL.rotation.x = -0.5; P.head.add(hornL);
    var hornR = hornL.clone(); hornR.position.x = 5; P.head.add(hornR);
    // mouth anchor for breath / particles
    P.mouth = new THREE.Object3D(); P.mouth.position.set(0, -1, 32); P.head.add(P.mouth);
    // tail chain
    prev = P.torso; P.tail = [];
    for (var k = 0; k < 10; k++) {
      var ts = box(10 - k * 0.4, 10 - k * 0.4, 10, { all: scales }, { key: 'tailSeg' + k });
      var tj = joint(0, 0, k === 0 ? -28 : -10, ts, 0, -5); ts.position.z = -5;
      var tsp = spike(); tsp.position.set(0, 6.5 - k * 0.2, -5); tj.add(tsp);
      prev.add(tj); prev = tj; P.tail.push(tj);
    }
    // wings: bone arm + membrane, then tip
    var membrane = function (g, w, h, r) {
      g.clearRect(0, 0, w, h);
      for (var y = 0; y < h; y++) for (var x = 0; x < w; x++) {
        if (y > h * (1 - x / w) * 0.25 + (x / w) * h * 0.1 && y < h - (x / w) * h * 0.35) px(g, x, y, ((x >> 2) + (y >> 2)) % 2 ? '#2a2a2a' : '#323232');
      }
      for (var v = 0; v < 4; v++) for (var yy = 0; yy < h * 0.9; yy++) px(g, (v * w / 4 + yy * 0.25) | 0, yy, '#4a4a4a');
    };
    function wing(flip) {
      var shoulder = new THREE.Group(); shoulder.position.set(flip * 12, 9, 10);
      var bone = box(56, 6, 6, { all: solid(DRAKE) }, { key: 'wingBone' }); bone.position.x = flip * 28; shoulder.add(bone);
      var mem = plane(56, 48, membrane, { key: 'membrane' }); mem.rotation.x = -PI / 2; mem.position.set(flip * 28, 0, -24); shoulder.add(mem);
      var tip = new THREE.Group(); tip.position.x = flip * 56; shoulder.add(tip);
      var bone2 = box(52, 4, 4, { all: solid(DRAKE) }, { key: 'wingBone2' }); bone2.position.x = flip * 26; tip.add(bone2);
      var mem2 = plane(52, 40, membrane, { key: 'membrane2' }); mem2.rotation.x = -PI / 2; mem2.position.set(flip * 26, 0, -20); tip.add(mem2);
      if (flip < 0) { mem.scale.x = -1; mem2.scale.x = -1; }
      P.torso.add(shoulder);
      return { s: shoulder, t: tip };
    }
    P.wL = wing(1); P.wR = wing(-1);
    function leg(x, z) { var l = box(5, 12, 5, { all: scales }, { key: 'dragonLeg' }); var j = joint(x, -9, z, l, -6); j.rotation.x = 0.9; P.torso.add(j); return j; }
    leg(-9, 18); leg(9, 18); leg(-9, -18); leg(9, -18);
    P.glow = new THREE.PointLight(0xc04dff, 0, 420, 2); P.mouth.add(P.glow);
    m.idle = function (t) {
      var f = Math.sin(t / 1000 * TAU * 1.55);
      P.wL.s.rotation.z = f * 0.75 + 0.1; P.wR.s.rotation.z = -f * 0.75 - 0.1;
      P.wL.t.rotation.z = Math.sin(t / 1000 * TAU * 1.55 - 0.9) * 0.55; P.wR.t.rotation.z = -Math.sin(t / 1000 * TAU * 1.55 - 0.9) * 0.55;
      for (var i = 0; i < P.tail.length; i++) { P.tail[i].rotation.y = Math.sin(t / 380 - i * 0.55) * 0.12; P.tail[i].rotation.x = Math.sin(t / 520 - i * 0.4) * 0.05; }
      for (var j = 0; j < P.neck.length; j++) P.neck[j].rotation.x = Math.sin(t / 600 - j * 0.5) * 0.05 + (P.neckDip || 0) / P.neck.length;
      P.torso.position.y = -f * 3;
      if (P.lastFlap == null || (f > 0.95 && t - P.lastFlap > 400)) { P.lastFlap = t; if (m.root.visible && P.flapSound) Audio.flap(0); }
    };
    m.reset = function () { P.jaw.rotation.set(0, 0, 0); P.head.rotation.set(0, 0, 0); P.neckDip = 0; P.glow.intensity = 0; b.rotation.set(0, 0, 0); };
    return m;
  }

  function buildVillager() {
    var m = mobRoot(3.0), b = m.body, P = m.parts;
    var head = box(8, 10, 8, {
      front: function (g, w, h, r) {
        noiseFill(g, w, h, SKIN, r);
        px(g, 0, 0, '#5a3f2a', 8, 1);
        px(g, 1, 4, '#ffffff'); px(g, 2, 4, '#2f7a3a'); px(g, 5, 4, '#2f7a3a'); px(g, 6, 4, '#ffffff');
        px(g, 2, 8, '#6d4a37', 4, 1);
      },
      top: solid(['#5a3f2a', '#4e3624']),
      all: function (g, w, h, r) { noiseFill(g, w, h, SKIN, r); px(g, 0, 0, '#5a3f2a', w, 2); }
    });
    P.head = joint(0, 24, 0, head, 5); b.add(P.head);
    var brow = box(6, 1, 0.6, { all: solid(['#3a281b', '#2f2016']) }, { key: 'brow' });
    P.brow = brow; brow.position.set(0, 6.6, 4.2); P.head.add(brow);
    var lids = box(6, 1, 0.5, { all: solid(SKIN) }, { key: 'lids' }); lids.position.set(0, 5.6, 4.15); lids.scale.y = 0.01; P.lids = lids; P.head.add(lids);
    var nose = box(2, 4, 2, { all: solid(['#a87b60', '#9c7158']) }, { key: 'vnose' }); nose.position.set(0, 2.5, 5); P.head.add(nose);
    var robe = box(8, 12, 6, { all: function (g, w, h, r) { noiseFill(g, w, h, ROBE, r); px(g, 0, h - 1, '#4a311f', w, 1); } }, { key: 'robe' });
    P.torso = joint(0, 24, 0, robe, -6); b.add(P.torso);
    var robeLow = box(8, 6, 6, { all: solid(ROBE) }, { key: 'robeLow' }); robeLow.position.set(0, 3, 0); b.add(robeLow);
    var arms = box(8, 4, 4, { all: function (g, w, h, r) { noiseFill(g, w, h, ROBE, r); px(g, 2, 0, SKIN[0], 4, h); } }, { key: 'varms' });
    P.arms = joint(0, 19, 3, arms, -1); P.arms.rotation.x = -0.6; b.add(P.arms);
    m.root.add(blobShadow(14));
    m.idle = function (t) { P.head.rotation.y = Math.sin(t / 1300) * 0.12; };
    m.reset = function () { P.head.rotation.set(0, 0, 0); P.brow.position.y = 6.6; P.brow.rotation.z = 0; P.lids.scale.y = 0.01; b.rotation.set(0.16, 0, 0); };
    return m;
  }

  function buildGolem() {
    var m = mobRoot(2.35), b = m.body, P = m.parts;
    var iron = function (g, w, h, r) {
      noiseFill(g, w, h, IRON, r);
      for (var i = 0; i < (w * h) / 30; i++) { var x = (r() * w) | 0, y = (r() * h) | 0; px(g, x, y, '#9a9184'); px(g, x + 1, y + 1, '#9a9184'); }
      for (var v = 0; v < (w * h) / 40; v++) px(g, (r() * w) | 0, (r() * h) | 0, VINE[(r() * 4) | 0]);
    };
    var head = box(8, 10, 8, {
      front: function (g, w, h, r) { iron(g, w, h, r); px(g, 1, 4, '#7a1a14', 2, 1); px(g, 5, 4, '#7a1a14', 2, 1); px(g, 1, 3, '#8a8174', 6, 1); },
      all: iron
    });
    P.head = joint(0, 33, 1, head, 5); b.add(P.head);
    var nose = box(2, 4, 2, { all: solid(IRON) }, { key: 'gnose' }); nose.position.set(0, 2.5, 5); P.head.add(nose);
    var chest = box(18, 12, 11, { all: iron, front: function (g, w, h, r) { iron(g, w, h, r); for (var y = 2; y < h; y += 4) px(g, 1, y, VINE[1], (r() * 8 + 4) | 0, 1); } });
    P.chest = joint(0, 21, 0, chest, 6); b.add(P.chest);
    var waist = box(9, 5, 6, { all: iron }); waist.position.set(0, 18.5, 0); b.add(waist);
    function arm() { return box(4, 30, 6, { all: function (g, w, h, r) { iron(g, w, h, r); px(g, 0, h - 4, '#a59c8f', w, 1); } }, { key: 'garm' }); }
    P.armR = joint(-11, 32, 0, arm(), -14); b.add(P.armR);
    P.armL = joint(11, 32, 0, arm(), -14); b.add(P.armL);
    function leg() { return box(6, 16, 5, { all: iron }, { key: 'gleg' }); }
    P.legR = joint(-4, 16, 0, leg(), -8); b.add(P.legR);
    P.legL = joint(4, 16, 0, leg(), -8); b.add(P.legL);
    // poppy in the right hand
    var poppy = new THREE.Group();
    var stem = box(0.8, 7, 0.8, { all: solid(['#2f7d22', '#3a9a2b']) }, { key: 'stem' }); stem.position.y = 3.5; poppy.add(stem);
    var petals = box(3.4, 3.4, 1.2, { all: function (g, w, h, r) { noiseFill(g, w, h, ['#d8261c', '#e8392b', '#c41e15'], r); px(g, 1, 1, '#2a1a10'); } }, { key: 'petal' });
    petals.position.y = 7.8; poppy.add(petals);
    poppy.position.set(0, -29, 3.5); poppy.rotation.x = 1.4; poppy.visible = false;
    P.armR.add(poppy); P.poppy = poppy; P.petals = petals;
    m.root.add(blobShadow(26));
    m.idle = function (t) { P.head.rotation.y = Math.sin(t / 1500) * 0.06; };
    m.reset = function () {
      [P.head, P.armR, P.armL, P.legR, P.legL].forEach(function (o) { o.rotation.set(0, 0, 0); });
      P.poppy.visible = false; b.rotation.set(0.16, 0, 0); b.position.set(0, 0, 0);
    };
    return m;
  }

  function buildAllay() {
    var m = mobRoot(4.4), b = m.body, P = m.parts;
    var head = box(5, 5, 5, {
      front: function (g, w, h, r, e) { noiseFill(g, w, h, ALLAY, r); px(g, 1, 2, '#0c2a6b'); px(g, 3, 2, '#0c2a6b'); px(g, 1, 1, '#ffffff'); e.px(0, 0, '#1a6c8a', w, h); },
      all: function (g, w, h, r, e) { noiseFill(g, w, h, ALLAY, r); e.px(0, 0, '#1a6c8a', w, h); }
    }, { glow: 1.4 });
    P.head = joint(0, 6.5, 0, head, 2.5); b.add(P.head);
    var torso = box(3, 4, 2, { all: function (g, w, h, r, e) { noiseFill(g, w, h, ALLAY, r); e.px(0, 0, '#1a6c8a', w, h); } }, { glow: 1.2 });
    torso.position.y = 4.5; b.add(torso);
    var wingFn = function (g, w, h) { g.clearRect(0, 0, w, h); for (var y = 0; y < h; y++) for (var x = 0; x < w; x++) if (x + y < w + 1 && y < h - (x >> 2)) px(g, x, y, (x + y) % 2 ? 'rgba(200,245,255,0.85)' : 'rgba(150,225,255,0.85)'); };
    P.wl = joint(1, 5.5, -1.2, plane(8, 5, wingFn, { key: 'awing' }), 0); P.wl.children[0].position.x = 4; b.add(P.wl);
    P.wr = joint(-1, 5.5, -1.2, plane(8, 5, wingFn, { key: 'awing' }), 0); P.wr.children[0].position.x = -4; P.wr.children[0].scale.x = -1; b.add(P.wr);
    var arm = function (x) { var a = box(1, 4, 1, { all: solid(ALLAY) }, { key: 'aarm' }); var j = joint(x, 6, 0, a, -2); b.add(j); return j; };
    P.al = arm(2); P.ar = arm(-2);
    P.light = new THREE.PointLight(0x6ad7ff, 0.8, 160, 2); P.light.position.y = 5; b.add(P.light);
    m.idle = function (t) {
      P.wl.rotation.y = -0.5 + Math.sin(t / 45) * 0.6; P.wr.rotation.y = 0.5 - Math.sin(t / 45) * 0.6;
      b.position.y = Math.sin(t / 260) * 0.8;
      P.al.rotation.z = Math.sin(t / 200) * 0.4; P.ar.rotation.z = -Math.sin(t / 200) * 0.4;
    };
    m.reset = function () { b.rotation.set(0.16, 0, 0); };
    return m;
  }

  function buildChest() {
    var m = mobRoot(4.0), b = m.body, P = m.parts;
    var dark = ['#10201e', '#162b27', '#0c1816', '#1b332e'];
    var base = box(14, 10, 14, { all: function (g, w, h, r) { noiseFill(g, w, h, dark, r); px(g, 0, 0, '#2b4a43', w, 1); } }, { key: 'chestBase' });
    base.position.y = 5; b.add(base);
    var lid = box(14, 5, 14, { all: function (g, w, h, r) { noiseFill(g, w, h, dark, r); px(g, 0, h - 1, '#2b4a43', w, 1); } }, { key: 'chestLid' });
    P.lid = joint(0, 10, -7, lid, 2.5, 7); b.add(P.lid);
    var latch = box(2, 4, 1, { all: function (g, w, h, r, e) { noiseFill(g, w, h, ['#1e8f74', '#27b08f'], r); e.px(0, 0, '#2fe0b4', w, h); } }, { glow: 1.6, key: 'latch' });
    latch.position.set(0, -1, 14.5); P.lid.add(latch);
    P.light = new THREE.PointLight(0x7a2bd8, 0, 220, 2); P.light.position.set(0, 12, 0); b.add(P.light);
    m.root.add(blobShadow(20));
    m.idle = function () {};
    m.reset = function () { P.lid.rotation.set(0, 0, 0); P.light.intensity = 0; };
    return m;
  }

  function textCanvasTex(text, w, h, opt) {
    opt = opt || {};
    var c = document.createElement('canvas'); c.width = w; c.height = h; var g = c.getContext('2d');
    if (opt.bg) opt.bg(g, w, h);
    var lines = String(text || '').split('\n');
    var size = opt.size || Math.floor(h / (lines.length + 0.6));
    g.textAlign = 'center'; g.textBaseline = 'middle';
    for (; size > 8; size--) {
      g.font = '900 ' + size + 'px monospace';
      var maxW = 0; lines.forEach(function (l) { maxW = Math.max(maxW, g.measureText(l).width); });
      if (maxW <= w * 0.88 && size * lines.length * 1.1 <= h * 0.86) break;
    }
    lines.forEach(function (l, i) {
      var y = h / 2 + (i - (lines.length - 1) / 2) * size * 1.1;
      if (opt.stroke) { g.lineWidth = Math.max(3, size / 6); g.strokeStyle = opt.stroke; g.strokeText(l, w / 2, y); }
      g.fillStyle = opt.color || '#2b1a0c'; g.fillText(l, w / 2, y);
    });
    var t = new THREE.CanvasTexture(c);
    t.magFilter = THREE.NearestFilter; t.minFilter = THREE.LinearFilter; t.generateMipmaps = false;
    if ('colorSpace' in t) t.colorSpace = THREE.SRGBColorSpace;
    return t;
  }

  function wrapSign(text) {
    var words = String(text).trim().split(/\s+/), lines = [], cur = '';
    words.forEach(function (wd) { if ((cur + ' ' + wd).trim().length > 11 && cur) { lines.push(cur); cur = wd; } else cur = (cur + ' ' + wd).trim(); });
    if (cur) lines.push(cur);
    return lines.slice(0, 3).join('\n');
  }

  function buildSign(text) {
    var S = 3.0, root = new THREE.Group(), body = new THREE.Group(); root.add(body); root.scale.setScalar(S); body.rotation.x = 0.1;
    var post = box(2, 14, 2, { all: solid(['#7a5a34', '#6b4e2c', '#86653c']) }, { key: 'signPost' }); post.position.y = 7; body.add(post);
    var board = box(26, 13, 2, { all: function (g, w, h, r) { noiseFill(g, w, h, OAK, r); for (var y = 3; y < h; y += 4) px(g, 0, y, '#8f6f40', w, 1); } }, { key: 'signBoard' });
    board.position.y = 18; body.add(board);
    var face = new THREE.Mesh(new THREE.PlaneGeometry(25, 12), new THREE.MeshLambertMaterial({
      map: textCanvasTex(wrapSign(text), 256, 124, {
        bg: function (g, w, h) {
          var r = rng(77); for (var y = 0; y < h; y += 8) for (var x = 0; x < w; x += 8) { g.fillStyle = OAK[(r() * 4) | 0]; g.fillRect(x, y, 8, 8); }
          g.fillStyle = 'rgba(90,60,25,0.55)'; for (var yy = 30; yy < h; yy += 31) g.fillRect(0, yy, w, 3);
        }, color: '#21140a'
      })
    }));
    face.position.set(0, 18, 1.02); body.add(face);
    root.add(blobShadow(20));
    root.traverse(function (o) { if (o.isMesh) o.castShadow = true; });
    root.visible = false; scene.add(root);
    return root;
  }

  function emojiSprite(ch, size) {
    var c = document.createElement('canvas'); c.width = c.height = 96; var g = c.getContext('2d');
    g.font = '72px sans-serif'; g.textAlign = 'center'; g.textBaseline = 'middle'; g.fillText(ch, 48, 54);
    var t = new THREE.CanvasTexture(c); if ('colorSpace' in t) t.colorSpace = THREE.SRGBColorSpace;
    var s = new THREE.Sprite(new THREE.SpriteMaterial({ map: t, transparent: true, depthWrite: false }));
    s.scale.set(size || 40, size || 40, 1); scene.add(s); return s;
  }

  function buildArrow() {
    var g = new THREE.Group();
    var shaft = box(16, 1, 1, { all: solid(['#8a5a2b', '#7a4f25']) }, { key: 'shaft' }); g.add(shaft);
    var head = box(3, 2.2, 2.2, { all: solid(['#b9b9b9', '#9a9a9a', '#e0e0e0']) }, { key: 'ahead' }); head.position.x = 9; g.add(head);
    var fl = box(4, 3, 0.4, { all: solid(['#f2f2f2', '#d8d8d8']) }, { key: 'fletch' }); fl.position.x = -7; g.add(fl);
    var fl2 = fl.clone(); fl2.rotation.x = PI / 2; g.add(fl2);
    // One shared glow material: the Settings → Skins arrow colour recolours every arrow instantly.
    if (!ArrowGlow.m) ArrowGlow.m = new THREE.MeshBasicMaterial({ color: ArrowGlow.hex, transparent: true, opacity: 0.55, blending: THREE.AdditiveBlending, depthWrite: false });
    var aura = new THREE.Mesh(new THREE.BoxGeometry(18, 2.6, 2.6), ArrowGlow.m); g.add(aura);
    g.scale.setScalar(2.6); g.visible = false; scene.add(g);
    return g;
  }

  // lazy, cached instances
  var M = {};
  function mob(name) {
    if (M[name]) return M[name];
    var t0 = now();
    switch (name) {
      case 'skeleton': M[name] = buildSkeleton(); break;
      case 'warden': M[name] = buildWarden(); break;
      case 'wolf': M[name] = buildWolf(); break;
      case 'dragon': M[name] = buildDragon(); break;
      case 'villager': M[name] = buildVillager(); break;
      case 'golem': M[name] = buildGolem(); break;
      case 'allay': M[name] = buildAllay(); break;
      case 'chest': M[name] = buildChest(); break;
      case 'shades': M[name] = buildShades(); break;
      case 'arrow': M[name] = buildArrow(); break;
    }
    log('built ' + name + ' in ' + Math.round(now() - t0) + 'ms');
    return M[name];
  }
  function show(m, x, y, z) { var o = m.root || m; o.position.copy(world(x, y, z || 0)); o.visible = true; if (m.reset) m.reset(); active.add(m); kick(); }
  function hide(m) { var o = m.root || m; o.visible = false; active.delete(m); }
  function place(m, x, y, z) { (m.root || m).position.copy(world(x, y, z || 0)); }

  // ------------------------------------------------------------------ timeline
  var tasks = [], active = new Set(), transient = [];
  function at(delay, dur, fn, end) { tasks.push({ s: now() + delay, d: Math.max(1, dur), fn: fn, end: end, go: false }); kick(); }
  function once(delay, fn) { at(delay, 1, function () {}, fn); }
  function temp(obj) { transient.push(obj); return obj; }
  function clearAll() {
    tasks.length = 0; parts.length = 0; fxs.length = 0; shakes.length = 0;
    active.forEach(function (m) { (m.root || m).visible = false; }); active.clear();
    transient.forEach(function (o) { if (o.parent) o.parent.remove(o); disposeTree(o); }); transient.length = 0;
    rim.intensity = 0; glow.intensity = 0;
    if (M.shades) { M.shades.visible = false; if (M.shades.parent !== scene) { M.shades.parent.remove(M.shades); scene.add(M.shades); } }
  }
  function disposeTree(o) {
    o.traverse && o.traverse(function (c) {
      if (c.geometry) c.geometry.dispose();
      if (c.material) { (Array.isArray(c.material) ? c.material : [c.material]).forEach(function (mm) { if (mm.userData && mm.userData.cached) return; if (mm.map) mm.map.dispose(); mm.dispose(); }); }
    });
  }
  function riseSign(text, x, y, delay, hold) {
    var s = temp(buildSign(text));
    var base = world(x, y, 10);
    at(delay, 520, function (p) { s.visible = true; s.position.set(base.x, base.y - 60 * (1 - E.spring(p)), base.z); s.scale.setScalar(3.0 * clamp(E.spring(p), 0.01, 2)); s.rotation.z = (1 - p) * 0.25; });
    once(delay, function () { burstPixels(x, y, 10, ['#8f6f40', '#b8945f', '#6b4e2c'], 140, 80); Audio.thud(0); });
    at(delay + 520 + (hold || 1600), 360, function (p) { s.scale.setScalar(3.0 * (1 - E.inBack(p) * 0.999)); }, function () { s.visible = false; });
    return s;
  }
  function popEmoji(ch, x, y, delay, size, dx, dy) {
    var e = temp(emojiSprite(ch, size || 42)), p0 = world(x, y, 30);
    at(delay, 1500, function (p) {
      var sp = E.spring(Math.min(1, p * 3));
      e.position.set(p0.x + (dx || 0) * p, p0.y + (dy == null ? 40 : dy) * E.outCubic(p), p0.z);
      e.scale.setScalar((size || 42) * sp * (p > 0.8 ? 1 - (p - 0.8) / 0.2 : 1));
      e.material.rotation = Math.sin(p * 12) * 0.2;
    }, function () { e.visible = false; });
  }
  function aura(n, x, y, delay) {
    if (!n) return;
    once(delay, function () {
      addPart({ k: 'aura', x: x, y: y, vx: 0, vy: 0, g: 0, life: 1700, ch: (n > 0 ? '+' : '') + n + ' AURA', c: n > 0 ? '#ffd84d' : '#ff4d6d', drag: 1 });
      if (n > 0) Audio.xp(0);
    });
  }

  // ------------------------------------------------------------------ choreography
  var R = null; // current layout
  function rectOr(o) {
    var r = o.rect;
    if (r && r.r > r.l && r.b > r.t) return r;
    var cy = (o.header || 80) + ((o.input || H - 80) - (o.header || 80)) * 0.6;
    return { l: W * 0.12, r: W * 0.72, t: cy - 26, b: cy + 26 };
  }
  function floorY(o) { return Math.min(o.input || H - 70, H - 10) - 6; }

  var Events = {};

  Events.COOL_VIBE = function (o) {
    var r = rectOr(o), cx = (r.l + r.r) / 2, cy = (r.t + r.b) / 2, fy = floorY(o);
    // 0–200 anticipation
    cue('anticip', o.id);
    addFx({ k: 'rectGlow', r: r, c: '#ffd84d', c2: '#2ef2ff', life: 420 });
    shake(1.5, 220, 60);
    rim.color.set(0x2ef2ff); at(0, 3600, function (p) { rim.intensity = E.bump(p) * 1.1; });
    // the star: cyber-wolf springs up bottom-right; the Warden looms behind it
    var wolf = mob('wolf'), warden = mob('warden'), shades = mob('shades');
    var wx = W - 74, wardenX = W - 168;
    show(warden, wardenX, fy, -120); warden.root.scale.setScalar(2.2);
    at(120, 650, function (p) { place(warden, wardenX, fy + 200 * (1 - E.outCubic(p)), -120); warden.body.rotation.y = 0.35; });
    show(wolf, wx, fy, 40);
    at(200, 500, function (p) { var e = E.spring(p); place(wolf, wx + 40 * (1 - e), fy + 170 * (1 - e), 40); wolf.body.rotation.z = (1 - p) * -0.3; });
    once(200, function () { burstPixels(wx, fy, 14, ['#2ef2ff', '#ff2e9a', '#1c1527'], 160, 120); Audio.whoosh(0, 0.3); });
    // look up, then the shades drop and SNAP
    at(560, 260, function (p) { wolf.parts.head.rotation.x = -0.35 * E.sine(p); });
    var face = new THREE.Vector3();
    once(600, function () {
      wolf.root.updateMatrixWorld(true); wolf.parts.face.getWorldPosition(face);
      shades.visible = true; shades.scale.setScalar(wolf.S * 0.62); shades.position.set(face.x, H / 2 + 60, face.z + 6);
      shades.rotation.set(0, -0.45, 0.3);
    });
    at(600, 420, function (p) {
      wolf.root.updateMatrixWorld(true); wolf.parts.face.getWorldPosition(face);
      var e = E.inCubic(p); shades.position.set(face.x, lerp(H / 2 + 60, face.y, e), face.z + 6); shades.rotation.z = 0.3 * (1 - p); shades.scale.setScalar(wolf.S * lerp(0.62, 0.39, e));
      wolf.parts.head.rotation.x = -0.35 * (1 - p);
    }, function () {
      wolf.parts.face.add(shades); shades.position.set(0, 0, 0.15); shades.rotation.set(0, 0, 0); shades.scale.setScalar(0.39);
    });
    once(1020, function () {
      cue('glasses', o.id); shake(3, 260, 50);
      Audio.sub808(0, 120, 45, 0.7); Audio.shing(0.02); Audio.chord(0.05, [261.6, 329.6, 392, 493.9, 587.3], 1.6, 0.06);
      var sp = screenOf(wolf.parts.face);
      burstStars(sp.x, sp.y, 15, ['#ffd84d', '#2ef2ff', '#fff6b0', '#7ffbff'], 300);
      addFx({ k: 'flash', c: '#fff8d6', a: 0.22, life: 180 });
    });
    at(1040, 220, function (p) { var s = 0.39 * (1 + E.bump(p) * 0.25); shades.scale.set(s, s * (1 - E.bump(p) * 0.2), s); });
    at(1180, 380, function (p) { var gl = shades.userData.glint; gl.material.opacity = E.bump(p) * 0.95; gl.position.x = lerp(-8, 8, p); });
    // aura: cyan/gold vignette 3 s with rising sparkles
    addFx({ k: 'vignette', c1: 'rgba(46,242,255,0.20)', c2: 'rgba(255,216,77,0.55)', a: 0.75, life: 3000, delay: 1050, sparkles: ['#ffd84d', '#2ef2ff', '#ffffff'] });
    riseSign(o.sign || '😎 CERTIFIED COOL', wx - 96, fy, 1250, 1500);
    aura(o.aura, cx, r.t - 8, 1300);
    at(1500, 420, function (p) { wolf.parts.head.rotation.x = Math.sin(p * TAU) * 0.18; });
    // exit
    at(3500, 450, function (p) { var e = E.inBack(p); place(wolf, wx, fy + 190 * e, 40); place(warden, wardenX, fy + 220 * e, -120); }, function () {
      hide(wolf); hide(warden); warden.root.scale.setScalar(warden.S);
      if (shades.parent) shades.parent.remove(shades); scene.add(shades); shades.visible = false;
    });
    return 4200;
  };

  Events.ROAST_WIN = function (o) {
    var r = rectOr(o), cx = (r.l + r.r) / 2, cy = (r.t + r.b) / 2, fy = floorY(o);
    var w = mob('warden'), right = (o.side === 'right');
    var wx = clamp(right ? r.l - 30 : r.r + 30, 70, W - 70);
    if (Math.abs(wx - cx) < 60) wx = right ? 70 : W - 70;
    show(w, wx, fy, -40);
    w.body.rotation.y = right ? 0.5 : -0.5;
    glow.color.set(0x2ef2ff); glow.position.copy(world(wx, fy - 70, 40));
    cue('anticip', o.id);
    // emerge from the deep dark
    Audio.creak(0, 0.9);
    at(0, 620, function (p) { place(w, wx, fy + 190 * (1 - E.outCubic(p)), -40); w.body.rotation.z = Math.sin(p * 18) * 0.04 * (1 - p); });
    once(0, function () { burstPixels(wx, fy, 22, TEAL.concat(['#2ef2ff']), 200, 160); });
    // charge: lean back, soul core blazes, particles get sucked into the chest
    at(620, 630, function (p) {
      w.body.rotation.x = 0.16 - 0.28 * E.sine(p); w.parts.head.rotation.x = -0.25 * p; w.parts.glowBoost = 1 + p * 2.5; glow.intensity = p * 2.2;
      if (Math.random() < 0.6) { var c = screenOf(w.parts.chest); var a = rand(0, TAU), d = rand(60, 120); addPart({ k: 'spark', x: c.x + Math.cos(a) * d, y: c.y + Math.sin(a) * d, vx: -Math.cos(a) * d * 2.6, vy: -Math.sin(a) * d * 2.6, g: 0, life: 380, s: 3, c: pick(SOUL), drag: 1 }); }
    });
    once(620, function () { Audio.charge(0, 0.63); });
    // BOOM
    once(1250, function () {
      cue('boom', o.id);
      Audio.boom(0); Audio.crackle(0.05, 1.2);
      shake(4, 620, 34);
      for (var i = 0; i < 5; i++) addFx({ k: 'ring', x: cx, y: cy, maxR: Math.hypot(W, H) * (0.9 + i * 0.08), w: 7 - i, c: i % 2 ? '#7ffbff' : '#2ef2ff', life: 900 + i * 120, delay: i * 90 });
      addFx({ k: 'flash', c: '#bffcff', a: 0.28, life: 260 });
      addFx({ k: 'flames', r: r, life: 2600, delay: 60 });
      burstStars(cx, cy, 12, ['#2ef2ff', '#bffcff'], 340);
    });
    at(1250, 420, function (p) { w.body.rotation.x = 0.16 - 0.12 + 0.42 * E.spring(p) * (1 - p * 0.7); w.parts.head.rotation.x = -0.25 + 0.5 * E.bump(p); w.parts.glowBoost = 3.5 - p * 2.5; glow.intensity = 2.2 * (1 - p); });
    var exitAt = 3600;
    if (o.savage) {
      // the Skeleton climbs the message and plants the verdict on top
      var sk = mob('skeleton'), sx = right ? r.l - 6 : r.r + 6;
      sx = clamp(sx, 26, W - 26);
      once(1550, function () { show(sk, sx, r.b + 40, 30); sk.parts.bow.visible = false; sk.body.rotation.y = right ? 0.9 : -0.9; Audio.whoosh(0, 0.25); });
      at(1550, 1000, function (p) {
        var y = lerp(r.b + 40, r.t + 4, E.inOut(p));
        place(sk, sx, y, 30);
        var c = Math.sin(p * PI * 7);
        sk.parts.armR.rotation.x = -2.6 + c * 0.6; sk.parts.armL.rotation.x = -2.6 - c * 0.6;
        sk.parts.legR.rotation.x = -0.6 + c * 0.5; sk.parts.legL.rotation.x = -0.6 - c * 0.5;
      });
      var topX = clamp(cx + (right ? -30 : 30), 30, W - 30);
      at(2550, 320, function (p) {
        place(sk, lerp(sx, topX, p), r.t - E.bump(p) * 34, 30);
        sk.parts.armR.rotation.x = lerp(-2.6, -0.4, p); sk.parts.armL.rotation.x = lerp(-2.6, -0.4, p);
        sk.parts.legR.rotation.x = 0; sk.parts.legL.rotation.x = 0; sk.body.rotation.y = lerp(right ? 0.9 : -0.9, 0, p);
      });
      once(2870, function () {
        cue('plant', o.id); shake(2, 200);
        burstPixels(topX, r.t, 12, ['#ffffff', '#cfcfcf', '#ffb229'], 160, 90);
        popEmoji('🔥', topX - 44, r.t - 26, 0, 46, -20, 60);
        popEmoji('💀', topX + 40, r.t - 30, 120, 40, 20, 70);
        popEmoji('🔥', topX + 4, r.t - 60, 240, 34, 0, 80);
      });
      riseSign(o.sign || "🔥 THAT'S HOT", clamp(topX + (right ? -70 : 70), 60, W - 60), r.t + 2, 2900, 1300);
      at(2950, 500, function (p) { sk.parts.armR.rotation.x = -2.8 * E.bump(p); sk.parts.armR.rotation.z = 0.3 * E.bump(p); });
      at(4300, 380, function (p) { sk.root.scale.setScalar(sk.S * (1 - E.inBack(p) * 0.99)); }, function () { hide(sk); sk.root.scale.setScalar(sk.S); sk.parts.bow.visible = true; });
      exitAt = 4300;
    } else {
      riseSign(o.sign || "🔥 THAT'S HOT", clamp(wx + (right ? 80 : -80), 60, W - 60), fy, 1500, 1500);
    }
    aura(o.aura, cx, r.t - 10, 1450);
    at(exitAt, 520, function (p) { place(w, wx, fy + 220 * E.inBack(p), -40); }, function () { hide(w); glow.intensity = 0; });
    return exitAt + 600;
  };

  Events.SKELETON_FIX = function (o) {
    var r = rectOr(o), cy = (r.t + r.b) / 2, fy = floorY(o);
    var right = (o.side === 'right');
    var sk = mob('skeleton'), arrow = mob('arrow');
    var fromRight = !right; // shoot across the chat from the opposite side
    var sx = fromRight ? W - 40 : 40, feet = clamp(r.b + 70, r.b + 30, fy);
    var target = { x: fromRight ? r.r : r.l, y: cy };
    show(sk, sx + (fromRight ? 90 : -90), feet, 20);
    sk.body.rotation.y = fromRight ? -1.35 : 1.35;
    at(0, 420, function (p) { place(sk, sx + (fromRight ? 90 : -90) * (1 - E.spring(p)), feet, 20); var c = Math.sin(p * PI * 4); sk.parts.legR.rotation.x = c * 0.6; sk.parts.legL.rotation.x = -c * 0.6; });
    // draw: bow arm up & forward, string hand pulls back (anticipation)
    at(420, 560, function (p) {
      var e = E.outCubic(p);
      sk.parts.armL.rotation.x = -1.57 * e; sk.parts.armR.rotation.x = -1.57 * e; sk.parts.armR.rotation.z = 0.25 * e;
      sk.parts.setDraw(e); sk.body.rotation.z = (fromRight ? 1 : -1) * 0.04 * Math.sin(p * 40) * p;
      sk.parts.head.rotation.x = -0.1 * e;
    });
    once(420, function () { Audio.creak(0, 0.55); });
    var p0 = { x: 0, y: 0 };
    once(1000, function () {
      sk.root.updateMatrixWorld(true);
      var bp = screenOf(sk.parts.bow); p0.x = bp.x; p0.y = bp.y;
      sk.parts.setDraw(0); Audio.twang(0); Audio.whoosh(0.03, 0.32);
      arrow.visible = true; arrow.scale.setScalar(2.6); active.add(arrow);
    });
    at(1000, 120, function (p) { sk.parts.armR.rotation.x = -1.57 + 0.4 * E.bump(p); sk.body.position.z = -2 * E.bump(p); });
    var lastTrail = 0;
    at(1000, 360, function (p, t) {
      var x = lerp(p0.x, target.x, p), y = lerp(p0.y, target.y, p) - Math.sin(p * PI) * 46;
      var nx = lerp(p0.x, target.x, p + 0.02), ny = lerp(p0.y, target.y, p + 0.02) - Math.sin((p + 0.02) * PI) * 46;
      arrow.position.copy(world(x, y, 40));
      arrow.rotation.set(0, 0, Math.atan2(-(ny - y), nx - x));
      if (t - lastTrail > 12) { lastTrail = t; addPart({ k: 'trail', x: x, y: y, vx: 0, vy: 0, g: 0, life: 380, s: 5, c: '#8ff7ff', drag: 1 }); }
    });
    once(1360, function () {
      cue(fromRight ? 'hitL' : 'hitR', o.id); shake(2.5, 220, 46); Audio.thud(0);
      burstPixels(target.x, target.y, 14, ['#ffffff', '#d8d8d8', '#8ff7ff'], 170, 40);
      addFx({ k: 'flash', c: '#ffffff', a: 0.14, life: 140 });
    });
    var rest = arrow.rotation.z;
    at(1360, 800, function (p) { arrow.rotation.z = (fromRight ? PI : 0) + Math.sin(p * 40) * 0.18 * (1 - p); });
    // little victory flourish, then leave
    at(1500, 500, function (p) { sk.parts.armL.rotation.x = lerp(-1.57, -0.2, E.outCubic(p)); sk.parts.armR.rotation.x = lerp(-1.57, 0, p); sk.parts.head.rotation.z = Math.sin(p * TAU) * 0.15; });
    at(2600, 420, function (p) { place(sk, sx + (fromRight ? 100 : -100) * E.inBack(p), feet, 20); }, function () { hide(sk); });
    at(2900, 500, function (p) { arrow.scale.setScalar(2.6 * (1 - E.inBack(p) * 0.99)); }, function () { arrow.visible = false; active.delete(arrow); });
    return 3500;
  };

  Events.TOPIC_SHIFT = function (o) {
    var r = rectOr(o), header = o.header || 90;
    var d = mob('dragon'), y = clamp(r.t - 110, header + 60, H * 0.6), beamY = r.t - 8;
    show(d, W + 300, y, -60);
    d.parts.flapSound = !!o.sound;
    d.body.rotation.y = -PI / 2 + 0.38; d.body.rotation.x = 0.12;
    rim.color.set(0xb04dff); at(0, 3200, function (p) { rim.intensity = E.bump(p) * 1.3; });
    Audio.roar(0.15, 1.9);
    once(900, function () { cue('roar', o.id); shake(2.5, 900, 18); });
    var lastP = 0;
    at(0, 3300, function (p, t) {
      var x = lerp(W + 300, -320, p);
      place(d, x, y + Math.sin(p * PI * 2) * 22, -60);
      d.body.rotation.z = Math.sin(p * PI * 2) * 0.08;
      if (t - lastP > 30) { lastP = t; var m = screenOf(d.parts.mouth); addPart({ k: 'px', x: m.x + rand(-10, 10), y: m.y + rand(-6, 6), vx: rand(20, 80), vy: rand(-30, 30), g: 0, life: rand(500, 900), s: pick([3, 4, 5]), c: pick(['#c04dff', '#e7b6ff', '#7a2bd8', '#ff7ac1']), drag: 0.97 }); }
    });
    // head dips, jaw opens, purple plasma beam → divider
    at(1000, 700, function (p) { d.parts.neckDip = 0.5 * E.bump(p); d.parts.jaw.rotation.x = 0.6 * E.bump(p); d.parts.glow.intensity = 3 * E.bump(p); });
    once(1180, function () {
      var m = screenOf(d.parts.mouth);
      addFx({ k: 'beam', x: clamp(m.x, 0, W), y: beamY, w: 16, life: 1500 });
      Audio.sub808(0, 90, 40, 0.9); Audio.shing(0.05);
      cue('beam', o.id);
    });
    at(3300, 1, function () {}, function () { hide(d); d.parts.flapSound = false; });
    return 3500;
  };

  Events.DRAGON_FLYBY = function (o) {
    var d = mob('dragon'), y = clamp((o.header || 90) + 140, 120, H * 0.5);
    show(d, W + 300, y, -80); d.parts.flapSound = !!o.sound;
    d.body.rotation.y = -PI / 2 + 0.38; d.body.rotation.x = 0.12;
    rim.color.set(0xb04dff); at(0, 3000, function (p) { rim.intensity = E.bump(p) * 1.1; });
    Audio.roar(0.2, 1.6);
    once(800, function () { cue('roar', ''); shake(2, 700, 18); });
    at(0, 3000, function (p) { place(d, lerp(W + 300, -320, p), y + Math.sin(p * PI * 2) * 26, -80); d.parts.jaw.rotation.x = 0.4 * E.bump(clamp((p - 0.25) * 3, 0, 1)); }, function () { hide(d); d.parts.flapSound = false; });
    return 3200;
  };

  Events.CAP_DETECTED = function (o) {
    var r = rectOr(o), cx = (r.l + r.r) / 2, fy = floorY(o);
    var v = mob('villager'), right = (o.side === 'right');
    var fromRight = !right, vx = fromRight ? W - 30 : 30, feet = clamp(r.b + 80, r.b + 40, fy);
    addFx({ k: 'spot', r: r, life: 3500 });
    cue('spot', o.id);
    show(v, vx + (fromRight ? 80 : -80), feet, 20);
    v.body.rotation.y = fromRight ? -0.7 : 0.7;
    at(250, 520, function (p) { place(v, vx + (fromRight ? 80 : -80) * (1 - E.spring(p)), feet, 20); v.body.rotation.z = (fromRight ? 1 : -1) * 0.22 * E.outCubic(p); });
    // squint + head tilt: "Hrmmm"
    at(850, 450, function (p) { var e = E.outCubic(p); v.parts.brow.position.y = 6.6 - 0.8 * e; v.parts.brow.rotation.z = 0.15 * e; v.parts.lids.scale.y = e; v.parts.head.rotation.z = (fromRight ? 1 : -1) * 0.22 * e; });
    once(880, function () { Audio.hrmm(0); });
    for (var i = 0; i < 9; i++) (function (k) {
      once(950 + k * 170, function () { var h = screenOf(v.parts.head); addPart({ k: 'glyph', ch: '?', x: h.x + rand(-18, 18), y: h.y - 30, vx: rand(-14, 14), vy: rand(-70, -45), g: 0, life: 1100, s: rand(16, 24), c: pick(['#ffe36b', '#ffffff', '#ffb3d9']), drag: 1 }); });
    })(i);
    at(1400, 900, function (p) { v.parts.head.rotation.y = Math.sin(p * PI * 3) * 0.3; });
    riseSign(o.sign || '🧢 CAP', clamp(vx + (fromRight ? -90 : 90), 60, W - 60), feet, 1300, 1400);
    aura(o.aura, cx, r.t - 10, 1200);
    at(2900, 450, function (p) { place(v, vx + (fromRight ? 90 : -90) * E.inBack(p), feet, 20); }, function () { hide(v); });
    return 3600;
  };

  Events.RESPECT = function (o) {
    var r = rectOr(o), cx = (r.l + r.r) / 2, fy = floorY(o);
    var g = mob('golem'), right = (o.side === 'right'), fromRight = !right;
    var gx = clamp(fromRight ? r.r + 60 : r.l - 60, 60, W - 60), start = fromRight ? W + 80 : -80, feet = clamp(r.b + 120, r.b + 60, fy);
    show(g, start, feet, 0);
    g.body.rotation.y = fromRight ? -0.8 : 0.8;
    rim.color.set(0xffd36b); at(0, 3400, function (p) { rim.intensity = E.bump(p) * 0.9; });
    at(0, 900, function (p) {
      place(g, lerp(start, gx, E.outCubic(p)), feet - Math.abs(Math.sin(p * PI * 2)) * 4, 0);
      var c = Math.sin(p * PI * 2); g.parts.legR.rotation.x = c * 0.5; g.parts.legL.rotation.x = -c * 0.5; g.parts.armR.rotation.x = -c * 0.35; g.parts.armL.rotation.x = c * 0.35;
    });
    once(0, function () { Audio.clank(0); Audio.clank(0.45); });
    // the offering
    once(900, function () { g.parts.poppy.visible = true; });
    at(900, 600, function (p) {
      var e = E.spring(p);
      g.parts.armR.rotation.x = -1.25 * e; g.parts.legR.rotation.x = 0; g.parts.legL.rotation.x = 0; g.parts.armL.rotation.x = 0;
      g.body.rotation.x = 0.16 + 0.12 * e; g.parts.head.rotation.x = 0.2 * e;
      g.body.rotation.y = lerp(fromRight ? -0.8 : 0.8, fromRight ? -1.2 : 1.2, e);
    });
    once(1350, function () {
      cue('respect', o.id); Audio.sparkle(0);
      var pp = screenOf(g.parts.petals);
      for (var i = 0; i < 12; i++) addPart({ k: 'px', x: pp.x, y: pp.y, vx: rand(-60, 60), vy: rand(-90, -20), g: 60, life: rand(900, 1500), s: pick([3, 4]), c: pick(['#d8261c', '#ff5a4a', '#ffd36b']), drag: 0.98 });
      addFx({ k: 'vignette', c1: 'rgba(255,211,107,0.12)', c2: 'rgba(255,211,107,0.4)', a: 0.6, life: 1800 });
    });
    riseSign(o.sign || '🫡 RESPECT', clamp(gx + (fromRight ? 80 : -80), 60, W - 60), feet, 1450, 1300);
    aura(o.aura, cx, r.t - 10, 1450);
    at(3100, 700, function (p) { place(g, lerp(gx, start, E.inCubic(p)), feet, 0); var c = Math.sin(p * PI * 2); g.parts.legR.rotation.x = c * 0.5; g.parts.legL.rotation.x = -c * 0.5; }, function () { hide(g); });
    return 3900;
  };

  Events.HYPE_LAUGH = function (o) {
    var r = rectOr(o), cx = (r.l + r.r) / 2, cy = (r.t + r.b) / 2;
    var a = mob('allay');
    show(a, W + 40, r.t - 120, 60);
    Audio.giggle(0.1); Audio.giggle(0.9);
    var last = 0;
    at(0, 2600, function (p, t) {
      var ang = p * TAU * 1.5;
      var x = lerp(W + 40, cx, Math.min(1, p * 3)) + Math.sin(ang) * (r.r - r.l) * 0.45 * Math.min(1, p * 3);
      var y = lerp(r.t - 120, cy - 50, Math.min(1, p * 3)) + Math.sin(ang * 2) * 28;
      if (p > 0.82) { x = lerp(x, -60, (p - 0.82) / 0.18); y -= (p - 0.82) * 400; }
      place(a, x, y, 60); a.body.rotation.y = Math.cos(ang) * 0.8; a.body.rotation.z = Math.sin(ang) * 0.3;
      if (t - last > 140) { last = t; addPart({ k: 'glyph', ch: pick(['♪', '♫', '♪']), x: x, y: y, vx: rand(-20, 20), vy: rand(-60, -30), g: 0, life: 900, s: rand(16, 22), c: pick(['#86e0ff', '#ffffff', '#ff7ac1']), drag: 1 }); }
    }, function () { hide(a); });
    once(300, function () { cue('laugh', o.id); });
    popEmoji('😂', cx - 30, r.t - 10, 400, 44, -20, 70);
    popEmoji('😂', cx + 34, r.t - 16, 650, 36, 24, 80);
    popEmoji('💀', cx, r.t - 30, 900, 32, 0, 90);
    aura(o.aura, cx, r.t - 10, 600);
    return 2800;
  };

  Events.EMOTIONAL_SUPPORT = function (o) {
    var r = rectOr(o), cx = (r.l + r.r) / 2;
    var a = mob('allay');
    show(a, -40, r.t - 100, 60);
    Audio.chime(0.2, 1046.5); Audio.chime(0.55, 1318.5);
    at(0, 2600, function (p) {
      var x = lerp(-40, cx, E.outCubic(Math.min(1, p * 2))), y = r.t - 70 + Math.sin(p * TAU * 2) * 10;
      if (p > 0.75) { x = lerp(cx, W + 60, (p - 0.75) / 0.25); y -= (p - 0.75) * 300; }
      place(a, x, y, 60); a.body.rotation.y = 0.5;
    }, function () { hide(a); });
    popEmoji('💙', cx, r.t - 40, 1100, 46, 0, 50);
    once(1200, function () { for (var i = 0; i < 8; i++) addPart({ k: 'glyph', ch: '♥', x: cx + rand(-60, 60), y: r.t, vx: rand(-10, 10), vy: rand(-60, -30), g: 0, life: 1200, s: rand(12, 18), c: pick(['#7fd6ff', '#ff7ac1']), drag: 1 }); });
    addFx({ k: 'vignette', c1: 'rgba(90,216,255,0.10)', c2: 'rgba(90,216,255,0.32)', a: 0.6, life: 2400 });
    return 2800;
  };

  Events.ARGUMENT = function (o) {
    var w = mob('warden'), fy = floorY(o), x = W / 2;
    show(w, x, fy + 120, -60);
    addFx({ k: 'pulse', c: 'rgba(0,30,36,0.85)', period: 900, life: 4200 });
    at(0, 700, function (p) { place(w, x, fy + 120 - 70 * E.outCubic(p), -60); });
    for (var i = 0; i < 4; i++) (function (k) {
      once(500 + k * 900, function () { Audio.heartbeat(0); if (k === 0) cue('heartbeat', o.id); });
      at(500 + k * 900, 500, function (p) { w.parts.glowBoost = 1 + E.bump(p) * 2.6; w.parts.tL.scale.setScalar(1 + E.bump(p) * 0.25); w.parts.tR.scale.set(-(1 + E.bump(p) * 0.25), 1 + E.bump(p) * 0.25, 1); });
    })(i);
    at(3800, 500, function (p) { place(w, x, fy + 50 + 90 * E.inBack(p), -60); }, function () { hide(w); });
    return 4400;
  };

  Events.CHEST_DROP = function (o) {
    var c = mob('chest'), x = W / 2, fy = floorY(o) - 20;
    show(c, x, fy - 200, 20);
    at(0, 450, function (p) { place(c, x, lerp(fy - 200, fy, E.inCubic(p)), 20); });
    once(450, function () { shake(2, 200); Audio.thud(0); burstPixels(x, fy, 12, ['#1b332e', '#2b4a43', '#7a2bd8'], 160, 60); });
    at(450, 200, function (p) { c.root.scale.set(c.S * (1 + E.bump(p) * 0.15), c.S * (1 - E.bump(p) * 0.15), c.S); });
    at(800, 500, function (p) { c.parts.lid.rotation.x = -1.6 * E.spring(p); c.parts.light.intensity = 2.5 * p; });
    once(800, function () { Audio.chest(0); cue('chest', o.id); burstStars(x, fy - 40, 12, ['#b04dff', '#2fe0b4', '#ffffff'], 220); });
    popEmoji(o.emoji || '🎁', x, fy - 50, 950, 48, 0, 90);
    at(2600, 400, function (p) { c.root.scale.setScalar(c.S * (1 - E.inBack(p) * 0.99)); }, function () { hide(c); c.root.scale.setScalar(c.S); });
    return 3100;
  };

  Events.XP_BURST = function (o) {
    var r = rectOr(o), cx = (r.l + r.r) / 2, cy = (r.t + r.b) / 2;
    for (var i = 0; i < 16; i++) addPart({ k: 'orb', x: cx, y: cy, vx: rand(-160, 160), vy: rand(-260, -80), g: 300, life: rand(900, 1400), s: rand(4, 7), drag: 0.98 });
    Audio.xp(0); Audio.xp(0.2); Audio.xp(0.4);
    aura(o.aura, cx, r.t - 10, 200);
    return 1500;
  };

  Events.AURA = function (o) { var r = rectOr(o); aura(o.aura || 50, (r.l + r.r) / 2, r.t - 10, 0); return 1800; };

  Events.VICTORY = function (o) {
    var d = Events.COOL_VIBE(o);
    once(1000, function () { Audio.victory(0); });
    return d;
  };

  // ------------------------------------------------------------------ residents: the cast that LIVES in the chat
  // Separate instances from the reaction cast, so a big reaction never fights over a mob. While a chat
  // is open the Skeleton patrols the top edge of the input bar and the cyber-wolf sits at its left end;
  // cameos (Warden, Allay, Villager) wander through now and then. They react to every message: my
  // messages get an arrow (bubble recoils), incoming ones send a sculk vibration to the wolf.
  // During a big reaction they pop out of the way, then pop straight back.
  var Res = { on: false, built: false, header: 90, input: 0, duck: 0, sk: null, wolf: null, arrow: null, cams: null, cam: null, nextCameo: 0, lastShot: -1e9 };
  var RS = { sk: 0.68, wolf: 0.62, warden: 0.52, allay: 0.8, villager: 0.6 };
  function approach(a, b, k) { return a + (b - a) * Math.min(1, Math.max(0, k)); }
  function resFloor() {
    var f = Res.input > 0 ? Res.input : H - 76;
    return clamp(f, (Res.header || 80) + 140, H - 4) - 1;
  }
  function resBuild() {
    if (Res.built) return;
    Res.built = true;
    var fy = resFloor();
    Res.sk = { m: buildSkeleton(), k: RS.sk, x: W * 0.58, y: fy, dir: -1, state: 'pause', until: 0, tx: W * 0.58, look: 0, phase: 0, shoot: null, born: 0 };
    Res.wolf = { m: buildWolf(), k: RS.wolf, x: 36, y: fy, perkAt: -1e9, lookAt: 0, trickAt: 0, trick: null, born: 0 };
    Res.wolf.m.body.rotation.set(0.12, 0.55, 0);
    Res.arrow = buildArrow();
    Res.cams = { warden: buildWarden(), allay: buildAllay(), villager: buildVillager() };
  }
  function resAll() {
    var a = [];
    if (!Res.built) return a;
    a.push(Res.sk.m.root, Res.wolf.m.root, Res.arrow);
    for (var k in Res.cams) a.push(Res.cams[k].root);
    return a;
  }
  function setResidents(on) {
    if (on === Res.on) return;
    if (on) {
      resBuild();
      Res.on = true;
      var t = now(), fy = resFloor();
      Res.sk.born = t + 160; Res.wolf.born = t;
      Res.sk.y = fy; Res.wolf.y = fy;
      Res.sk.x = clamp(rand(W * 0.4, W * 0.75), 100, W - 56); Res.sk.state = 'pause'; Res.sk.until = t + rand(900, 2200); Res.sk.shoot = null;
      Res.sk.m.reset(); Res.sk.m.body.rotation.y = 0.35;
      Res.sk.m.root.visible = true; Res.wolf.m.root.visible = true;
      Res.wolf.trickAt = t + rand(9000, 16000);
      Res.nextCameo = t + rand(7000, 12000);
      Res.duck = 0;
      once(0, function () { burstPixels(Res.wolf.x, fy - 4, 8, ['#2ef2ff', '#ff2e9a', '#1c1527'], 110, 70); });
      once(160, function () { burstPixels(Res.sk.x, fy - 4, 8, ['#e6e6e6', '#bdbdbd', '#6b6b6b'], 110, 70); });
    } else {
      Res.on = false;
      Res.cam = null;
      if (Res.sk) Res.sk.shoot = null;
      resAll().forEach(function (o) { o.visible = false; });
    }
    kick();
  }
  function popScale(born, t) { return t < born ? 0.001 : clamp(E.spring(clamp((t - born) / 520, 0, 1)), 0.001, 1.4); }

  function stepSkeleton(s, t, dt, fy) {
    var m = s.m, P = m.parts, b = m.body;
    var minX = 100, maxX = W - 56;
    m.idle(t);
    if (s.shoot) { stepShot(s, t, dt); }
    else if (s.state === 'walk') {
      var d = s.tx - s.x, stepPx = 34 * dt;
      if (Math.abs(d) <= stepPx) { s.x = s.tx; s.state = 'pause'; s.until = t + rand(1500, 4600); s.look = pick([-0.7, -0.35, 0, 0.35, 0.7]); }
      else { s.x += (d > 0 ? 1 : -1) * stepPx; s.dir = d > 0 ? 1 : -1; }
      s.phase += dt * 8;
      var c = Math.sin(s.phase);
      P.legR.rotation.x = c * 0.6; P.legL.rotation.x = -c * 0.6;
      P.armR.rotation.x = -c * 0.45; P.armL.rotation.x = c * 0.45;
      b.position.y = Math.abs(Math.cos(s.phase)) * 0.7;
      b.rotation.y = approach(b.rotation.y, s.dir * 1.35, dt * 9);
      P.head.rotation.y = approach(P.head.rotation.y, 0, dt * 6);
    } else {
      [P.legR, P.legL, P.armR, P.armL].forEach(function (o) { o.rotation.x = approach(o.rotation.x, 0, dt * 10); o.rotation.z = approach(o.rotation.z, 0, dt * 10); });
      b.position.y = approach(b.position.y, 0, dt * 10);
      b.rotation.y = approach(b.rotation.y, s.look, dt * 5);
      P.head.rotation.y = Math.sin(t / 780) * 0.4;
      P.head.rotation.x = Math.sin(t / 1300) * 0.08;
      if (t > s.until) {
        var tx = clamp(s.x + rand(-1, 1) * W * 0.45, minX, maxX);
        if (Math.abs(tx - s.x) < 40) tx = s.x > (minX + maxX) / 2 ? minX + rand(0, 40) : maxX - rand(0, 40);
        s.tx = tx; s.state = 'walk';
      }
    }
    s.x = clamp(s.x, minX - 10, maxX + 10);
    s.y = approach(s.y, fy, dt * 16);
  }

  /** The resident Skeleton turns, draws and lands an arrow on a fresh bubble. */
  function stepShot(s, t, dt) {
    var m = s.m, P = m.parts, b = m.body, sh = s.shoot, e = t - sh.start, A = Res.arrow;
    var dir = sh.tx > s.x ? 1 : -1;
    if (e < 260) {
      b.rotation.y = approach(b.rotation.y, dir * 1.25, dt * 14);
      [P.legR, P.legL].forEach(function (o) { o.rotation.x = approach(o.rotation.x, 0, dt * 14); });
      b.position.y = approach(b.position.y, 0, dt * 14);
    } else if (e < 760) {
      var p = E.outCubic((e - 260) / 500);
      P.armL.rotation.x = -1.57 * p - 0.45 * p; P.armR.rotation.x = -1.57 * p - 0.45 * p; P.armR.rotation.z = 0.25 * p;
      P.setDraw(p); P.head.rotation.x = -0.3 * p; P.head.rotation.y = approach(P.head.rotation.y, 0, dt * 10);
      b.rotation.y = dir * 1.25; b.rotation.z = -dir * 0.03 * Math.sin(e / 18) * p;
      if (!sh.creak) { sh.creak = true; Audio.creak(0, 0.45); }
    } else if (!sh.fired) {
      sh.fired = true;
      m.root.updateMatrixWorld(true);
      var bp = screenOf(P.bow); sh.x0 = bp.x; sh.y0 = bp.y;
      P.setDraw(0); Audio.twang(0); Audio.whoosh(0.02, 0.28);
      A.visible = true; A.scale.setScalar(2.1);
      b.rotation.z = 0;
    } else if (e < 1080) {
      var q = (e - 760) / 320;
      var x = lerp(sh.x0, sh.tx, q), y = lerp(sh.y0, sh.ty, q) - Math.sin(q * PI) * 40;
      var q2 = Math.min(1, q + 0.03), nx = lerp(sh.x0, sh.tx, q2), ny = lerp(sh.y0, sh.ty, q2) - Math.sin(q2 * PI) * 40;
      A.position.copy(world(x, y, 40)); A.rotation.set(0, 0, Math.atan2(-(ny - y), nx - x));
      if (t - (sh.trail || 0) > 14) { sh.trail = t; addPart({ k: 'trail', x: x, y: y, vx: 0, vy: 0, g: 0, life: 320, s: 4, c: '#8ff7ff', drag: 1 }); }
      P.armR.rotation.x = -2.02 + 0.4 * E.bump(Math.min(1, (e - 760) / 140));
    } else if (!sh.hit) {
      sh.hit = true;
      A.position.copy(world(sh.tx, sh.ty, 40));
      cue(sh.tx < s.x ? 'hitL' : 'hitR', sh.id); Audio.thud(0);
      burstPixels(sh.tx, sh.ty, 12, ['#ffffff', '#d8d8d8', '#8ff7ff'], 150, 40);
      sh.rest = A.rotation.z;
    } else if (e < 1900) {
      var w = (e - 1080) / 820;
      A.rotation.z = sh.rest + Math.sin(w * 40) * 0.16 * (1 - w);
      P.armL.rotation.x = lerp(-2.02, 0, E.outCubic(Math.min(1, w * 1.6))); P.armR.rotation.x = lerp(-2.02, 0, E.outCubic(Math.min(1, w * 1.6))); P.armR.rotation.z = 0;
      P.head.rotation.x = lerp(-0.3, 0, w); P.head.rotation.z = Math.sin(w * TAU) * 0.15;
    } else if (e < 2200) {
      A.scale.setScalar(2.1 * Math.max(0.001, 1 - E.inBack((e - 1900) / 300)));
    } else {
      A.visible = false; s.shoot = null; s.state = 'pause'; s.until = t + rand(1200, 3000); s.look = dir * 0.4;
      P.head.rotation.z = 0;
    }
  }

  function stepWolf(w, t, dt, fy) {
    var m = w.m, P = m.parts, b = m.body;
    m.idle(t);
    var perk = clamp(1 - (t - w.perkAt) / 900, 0, 1);
    var look = clamp(w.lookAt, -1, 1);
    P.head.rotation.y = approach(P.head.rotation.y, perk > 0 ? look * 0.7 : Math.sin(t / 2100) * 0.35, dt * 8);
    P.head.rotation.x = approach(P.head.rotation.x, perk > 0 ? -0.35 * E.bump(Math.min(1, (t - w.perkAt) / 600)) : 0, dt * 10);
    b.position.y = perk > 0 ? Math.abs(Math.sin(clamp((t - w.perkAt) / 380, 0, 1) * PI)) * 3 : approach(b.position.y, 0, dt * 10);
    if (perk > 0) P.tail.rotation.z = Math.sin(t / 55) * 0.8;
    // little tricks so it never feels frozen: head tilt, happy spin
    if (!w.trick && t > w.trickAt && !(Res.sk && Res.sk.shoot)) { w.trick = { k: pick(['tilt', 'spin', 'tilt']), s: t }; }
    if (w.trick) {
      var q = (t - w.trick.s) / (w.trick.k === 'spin' ? 900 : 1400);
      if (q >= 1) { w.trick = null; w.trickAt = t + rand(12000, 24000); b.rotation.y = 0.55; P.head.rotation.z = 0; }
      else if (w.trick.k === 'tilt') { P.head.rotation.z = Math.sin(q * PI) * 0.4 * (q < 0.5 ? 1 : -1); }
      else { b.rotation.y = 0.55 + E.inOut(q) * TAU; b.position.y = Math.sin(q * PI) * 5; }
    }
    w.y = approach(w.y, fy, dt * 16);
  }

  function startCameo(kind, t, reason) {
    if (!Res.on || Res.cam || t < busyUntil) return false;
    var m = Res.cams[kind]; if (!m) return false;
    var fromRight = kind === 'warden' ? true : Math.random() < 0.5;
    m.reset(); m.root.visible = true;
    var c = { kind: kind, m: m, s: t, fromRight: fromRight, reason: reason || '' };
    if (kind === 'warden') c.dur = 6200; else if (kind === 'allay') c.dur = 6000; else c.dur = 8200;
    Res.cam = c;
    if (kind === 'warden') Audio.creak(0.1, 0.6);
    return true;
  }

  function stepCameo(c, t, dt, fy) {
    var m = c.m, P = m.parts, b = m.body, e = t - c.s, q = e / c.dur, k = RS[c.kind], fr = c.fromRight;
    if (q >= 1) { m.root.visible = false; Res.cam = null; return; }
    m.idle(t);
    var off = fr ? W + 60 : -60;
    if (c.kind === 'warden') {
      // heavy walk in from the edge, sniff the chat with the soul-core pulsing, walk back out
      var stand = W - 64, x;
      if (e < 1700) { var p = E.outCubic(e / 1700); x = lerp(off, stand, p); var cy = Math.sin(e / 1700 * PI * 3); P.legR.rotation.x = cy * 0.45; P.legL.rotation.x = -cy * 0.45; P.armR.rotation.x = -cy * 0.25; P.armL.rotation.x = cy * 0.25; b.rotation.y = -1.0; }
      else if (e < c.dur - 1700) {
        x = stand; [P.legR, P.legL, P.armR, P.armL].forEach(function (o) { o.rotation.x = approach(o.rotation.x, 0, dt * 8); });
        b.rotation.y = approach(b.rotation.y, -0.35, dt * 4);
        var se = e - 1700;
        P.head.rotation.x = -0.12 + Math.sin(se / 260) * 0.08; P.head.rotation.y = Math.sin(se / 700) * 0.4;
        var beat = Math.pow(Math.max(0, Math.sin(se / 1000 * PI * 1.3)), 10);
        P.glowBoost = 1 + beat * 2.4; P.tL.scale.setScalar(1 + beat * 0.25); P.tR.scale.set(-(1 + beat * 0.25), 1 + beat * 0.25, 1);
        if (!c.beat && se > 500) { c.beat = true; Audio.heartbeat(0); if (c.reason === 'mention') { var hp = screenOf(P.chest); addFx({ k: 'ring', x: hp.x, y: hp.y, maxR: 90, w: 3, c: '#2ef2ff', life: 900 }); } }
      } else { var p2 = E.inCubic((e - (c.dur - 1700)) / 1700); x = lerp(stand, off, p2); var cy2 = Math.sin(p2 * PI * 3); P.legR.rotation.x = cy2 * 0.45; P.legL.rotation.x = -cy2 * 0.45; b.rotation.y = approach(b.rotation.y, 1.2, dt * 6); P.glowBoost = 1; }
      place(m, x, fy, -30);
    } else if (c.kind === 'allay') {
      var ax = lerp(fr ? W + 40 : -40, fr ? -40 : W + 40, q);
      var top = (Res.header || 90) + 40, low = fy - 110;
      var ay = lerp(top, Math.max(top + 10, low), 0.55 + Math.sin(q * TAU * 1.5) * 0.35);
      place(m, ax, ay, 60);
      b.rotation.y = (fr ? -1 : 1) * 0.7 + Math.sin(e / 400) * 0.3; b.rotation.z = Math.sin(e / 300) * 0.15;
      if (t - (c.note || 0) > 420) { c.note = t; addPart({ k: 'glyph', ch: pick(['♪', '♫']), x: ax, y: ay - 10, vx: rand(-12, 12), vy: rand(-40, -24), g: 0, life: 900, s: rand(13, 17), c: pick(['#86e0ff', '#ffffff', '#ff7ac1']), drag: 1 }); }
      if (!c.chime && q > 0.35) { c.chime = true; Audio.chime(0, 1318.5); }
    } else {
      // villager strolls across the floor, stops mid-way: "Hrmm", shakes its head at the chat
      var mid = W * (fr ? 0.62 : 0.38), vx;
      var walkIn = c.dur * 0.38, pauseEnd = c.dur * 0.62;
      if (e < walkIn) { vx = lerp(off, mid, e / walkIn); b.rotation.y = fr ? -1.3 : 1.3; b.position.y = Math.abs(Math.sin(e / 160)) * 0.8; b.rotation.z = Math.sin(e / 160) * 0.05; }
      else if (e < pauseEnd) {
        vx = mid; b.position.y = 0; b.rotation.z = 0; b.rotation.y = approach(b.rotation.y, 0, dt * 5);
        var pe = (e - walkIn) / (pauseEnd - walkIn);
        P.head.rotation.y = Math.sin(pe * PI * 3) * 0.35; P.lids.scale.y = 0.6 * E.bump(pe); P.brow.position.y = 6.6 - 0.6 * E.bump(pe);
        if (!c.hrmm && pe > 0.15) { c.hrmm = true; Audio.hrmm(0); var hp2 = screenOf(P.head); addPart({ k: 'glyph', ch: '?', x: hp2.x, y: hp2.y - 18, vx: 0, vy: -40, g: 0, life: 1000, s: 18, c: '#ffe36b', drag: 1 }); }
      } else { var p3 = (e - pauseEnd) / (c.dur - pauseEnd); vx = lerp(mid, fr ? -60 : W + 60, p3); b.rotation.y = fr ? -1.3 : 1.3; b.position.y = Math.abs(Math.sin(e / 160)) * 0.8; P.head.rotation.y = 0; }
      place(m, vx, fy, -12);
    }
    var pop = clamp(Math.min(1, e / 260) * Math.min(1, (c.dur - e) / 260), 0.001, 1);
    if (c.kind === 'allay') m.root.scale.setScalar(m.S * k * Math.max(0.001, pop * (1 - Res.duck)));
    else m.root.scale.setScalar(m.S * k * Math.max(0.001, 1 - Res.duck));
  }

  function stepResidents(t, dt) {
    if (!Res.on || !Res.built) return false;
    var fy = resFloor();
    var reacting = t < busyUntil;
    Res.duck = approach(Res.duck, reacting ? 1 : 0, dt * (reacting ? 12 : 7));
    if (reacting && Res.cam) { Res.cam.m.root.visible = false; Res.cam = null; }
    if (reacting && Res.sk.shoot) { Res.arrow.visible = false; Res.sk.shoot = null; }
    stepSkeleton(Res.sk, t, dt, fy);
    stepWolf(Res.wolf, t, dt, fy);
    var sk = Res.sk, wf = Res.wolf, hide = Res.duck > 0.98;
    sk.m.root.visible = !hide; wf.m.root.visible = !hide;
    place(sk.m, sk.x, sk.y, 20); place(wf.m, wf.x, wf.y, 30);
    sk.m.root.scale.setScalar(sk.m.S * sk.k * popScale(sk.born, t) * Math.max(0.001, 1 - Res.duck));
    wf.m.root.scale.setScalar(wf.m.S * wf.k * popScale(wf.born, t) * Math.max(0.001, 1 - Res.duck));
    if (Res.cam) stepCameo(Res.cam, t, dt, fy);
    else if (t > Res.nextCameo) {
      var r = Math.random(), kind = r < 0.4 ? 'allay' : (r < 0.7 ? 'villager' : 'warden');
      if (startCameo(kind, t, 'idle')) Res.nextCameo = t + rand(32000, 70000);
      else Res.nextCameo = t + 4000;
    }
    return true;
  }

  /** A message landed: mine → arrow at the bubble; theirs → sculk vibration to the wolf (+ Warden on @mention). */
  function residentPing(o) {
    if (!Res.on || !Res.built) return;
    var t = now();
    if (t < busyUntil) return;
    var r = o.rect && o.rect.r > o.rect.l && o.rect.b > o.rect.t ? o.rect : null;
    var fy = resFloor();
    if (o.k === 'mine') {
      if (!r || Res.sk.shoot || t - Res.lastShot < 4500 || Res.duck > 0.05) return;
      if (r.b > fy - 8 || r.t < (Res.header || 0)) return;
      Res.lastShot = t;
      var tx = clamp(r.l + Math.min(18, (r.r - r.l) * 0.2), 8, W - 8), ty = clamp(r.b - Math.min(14, (r.b - r.t) * 0.35), 0, fy - 30);
      Res.sk.shoot = { start: t, id: o.id || '', tx: tx, ty: ty, fired: false, hit: false };
      Res.sk.state = 'shoot';
    } else {
      var w = Res.wolf;
      w.perkAt = t;
      var src = r ? { x: Math.min(r.r, (r.l + r.r) / 2), y: (r.t + r.b) / 2 } : { x: W * 0.3, y: fy - 120 };
      w.lookAt = clamp((src.x - w.x) / (W * 0.5), -1, 1);
      // sculk vibration: a cyan pulse rides from the bubble down to the wolf
      var wx = w.x, wy = fy - 22, n = 7;
      for (var i = 0; i < n; i++) {
        var f = i / (n - 1);
        addPart({ k: 'trail', x: src.x, y: src.y, vx: (wx - src.x) * 2.2, vy: (wy - src.y) * 2.2, g: 0, life: 440 - i * 18, s: 5 - i * 0.4, c: i % 2 ? '#7ffbff' : '#2ef2ff', drag: 1 });
      }
      addFx({ k: 'ring', x: src.x, y: src.y, maxR: 34, w: 2, c: '#2ef2ff', life: 520 });
      addFx({ k: 'ring', x: wx, y: wy, maxR: 44, w: 3, c: '#2ef2ff', life: 620, delay: 430 });
      if (o.k === 'mention') startCameo('warden', t, 'mention');
      else if (!Res.cam && Math.random() < 0.12) startCameo(Math.random() < 0.5 ? 'warden' : 'allay', t, 'msg');
    }
    kick();
  }

  // ------------------------------------------------------------------ loop
  var running = false, lastT = 0, idleSince = 0, idleTold = true;
  function kick() { if (!running) { running = true; lastT = now(); idleTold = false; requestAnimationFrame(frame); } }
  function frame(t) {
    var dt = Math.min(0.05, (t - lastT) / 1000); lastT = t;
    var tn = now();
    for (var i = 0; i < tasks.length; i++) {
      var k = tasks[i];
      if (tn < k.s) continue;
      var p = Math.min(1, (tn - k.s) / k.d);
      try { k.fn(p, tn); } catch (e) { log('task: ' + e); }
      if (p >= 1) { k.done = true; if (k.end) { try { k.end(); } catch (e2) { log('end: ' + e2); } } }
    }
    for (var j = tasks.length - 1; j >= 0; j--) if (tasks[j].done) tasks.splice(j, 1);
    active.forEach(function (m) { if (m.idle && (m.root ? m.root.visible : m.visible)) { try { m.idle(tn); } catch (e) {} } });
    var resLive = false;
    try { resLive = stepResidents(tn, dt); } catch (e) { log('residents: ' + (e && e.stack || e)); }
    stepFx(tn); stepParts(tn, dt); stepShake(tn);
    if (ok3d) renderer.render(scene, camera);
    var busy = tasks.length || parts.length || fxs.length || shakes.length || active.size || resLive;
    if (busy) { idleSince = tn; requestAnimationFrame(frame); return; }
    if (tn - idleSince < 250) { requestAnimationFrame(frame); return; }
    running = false;
    transient.forEach(function (o) { if (o.parent) o.parent.remove(o); disposeTree(o); }); transient.length = 0;
    if (ok3d) renderer.render(scene, camera);
    bx.clearRect(0, 0, W, H); fx.clearRect(0, 0, W, H);
    if (!idleTold) { idleTold = true; try { Bridge.idle(); } catch (e) {} }
  }

  window.addEventListener('resize', function () { resize(); kick(); });

  // ------------------------------------------------------------------ public API
  var queue = [], busyUntil = 0;
  window.Mobs = {
    play: function (json) {
      var o = typeof json === 'string' ? JSON.parse(json) : json;
      if (o.w && o.h) { if (Math.abs(o.w - W) > 2 || Math.abs(o.h - H) > 2) { W = o.w; H = o.h; resize(); } }
      Audio.setOn(o.sound !== false);
      var fn = Events[o.ev];
      if (!fn) { log('unknown event ' + o.ev); return 0; }
      // A new reaction interrupts the previous one cleanly (no stacking chaos on screen).
      if (now() < busyUntil && !o.stack) clearAll();
      var d = 0;
      try { d = fn(o) || 2000; } catch (e) { log('play ' + o.ev + ': ' + (e && e.stack || e)); }
      busyUntil = now() + d;
      kick();
      return d;
    },
    prewarm: function () {
      var names = ['wolf', 'shades', 'warden', 'skeleton', 'arrow', 'dragon', 'villager', 'golem', 'allay', 'chest'];
      var i = 0;
      (function next() {
        if (i >= names.length) {
          try { resBuild(); } catch (e) { log('resBuild: ' + e); }
          if (ok3d) {
            // compile every shader once, off-screen, so the first reaction has zero hitch
            names.forEach(function (n) { var m = M[n]; if (m) { var o = m.root || m; o.visible = true; o.position.set(0, -H * 4, 0); } });
            try { renderer.compile(scene, camera); renderer.render(scene, camera); } catch (e) {}
            names.forEach(function (n) { var m = M[n]; if (m) (m.root || m).visible = false; });
            renderer.render(scene, camera);
          }
          try { Bridge.ready(); } catch (e) {}
          return;
        }
        mob(names[i++]);
        setTimeout(next, 0);
      })();
    },
    unlockAudio: function () { Audio.unlock(); },
    /** Chat layout + resident switch: {w,h,header,input,sound,residents}. Safe to call every frame. */
    layout: function (json) {
      var o = typeof json === 'string' ? JSON.parse(json) : json;
      if (o.w && o.h) { if (Math.abs(o.w - W) > 2 || Math.abs(o.h - H) > 2) { W = o.w; H = o.h; resize(); } }
      if (o.header > 0) Res.header = o.header;
      if (o.input > 0) Res.input = o.input;
      if ('sound' in o) Audio.setOn(o.sound !== false);
      if ('residents' in o) setResidents(!!o.residents);
      if (o.arrow && /^#[0-9a-fA-F]{6}$/.test(o.arrow)) { ArrowGlow.hex = o.arrow; if (ArrowGlow.m) ArrowGlow.m.color.set(o.arrow); }
      kick();
    },
    /** A message landed: {k:'mine'|'theirs'|'mention', id, rect}. */
    ping: function (json) {
      var o = typeof json === 'string' ? JSON.parse(json) : json;
      try { residentPing(o); } catch (e) { log('ping: ' + e); }
    },
    cameo: function (kind) { return startCameo(kind || 'allay', now(), 'manual'); },
    clear: function () { clearAll(); kick(); },
    events: function () { return Object.keys(Events).join(','); }
  };

  resize();
  setTimeout(function () { window.Mobs.prewarm(); }, 30);
})();
