/*
 * 🎬 SIEGE CINEMA — real-time 9:16 cutscenes inside the mobs3d WebView (no video files).
 *
 * The chat dissolves into pixels, letterbox bars slide in and a fully 3D set takes the whole screen:
 * Entity 303 hunts the Skeleton, Herobrine brings the Dragon down, a villain beats up the Player Twin
 * when your HP breaks, the squad's micro-cuts… then the chat reassembles.
 *
 *  - Same renderer + same VoxKit rigs as the battle (one WebView, ~0 MB of assets).
 *  - Every cutscene is a SEED: kind × move × set × sky × camera grammar → 100 000+ combinations, and
 *    every phone in the room builds the identical cut from the same seed.
 *  - Whoever is speaking (Groq / backup voices, played by voice.js) gets viseme lip-sync, a face
 *    close-up during the talk phase and word-by-word subtitles. Shots stretch to fit the voice.
 *  - Light: 2 draw calls per set (instanced), pooled FX, pixel ratio ≤ 1.25 in cinema, automatic
 *    quality drop when a frame takes longer than 22 ms. Tap anywhere = skip (Kotlin forwards it).
 *
 * Kotlin → window.Cinema.cmd({op:'play', kind, seed, a, b, title, text, name, big, talk, twin, hpFrom, hpTo, hpMax})
 *          window.Cinema.cmd({op:'skip'|'stop'|'reset'})
 * JS → MobBridge cues 'cinemaStart' / 'cinemaEnd' (id = kind).
 */
(function () {
  'use strict';
  var K = window.Mobs && window.Mobs._k, VK = window.VoxKit;
  if (!K || !VK) return;
  var T = K.THREE, P = VK.pose, E = VK.ease, HS = VK.hash, PI = Math.PI;
  function cl(t) { return t < 0 ? 0 : t > 1 ? 1 : t; }
  function lerp(a, b, t) { return a + (b - a) * t; }
  function seg(k, a, b) { return cl((k - a) / (b - a)); }
  function log(m) { try { K.log('cinema: ' + m); } catch (e) {} }
  function sfx(name, a, b, c) { try { var A = K.Audio; if (A && typeof A[name] === 'function') A[name](a || 0, b, c); } catch (e) {} }
  function rngOf(seed) { var s = (seed >>> 0) || 1; return function () { s = (s * 1664525 + 1013904223) >>> 0; return s / 4294967296; }; }
  function pickR(r, arr) { return arr[Math.floor(r() * arr.length) % arr.length]; }

  // ================================================================== scene, camera, lights, sky
  var cs = new T.Scene();
  cs.background = new T.Color(0x05060a);
  cs.fog = new T.Fog(0x05060a, 8, 60);
  var cam = new T.PerspectiveCamera(50, 0.5, 0.1, 320);
  var hemi = new T.HemisphereLight(0xbfd6ff, 0x30281f, 1.0); cs.add(hemi);
  var sun = new T.DirectionalLight(0xffe2b8, 1.5); sun.position.set(-6, 10, 6); cs.add(sun);
  var flashL = new T.PointLight(0xdff6ff, 0, 30, 1.6); cs.add(flashL);
  var skyU = { uTop: { value: new T.Color() }, uMid: { value: new T.Color() }, uBot: { value: new T.Color() } };
  var sky = new T.Mesh(new T.SphereGeometry(160, 16, 10), new T.ShaderMaterial({
    uniforms: skyU, side: T.BackSide, depthWrite: false, fog: false,
    vertexShader: 'varying vec3 vD; void main(){ vD = position; gl_Position = projectionMatrix * modelViewMatrix * vec4(position,1.0); }',
    fragmentShader: 'uniform vec3 uTop; uniform vec3 uMid; uniform vec3 uBot; varying vec3 vD;' +
      'void main(){ float h = normalize(vD).y; vec3 c = h > 0.0 ? mix(uMid, uTop, pow(h, 0.6)) : mix(uMid, uBot, pow(-h, 0.5)); gl_FragColor = vec4(c, 1.0); }'
  }));
  sky.renderOrder = -10; cs.add(sky);
  var moon = new T.Mesh(new T.SphereGeometry(6, 14, 10), new T.MeshBasicMaterial({ color: 0xff3030, fog: false }));
  moon.position.set(-40, 55, -110); moon.visible = false; cs.add(moon);
  var fx = VK.Fx(cs, K.lowEnd() ? 220 : 380);
  fx.floor = function () { return 0.02; };

  // ================================================================== 2D overlay (letterbox, subtitles, titles, dissolve)
  var ov = document.createElement('canvas');
  ov.id = 'cin';
  ov.style.cssText = 'position:fixed;left:0;top:0;width:100%;height:100%;pointer-events:none;z-index:6;display:none';
  (document.getElementById('stage') || document.body).appendChild(ov);
  var g2 = ov.getContext ? ov.getContext('2d') : null;
  var OVR = 1;
  function W() { return K.W() || 360; }
  function H() { return K.H() || 760; }
  function sizeOverlay() {
    OVR = Math.min(window.devicePixelRatio || 1, 2);
    ov.width = Math.round(W() * OVR); ov.height = Math.round(H() * OVR);
    if (g2 && g2.setTransform) g2.setTransform(OVR, 0, 0, OVR, 0, 0);
    cam.aspect = W() / H(); cam.updateProjectionMatrix();
  }

  // ================================================================== sets (2 instanced draw calls each)
  var BOX = new T.BoxGeometry(1, 1, 1);
  var SETS = {
    deepdark: { sky: [0x05080c, 0x0b1a20, 0x020304], fog: [0x061014, 6, 42], hemi: [0x3fa7b5, 0x0a0f12, 0.75], sun: [0x7fe8ff, 0.55],
      ground: [0x1d2329, 0x262d33, 0x15191d, 0x20282d], amb: 'spores' },
    nether: { sky: [0x2a0505, 0x7a1d0a, 0x1a0302], fog: [0x5a1408, 8, 48], hemi: [0xff8a5a, 0x2a0a05, 0.9], sun: [0xffa060, 1.1],
      ground: [0x6b1f1f, 0x7d2626, 0x5a1818, 0x732222], amb: 'ash' },
    end: { sky: [0x1a0730, 0x2a0f3d, 0x05010a], fog: [0x1c0b2c, 12, 70], hemi: [0xc9a8ff, 0x201830, 0.85], sun: [0xf5e9ff, 1.0],
      ground: [0xdfdba0, 0xd4cf92, 0xe6e2ae, 0xcfc98a], amb: 'stars' },
    village: { sky: [0x3b5fa8, 0xf2a15c, 0xf7c77e], fog: [0xe9a77a, 14, 70], hemi: [0xbfd6ff, 0x4a5a2a, 1.0], sun: [0xffd7a0, 1.6],
      ground: [0x4f9a3a, 0x5aa843, 0x468a33, 0x57a03f], amb: 'none' },
    rooftop: { sky: [0x070a1c, 0x1b2550, 0x0a0c18], fog: [0x10152c, 14, 80], hemi: [0x8fa8ff, 0x1a1a22, 0.8], sun: [0xbfd0ff, 0.9],
      ground: [0x4a4f5a, 0x555b66, 0x40444e, 0x4e535e], amb: 'none' },
    desert: { sky: [0x4a7fd0, 0xf5c27a, 0xf7d9a0], fog: [0xf0cf98, 16, 80], hemi: [0xfff0d0, 0x8a6a3a, 1.05], sun: [0xfff0c8, 1.8],
      ground: [0xe3c98a, 0xd9bd7a, 0xead39a, 0xdcc283], amb: 'dust' },
    ocean: { sky: [0x0a3a4a, 0x1d6f7a, 0x041a20], fog: [0x13525a, 5, 36], hemi: [0x8ff0e6, 0x0c2a2c, 0.95], sun: [0xc8fff4, 0.9],
      ground: [0x3d8f86, 0x4aa59a, 0x2f7a72, 0x43998f], amb: 'bubbles' },
    phone: { sky: [0x12051f, 0x3a0d4a, 0x05020a], fog: [0x1a0826, 10, 60], hemi: [0xff9ad8, 0x10081a, 0.85], sun: [0xc9f3ff, 0.9],
      ground: [0x15101f, 0x1a1428, 0x120d1a, 0x18122a], amb: 'pixels' }
  };
  var SET_NAMES = Object.keys(SETS);
  var built = {}, builtOrder = [];
  function buildSet(name) {
    if (built[name]) return built[name];
    var D = SETS[name], r = rngOf(name.length * 977 + name.charCodeAt(0) * 31);
    var solid = [], glow = [];
    function S(x, y, z, sx, sy, sz, c) { solid.push([x, y, z, sx, sy, sz, c]); }
    function G(x, y, z, sx, sy, sz, c) { glow.push([x, y, z, sx, sy, sz, c]); }
    // terrain: a flat 9 m arena, rolling blocks around it
    var step = 1.5;
    for (var i = -8; i <= 8; i++) for (var j = -8; j <= 8; j++) {
      var x = i * step, z = j * step, d = Math.hypot(x, z * 1.15);
      var h = d < 5.5 ? 0 : Math.floor((d - 5.5) * 0.45 + r() * 1.6) * 0.5;
      if (name === 'end' && d > 13) continue; // floating island edge
      if (name === 'rooftop' && d > 9.5) continue; // roof edge → city below
      var c = D.ground[Math.floor(r() * D.ground.length)];
      S(x, h - 1, z, step, 2, step, c);
    }
    var k;
    if (name === 'deepdark') {
      for (k = 0; k < 14; k++) { var a = r() * PI * 2, rr = 6 + r() * 6; S(Math.cos(a) * rr, 7 - r() * 2, Math.sin(a) * rr, 0.8, 4 + r() * 4, 0.8, 0x262d33); }
      for (k = 0; k < 26; k++) { var a2 = r() * PI * 2, r2 = 2 + r() * 9; G(Math.cos(a2) * r2, 0.02, Math.sin(a2) * r2, 0.6 + r(), 0.06, 0.6 + r(), 0x2ef2e2); }
      for (k = 0; k < 6; k++) { var a3 = r() * PI * 2; S(Math.cos(a3) * 7, 0.6, Math.sin(a3) * 7, 0.9, 1.2, 0.9, 0x0f2a30); G(Math.cos(a3) * 7, 1.25, Math.sin(a3) * 7, 0.5, 0.12, 0.5, 0x7ff6ff); }
    } else if (name === 'nether') {
      for (k = 0; k < 9; k++) { var b = r() * PI * 2, br = 6.5 + r() * 5; S(Math.cos(b) * br, 2.5, Math.sin(b) * br, 1.2, 5 + r() * 5, 1.2, 0x2a2a30); }
      for (k = 0; k < 7; k++) { var b2 = r() * PI * 2, b2r = 6 + r() * 7; G(Math.cos(b2) * b2r, 0.03, Math.sin(b2) * b2r, 2 + r() * 2, 0.05, 2 + r() * 2, r() < 0.5 ? 0xff6a1a : 0xffa02a); }
      for (k = 0; k < 4; k++) G(-10 + k * 6, 6 + r() * 3, -14, 0.5, 9, 0.5, 0xff7a20);
    } else if (name === 'end') {
      for (k = 0; k < 8; k++) { var e = k / 8 * PI * 2 + 0.3, er = 9 + (k % 2) * 2.5, eh = 7 + (k % 3) * 3; S(Math.cos(e) * er, eh / 2, Math.sin(e) * er, 1.6, eh, 1.6, 0x140c1f); G(Math.cos(e) * er, eh + 0.6, Math.sin(e) * er, 0.6, 0.6, 0.6, 0xff6adf); }
      for (k = 0; k < 70; k++) { var sa = r() * PI * 2, sh = 10 + r() * 60, sr = 70 + r() * 30; G(Math.cos(sa) * sr, sh, Math.sin(sa) * sr, 0.35, 0.35, 0.35, 0xffffff); }
    } else if (name === 'village') {
      [[-8, -7], [7, -8], [-10, 4], [10, 3], [0, -11]].forEach(function (p, n) {
        S(p[0], 1.4, p[1], 3.2, 2.8, 3, 0xa5814e); S(p[0], 3.2, p[1], 3.6, 0.8, 3.4, 0x5b3a1e); S(p[0], 3.8, p[1], 2.4, 0.6, 2.2, 0x5b3a1e);
        G(p[0] + 0.9, 1.6, p[1] + 1.52, 0.6, 0.6, 0.04, 0xffd27a);
      });
      for (k = 0; k < 10; k++) S(-1.2 + (k % 2) * 2.4, -0.48, -10 + k * 2, 1.2, 1, 2, 0x8b6a3e);
      for (k = 0; k < 7; k++) { var ta = r() * PI * 2, tr = 12 + r() * 4; S(Math.cos(ta) * tr, 1.5, Math.sin(ta) * tr, 0.5, 3, 0.5, 0x6b4a2e); S(Math.cos(ta) * tr, 3.6, Math.sin(ta) * tr, 2.4, 2, 2.4, 0x3f7f2a); }
    } else if (name === 'rooftop') {
      S(4, 0.5, -4, 1.6, 1, 1.2, 0x6a707c); S(-5, 0.6, -3, 1.2, 1.2, 1.2, 0x6a707c); S(-3, 2.5, -7, 0.15, 5, 0.15, 0x888888); G(-3, 5.1, -7, 0.25, 0.25, 0.25, 0xff3040);
      for (k = 0; k < 26; k++) {
        var ca = -PI * 0.95 + r() * PI * 0.9, cr = 22 + r() * 30, ch = 8 + r() * 26, cx = Math.cos(ca) * cr, cz = Math.sin(ca) * cr;
        S(cx, ch / 2 - 14, cz, 4 + r() * 4, ch, 4 + r() * 4, r() < 0.5 ? 0x1c2238 : 0x232a44);
        for (var wv = 0; wv < 4; wv++) G(cx + (r() - 0.5) * 3, -14 + ch * (0.3 + r() * 0.65), cz + 2.3, 0.5, 0.35, 0.05, r() < 0.7 ? 0xffd27a : 0x7fd8ff);
      }
    } else if (name === 'desert') {
      for (k = 0; k < 5; k++) S(0, k * 1.2 + 0.6, -16, 14 - k * 2.6, 1.2, 10 - k * 1.8, 0xd8b26a);
      for (k = 0; k < 8; k++) { var da = r() * PI * 2, dr = 8 + r() * 6; S(Math.cos(da) * dr, 1.1, Math.sin(da) * dr, 0.5, 2.2, 0.5, 0x3f8f3a); }
      G(0, 6.7, -16, 0.6, 0.6, 0.6, 0x7fe8ff);
    } else if (name === 'ocean') {
      for (k = 0; k < 10; k++) { var oa = k / 10 * PI * 2, orr = 9; S(Math.cos(oa) * orr, 3, Math.sin(oa) * orr, 1.4, 6, 1.4, 0x2f7a72); G(Math.cos(oa) * orr, 6.3, Math.sin(oa) * orr, 1, 0.6, 1, 0xcfeee6); }
      for (k = 0; k < 14; k++) { var ka = r() * PI * 2, kr = 3 + r() * 9; S(Math.cos(ka) * kr, 0.5 + r(), Math.sin(ka) * kr, 0.15, 1 + r() * 2, 0.15, 0x2c6e2a); }
    } else if (name === 'phone') {
      for (k = -8; k <= 8; k++) { G(k * 1.5, 0.01, 0, 0.04, 0.02, 24, 0x7a2cff); G(0, 0.01, k * 1.5, 24, 0.02, 0.04, 0x7a2cff); }
      for (k = 0; k < 16; k++) {
        var pa = r() * PI * 2, pr = 6 + r() * 8, ph = 1.5 + r() * 6, pw = 1.6 + r() * 2.2, pc = r() < 0.5 ? 0xff4fa3 : 0x2ef2ff;
        S(Math.cos(pa) * pr, ph, Math.sin(pa) * pr, pw, 0.7, 0.2, 0x241a33);
        G(Math.cos(pa) * pr - pw * 0.1, ph + 0.12, Math.sin(pa) * pr + 0.11, pw * 0.7, 0.08, 0.02, 0xffffff);
        G(Math.cos(pa) * pr - pw * 0.2, ph - 0.12, Math.sin(pa) * pr + 0.11, pw * 0.5, 0.08, 0.02, pc);
      }
    }
    function inst(list, mat) {
      var m = new T.InstancedMesh(BOX, mat, Math.max(1, list.length)), m4 = new T.Matrix4(), q = new T.Quaternion(), p = new T.Vector3(), s = new T.Vector3(), col = new T.Color();
      for (var n = 0; n < list.length; n++) { var o = list[n]; m4.compose(p.set(o[0], o[1], o[2]), q, s.set(o[3], o[4], o[5])); m.setMatrixAt(n, m4); m.setColorAt(n, col.set(o[6])); }
      m.count = list.length; m.instanceMatrix.needsUpdate = true; if (m.instanceColor) m.instanceColor.needsUpdate = true;
      return m;
    }
    var grp = new T.Group();
    grp.add(inst(solid, new T.MeshLambertMaterial({ color: 0xffffff })));
    if (glow.length) grp.add(inst(glow, new T.MeshBasicMaterial({ color: 0xffffff, toneMapped: false, fog: name !== 'end' })));
    grp.visible = false; cs.add(grp);
    // camera collision boxes: every solid block that pokes above the arena floor
    var boxes = [];
    solid.forEach(function (o) { if (o[1] + o[4] / 2 > 0.05) boxes.push([o[0] - o[3] / 2, o[1] - o[4] / 2, o[2] - o[5] / 2, o[0] + o[3] / 2, o[1] + o[4] / 2, o[2] + o[5] / 2]); });
    built[name] = { g: grp, d: D, boxes: boxes };
    builtOrder.push(name);
    // keep at most 3 sets in memory
    while (builtOrder.length > 3) {
      var old = builtOrder.shift(), ob = built[old]; delete built[old];
      if (ob) { cs.remove(ob.g); ob.g.traverse(function (o) { if (o.isInstancedMesh) { o.material.dispose(); o.dispose && o.dispose(); } }); }
    }
    return built[name];
  }

  // ================================================================== weather (one instanced particle cloud)
  var WX = ['clear', 'storm', 'blood', 'snow', 'golden'];
  var NP = K.lowEnd() ? 90 : 170;
  var amb = new T.InstancedMesh(BOX, new T.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.75, depthWrite: false, toneMapped: false }), NP);
  amb.frustumCulled = false; amb.count = 0; cs.add(amb);
  var ambP = [], ambKind = 'none';
  for (var ai = 0; ai < NP; ai++) ambP.push({ x: 0, y: 0, z: 0, v: 0, ph: Math.random() * 6 });
  var _m4 = new T.Matrix4(), _q = new T.Quaternion(), _p = new T.Vector3(), _s = new T.Vector3(), _c = new T.Color();
  function ambStart(kind) {
    ambKind = kind;
    var col = { rain: 0x9fc6ff, snow: 0xffffff, ash: 0xffa070, spores: 0x6ff6ff, bubbles: 0xcff6ff, dust: 0xf5deaa, pixels: 0xff7ad8, stars: 0xe8d8ff }[kind];
    amb.material.color.set(col || 0xffffff);
    amb.count = kind === 'none' ? 0 : NP;
    for (var i = 0; i < NP; i++) { var p = ambP[i]; p.x = (Math.random() - 0.5) * 24; p.y = Math.random() * 10; p.z = (Math.random() - 0.5) * 24; p.v = 0.5 + Math.random(); }
  }
  function ambStep(dt, t) {
    if (!amb.count) return;
    for (var i = 0; i < NP; i++) {
      var p = ambP[i], sx = 0.05, sy = 0.05;
      if (ambKind === 'rain') { p.y -= dt * 16 * p.v; sx = 0.02; sy = 0.55; p.x -= dt * 2; }
      else if (ambKind === 'snow') { p.y -= dt * 1.1 * p.v; p.x += Math.sin(t * 0.0012 + p.ph) * dt * 0.6; sx = sy = 0.07; }
      else if (ambKind === 'bubbles') { p.y += dt * 1.3 * p.v; p.x += Math.sin(t * 0.003 + p.ph) * dt * 0.3; sx = sy = 0.08; }
      else if (ambKind === 'stars') { sx = sy = 0.04; p.y += Math.sin(t * 0.002 + p.ph) * dt * 0.2; }
      else { p.y += dt * 0.35 * p.v; p.x += Math.sin(t * 0.0009 + p.ph) * dt * 0.5; sx = sy = ambKind === 'pixels' ? 0.09 : 0.05; }
      if (p.y < 0) p.y += 10; if (p.y > 10) p.y -= 10;
      _m4.compose(_p.set(p.x, p.y, p.z), _q, _s.set(sx, sy, sx)); amb.setMatrixAt(i, _m4);
    }
    amb.instanceMatrix.needsUpdate = true;
  }

  // ================================================================== cast (VoxKit rigs at 1 unit = 1 m)
  var RIGS = {};
  var NAME = { magin: 'MAGIN-X', herobrine: 'HEROBRINE', e303: 'ENTITY 303', twin: 'PLAYER TWIN', warden: 'WARDEN', skeleton: 'SKELETON', dragon: 'ENDER DRAGON',
    villager: 'VILLAGER', golem: 'IRON GOLEM', allay: 'ALLAY', creeper_s: 'SHADES CREEPER', creeper_w: 'WILD CREEPER', wolf: 'WOLF', enderman: 'ENDERMAN' };
  var COLOR = { magin: '#b04dff', herobrine: '#e8fbff', e303: '#ff3b52', twin: '#45e6e0', warden: '#2ef2e2', skeleton: '#ffffff', dragon: '#c04dff', villager: '#4dff8c',
    golem: '#ff8a5a', allay: '#63d3ff', creeper_s: '#9bff8a', creeper_w: '#9bff8a', wolf: '#dddddd' };
  var twinProfile = null, twinKey = '';
  function brows(a, col, y) {
    if (!a.head || a.browL) return;
    var m = VK.mat(col || 0x1a1a1a), s = a.s;
    a.browL = VK.box(0.13 * s, 0.035 * s, 0.02 * s, m, -0.11 * s, (y || 0.3) * s, 0.236 * s, true);
    a.browR = VK.box(0.13 * s, 0.035 * s, 0.02 * s, m, 0.11 * s, (y || 0.3) * s, 0.236 * s, true);
    a.head.add(a.browL); a.head.add(a.browR);
  }
  function buildTwin(p) {
    p = p || {};
    var a = VK.humanoid({ kind: 'twin', s: 1, skin: p.skin || 0xC8946E, hair: p.hair || 0x2B1B10, shirt: p.shirt || 0x45E6E0, sleeve: p.shirt || 0x45E6E0, pants: p.pants || 0x1C3C9F, shoes: 0x333333, hand: p.skin || 0xC8946E });
    VK.face(a.head, 1, VK.mat(0xffffff), VK.mat(p.eyes || 0x3B4CC0), 0.22, 0.1);
    var hm = VK.mat(p.hair || 0x2B1B10);
    // 👩 she: long hair to the shoulder blades, shoulder-length side strands, a fringe (matches siege.js twinRig)
    a.head.add(VK.box(0.5, 0.95, 0.1, hm, 0, -0.02, -0.24));
    a.head.add(VK.box(0.08, 0.62, 0.36, hm, -0.25, 0.12, -0.04, true));
    a.head.add(VK.box(0.08, 0.62, 0.36, hm, 0.25, 0.12, -0.04, true));
    a.head.add(VK.box(0.5, 0.08, 0.1, hm, 0, 0.44, 0.2, true));
    var hand = VK.hand(a.rA, 1), w = new T.Group(); hand.add(w);
    if ((p.weapon || 'bow') === 'bow') {
      var wood = VK.mat(0x7A5230);
      for (var i = -3; i <= 3; i++) w.add(VK.box(0.05, 0.13, 0.05, wood, 0, i * 0.12, Math.abs(i) * Math.abs(i) * 0.012, true));
      w.add(VK.box(0.01, 0.8, 0.01, VK.mat(0xEEEEEE, { glow: true }), 0, 0, 0.13, true));
      w.rotation.x = -PI / 2;
    } else {
      w.add(VK.box(0.06, 0.22, 0.06, VK.mat(0x5A3A1E), 0, 0, 0));
      w.add(VK.box(0.1, 0.95, 0.05, VK.mat(p.weapon === 'trident' ? 0x2EF2E2 : 0x9FFFFF, { emissive: 0x8A5BFF, ei: 1.1 }), 0, 0.62, 0));
    }
    brows(a, p.hair || 0x2B1B10, 0.3);
    return a;
  }
  function buildVillager() {
    var robe = 0x6B4A2E;
    var a = VK.humanoid({ kind: 'villager', s: 1, skin: 0xBD8B72, hair: 0x4a3020, shirt: robe, sleeve: robe, pants: robe, shoes: 0x3a2a1a, hand: 0xBD8B72 });
    VK.face(a.head, 1, VK.mat(0xffffff), VK.mat(0x2f9a3a), 0.25, 0.1);
    a.head.add(VK.box(0.1, 0.2, 0.1, VK.mat(0xA8775F), 0, 0.14, 0.27));
    a.head.add(VK.box(0.34, 0.04, 0.02, VK.mat(0x3a2414), 0, 0.31, 0.236, true));
    a.lA.rotation.x = -0.9; a.rA.rotation.x = -0.9;
    return a;
  }
  function buildWolf() {
    var root = new T.Group(), body = new T.Group(); root.add(body);
    var fur = VK.mat(0xdedad6), dk = VK.mat(0x8a8580);
    var a = { root: root, body: body, kind: 'wolf', s: 1, h: 0.85, legs: [] };
    body.add(VK.box(0.36, 0.34, 0.8, fur, 0, 0.55, 0));
    a.head = new T.Group(); a.head.position.set(0, 0.72, 0.48); body.add(a.head);
    a.head.add(VK.box(0.34, 0.32, 0.3, fur, 0, 0, 0));
    a.head.add(VK.box(0.18, 0.14, 0.18, dk, 0, -0.05, 0.2));
    a.head.add(VK.box(0.08, 0.1, 0.06, fur, -0.11, 0.2, -0.04)); a.head.add(VK.box(0.08, 0.1, 0.06, fur, 0.11, 0.2, -0.04));
    a.head.add(VK.box(0.06, 0.05, 0.02, VK.mat(0x111111), -0.08, 0.05, 0.16, true)); a.head.add(VK.box(0.06, 0.05, 0.02, VK.mat(0x111111), 0.08, 0.05, 0.16, true));
    a.head.add(VK.box(0.4, 0.06, 0.34, VK.mat(0xd03030), 0, -0.14, -0.1, true));
    [[-0.12, 0.28], [0.12, 0.28], [-0.12, -0.28], [0.12, -0.28]].forEach(function (q) { a.legs.push(VK.limb(body, 0.11, 0.38, 0.11, fur, q[0], 0.4, q[1])); });
    a.tail = VK.limb(body, 0.1, 0.36, 0.1, fur, 0, 0.66, -0.4); a.tail.rotation.x = -2.2;
    return a;
  }
  function rig(id) {
    if (id === 'twin') {
      var key = JSON.stringify(twinProfile || {});
      if (RIGS.twin && key !== twinKey) { cs.remove(RIGS.twin.root); delete RIGS.twin; }
      twinKey = key;
    }
    if (RIGS[id]) return RIGS[id];
    var a = null;
    switch (id) {
      case 'herobrine': a = VK.herobrine(1); brows(a, 0x2a1a10, 0.31); break;
      case 'e303': case 'clone1': case 'clone2': a = VK.entity303(1); break;
      case 'magin': a = VK.maginx(1); break;
      case 'twin': a = buildTwin(twinProfile); break;
      case 'skeleton': a = VK.skeleton(1); break;
      case 'creeper_w': case 'creeper_s': a = VK.creeper(1); if (a.shades) a.shades.visible = id === 'creeper_s'; break;
      case 'warden': a = VK.warden(0.85); break;
      case 'golem': a = VK.golem(0.85); break;
      case 'allay': a = VK.allay(1.3); break;
      case 'dragon': a = VK.dragon(2.2); break;
      case 'villager': a = buildVillager(); break;
      case 'wolf': a = buildWolf(); break;
      default: return null;
    }
    a.id = id; a.root.visible = false;
    a.root.traverse(function (o) { if (o.isMesh) { o.castShadow = false; o.receiveShadow = false; } });
    cs.add(a.root);
    RIGS[id] = a;
    return a;
  }

  // ================================================================== props + FX pools
  function glowMat(c, op) { return new T.MeshBasicMaterial({ color: c, transparent: true, opacity: op == null ? 0.9 : op, blending: T.AdditiveBlending, depthWrite: false, toneMapped: false }); }
  var props = new T.Group(); cs.add(props);
  function mk(geo, mat) { var m = new T.Mesh(geo, mat); m.visible = false; m.frustumCulled = false; props.add(m); return m; }
  var BOLTS = [];
  for (var bi = 0; bi < 4; bi++) { var segs = []; for (var si = 0; si < 9; si++) segs.push(mk(VK.boltGeo, glowMat(0xe8fbff, 0.95))); BOLTS.push(segs); }
  var beamCore = mk(BOX, glowMat(0xffffff, 0.95)), beamGlow = mk(BOX, glowMat(0xc04dff, 0.5));
  var RINGS = []; for (var ri = 0; ri < 4; ri++) RINGS.push(mk(new T.RingGeometry(0.86, 1, 40), glowMat(0x2ef2e2, 0.8)));
  RINGS.forEach(function (m) { m.material.side = T.DoubleSide; });
  var SLASH = []; for (var li = 0; li < 2; li++) SLASH.push(mk(new T.TorusGeometry(1.2, 0.05, 4, 26, PI * 0.95), glowMat(0xff2442, 0.95)));
  var shieldM = mk(new T.SphereGeometry(1.25, 18, 12), glowMat(0x9fe8ff, 0.28));
  var ghostM = mk(BOX, glowMat(0x9ff6ff, 0.22));
  var crate = (function () { var g = new T.Group(); g.add(VK.box(0.7, 0.7, 0.7, VK.mat(0xa5814e), 0, 0, 0)); g.add(VK.box(0.72, 0.08, 0.72, VK.mat(0x6b4a2e), 0, 0.2, 0, true)); g.add(VK.box(0.72, 0.08, 0.72, VK.mat(0x6b4a2e), 0, -0.2, 0, true)); g.visible = false; props.add(g); return g; })();
  var totem = (function () { var g = new T.Group(); g.add(VK.box(0.3, 0.42, 0.12, VK.mat(0xffd84d, { emissive: 0x7a5a00, ei: 0.6 }), 0, 0, 0)); g.add(VK.box(0.08, 0.06, 0.02, VK.mat(0x2f9a3a, { glow: true }), -0.07, 0.07, 0.07, true)); g.add(VK.box(0.08, 0.06, 0.02, VK.mat(0x2f9a3a, { glow: true }), 0.07, 0.07, 0.07, true)); g.visible = false; props.add(g); return g; })();
  var egg = (function () { var g = new T.Group(); g.add(VK.box(0.5, 0.6, 0.5, VK.mat(0x1a0a2a, { emissive: 0x5a1a8a, ei: 0.8 }), 0, 0.3, 0)); g.add(VK.box(0.36, 0.2, 0.36, VK.mat(0x2a0a3a), 0, 0.68, 0)); g.visible = false; props.add(g); return g; })();
  var bones = (function () { var g = new T.Group(), m = VK.mat(0xD9D9D4); for (var i = 0; i < 9; i++) { var b = VK.box(0.3 + (i % 3) * 0.1, 0.08, 0.08, m, (Math.sin(i * 7) * 0.5), 0.05 + (i % 2) * 0.06, Math.cos(i * 5) * 0.4); b.rotation.y = i * 1.3; g.add(b); } g.add(VK.box(0.36, 0.36, 0.36, VK.mat(0xE3E3DD), 0.2, 0.18, 0.1)); g.visible = false; props.add(g); return g; })();
  var car = (function () {
    var g = new T.Group(), paint = VK.mat(0x8a2be2, { emissive: 0x2a0a4a, ei: 0.5 }), dark = VK.mat(0x111111), chrome = VK.mat(0xdddddd);
    g.add(VK.box(3.6, 0.5, 1.6, paint, 0, 0.55, 0)); g.add(VK.box(2.0, 0.45, 1.5, paint, -0.2, 1.0, 0));
    g.add(VK.box(1.9, 0.38, 1.52, VK.mat(0x6fd8ff, { glow: true, opacity: 0.6 }), -0.2, 1.0, 0, true));
    [[-1.2, 0.8], [1.2, 0.8], [-1.2, -0.8], [1.2, -0.8]].forEach(function (w) { g.add(VK.box(0.6, 0.6, 0.25, dark, w[0], 0.3, w[1])); g.add(VK.box(0.3, 0.3, 0.27, chrome, w[0], 0.3, w[1], true)); });
    g.add(VK.box(3.7, 0.06, 1.7, VK.mat(0xff4fd8, { glow: true }), 0, 0.22, 0, true));
    g.visible = false; props.add(g); return g;
  })();
  var portal = (function () {
    var g = new T.Group(), ob = VK.mat(0x140c1f);
    g.add(VK.box(0.6, 4.2, 0.6, ob, -1.5, 2.1, 0)); g.add(VK.box(0.6, 4.2, 0.6, ob, 1.5, 2.1, 0)); g.add(VK.box(3.6, 0.6, 0.6, ob, 0, 4.2, 0)); g.add(VK.box(3.6, 0.6, 0.6, ob, 0, 0.0, 0));
    var f = new T.Mesh(BOX, glowMat(0xa040ff, 0.75)); f.scale.set(2.4, 3.6, 0.1); f.position.y = 2.1; g.add(f); g.userData.face = f;
    g.visible = false; props.add(g); return g;
  })();
  var ARROWS = []; for (var ar = 0; ar < 3; ar++) { var ag = new T.Group(); ag.add(VK.box(0.6, 0.035, 0.035, VK.mat(0x8a6a3e), 0, 0, 0, true)); ag.add(VK.box(0.09, 0.07, 0.07, VK.mat(0xcccccc), 0.32, 0, 0, true)); ag.visible = false; props.add(ag); ARROWS.push(ag); }
  var wordSprite = null;
  function resetProps() {
    props.children.forEach(function (o) { o.visible = false; });
    BOLTS.forEach(function (s) { s.forEach(function (m) { m.visible = false; }); });
    shieldM.scale.setScalar(1); crate.rotation.set(0, 0, 0);
    if (wordSprite) { cs.remove(wordSprite); try { wordSprite.material.map.dispose(); wordSprite.material.dispose(); } catch (e) {} wordSprite = null; }
  }
  var _v1 = new T.Vector3(), _v2 = new T.Vector3(), _v3 = new T.Vector3();
  function bolt(i, a, b, seed, thick) { var s = BOLTS[i % BOLTS.length]; VK.bolt(s, a, b, seed, 1.1, thick || 0.07); }
  function beam(a, b, col, w) { beamGlow.material.color.set(col || 0xc04dff); VK.span(beamCore, a, b, (w || 0.12)); VK.span(beamGlow, a, b, (w || 0.12) * 3.2); beamCore.visible = beamGlow.visible = true; }
  function ring(i, x, y, z, rad, col, vertical, ry, op) {
    var m = RINGS[i % RINGS.length]; m.visible = true; m.position.set(x, y, z); m.scale.setScalar(Math.max(0.01, rad));
    m.rotation.set(vertical ? 0 : -PI / 2, vertical ? (ry || 0) : 0, 0); m.material.color.set(col || 0x2ef2e2); m.material.opacity = op == null ? 0.8 : op;
  }
  function slash(i, x, y, z, ry, roll, k, col) {
    var m = SLASH[i % SLASH.length]; m.visible = k > 0 && k < 1; m.position.set(x, y, z);
    m.rotation.set(0, ry, roll + k * 2.2); m.material.opacity = 0.95 * (1 - k); m.material.color.set(col || 0xff2442); m.scale.setScalar(0.8 + k * 0.5);
  }
  function burst(x, y, z, cols, n, sp, life, size, opts) { fx.burst(_v3.set(x, y, z), cols, Math.round(n * Q.fx), sp, life, size, opts); }

  // ================================================================== state
  var C = { on: false, phase: 'off', pt: 0, sc: 0, si: 0, shots: [], spec: null, cast: {}, used: {}, fired: {}, title: '', sub: '', tag: '',
    talkT: 0, lastSpeakAt: 0, linesSeen: 0, lastWho: null, lastText: '', shakeA: 0, flashA: 0, flashCol: '#ffffff', glitchA: 0, hp: null, speakRig: null,
    savedPR: 0, frames: 0, slow: 0, t: 0, kind: '', setName: '', wx: 'clear', big: true };
  var Q = { pr: 1.25, fx: 1 };
  var frameAvg = 16;
  function once(key) { if (C.fired[key]) return false; C.fired[key] = true; return true; }

  // ================================================================== rig helpers
  function show(id) { var a = rig(id); if (!a) return null; a.root.visible = true; C.cast[id] = a; return a; }
  function put(a, x, z, ry, y) { if (!a) return; a.root.position.set(x, y || 0, z); if (ry != null) a.root.rotation.set(0, ry, 0); }
  function faceTo(a, x, z) { if (!a) return; a.root.rotation.y = Math.atan2(x - a.root.position.x, z - a.root.position.z); }
  // real head position (follows knock-downs, kneels, flights); standing estimate for rigs without a head node
  function headOf(a, out) {
    out = out || _v1; if (!a) return out.set(0, 1.6, 0);
    var s = a.root.scale.y || 1;
    if (a.head && a.root.visible && a.kind !== 'dragon') { a.root.updateMatrixWorld(true); a.head.getWorldPosition(out); out.y += 0.18 * (a.s || 1) * s; return out; }
    return out.set(a.root.position.x, a.root.position.y + (a.h || 1.95) * 0.86 * s, a.root.position.z);
  }
  function chestOf(a, out) { out = out || _v2; if (!a) return out.set(0, 1.1, 0); var s = a.root.scale.y || 1; return out.set(a.root.position.x, a.root.position.y + (a.h || 1.95) * 0.58 * s, a.root.position.z); }
  function reset(a) { if (!a) return; try { P.reset(a); } catch (e) {} if (a.root) { a.root.scale.setScalar(1); } if (a.body) a.body.rotation.set(0, 0, 0); }
  function idle(a, t) { if (!a) return; try { P.idle(a, t); } catch (e) {} }
  function walk(a, t, amp, sp) { if (!a) return; try { P.walk(a, t, amp, sp); } catch (e) {} }
  function knock(B, k, x0, dir, dist) {
    // fly back in an arc, tumble, land on the back
    var e = E.out(cl(k * 1.3));
    B.root.position.x = x0 + dir * dist * e;
    B.root.position.y = Math.sin(cl(k * 1.3) * PI) * 0.9;
    if (B.body) B.body.rotation.x = -cl(k * 1.6) * PI / 2;
    if (B.lA) { B.lA.rotation.x = -2.2 * (1 - k); B.rA.rotation.x = -2.0 * (1 - k); }
  }
  function lift(B, h) { if (!B) return; B.root.position.y = h; if (B.lL) { B.lL.rotation.x = Math.sin(C.t * 0.02) * 0.4; B.rL.rotation.x = -Math.sin(C.t * 0.02) * 0.4; } }
  function kneel(B, k) { if (!B || !B.body) return; B.body.position.y = -0.35 * k; if (B.lL) { B.lL.rotation.x = -1.2 * k; B.rL.rotation.x = 0.4 * k; } if (B.head) B.head.rotation.x = 0.4 * k; }
  function emote(a, mood) {
    if (!a || !a.browL) return;
    var r = mood === 'angry' ? 0.35 : mood === 'hurt' ? -0.35 : mood === 'smug' ? 0.15 : 0;
    a.browL.rotation.z = -r; a.browR.rotation.z = r;
    a.browL.position.y = a.browR.position.y = (mood === 'hurt' ? 0.33 : mood === 'angry' ? 0.285 : 0.3) * a.s;
  }

  // ================================================================== camera grammar (14 templates)
  var camShake = new T.Vector3();
  // 9:16 portrait only sees ~27° horizontally: templates are framed for ~0.62 aspect, so pull back to fit.
  function fitK() { var asp = cam.aspect || 0.5; return asp >= 0.62 ? 1 : Math.min(1.45, 1 + (0.62 - asp) * 2.1); }
  // spring arm: ray from the look target to the camera; the first set block hit pulls the camera in front of it
  function armHit(lx, ly, lz, dx, dy, dz) {
    var B = built[C.setName], best = 1, pad = 0.3;
    if (!B || !B.boxes) return best;
    for (var i = 0; i < B.boxes.length; i++) {
      var b = B.boxes[i], t0 = 0, t1 = best, o = [lx, ly, lz], d = [dx, dy, dz], ok = true;
      for (var ax = 0; ax < 3 && ok; ax++) {
        var mn = b[ax] - pad, mx = b[ax + 3] + pad;
        if (Math.abs(d[ax]) < 1e-9) { if (o[ax] < mn || o[ax] > mx) ok = false; continue; }
        var ta = (mn - o[ax]) / d[ax], tb = (mx - o[ax]) / d[ax]; if (ta > tb) { var sw = ta; ta = tb; tb = sw; }
        if (ta > t0) t0 = ta; if (tb < t1) t1 = tb; if (t0 > t1) ok = false;
      }
      if (ok && t0 > 0.02 && t0 < best) best = t0; // target itself inside a block (t0≈0) → ignore that block
    }
    return best;
  }
  var _bx = new T.Box3();
  function rigPush(px, py, pz, lx, ly, lz) {
    for (var id in C.cast) {
      var a = C.cast[id]; if (!a || !a.root.visible || a.kind === 'dragon' || id === 'dragon') continue;
      _bx.setFromObject(a.root); _bx.expandByScalar(0.12);
      if (!(px > _bx.min.x && px < _bx.max.x && py > _bx.min.y && py < _bx.max.y && pz > _bx.min.z && pz < _bx.max.z)) continue;
      var tIn = lx > _bx.min.x && lx < _bx.max.x && ly > _bx.min.y && ly < _bx.max.y && lz > _bx.min.z && lz < _bx.max.z;
      var dx = (tIn ? px - lx : lx - px), dy = (tIn ? py - ly : ly - py), dz = (tIn ? pz - lz : lz - pz), L = Math.hypot(dx, dy, dz) || 1;
      dx /= L; dy /= L; dz /= L;
      // distance along d to leave the box (slab exit)
      var ex = Infinity, o = [px, py, pz], d = [dx, dy, dz], mn = [_bx.min.x, _bx.min.y, _bx.min.z], mx = [_bx.max.x, _bx.max.y, _bx.max.z];
      for (var ax = 0; ax < 3; ax++) { if (Math.abs(d[ax]) < 1e-6) continue; var te = d[ax] > 0 ? (mx[ax] - o[ax]) / d[ax] : (mn[ax] - o[ax]) / d[ax]; if (te < ex) ex = te; }
      if (!isFinite(ex)) continue;
      if (!tIn) ex = Math.min(ex + 0.08, L - 0.3); else ex += 0.08;
      px += dx * ex; py += dy * ex; pz += dz * ex;
    }
    return [px, py, pz];
  }
  function CAM(px, py, pz, lx, ly, lz, fov, roll, noFit) {
    if (!noFit) { var f = fitK(); px = lx + (px - lx) * f; py = ly + (py - ly) * f; pz = lz + (pz - lz) * f; }
    var dx = px - lx, dy = py - ly, dz = pz - lz, len = Math.hypot(dx, dy, dz);
    if (len > 0.5) { var t = armHit(lx, ly, lz, dx, dy, dz); if (t < 1) { t = Math.max(0.6 / len, t - 0.25 / len); px = lx + dx * t; py = ly + dy * t; pz = lz + dz * t; } }
    // never inside an actor: out through the front toward the target, or (inside the target itself) back out
    var cp = rigPush(px, py, pz, lx, ly, lz); px = cp[0]; py = cp[1]; pz = cp[2];
    if (py < 0.25) py = 0.25;
    cam.position.set(px, py, pz); cam.up.set(0, 1, 0);
    cam.lookAt(lx, ly, lz);
    if (roll) cam.rotateZ(roll);
    if (fov && Math.abs(cam.fov - fov) > 0.01) { cam.fov = fov; cam.updateProjectionMatrix(); }
  }
  function fwd(a) { var r = a ? a.root.rotation.y : 0; return { x: Math.sin(r), z: Math.cos(r) }; }
  var CT = {
    estab: function (k, c) { var e = E.out(k); CAM(lerp(c.x - 2.5, c.x, e), lerp(6.5, 2.4, e), lerp(12, 8.2, e), c.x, 1.1, 0, 50, 0, true); },
    side: function (k, c) { CAM(lerp(c.x - 1.5, c.x + 1.5, k), 1.5, 6.8, c.x + lerp(-0.5, 0.5, k), 1.2, 0, 42); },
    ots: function (k, a, b) { var hA = headOf(a, _v1).clone(), hB = headOf(b, _v2).clone(); var dx = hB.x - hA.x, dz = hB.z - hA.z, L = Math.hypot(dx, dz) || 1; dx /= L; dz /= L;
      // the closer the pair, the wider/further the shoulder sits so the foreground actor never fills the 9:16 frame
      var tight = Math.max(0, 2.4 - L), back = 2.3 + tight * 0.7 - k * 0.3, side = 1.05 + tight * 0.55;
      var px = hA.x - dx * back + dz * side, pz = hA.z - dz * back - dx * side, lk = 0.55 + Math.min(0.35, L * 0.1);
      CAM(px, hA.y + 0.4 + tight * 0.15, pz, lerp(hA.x, hB.x, lk), lerp(hA.y, hB.y, lk) - 0.35, lerp(hA.z, hB.z, lk), 46); },
    low: function (k, a) { var f = fwd(a), h = headOf(a); CAM(a.root.position.x + f.x * 2.6 + f.z * 1.2, 0.35, a.root.position.z + f.z * 2.6 - f.x * 1.2 + 0.8, h.x, h.y - 0.1, h.z, lerp(56, 46, E.out(k))); },
    // three-quarter close-up: 35° off the facing axis keeps whoever they're facing out of the lens
    close: function (k, a) { var r = (a ? a.root.rotation.y : 0) + 0.62, h = headOf(a).clone(), d = lerp(2.7, 2.3, E.io(k)); h.y = Math.max(0.55, h.y); CAM(h.x + Math.sin(r) * d, h.y + 0.15, h.z + Math.cos(r) * d, h.x, h.y - 0.3, h.z, 40); },
    crash: function (k, a) { var f = fwd(a), h = headOf(a); CAM(h.x + f.x * 5 + 0.6, h.y + 0.2, h.z + f.z * 5 + 1.8, h.x, h.y, h.z, lerp(62, 30, E.out(cl(k * 2.5))), 0, true); },
    orbit: function (k, c, a0) { var ang = (a0 || 0) + k * 0.9; CAM(c.x + Math.sin(ang) * 4.6, 1.7, Math.cos(ang) * 4.6, c.x, 1.15, 0, 44); },
    dutch: function (k, a) { var h = headOf(a); CAM(h.x + 2.2, h.y - 0.3, h.z + 3.2, h.x, h.y - 0.3, h.z, 44, 0.24 + k * 0.05); },
    top: function (k, c) { var r = k * 0.8; CAM(c.x + Math.sin(r) * 0.6, 9.5, Math.cos(r) * 0.6 + 0.01, c.x, 0, 0, 48, 0, true); },
    dolly: function (k, a) { var h = headOf(a), d = lerp(2.4, 7.5, E.io(k)), fov = 2 * Math.atan(1.3 / d) * 180 / PI; CAM(h.x + 0.4, h.y, h.z + d, h.x, h.y, h.z, fov); },
    pov: function (k, a, b) { var hA = headOf(a, _v1).clone(), hB = headOf(b, _v2), f = fwd(a); hA.x += f.x * 0.4; hA.z += f.z * 0.4; hA.y += 0.05; CAM(hA.x, hA.y, hA.z, hB.x, hB.y - 0.2 + Math.sin(k * 6) * 0.05, hB.z, 58, 0, true); },
    hand: function (k, a, b) { var mx = (a.root.position.x + b.root.position.x) / 2; CAM(mx + Math.sin(C.t * 0.011) * 0.12, 1.6 + Math.sin(C.t * 0.017) * 0.08, 5.6, mx, 1.2, 0, 44); },
    high: function (k, a) { var p = a.root.position; CAM(p.x + 1.2, lerp(5, 7, k), p.z + 2.4, p.x, 0.4, p.z, 46); },
    sky: function (k, target) { CAM(0, 0.6, 7.5, target.x, target.y, target.z, 56); }
  };

  // ================================================================== shot builder
  function shot(d, camFn, act, opt) { opt = opt || {}; return { d: d, cam: camFn, act: act, slow: opt.slow || null, label: opt.label || '' }; }
  var AX = 2.4, BX = -2.4;
  function stand(a, x, tx, t) { if (!a) return; put(a, x, 0); faceTo(a, tx, 0); idle(a, t * 0.001); }

  // ---------------------------------------------------------------- villain moves (attacker A → victim B)
  // each returns shots; the victim ends knocked back (or held for an outcome shot by the caller)
  var MOVES = {
    slash: function (A, B, r) {
      return [shot(0.9, function (k) { CT.ots(k, B, A); }, function (k, t) {
        stand(B, BX, AX, t); put(A, lerp(AX, BX + 1.0, E.in(k)), 0); faceTo(A, BX, 0); P.run(A, t * 0.001); emote(B, 'hurt');
        if (k > 0.85 && once('sw1')) sfx('whoosh');
      }), shot(1.3, function (k) { CT.orbit(k, { x: BX + 0.5 }, 0.6); }, function (k, t) {
        put(A, BX + 1.0, 0); faceTo(A, BX, 0); P.swing(A, cl(k * 2.2)); slash(0, BX + 0.4, 1.3, 0, PI / 2, 0.3, cl(k * 2.5));
        if (k > 0.35 && once('hit1')) hit(B, 0xff2442, 1);
        reset(B); knock(B, seg(k, 0.35, 1), BX, -1, 2.2); emote(B, 'hurt');
      }, { slow: [0.3, 0.55, 0.25] })];
    },
    teleport: function (A, B, r) {
      return [shot(0.8, function (k) { CT.crash(k, A); }, function (k, t) {
        stand(B, BX, AX, t); stand(A, AX, BX, t); A.root.scale.setScalar(k > 0.7 ? Math.max(0.01, 1 - (k - 0.7) * 3.3) : 1);
        if (k > 0.7 && once('tp')) { burst(AX, 1.1, 0, ['#ff2442', '#1a0a10', '#ffffff'], 46, 3, 0.6, 0.08); sfx('pop'); C.glitchA = 0.8; }
      }), shot(1.4, function (k) { CT.ots(k, A, B); }, function (k, t) {
        put(A, BX - 1.1, 0.2); faceTo(A, BX, 0); A.root.scale.setScalar(Math.min(1, 0.2 + k * 4));
        if (once('tp2')) burst(BX - 1.1, 1.1, 0.2, ['#ff2442', '#1a0a10'], 40, 2.5, 0.5, 0.08);
        P.swing(A, cl((k - 0.15) * 2)); slash(1, BX - 0.5, 1.25, 0.1, -PI / 2, -0.4, cl((k - 0.2) * 2.5));
        if (k > 0.4 && once('hit2')) hit(B, 0xff2442, 1.2);
        reset(B); if (k < 0.4) { stand(B, BX, AX, t); } else knock(B, seg(k, 0.4, 1), BX, 1, 2.6);
      }, { slow: [0.35, 0.6, 0.22] })];
    },
    bolt: function (A, B, r) {
      return [shot(1.0, function (k) { CT.low(k, A); }, function (k, t) {
        stand(B, BX, AX, t); stand(A, AX, BX, t); if (A.rA) { A.rA.rotation.x = -2.9 * E.out(k); A.lA.rotation.x = -2.6 * E.out(k); }
        if (A.auraBolts) VK.crackle(A, t * 0.001, k); emote(A, 'angry'); if (k > 0.6 && once('ch')) sfx('charge', 0, 0.8);
      }), shot(1.2, function (k) { CT.side(k, { x: BX + 1 }); }, function (k, t) {
        stand(A, AX, BX, t); if (A.rA) A.rA.rotation.x = -2.9; if (A.auraBolts) VK.crackle(A, t * 0.001, 1);
        if (k > 0.15 && k < 0.55) { bolt(0, _v1.set(BX + 0.4, 14, -2), chestOf(B), Math.floor(t / 60), 0.1); bolt(1, headOf(A, _v3).clone(), chestOf(B), Math.floor(t / 70) + 9, 0.05); }
        else BOLTS[0].concat(BOLTS[1]).forEach(function (m) { m.visible = false; });
        if (k > 0.2 && once('hit3')) hit(B, 0xdff6ff, 1.4);
        reset(B); if (k < 0.2) stand(B, BX, AX, t); else knock(B, seg(k, 0.2, 1), BX, -1, 2.4);
      }, { slow: [0.18, 0.45, 0.3] })];
    },
    grabSlam: function (A, B, r) {
      return [shot(1.1, function (k) { CT.hand(k, A, B); }, function (k, t) {
        var x = lerp(AX, BX + 0.9, E.io(seg(k, 0, 0.4))); put(A, x, 0); faceTo(A, BX, 0); if (k < 0.4) P.run(A, t * 0.001);
        if (A.rA) A.rA.rotation.x = -1.6 * seg(k, 0.35, 0.5); if (A.auraBolts) VK.crackle(A, t * 0.001, 0.8);
        stand(B, BX, AX, t); if (k > 0.5) { lift(B, 1.4 * E.out(seg(k, 0.5, 1))); emote(B, 'hurt'); }
      }), shot(1.2, function (k) { CT.low(k, A); }, function (k, t) {
        put(A, BX + 0.9, 0); faceTo(A, BX, 0); if (A.rA) A.rA.rotation.x = lerp(-2.8, -0.4, E.in(seg(k, 0, 0.3)));
        reset(B); put(B, BX, 0); faceTo(B, AX, 0);
        if (k < 0.3) lift(B, lerp(2.0, 0, E.in(k / 0.3))); else { B.root.position.y = 0; if (B.body) B.body.rotation.x = -PI / 2; }
        if (k > 0.3 && once('slam')) { hit(B, 0xdff6ff, 1.6); burst(BX, 0.2, 0, ['#8a8a8a', '#5a5a5a', '#dff6ff'], 60, 5, 1.0, 0.16, { up: 3 }); sfx('boom'); }
        if (k > 0.3) ring(0, BX, 0.05, 0, 0.5 + seg(k, 0.3, 1) * 5, 0xdff6ff, false, 0, 0.9 * (1 - seg(k, 0.3, 1)));
      }, { slow: [0.25, 0.5, 0.3] })];
    },
    uppercut: function (A, B, r) {
      return [shot(0.8, function (k) { CT.ots(k, B, A); }, function (k, t) {
        stand(B, BX, AX, t); put(A, lerp(AX, BX + 0.8, E.in(k)), 0); faceTo(A, BX, 0); P.run(A, t * 0.001);
      }), shot(1.5, function (k) { CT.sky(k, headOf(B, _v3).clone()); }, function (k, t) {
        put(A, BX + 0.8, 0); faceTo(A, BX, 0); if (A.rA) A.rA.rotation.x = lerp(0.4, -3.0, E.out(seg(k, 0, 0.25)));
        if (k > 0.2 && once('upc')) hit(B, 0xffffff, 1.3);
        reset(B); put(B, BX, 0); faceTo(B, AX, 0);
        var u = seg(k, 0.2, 1); B.root.position.y = Math.sin(u * PI) * 3.2; if (B.body) B.body.rotation.x = -u * PI * 1.5;
      }, { slow: [0.2, 0.55, 0.28] })];
    },
    clones: function (A, B, r) {
      var c1 = show('clone1'), c2 = show('clone2');
      return [shot(1.0, function (k) { CT.top(k, { x: BX }); }, function (k, t) {
        stand(B, BX, AX, t); emote(B, 'hurt');
        [A, c1, c2].forEach(function (c, i) { var ang = i / 3 * PI * 2 + k * 2; put(c, BX + Math.cos(ang) * 2.2, Math.sin(ang) * 2.2); faceTo(c, BX, 0); c.root.visible = i === 0 || Math.floor(t / 70 + i) % 4 !== 0; });
        if (once('clo')) { sfx('pop'); C.glitchA = 0.7; }
      }), shot(1.3, function (k) { CT.orbit(k, { x: BX }, 2.2); }, function (k, t) {
        [A, c1, c2].forEach(function (c, i) { var ang = i / 3 * PI * 2 + 2, kk = seg(k, i * 0.15, i * 0.15 + 0.35);
          put(c, BX + Math.cos(ang) * lerp(2.2, 0.9, kk), Math.sin(ang) * lerp(2.2, 0.9, kk)); faceTo(c, BX, 0); P.swing(c, kk); c.root.visible = true;
          if (kk > 0.5 && once('cl' + i)) { hit(B, 0xff2442, 0.7); slash(i % 2, BX, 1.2, 0, ang, i, 0.2); }
        });
        reset(B); if (k < 0.55) { stand(B, BX, AX, t); lift(B, Math.sin(k * 40) * 0.05); } else knock(B, seg(k, 0.55, 1), BX, -1, 2);
      }, { slow: [0.45, 0.7, 0.3] })];
    },
    choke: function (A, B, r) {
      return [shot(1.6, function (k) { CT.dolly(k, B); }, function (k, t) {
        put(A, BX + 0.85, 0); faceTo(A, BX, 0); if (A.rA) A.rA.rotation.x = -1.7; if (A.auraBolts) VK.crackle(A, t * 0.001, 1); emote(A, 'angry');
        reset(B); put(B, BX, 0); faceTo(B, AX, 0); lift(B, 0.6 + E.out(k) * 0.6); emote(B, 'hurt'); if (B.head) B.head.rotation.x = -0.3;
        if (once('ck')) sfx('crackle', 0, 1.4);
      }), shot(1.0, function (k) { CT.side(k, { x: BX - 1 }); }, function (k, t) {
        put(A, BX + 0.85, 0); faceTo(A, BX, 0); if (A.rA) A.rA.rotation.x = lerp(-1.7, -0.2, E.out(k));
        if (once('thr')) hit(B, 0xdff6ff, 1.2);
        reset(B); knock(B, k, BX, -1, 3.4); B.root.position.y += 1.2 * (1 - cl(k * 1.4));
      }, { slow: [0, 0.3, 0.4] })];
    },
    chain: function (A, B, r) {
      return [shot(1.6, function (k) { CT.orbit(k, { x: 0 }, -0.6); }, function (k, t) {
        stand(A, AX, BX, t); if (A.rA) { A.rA.rotation.x = -1.6; A.lA.rotation.x = -1.6; } if (A.auraBolts) VK.crackle(A, t * 0.001, 1);
        reset(B); put(B, BX, 0); faceTo(B, AX, 0);
        var on = Math.floor(t / 90) % 2 === 0;
        if (k > 0.15) { bolt(0, chestOf(A, _v3).clone(), chestOf(B), Math.floor(t / 50), 0.06); bolt(1, headOf(A, _v3).clone(), headOf(B), Math.floor(t / 55) + 4, 0.04); bolt(2, chestOf(B, _v3).clone(), _v1.set(BX - 1.5, 0, 1.2), Math.floor(t / 60) + 2, 0.04); }
        lift(B, k > 0.15 ? 0.25 + Math.sin(t * 0.05) * 0.06 : 0); if (B.body) B.body.rotation.z = on ? 0.08 : -0.08; emote(B, 'hurt');
        if (k > 0.15 && once('chn')) { sfx('crackle', 0, 1.5); hit(B, 0xdff6ff, 0.8); }
        if (k > 0.9 && once('chn2')) hit(B, 0xdff6ff, 1.2);
      })];
    },
    spin: function (A, B, r) {
      return [shot(1.5, function (k) { CT.high(k, B); }, function (k, t) {
        var x = lerp(AX, BX + 0.5, E.io(seg(k, 0, 0.6))); put(A, x, 0); A.root.rotation.y = t * 0.03;
        if (A.lA) { A.lA.rotation.z = -1.5; A.rA.rotation.z = 1.5; }
        if (k > 0.1 && k < 0.7) ring(1, x, 1.2, 0, 1.6, 0xff2442, false, 0, 0.6);
        if (k > 0.55 && once('spn')) hit(B, 0xff2442, 1.3);
        reset(B); if (k < 0.55) stand(B, BX, AX, t); else knock(B, seg(k, 0.55, 1), BX, -1, 3);
      }, { slow: [0.5, 0.7, 0.35] })];
    },
    pound: function (A, B, r) {
      return [shot(1.6, function (k) { CT.side(k, { x: 0 }); }, function (k, t) {
        var j = seg(k, 0, 0.5); put(A, lerp(AX, 0.8, j), 0); A.root.position.y = Math.sin(j * PI) * 3; faceTo(A, BX, 0);
        if (A.rA) { A.rA.rotation.x = -3 * (1 - seg(k, 0.4, 0.5)); A.lA.rotation.x = A.rA.rotation.x; }
        if (k > 0.5 && once('pnd')) { hit(B, 0xffd84d, 1.5); burst(0.8, 0.2, 0, ['#7a7a7a', '#a08060', '#ffd84d'], 70, 6, 1.1, 0.18, { up: 4 }); sfx('boom'); }
        if (k > 0.5) ring(0, 0.8, 0.05, 0, 0.5 + seg(k, 0.5, 1) * 7, 0xffd84d, false, 0, 0.9 * (1 - seg(k, 0.5, 1)));
        reset(B); if (k < 0.55) stand(B, BX, AX, t); else knock(B, seg(k, 0.55, 1), BX, -1, 2.6);
      }, { slow: [0.45, 0.65, 0.3] })];
    },
    glitch: function (A, B, r) {
      return [shot(1.5, function (k) { CT.dutch(k, B); }, function (k, t) {
        stand(A, AX, BX, t); if (A.rA) A.rA.rotation.x = -1.6;
        reset(B); put(B, BX + (Math.floor(t / 50) % 3 - 1) * 0.08 * cl(k * 3), 0); faceTo(B, AX, 0); emote(B, 'hurt');
        if (k > 0.2) C.glitchA = Math.max(C.glitchA, 0.6);
        if (k > 0.25 && Math.floor(t / 120) % 2 === 0) burst(BX, 1.1, 0, ['#ff2442', '#2ef2ff', '#ffffff'], 6, 2, 0.4, 0.06);
        if (k > 0.75 && once('gl')) { hit(B, 0xff2442, 1.3); sfx('boom'); }
        if (k > 0.75) knock(B, seg(k, 0.75, 1), BX, -1, 2.4);
      })];
    },
    eyes: function (A, B, r) {
      return [shot(1.0, function (k) { CT.close(k, A); }, function (k, t) {
        stand(A, AX, BX, t); stand(B, BX, AX, t); emote(A, 'angry'); if (A.eyeHalo) A.eyeHalo.scale.setScalar(1 + k * 1.5); if (once('eyc')) sfx('charge', 0, 0.8);
      }), shot(1.3, function (k) { CT.ots(k, A, B); }, function (k, t) {
        stand(A, AX, BX, t); if (A.eyeHalo) A.eyeHalo.scale.setScalar(2.5);
        if (k > 0.1 && k < 0.6) beam(headOf(A, _v3).clone(), chestOf(B), 0xe8fbff, 0.08); else { beamCore.visible = beamGlow.visible = false; }
        if (k > 0.15 && once('eyh')) hit(B, 0xe8fbff, 1.3);
        reset(B); if (k < 0.15) stand(B, BX, AX, t); else knock(B, seg(k, 0.15, 1), BX, -1, 2.6);
      }, { slow: [0.1, 0.4, 0.3] })];
    }
  };
  var MOVE_NAMES = { bolt: 'LIGHTNING STRIKE', grabSlam: 'LIGHTNING SLAM', uppercut: 'UPPERCUT', choke: 'CHOKEHOLD', chain: 'CHAIN LIGHTNING', pound: 'GROUND POUND',
    eyes: 'EYE BEAM', slash: 'BLADE DASH', teleport: 'TELEPORT SLASH', clones: 'CLONE AMBUSH', spin: 'BLADE CYCLONE', glitch: 'GLITCH BURST' };
  var HB_MOVES = ['bolt', 'grabSlam', 'uppercut', 'choke', 'chain', 'pound', 'eyes'];
  var E3_MOVES = ['slash', 'teleport', 'clones', 'spin', 'glitch', 'uppercut', 'pound'];
  function hit(B, col, power) {
    var c = chestOf(B, _v3);
    burst(c.x, c.y, c.z, ['#' + (col >>> 0).toString(16).padStart(6, '0'), '#ffffff', '#ffd84d'], 34 * (power || 1), 4.5, 0.6, 0.09);
    C.shakeA = Math.max(C.shakeA, 0.18 * (power || 1)); C.flashA = Math.max(C.flashA, 0.45 * Math.min(1, power || 1));
    C.flashCol = '#' + (col >>> 0).toString(16).padStart(6, '0');
    flashL.position.copy(c); flashL.color.set(col); flashL.intensity = 6 * (power || 1);
    sfx('thud'); if ((power || 1) > 1.2) sfx('boom');
    if (C.hp && !C.hp.hitAt) C.hp.hitAt = C.t;
  }

  // ---------------------------------------------------------------- cut builders
  function pickMove(list, r, kind) {
    var used = C.used[kind] || (C.used[kind] = []);
    var fresh = list.filter(function (m) { return used.indexOf(m) < 0; });
    if (!fresh.length) { used.length = 0; fresh = list.slice(); }
    var m = pickR(r, fresh); used.push(m); return m;
  }
  function villainId(id) { return id === 'e303' ? 'e303' : 'herobrine'; }
  var CUTS = {};

  CUTS.ambush = function (s, r) {
    var H = show('herobrine'), E3 = show('e303'), TW = show('twin'), MG = show('magin');
    C.title = 'SIEGE'; C.sub = 'HEROBRINE + ENTITY 303 HAVE ENTERED THE CHAT';
    return [
      shot(1.3, function (k) { CT.estab(k, { x: 0 }); }, function (k, t) {
        stand(TW, -1.2, 3, t); stand(MG, -2.4, 3, t); H.root.visible = E3.root.visible = false;
        if (k > 0.5 && once('am1')) { C.flashA = 0.9; sfx('boom'); }
      }),
      shot(1.4, function (k) { CT.low(k, H); }, function (k, t) {
        H.root.visible = true; stand(H, 2.2, -1.2, t); VK.crackle(H, t * 0.001, 1); emote(H, 'angry');
        if (k < 0.35) bolt(0, _v1.set(2.2, 16, 0), _v2.set(2.2, 0, 0), Math.floor(t / 50), 0.14); else BOLTS[0].forEach(function (m) { m.visible = false; });
        if (once('am2')) { hit(H, 0xdff6ff, 1.2); burst(2.2, 0.2, 0, ['#dff6ff', '#8a8a8a'], 50, 5, 1, 0.14, { up: 3 }); }
      }),
      shot(1.3, function (k) { CT.crash(k, E3); }, function (k, t) {
        stand(H, 2.2, -1.2, t); VK.crackle(H, t * 0.001, 0.6); E3.root.visible = true; stand(E3, 3.6, -1.2, t);
        E3.root.scale.setScalar(Math.max(0.01, E.out(cl(k * 2.2)))); if (once('am3')) { C.glitchA = 1; sfx('pop'); burst(3.6, 1.1, 0, ['#ff2442', '#1a0a10'], 60, 3, 0.7, 0.08); }
      }),
      shot(1.4, function (k) { CT.ots(k, TW, H); }, function (k, t) {
        stand(TW, -1.2, 3, t); stand(MG, -2.4, 3, t); stand(H, 2.2, -1.2, t); stand(E3, 3.6, -1.2, t); VK.crackle(H, t * 0.001, 0.5); emote(TW, 'hurt');
        if (TW.rA) TW.rA.rotation.x = -1.3 * E.out(k);
      })
    ];
  };

  CUTS.killSkeleton = function (s, r) {
    var A = show('e303'), B = show('skeleton');
    C.title = 'ENTITY 303 · KILLS · SKELETON'; C.sub = 'THE BONE PILE REMAINS';
    var mv = pickMove(['slash', 'teleport', 'clones', 'spin', 'glitch'], r, 'killSkeleton');
    var deflect = r() < 0.5;
    var shots = [
      shot(1.1, function (k) { CT.estab(k, { x: 0 }); }, function (k, t) { stand(B, BX, AX, t); stand(A, AX + 2, BX, t); P.aim(B, 0.3); }),
      shot(1.5, function (k) { CT.ots(k, B, A); }, function (k, t) {
        stand(B, BX, AX, t); P.aim(B, 1); stand(A, AX, BX, t);
        for (var i = 0; i < 3; i++) {
          var ak = seg(k, i * 0.22, i * 0.22 + 0.3), arw = ARROWS[i]; arw.visible = ak > 0 && ak < 1;
          arw.position.set(lerp(BX + 0.5, AX - 0.2, ak), 1.45 + i * 0.05, 0); arw.rotation.set(0, 0, 0);
          if (ak > 0.02 && once('ar' + i)) sfx('twang');
          if (ak >= 1 && once('arh' + i)) { burst(AX - 0.3, 1.4, 0, deflect ? ['#ff2442', '#ffffff'] : ['#1a0a10', '#ff2442'], 14, 3, 0.4, 0.06); if (deflect) P.swing(A, 0.6); }
        }
        if (deflect && A.blades && k > 0.3) P.swing(A, (Math.sin(k * 30) + 1) / 2);
        emote(B, k > 0.7 ? 'hurt' : 'angry');
      })
    ];
    shots = shots.concat(MOVES[mv](A, B, r));
    shots.push(shot(1.4, function (k) { CT.high(k, B); }, function (k, t) {
      stand(A, B.root.position.x + 1.3, B.root.position.x, t); B.root.visible = k < 0.25;
      if (k > 0.2 && once('shatter')) { var p = chestOf(B, _v3); burst(p.x, 0.6, p.z, ['#e3e3dd', '#d9d9d4', '#8e8e88'], 70, 4, 1.2, 0.14, { up: 2 }); sfx('crunch'); sfx('thud'); C.shakeA = 0.3; }
      bones.visible = k > 0.25; bones.position.set(B.root.position.x, 0, B.root.position.z);
    }));
    return shots;
  };

  CUTS.killDragon = function (s, r) {
    var A = show('herobrine'), D = show('dragon');
    C.title = 'HEROBRINE · KILLS · ENDER DRAGON'; C.sub = 'ONLY THE EGG REMAINS';
    var dive = r() < 0.5 ? 1 : -1;
    function fly(t, k, x0, x1, y0, y1) { put(D, lerp(x0, x1, k), -3, dive > 0 ? PI / 2 : -PI / 2, lerp(y0, y1, k)); P.flap(D, t * 0.008, 0.8); P.serpent(D, t * 0.001, 0.2); }
    return [
      shot(1.4, function (k) { CT.sky(k, _v3.set(D.root.position.x, D.root.position.y, -3)); }, function (k, t) { fly(t, k, -14 * dive, -2 * dive, 9, 7); stand(A, 2, 0, t); A.root.visible = false; if (once('dr1')) sfx('roar', 0, 1); }),
      shot(1.2, function (k) { CT.low(k, A); }, function (k, t) {
        A.root.visible = true; stand(A, 2, -1, t); A.root.position.y = E.out(k) * 2.2; if (A.rA) { A.rA.rotation.x = -3; A.lA.rotation.x = -3; } VK.crackle(A, t * 0.001, 1); emote(A, 'angry');
        fly(t, 0.5, -2 * dive, 2 * dive, 7, 7);
      }),
      shot(1.6, function (k) { CT.orbit(k, { x: 0 }, -0.4); }, function (k, t) {
        stand(A, 2, -1, t); A.root.position.y = 2.2; if (A.rA) { A.rA.rotation.x = -3; A.lA.rotation.x = -3; } VK.crackle(A, t * 0.001, 1);
        fly(t, k, -2 * dive, 1 * dive, 7, 6);
        var dp = _v2.set(D.root.position.x, D.root.position.y, D.root.position.z);
        if (k > 0.1) { var hp = headOf(A, _v3).clone(); bolt(0, hp, dp, Math.floor(t / 50), 0.08); bolt(1, _v1.set(dp.x + 2, 18, dp.z), dp, Math.floor(t / 60) + 3, 0.1); bolt(2, hp, _v1.set(dp.x - 1, dp.y - 0.5, dp.z + 1), Math.floor(t / 45) + 7, 0.05); }
        if (k > 0.12 && once('drh')) { C.flashA = 0.9; sfx('crackle', 0, 1.6); sfx('roar', 0.2, 1.2); }
        if (k > 0.5) burst(dp.x, dp.y, dp.z, ['#c04dff', '#1a0a2a', '#ffffff'], 4, 3, 0.6, 0.12);
      }, { slow: [0.1, 0.5, 0.4] }),
      shot(1.6, function (k) { CT.high(k, { root: { position: _v3.set(0.5 * dive, 0, -3) } }); }, function (k, t) {
        stand(A, 2, -1, t); A.root.position.y = lerp(2.2, 0, k); BOLTS.forEach(function (s) { s.forEach(function (m) { m.visible = false; }); });
        var f = E.in(cl(k * 1.4)); put(D, lerp(1 * dive, 0.5 * dive, f), -3, (dive > 0 ? PI / 2 : -PI / 2), lerp(6, 0.4, f)); D.root.rotation.z = f * 0.9 * dive; P.flap(D, t * 0.004, 0.2 * (1 - f));
        if (f >= 1 && once('crash')) { burst(0.5 * dive, 0.4, -3, ['#c04dff', '#dfdba0', '#1a0a2a'], 90, 6, 1.4, 0.18, { up: 4 }); sfx('boom'); C.shakeA = 0.5; ring(0, 0.5 * dive, 0.05, -3, 1, 0xc04dff); }
        if (f >= 1) { ring(0, 0.5 * dive, 0.05, -3, 1 + (k - 0.71) * 18, 0xc04dff, false, 0, 0.8 * (1 - k)); D.root.visible = k < 0.82; D.root.scale.setScalar(Math.max(0.01, 1 - (k - 0.71) * 8)); }
        egg.visible = k > 0.8; egg.position.set(0.5 * dive, 0, -3); egg.rotation.y = t * 0.001;
      })
    ];
  };

  CUTS.beatTwin = function (s, r) {
    var vid = villainId(s.a), A = show(vid), B = show('twin');
    var mv = pickMove(vid === 'e303' ? E3_MOVES : HB_MOVES, r, 'beat_' + vid);
    if (s.hpMax) C.hp = { from: s.hpFrom || 0, to: s.hpTo || 0, max: s.hpMax, hitAt: 0 };
    C.title = (vid === 'e303' ? 'ENTITY 303' : 'HEROBRINE') + ' · ' + (MOVE_NAMES[mv] || mv.toUpperCase()); C.sub = (s.hpTo != null && s.hpMax) ? 'HP ' + s.hpTo + ' / ' + s.hpMax : '';
    var shots = [shot(1.0, function (k) { CT[r() < 0.5 ? 'estab' : 'orbit'](k, { x: 0 }, 0.5); }, function (k, t) { stand(B, BX, AX, t); stand(A, AX, BX, t); emote(A, 'smug'); if (A.auraBolts) VK.crackle(A, t * 0.001, 0.4); })];
    shots = shots.concat(MOVES[mv](A, B, r));
    shots.push(shot(1.3, function (k) { CT.close(k, B); }, function (k, t) {
      reset(B); put(B, B.root.position.x, 0); var g = E.out(k); if (B.body) B.body.rotation.x = -PI / 2 * (1 - g) * 0.6; kneel(B, 1 - g * 0.6); emote(B, 'hurt'); faceTo(B, AX, 0);
      stand(A, B.root.position.x + 2.6, B.root.position.x, t); emote(A, 'smug');
    }));
    return shots;
  };

  CUTS.doubleTeam = function (s, r) {
    var H = show('herobrine'), E3 = show('e303'), B = show('twin');
    C.title = 'DOUBLE TEAM'; C.sub = 'HEROBRINE + ENTITY 303';
    return [
      shot(1.1, function (k) { CT.top(k, { x: 0 }); }, function (k, t) { stand(B, 0, 3, t); put(H, lerp(4, 1.4, E.io(k)), 1.2); faceTo(H, 0, 0); put(E3, lerp(-4, -1.4, E.io(k)), 1.2); faceTo(E3, 0, 0); P.run(H, t * 0.001); P.run(E3, t * 0.001); emote(B, 'hurt'); }),
      shot(1.6, function (k) { CT.orbit(k, { x: 0 }, 1.2); }, function (k, t) {
        put(H, 1.4, 1.2); faceTo(H, 0, 0); put(E3, -1.4, 1.2); faceTo(E3, 0, 0); VK.crackle(H, t * 0.001, 1);
        if (H.rA) H.rA.rotation.x = -1.6; P.swing(E3, cl(k * 2));
        if (k > 0.2 && k < 0.6) bolt(0, headOf(H, _v3).clone(), chestOf(B), Math.floor(t / 50), 0.06); else BOLTS[0].forEach(function (m) { m.visible = false; });
        slash(0, 0, 1.2, 0.3, 0, 0.6, cl((k - 0.25) * 2.5));
        if (k > 0.3 && once('dt')) { hit(B, 0xff7fe9, 1.6); C.glitchA = 0.7; }
        reset(B); if (k < 0.3) stand(B, 0, 3, t); else { put(B, 0, 0); B.root.position.y = Math.sin(seg(k, 0.3, 1) * PI) * 2.4; if (B.body) B.body.rotation.x = -seg(k, 0.3, 1) * PI; }
      }, { slow: [0.25, 0.55, 0.25] }),
      shot(1.2, function (k) { CT.high(k, B); }, function (k, t) { put(B, 0, 0); if (B.body) B.body.rotation.x = -PI / 2; stand(H, 1.4, 0, t); stand(E3, -1.4, 0, t); emote(H, 'smug'); })
    ];
  };

  CUTS.transform = function (s, r) {
    var vid = villainId(s.a), A = show(vid);
    C.title = vid === 'e303' ? 'ENTITY 303 · RAGE' : 'HEROBRINE · NULL FORM'; C.sub = 'HALF HP. FULL POWER.';
    var col = vid === 'e303' ? 0xff2442 : 0xdff6ff;
    return [
      shot(1.4, function (k) { CT.dolly(k, A); }, function (k, t) { stand(A, 0, 0, t); A.root.rotation.y = 0; kneel(A, 1 - k * 0.3); emote(A, 'angry'); if (A.auraBolts) VK.crackle(A, t * 0.001, k); if (once('tr1')) sfx('heartbeat'); }),
      shot(1.8, function (k) { CT.orbit(k, { x: 0 }, 0); }, function (k, t) {
        stand(A, 0, 0, t); A.root.rotation.y = 0; A.root.position.y = E.out(k) * 1.4; if (A.lA) { A.lA.rotation.z = -1.2 * E.out(k); A.rA.rotation.z = 1.2 * E.out(k); }
        if (A.auraBolts) VK.crackle(A, t * 0.001, 1);
        if (A.eyeHalo) A.eyeHalo.scale.setScalar(1 + k * 2);
        for (var i = 0; i < 2; i++) { var a = t * 0.004 + i * PI; burst(Math.cos(a) * 1.2, 0.3 + k * 2.4, Math.sin(a) * 1.2, ['#' + col.toString(16).padStart(6, '0'), '#ffffff'], 2, 0.6, 0.8, 0.07, { g: -0.3 }); }
        ring(0, 0, 0.05, 0, 0.5 + k * 4, col, false, 0, 0.8 * (1 - k)); ring(1, 0, 1.2 + k * 1.4, 0, 1 + Math.sin(t * 0.01) * 0.2, col, false, 0, 0.5);
        if (k > 0.6 && once('tr2')) { C.flashA = 0.8; sfx('roar', 0, 1.2); C.shakeA = 0.4; }
      })
    ];
  };

  CUTS.stagger = function (s, r) {
    var vid = villainId(s.a), A = show(vid), B = show('twin');
    C.title = ''; C.sub = '';
    var words = String(s.text || 'GET ROASTED').toUpperCase().slice(0, 28);
    return [
      shot(1.1, function (k) { CT.ots(k, B, A); }, function (k, t) {
        stand(B, BX, AX, t); stand(A, AX, BX, t); if (B.rA) B.rA.rotation.x = -1.6 * E.out(k);
        if (!wordSprite && once('ws')) { wordSprite = VK.textSprite(words, '#ffffff', 54, '#ff2e9a'); wordSprite.scale.set(3.2, 0.8, 1); cs.add(wordSprite); }
        if (wordSprite) { var p = seg(k, 0.35, 1); wordSprite.visible = p > 0; wordSprite.position.set(lerp(BX + 0.6, AX - 0.2, E.in(p)), 1.6 + Math.sin(p * PI) * 0.6, 0); }
      }),
      shot(1.5, function (k) { CT.crash(k, A); }, function (k, t) {
        if (wordSprite) wordSprite.visible = k < 0.12;
        if (once('stg')) { hit(A, 0xff2e9a, 1.6); burst(AX, 1.7, 0, ['#ff2e9a', '#ffffff', '#ffd84d'], 50, 5, 0.8, 0.1); }
        reset(A); knock(A, k * 0.8, AX, 1, 1.8); emote(A, 'hurt'); stand(B, BX, AX, t);
      }, { slow: [0, 0.4, 0.25] })
    ];
  };

  CUTS.twinDown = function (s, r) {
    var vid = villainId(s.a), A = show(vid), B = show('twin'), G = show('golem');
    C.title = 'K.O.'; C.sub = 'REVIVE IN 30 S · THE SQUAD COVERS YOU';
    return [
      shot(2.0, function (k) { CT.high(k, B); }, function (k, t) {
        reset(B); put(B, 0, 0); faceTo(B, 3, 0); var f = E.in(cl(k * 1.4)); kneel(B, cl(k * 2)); if (B.body) B.body.rotation.x = -f * PI / 2 * cl(k * 1.4 - 0.4);
        stand(A, 3, 0, t); emote(A, 'smug'); G.root.visible = false; if (once('ko')) { sfx('heartbeat'); C.flashA = 0.4; C.flashCol = '#ff0000'; }
      }, { slow: [0, 1, 0.5] }),
      shot(1.6, function (k) { CT.side(k, { x: -0.5 }); }, function (k, t) {
        put(B, 0, 0); if (B.body) B.body.rotation.x = -PI / 2; G.root.visible = true; put(G, lerp(-5, -1.5, E.out(k)), 0.4); faceTo(G, 0, 0); if (k < 0.8) walk(G, t * 0.001, 0.6, 6);
        stand(A, 3, 0, t); if (k > 0.85 && G.rA) G.rA.rotation.x = -1.2;
      })
    ];
  };

  CUTS.defeat = function (s, r) {
    var vid = villainId(s.a), A = show(vid), B = show('twin');
    C.title = (vid === 'e303' ? 'ENTITY 303' : 'HEROBRINE') + ' · DEFEATED'; C.sub = s.name ? 'FINAL HIT · ' + String(s.name).toUpperCase().slice(0, 24) : '';
    var col = vid === 'e303' ? ['#ff2442', '#1a0a10', '#ffffff'] : ['#dff6ff', '#2cb5c4', '#ffffff'];
    return [
      shot(1.4, function (k) { CT.low(k, A); }, function (k, t) { stand(A, 0, -3, t); kneel(A, E.out(k)); emote(A, 'hurt'); stand(B, -3, 0, t); if (once('df')) sfx('thud'); }),
      shot(2.2, function (k) { CT.orbit(k, { x: 0 }, 0.4); }, function (k, t) {
        stand(A, 0, -3, t); kneel(A, 1); A.root.scale.setScalar(Math.max(0.01, 1 - E.in(seg(k, 0.25, 1))));
        if (k > 0.2) burst(0, 0.3 + k * 1.6, 0, col, 6, 1.6, 1.2, 0.09, { g: -0.6 });
        if (k > 0.25 && once('df2')) { C.flashA = 0.6; sfx('boom'); }
        stand(B, -3, 0, t); if (B.rA) B.rA.rotation.x = -2.6 * E.out(seg(k, 0.6, 1));
      })
    ];
  };

  CUTS.mvp = function (s, r) {
    var line = ['golem', 'warden', 'magin', 'twin', 'villager', 'creeper_s', 'wolf'];
    var cast = line.map(function (id) { return show(id); });
    var AL = show('allay');
    C.title = 'MVP · ' + String(s.name || 'THE SQUAD').toUpperCase().slice(0, 22); C.sub = s.dmg ? s.dmg + ' DAMAGE · +500 AURA' : '+500 AURA';
    return [
      shot(1.8, function (k) { CT.estab(k, { x: 0 }); }, function (k, t) { cast.forEach(function (a, i) { stand(a, (i - 3) * 1.25, 0, t); faceTo(a, (i - 3) * 1.25, 9); }); put(AL, 0, 0.6, 0, 2.6 + Math.sin(t * 0.003) * 0.15); if (once('mv')) sfx('victory'); }),
      shot(2.0, function (k) { CT.low(k, cast[3]); }, function (k, t) {
        cast.forEach(function (a, i) { stand(a, (i - 3) * 1.25, 0, t); faceTo(a, (i - 3) * 1.25, 9); if (a.rA) a.rA.rotation.x = -3 * E.out(seg(k, 0.1 + i * 0.05, 0.4 + i * 0.05)); a.root.position.y = Math.abs(Math.sin(t * 0.008 + i)) * 0.25 * k; });
        put(AL, 0, 0.6, 0, 2.6 + Math.sin(t * 0.003) * 0.15);
        if (Math.floor(t / 80) % 2 === 0) burst((r() - 0.5) * 8, 5, (r() - 0.5) * 2, ['#ffd84d', '#ff2e9a', '#2ef2ff', '#4dff8c'], 6, 2, 1.6, 0.07, { g: 0.25 });
      })
    ];
  };

  CUTS.escape = function (s, r) {
    var H = show('herobrine'), E3 = show('e303');
    C.title = 'THEY WILL RETURN'; C.sub = 'THE VILLAINS FORFEIT';
    return [
      shot(1.6, function (k) { CT.side(k, { x: 1 }); }, function (k, t) { portal.visible = true; portal.position.set(4.5, 0, -1); portal.rotation.y = -PI / 2; put(H, lerp(0, 3.4, k), -0.5); faceTo(H, 6, -1); walk(H, t * 0.001); put(E3, lerp(-1.2, 2.6, k), 0.6); faceTo(E3, 6, -1); walk(E3, t * 0.001); }),
      shot(1.6, function (k) { CAM(lerp(-0.8, 0.2, E.io(k)), lerp(1.5, 1.9, k), lerp(6.2, 5.4, k), 3.9, 1.3, -0.4, 44); }, function (k, t) {
        portal.visible = true; put(H, 3.6, -0.5); faceTo(H, -5, 0); emote(H, 'smug'); VK.crackle(H, t * 0.001, 0.5); put(E3, 3.9, 0.6); faceTo(E3, -5, 0);
        H.root.visible = E3.root.visible = k < 0.7; if (k > 0.7 && once('es')) { burst(4.5, 1.5, -1, ['#a040ff', '#ffffff'], 60, 3, 0.8, 0.1); sfx('pop'); }
      })
    ];
  };

  // ---------------------------------------------------------------- squad micro-cuts (2.5–4 s)
  function villainTarget(s) { var v = show(villainId(s.b || s.target || 'herobrine')); return v; }
  CUTS.golem = function (s, r) {
    var G = show('golem'), V = villainTarget(s); C.tag = '🛡️ IRON GOLEM · CRATE';
    return [shot(1.2, function (k) { CT.low(k, G); }, function (k, t) { stand(G, BX, AX, t); stand(V, AX, BX, t); if (G.rA) { G.rA.rotation.x = -3 * E.out(k); G.lA.rotation.x = -3 * E.out(k); } crate.visible = true; crate.position.set(BX, 2.9 + 0.2 * E.out(k), 0.6); if (once('gw')) sfx('creak'); }),
      shot(1.5, function (k) { CT.side(k, { x: 0 }); }, function (k, t) {
        stand(G, BX, AX, t); if (G.rA) { G.rA.rotation.x = lerp(-3, -0.8, E.out(seg(k, 0, 0.2))); G.lA.rotation.x = G.rA.rotation.x; }
        var p = seg(k, 0.1, 0.55); crate.visible = p < 1; crate.position.set(lerp(BX, AX, p), 2.9 + Math.sin(p * PI) * 1.5 - p * 1.2, lerp(0.6, 0, p)); crate.rotation.set(p * 6, p * 4, 0);
        if (p >= 1 && once('gh')) { hit(V, 0xffd84d, 1.2); burst(AX, 1.4, 0, ['#a5814e', '#6b4a2e', '#ffd84d'], 40, 4, 0.8, 0.12); sfx('crunch'); }
        reset(V); if (p < 1) stand(V, AX, BX, t); else knock(V, seg(k, 0.55, 1) * 0.6, AX, 1, 1.4);
      }, { slow: [0.5, 0.65, 0.35] })];
  };
  CUTS.warden = function (s, r) {
    var Wd = show('warden'), V = villainTarget(s); C.tag = '🫀 WARDEN · SONIC BOOM';
    return [shot(1.1, function (k) { CT.close(k, Wd); }, function (k, t) { stand(Wd, BX, AX, t); stand(V, AX, BX, t); if (Wd.jaw) Wd.jaw.rotation.x = 0.6 * E.out(k); if (Wd.tL) { Wd.tL.rotation.z = Math.sin(t * 0.03) * 0.3; Wd.tR.rotation.z = -Wd.tL.rotation.z; } if (once('wh')) sfx('heartbeat'); }),
      shot(1.6, function (k) { CT.ots(k, Wd, V); }, function (k, t) {
        stand(Wd, BX, AX, t); if (Wd.jaw) Wd.jaw.rotation.x = 0.7;
        for (var i = 0; i < 3; i++) { var rk = seg(k, i * 0.12, i * 0.12 + 0.5); if (rk > 0 && rk < 1) ring(i, lerp(BX + 0.8, AX, rk), 1.8, 0, 0.4 + rk * 0.5, 0x2ef2e2, true, PI / 2, 0.85 * (1 - rk * 0.6)); else RINGS[i].visible = false; }
        if (k > 0.45 && once('wb')) { hit(V, 0x2ef2e2, 1.4); sfx('boom'); }
        reset(V); if (k < 0.45) stand(V, AX, BX, t); else knock(V, seg(k, 0.45, 1) * 0.7, AX, 1, 2.2);
      }, { slow: [0.4, 0.6, 0.35] })];
  };
  CUTS.creeper = function (s, r) {
    var Cr = show('creeper_w'), V = villainTarget(s); C.tag = '💥 WILD CREEPER · KABOOM';
    return [shot(1.2, function (k) { CT.side(k, { x: 0 }); }, function (k, t) { put(Cr, lerp(BX - 1, AX - 1, E.in(k)), 0); faceTo(Cr, AX, 0); walk(Cr, t * 0.001, 0.9, 14); stand(V, AX, BX, t); if (once('cs')) sfx('hiss'); }),
      shot(1.4, function (k) { CT.crash(k, Cr); }, function (k, t) {
        put(Cr, AX - 1, 0); faceTo(Cr, AX, 0); Cr.root.scale.setScalar(k < 0.5 ? 1 + Math.sin(k * 60) * 0.06 + k * 0.3 : 1.15); Cr.root.visible = k < 0.5;
        if (k > 0.5 && once('cb')) { burst(AX - 1, 1, 0, ['#ffffff', '#ffd84d', '#ff7a1a', '#4dff8c'], 90, 7, 1, 0.16, { up: 3 }); hit(V, 0xffd84d, 1.8); sfx('boom'); C.flashA = 1; C.flashCol = '#ffe9a0'; }
        if (k > 0.5) ring(0, AX - 1, 0.05, 0, (k - 0.5) * 14, 0xffd84d, false, 0, 0.9 * (1 - k));
        reset(V); if (k < 0.5) stand(V, AX, BX, t); else knock(V, seg(k, 0.5, 1) * 0.7, AX, 1, 2);
      })];
  };
  CUTS.shades = function (s, r) {
    var Cr = show('creeper_s'), V = villainTarget(s); C.tag = '😎 SHADES CREEPER · DRIVE-BY ×1.5';
    return [shot(2.4, function (k) { CT.side(k, { x: Math.max(-4, Math.min(4, lerp(-12, 12, k) * 0.45)) }); }, function (k, t) {
      car.visible = true; var x = lerp(-12, 12, k); car.position.set(x, Math.abs(Math.sin(t * 0.012)) * 0.35, 2.2); car.rotation.set(0, 0, Math.sin(t * 0.012) * 0.05);
      put(Cr, x - 0.2, 2.2, PI, 1.0 + car.position.y); stand(V, AX, 2, t); faceTo(V, x, 2.2); emote(V, 'hurt');
      if (once('dr')) sfx('bounceBeat'); if (Math.floor(t / 90) % 3 === 0) burst(x - 1.8, 0.3, 2.2, ['#ff4fd8', '#2ef2ff'], 3, 1, 0.5, 0.06);
    })];
  };
  CUTS.allay = function (s, r) {
    var Al = show('allay'), B = show('twin'), V = villainTarget(s); C.tag = '💙 ALLAY · SHIELD UP';
    return [shot(2.6, function (k) { CT.orbit(k, { x: BX }, 0.5); }, function (k, t) {
      stand(B, BX, AX, t); stand(V, AX, BX, t); put(Al, BX + Math.cos(t * 0.004) * 0.9, Math.sin(t * 0.004) * 0.9, null, 2.2 + Math.sin(t * 0.006) * 0.15); faceTo(Al, BX, 0);
      if (Al.wl) { Al.wl.rotation.y = Math.sin(t * 0.04) * 0.8; Al.wr.rotation.y = -Al.wl.rotation.y; }
      shieldM.visible = k > 0.25; shieldM.position.set(BX, 1.1, 0); shieldM.scale.setScalar(E.back(seg(k, 0.25, 0.5)) * 1.0 + 0.001);
      if (k > 0.25 && once('sh')) sfx('chime');
      if (k > 0.55 && k < 0.75) bolt(0, headOf(V, _v3).clone(), _v1.set(BX + 1.2, 1.4, 0), Math.floor(t / 50), 0.05); else BOLTS[0].forEach(function (m) { m.visible = false; });
      if (k > 0.6 && once('blk')) { burst(BX + 1.2, 1.4, 0, ['#9fe8ff', '#ffffff'], 30, 3, 0.5, 0.07); sfx('clank'); }
    })];
  };
  CUTS.villager = function (s, r) {
    var Vg = show('villager'); C.tag = '🧑‍🌾 VILLAGER · TOTEM OF UNDYING';
    return [shot(2.6, function (k) { CT.close(k * 0.5, Vg); }, function (k, t) {
      stand(Vg, 0, 0, t); Vg.root.rotation.y = 0.3; totem.visible = k > 0.3; totem.position.set(0.3, 1.6 + E.out(seg(k, 0.3, 0.7)) * 0.9, 0.6); totem.rotation.y = t * 0.006;
      if (k > 0.3 && once('tt')) { sfx('hrmm'); sfx('sparkle', 0.3); }
      if (k > 0.5) burst(0.3, 2.4, 0.6, ['#ffd84d', '#4dff8c', '#ffffff'], 3, 1.5, 0.8, 0.05, { g: -0.2 });
    })];
  };
  CUTS.dragon = function (s, r) {
    var D = show('dragon'), V = villainTarget(s); C.tag = '🐉 ENDER DRAGON · SKY BEAM';
    return [shot(1.2, function (k) { CT.sky(k, _v3.set(D.root.position.x, D.root.position.y, D.root.position.z)); }, function (k, t) { put(D, lerp(-10, -2, k), -4, PI / 2, lerp(9, 6.5, k)); P.flap(D, t * 0.008); P.serpent(D, t * 0.001, k); stand(V, AX, 0, t); if (once('dg')) sfx('roar', 0, 0.9); }),
      shot(1.6, function (k) { CT.orbit(k, { x: 1 }, -0.8); }, function (k, t) {
        put(D, lerp(-2, 1, k), -4, PI / 2, lerp(6.5, 5, k)); P.flap(D, t * 0.006); P.serpent(D, t * 0.001, 1);
        var mp = _v2.set(D.root.position.x + 1.6, D.root.position.y - 0.3, D.root.position.z);
        if (k > 0.15 && k < 0.7) beam(mp.clone(), chestOf(V, _v3).clone(), 0xc04dff, 0.14); else beamCore.visible = beamGlow.visible = false;
        if (k > 0.2 && once('dbh')) { hit(V, 0xc04dff, 1.5); sfx('boom'); }
        reset(V); if (k < 0.2) stand(V, AX, 0, t); else knock(V, seg(k, 0.2, 1) * 0.6, AX, 1, 1.8);
      }, { slow: [0.15, 0.4, 0.35] })];
  };
  CUTS.skeleton = function (s, r) {
    var Sk = show('skeleton'), V = villainTarget(s); C.tag = '🏹 SKELETON · HEADSHOT';
    return [shot(1.0, function (k) { CT.close(k, Sk); }, function (k, t) { stand(Sk, BX, AX, t); P.aim(Sk, E.out(k)); stand(V, AX, BX, t); if (Sk.jaw) Sk.jaw.rotation.x = 0.3; }),
      shot(1.6, function (k) { CT.pov(k, Sk, V); }, function (k, t) {
        stand(Sk, BX, AX, t); P.aim(Sk, 1); for (var i = 0; i < 3; i++) { var ak = seg(k, i * 0.15, i * 0.15 + 0.35), arw = ARROWS[i]; arw.visible = ak > 0 && ak < 1; arw.position.set(lerp(BX + 0.5, AX, ak), lerp(1.5, 1.7, ak), 0); if (ak > 0.02 && once('sa' + i)) sfx('twang'); }
        if (k > 0.65 && once('shh')) hit(V, 0xffffff, 1.2);
        reset(V); if (k < 0.65) stand(V, AX, BX, t); else knock(V, seg(k, 0.65, 1) * 0.5, AX, 1, 1.2);
      })];
  };
  CUTS.wolf = function (s, r) {
    var Wf = show('wolf'), V = villainTarget(s); C.tag = '🐺 WOLF · BITE';
    return [shot(2.4, function (k) { CT.side(k, { x: 0.5 }); }, function (k, t) {
      var j = seg(k, 0.1, 0.55); put(Wf, lerp(BX, AX - 0.5, E.in(j)), 0); Wf.root.position.y = Math.sin(seg(k, 0.4, 0.6) * PI) * 1.2; faceTo(Wf, AX, 0); walk(Wf, t * 0.001, 0.9, 16);
      if (k > 0.55 && once('wfb')) { hit(V, 0xffffff, 1); sfx('thud'); }
      reset(V); if (k < 0.55) stand(V, AX, BX, t); else { stand(V, AX, BX, t); V.root.rotation.y += Math.sin(t * 0.05) * 0.3; emote(V, 'hurt'); }
    })];
  };
  CUTS.ultimate = function (s, r) {
    var B = show('twin'), MG = show('magin'), G = show('golem'), Wd = show('warden'); C.tag = '✨ AURA NOVA · SQUAD ULTIMATE';
    return [shot(1.4, function (k) { CT.low(k, B); }, function (k, t) { stand(B, 0, 0, t); B.root.rotation.y = 0; stand(MG, -1.6, 1, t); stand(G, 1.8, -0.6, t); stand(Wd, -2.6, -1, t); B.root.position.y = E.out(k) * 1.2; if (B.lA) { B.lA.rotation.z = -1.4 * k; B.rA.rotation.z = 1.4 * k; } emote(B, 'angry'); if (once('ul')) sfx('charge', 0, 1.2); }),
      shot(1.8, function (k) { CT.top(k, { x: 0 }); }, function (k, t) {
        stand(B, 0, 0, t); B.root.position.y = 1.2; stand(MG, -1.6, 1, t); stand(G, 1.8, -0.6, t); stand(Wd, -2.6, -1, t);
        ring(0, 0, 1.2, 0, k * 12, 0xff2e9a, false, 0, 0.9 * (1 - k)); ring(1, 0, 0.05, 0, k * 9, 0x2ef2ff, false, 0, 0.9 * (1 - k));
        if (once('ul2')) { C.flashA = 1; C.flashCol = '#ff9ad8'; sfx('boom'); C.shakeA = 0.5; }
        burst(0, 1.4, 0, ['#ff2e9a', '#2ef2ff', '#ffd84d'], 5, 6, 0.8, 0.08);
      })];
  };
  CUTS.rally = function (s, r) {
    var MG = show('magin'), B = show('twin'); C.tag = '🎙️ MAGIN-X · RALLY';
    return [shot(2.8, function (k) { CT.low(k, MG); }, function (k, t) {
      stand(MG, 0, 0, t); MG.root.rotation.y = 0.2; if (MG.rA) MG.rA.rotation.x = -2.8 * E.out(seg(k, 0.1, 0.4)); if (MG.halo) MG.halo.rotation.y = t * 0.004; stand(B, -1.6, -0.8, t); faceTo(B, 0, 0);
      if (MG.glowMats) MG.glowMats.forEach(function (m) { if (m.color) { m.userData.c0 = m.userData.c0 || m.color.clone(); m.color.copy(m.userData.c0).multiplyScalar(1 + Math.sin(t * 0.01) * 0.3); } });
    })];
  };
  CUTS.ghost = function (s, r) {
    var who = s.a === 'dragon' ? 'dragon' : 'skeleton', Gh = show(who); C.tag = who === 'dragon' ? '👻 THE DRAGON\'S GHOST' : '👻 THE SKELETON\'S GHOST';
    return [shot(3.0, function (k) { CT.dolly(k * 0.6, Gh); }, function (k, t) {
      (who === 'dragon' ? egg : bones).visible = true; (who === 'dragon' ? egg : bones).position.set(0, 0, 0);
      put(Gh, 0, 0, 0, 0.4 + Math.sin(t * 0.002) * 0.15 + k * 0.4); if (who === 'dragon') { Gh.root.scale.setScalar(0.45); P.flap(Gh, t * 0.004, 0.4); }
      Gh.root.visible = Math.floor(t / 90) % 5 !== 0; ghostM.visible = true; ghostM.position.set(0, (Gh.h || 1.9) * 0.5 + Gh.root.position.y, 0); ghostM.scale.set(1.0, (Gh.h || 1.9) * 1.1, 0.8);
      ghostM.material.opacity = 0.15 + Math.sin(t * 0.006) * 0.06;
      burst(0, 0.4, 0, ['#9ff6ff', '#ffffff'], 1, 0.5, 1.4, 0.05, { g: -0.15 });
    })];
  };
  var BIG = { ambush: 1, killSkeleton: 1, killDragon: 1, beatTwin: 1, doubleTeam: 1, transform: 1, stagger: 0, twinDown: 1, defeat: 1, mvp: 1, escape: 1 };
  var PREF_SETS = {
    ambush: ['rooftop', 'village', 'phone', 'desert'], killSkeleton: ['deepdark', 'nether', 'village', 'phone'], killDragon: ['end', 'rooftop', 'ocean', 'desert'],
    warden: ['deepdark', 'deepdark', 'nether'], dragon: ['end', 'rooftop'], shades: ['rooftop', 'village', 'desert'], ghost: ['deepdark', 'end', 'phone'],
    mvp: ['village', 'rooftop', 'phone', 'end'], escape: ['nether', 'end', 'phone'], transform: ['nether', 'end', 'deepdark', 'phone']
  };

  // ================================================================== lip-sync v2 (visemes from the spoken text + live loudness)
  var VIS = { a: [0.95, 0.95], h: [0.7, 0.9], e: [0.45, 1.18], i: [0.4, 1.2], y: [0.4, 1.15], o: [0.75, 0.55], u: [0.6, 0.5], w: [0.5, 0.5], q: [0.5, 0.55],
    m: [0, 0.9], b: [0, 0.9], p: [0, 0.92], f: [0.15, 1.05], v: [0.15, 1.05], ' ': [0.05, 1], '.': [0, 1], ',': [0.05, 1], '!': [0.05, 1], '?': [0.05, 1] };
  var lip = { open: 0, wide: 1, env: 0, prevAmp: 0, nod: 0 };
  function speech() {
    var V = window.MaginNeuralVoice;
    if (!V || !V.speaking) return null;
    return { who: window.activeSpeakerId || V.who, text: V.text || '', at: V.startedAt || 0, dur: V.duration || 0 };
  }
  function speechProgress(sp) {
    var est = sp.dur > 0 ? sp.dur * 1000 : Math.max(900, sp.text.length * 62);
    return cl((performance.now() - sp.at) / est);
  }
  function lipSync(dt, t) {
    var sp = speech(), amp = window.getActiveSpeakerAmplitude ? (+window.getActiveSpeakerAmplitude() || 0) : 0;
    lip.env += (amp - lip.env) * Math.min(1, dt * 22);
    var who = sp ? (sp.who === 'creeper' ? 'creeper_w' : sp.who) : null;
    for (var id in C.cast) {
      var a = C.cast[id]; if (!a || !a.root.visible) continue;
      var speaking = who === id && sp;
      if (!speaking) { if (a.jaw && a.id !== 'warden' && a.id !== 'dragon') a.jaw.rotation.x *= 0.8; continue; }
      var pg = speechProgress(sp), txt = sp.text.toLowerCase(), ch = txt.charAt(Math.min(txt.length - 1, Math.floor(pg * txt.length))) || ' ';
      var v = VIS[ch] || (/[a-z]/.test(ch) ? [0.32, 0.92] : [0.05, 1]);
      var loud = sp.dur > 0 || amp > 0 ? cl(0.25 + lip.env * 1.4) : 0.8;
      if (lip.env < 0.03 && amp >= 0 && window.getActiveSpeakerAmplitude) loud *= 0.4;
      lip.open += (v[0] * loud - lip.open) * Math.min(1, dt * 26); lip.wide += (v[1] - lip.wide) * Math.min(1, dt * 20);
      if (a.jaw) a.jaw.rotation.x = lip.open * (id === 'dragon' ? 0.7 : 0.5);
      if (a.jawPlate) a.jawPlate.scale.x = lip.wide;
      if (a.head) { a.head.rotation.x += Math.sin(t * 0.009) * 0.03 * lip.env - lip.nod * 0.1; a.head.rotation.z = Math.sin(t * 0.004) * 0.04; }
      if (amp - lip.prevAmp > 0.16) lip.nod = Math.min(1, 0.5 + amp);
      lip.nod *= 0.9; lip.prevAmp = amp;
      if (a.browL && amp > 0.35) { a.browL.position.y += 0.012; a.browR.position.y += 0.012; }
    }
  }

  // ================================================================== overlay drawing
  var pix = [];
  function seedPixels(converge) {
    pix.length = 0;
    var L = (K.Plat && K.Plat.list) || [], n = K.lowEnd() ? 140 : 260;
    for (var i = 0; i < n; i++) {
      var b = L.length ? L[i % L.length] : { l: 20, t: H() * 0.2, r: W() - 20, b: H() * 0.8 };
      var x = b.l + Math.random() * (b.r - b.l), y = b.t + Math.random() * (b.b - b.t);
      pix.push({ x: x, y: y, vx: (Math.random() - 0.5) * 60, vy: -40 - Math.random() * 160, s: 3 + Math.random() * 5, c: Math.random() < 0.5 ? '#ff7ad8' : (Math.random() < 0.5 ? '#6ff6ff' : '#e8e0ff'), x0: x, y0: y, conv: converge });
    }
  }
  function wrapText(text, maxW, font, maxLines) {
    g2.font = font; var words = String(text || '').split(/\s+/), lines = [], cur = '';
    for (var i = 0; i < words.length; i++) { var t = cur ? cur + ' ' + words[i] : words[i]; if (g2.measureText(t).width > maxW && cur) { lines.push(cur); cur = words[i]; if (lines.length >= maxLines) break; } else cur = t; }
    if (cur && lines.length < maxLines) lines.push(cur);
    return lines;
  }
  function drawOverlay(dt) {
    if (!g2) return;
    var w = W(), h = H();
    g2.clearRect(0, 0, w, h);
    var ph = C.phase, inK = ph === 'in' ? cl(C.pt / 0.42) : 1, outK = ph === 'out' ? cl(C.pt / 0.42) : 0;
    // dissolve pixels (in: fly up from the bubbles · out: fly back into them)
    if (ph === 'in' || ph === 'out') {
      for (var i = 0; i < pix.length; i++) {
        var p = pix[i], k = ph === 'in' ? inK : outK;
        var x = ph === 'in' ? p.x0 + p.vx * k : lerp(p.x0 + p.vx, p.x0, E.out(k)), y = ph === 'in' ? p.y0 + p.vy * k * 1.4 : lerp(p.y0 + p.vy * 1.4, p.y0, E.out(k));
        g2.globalAlpha = ph === 'in' ? 1 - k * 0.8 : k; g2.fillStyle = p.c; g2.fillRect(x, y, p.s, p.s);
      }
      g2.globalAlpha = 1;
    }
    // letterbox
    var bar = h * 0.075 * (ph === 'in' ? E.out(inK) : ph === 'out' ? 1 - E.in(outK) : 1);
    g2.fillStyle = '#000'; g2.fillRect(0, 0, w, bar); g2.fillRect(0, h - bar, w, bar);
    // flash + glitch + vignette
    if (C.flashA > 0.01) { g2.globalAlpha = Math.min(0.85, C.flashA); g2.fillStyle = C.flashCol || '#fff'; g2.fillRect(0, bar, w, h - bar * 2); g2.globalAlpha = 1; }
    if (C.glitchA > 0.02) {
      for (var gi = 0; gi < 7; gi++) { var gy = Math.random() * h, gh = 2 + Math.random() * 10; g2.globalAlpha = C.glitchA * 0.6; g2.fillStyle = gi % 2 ? '#ff2442' : '#2ef2ff'; g2.fillRect(Math.random() * 30 - 15, gy, w, gh); }
      g2.globalAlpha = 1;
    }
    // micro-cut tag (top letterbox) / skip hint
    g2.textBaseline = 'middle';
    // tag left, "tap to skip" right: the tag shrinks to fit, the hint steps aside if there's still no room
    var skipW = 0;
    if (C.t < 2200 && bar > 10) { g2.font = '600 11px sans-serif'; skipW = g2.measureText('tap to skip').width + 20; }
    if (C.tag && bar > 10) {
      var tf = 13; g2.font = '900 ' + tf + 'px sans-serif';
      while (tf > 9 && g2.measureText(C.tag).width > w - 28 - skipW) { tf--; g2.font = '900 ' + tf + 'px sans-serif'; }
      if (g2.measureText(C.tag).width > w - 28 - skipW) skipW = 0;
      g2.fillStyle = '#ffffff'; g2.textAlign = 'left'; g2.fillText(C.tag, 14, bar / 2);
    }
    if (skipW) { g2.font = '600 11px sans-serif'; g2.fillStyle = 'rgba(255,255,255,0.55)'; g2.textAlign = 'right'; g2.fillText('tap to skip', w - 12, bar / 2); }
    // HP bar (Twin beaten)
    if (C.hp && C.hp.max > 0 && ph !== 'out') {
      var bw = Math.min(220, w * 0.55), bx = 14, by = bar + 12, hk = C.hp.hitAt ? cl((C.t - C.hp.hitAt) / 700) : 0;
      var v = lerp(C.hp.from, C.hp.to, E.out(hk)) / C.hp.max;
      g2.fillStyle = 'rgba(0,0,0,0.55)'; g2.fillRect(bx - 3, by - 3, bw + 6, 16);
      g2.fillStyle = '#5a1020'; g2.fillRect(bx, by, bw * C.hp.from / C.hp.max, 10);
      g2.fillStyle = v > 0.5 ? '#4dff8c' : v > 0.25 ? '#ffd84d' : '#ff4d4d'; g2.fillRect(bx, by, bw * v, 10);
      if (hk > 0 && hk < 1) { g2.strokeStyle = '#ff2442'; g2.lineWidth = 2; g2.beginPath(); var cx = bx + bw * v; g2.moveTo(cx, by - 4); g2.lineTo(cx - 6, by + 5); g2.lineTo(cx + 3, by + 14); g2.stroke(); }
      g2.font = '800 10px sans-serif'; g2.fillStyle = '#fff'; g2.textAlign = 'left'; g2.fillText('HP ' + Math.round(v * C.hp.max) + ' / ' + C.hp.max, bx + bw + 8, by + 5);
    }
    // subtitles (whoever is speaking), word by word
    var sp = speech();
    if (sp && sp.text && ph !== 'in') {
      var name = NAME[sp.who] || NAME[sp.who === 'creeper' ? 'creeper_w' : ''] || String(sp.who || '').toUpperCase();
      var col = COLOR[sp.who] || '#ff7ad8', maxW = w - 36, font = '700 15px sans-serif';
      var lines = wrapText(sp.text, maxW, font, 2), pg = speechProgress(sp);
      var total = sp.text.split(/\s+/).length, said = Math.floor(pg * total + 0.5), base = h - bar - 14 - lines.length * 20;
      g2.fillStyle = 'rgba(0,0,0,0.45)'; g2.fillRect(10, base - 24, w - 20, lines.length * 20 + 30);
      g2.textAlign = 'center'; g2.font = '900 12px sans-serif'; g2.fillStyle = col; g2.fillText(name, w / 2, base - 10);
      var wi = 0;
      for (var li = 0; li < lines.length; li++) {
        var ws = lines[li].split(' '); g2.font = font; var lw = g2.measureText(lines[li]).width, x0 = w / 2 - lw / 2, ly = base + 10 + li * 20;
        g2.textAlign = 'left';
        for (var j = 0; j < ws.length; j++) { var word = ws[j] + (j < ws.length - 1 ? ' ' : ''); g2.fillStyle = wi < said - 1 ? '#ffffff' : wi === said - 1 || wi === said ? col : 'rgba(255,255,255,0.45)'; g2.fillText(word, x0, ly); x0 += g2.measureText(word).width; wi++; }
      }
    }
    // title card
    if (ph === 'title' && C.title) {
      var tk = cl(C.pt / 0.35), sc = lerp(1.7, 1, E.out(tk)), ty = h * 0.62;
      g2.save(); g2.translate(w / 2, ty); g2.scale(sc, sc); g2.globalAlpha = tk;
      g2.textAlign = 'center'; g2.font = '900 ' + Math.round(Math.min(30, w / 13)) + 'px Impact, "Arial Black", sans-serif';
      var parts = C.title.split(' · '), fs0 = Math.round(Math.min(30, w / 13)), stack = parts.length > 1 && g2.measureText(C.title).width > w * 0.88;
      // stacked: VILLAIN / · MOVE · / VICTIM — every line shrunk until it fits the 9:16 width
      var lines = stack ? parts.map(function (p, i) { return (parts.length === 3 && i === 1) || (parts.length === 2 && i === 1) ? '· ' + p + ' ·' : p; }) : [C.title];
      var widest = 0; lines.forEach(function (l) { widest = Math.max(widest, g2.measureText(l).width); });
      var fs = widest > w * 0.88 ? Math.max(14, Math.floor(fs0 * w * 0.88 / widest)) : fs0, lh = fs * 1.08;
      g2.font = '900 ' + fs + 'px Impact, "Arial Black", sans-serif';
      g2.lineWidth = Math.max(3, fs / 6); g2.strokeStyle = '#000'; g2.lineJoin = 'round';
      var y0 = -((lines.length - 1) * lh) / 2;
      lines.forEach(function (l, i) { var y = y0 + i * lh; g2.fillStyle = stack && i === 1 ? '#ff2442' : '#ffffff'; g2.strokeText(l, 0, y); g2.fillText(l, 0, y); });
      if (C.sub) { g2.font = '800 14px sans-serif'; g2.fillStyle = 'rgba(255,255,255,0.92)'; g2.lineWidth = 3; g2.strokeText(C.sub, 0, y0 + lines.length * lh + 6); g2.fillText(C.sub, 0, y0 + lines.length * lh + 6); }
      g2.restore();
    }
  }

  // ================================================================== playback
  function applyLook(set, wx) {
    var D = SETS[set];
    var top = new T.Color(D.sky[0]), mid = new T.Color(D.sky[1]), bot = new T.Color(D.sky[2]), fogC = new T.Color(D.fog[0]);
    var hs = new T.Color(D.hemi[0]), hg = new T.Color(D.hemi[1]), hi = D.hemi[2], sc = new T.Color(D.sun[0]), si = D.sun[1];
    var tint = null;
    if (wx === 'storm') { tint = new T.Color(0x2a3550); hi *= 0.7; si *= 0.5; }
    else if (wx === 'blood') tint = new T.Color(0x8a0a12);
    else if (wx === 'snow') tint = new T.Color(0xdfe8ff);
    else if (wx === 'golden') tint = new T.Color(0xffa040);
    if (tint) { [top, mid, fogC].forEach(function (c) { c.lerp(tint, 0.45); }); bot.lerp(tint, 0.25); hs.lerp(tint, 0.3); sc.lerp(tint, 0.35); }
    skyU.uTop.value.copy(top); skyU.uMid.value.copy(mid); skyU.uBot.value.copy(bot);
    cs.background.copy(mid); cs.fog.color.copy(fogC); cs.fog.near = D.fog[1]; cs.fog.far = D.fog[2];
    hemi.color.copy(hs); hemi.groundColor.copy(hg); hemi.intensity = hi; sun.color.copy(sc); sun.intensity = si;
    moon.visible = wx === 'blood';
    var a = D.amb;
    if (wx === 'storm') a = 'rain'; else if (wx === 'snow') a = 'snow';
    ambStart(a);
  }
  function hideAll() { for (var id in RIGS) { var hr = RIGS[id]; hr.root.visible = false; hr._s = null; hr._y = null; reset(hr); hr.root.position.set(0, 0, 0); } for (var n in built) built[n].g.visible = false; resetProps(); RINGS.forEach(function (m) { m.visible = false; }); beamCore.visible = beamGlow.visible = false; fx.clear(); }

  function play(s) {
    if (!s || !CUTS[s.kind]) return false;
    if (C.on) end(true);
    if (s.twin) twinProfile = s.twin;
    var seed = (s.seed | 0) || Math.floor(Math.random() * 1e9), r = rngOf(seed);
    hideAll();
    C.cast = {}; C.fired = {}; C.title = ''; C.sub = ''; C.tag = ''; C.hp = null; C.shakeA = 0; C.flashA = 0; C.glitchA = 0; C.speakRig = null;
    C.kind = s.kind; C.spec = s; C.big = s.big != null ? !!s.big : !!BIG[s.kind];
    var pref = PREF_SETS[s.kind], set = pref && r() < 0.75 ? pickR(r, pref) : pickR(r, SET_NAMES);
    var wx = r() < 0.45 ? 'clear' : pickR(r, WX);
    if (set === 'phone' || set === 'deepdark' || set === 'ocean') { if (wx === 'snow' || wx === 'golden') wx = 'clear'; }
    C.setName = set; C.wx = wx;
    try { buildSet(set).g.visible = true; } catch (e) { log('set ' + e); }
    applyLook(set, wx);
    try { C.shots = CUTS[s.kind](s, r) || []; } catch (e) { log('build ' + s.kind + ': ' + (e && e.stack || e)); C.shots = []; }
    if (!C.shots.length) { hideAll(); return false; }
    C.on = true; C.phase = 'in'; C.pt = 0; C.si = 0; C.sc = 0; C.t = 0; C.talkT = 0; C.linesSeen = 0; C.lastWho = null; C.lastSpeakAt = 0; C.frames = 0;
    var R = K.renderer && K.renderer();
    if (R) { try { C.savedPR = R.getPixelRatio(); Q.pr = Math.min(K.qualityPr ? K.qualityPr() : 2, K.lowEnd() ? 1 : Math.min(1.25, window.devicePixelRatio || 1)); R.setPixelRatio(Q.pr); R.shadowMap && (C.savedShadow = R.shadowMap.enabled, R.shadowMap.enabled = false); } catch (e) {} }
    Q.fx = K.lowEnd() ? 0.6 : 1;
    sizeOverlay(); seedPixels(false);
    ov.style.display = 'block';
    var gl = document.getElementById('gl'); if (gl) { gl.style.transition = 'none'; gl.style.opacity = '0'; }
    ['bk', 'fr'].forEach(function (id) { var el = document.getElementById(id); if (el) el.style.visibility = 'hidden'; });
    try { K.cue('cinemaStart', s.kind + '#' + (s.tok || 0)); } catch (e) {}
    K.kick();
    return true;
  }
  function end(silent) {
    if (!C.on) return;
    C.on = false; C.phase = 'off';
    hideAll();
    ov.style.display = 'none'; if (g2) g2.clearRect(0, 0, W(), H());
    var gl = document.getElementById('gl'); if (gl) gl.style.opacity = '1';
    ['bk', 'fr'].forEach(function (id) { var el = document.getElementById(id); if (el) el.style.visibility = 'visible'; });
    var R = K.renderer && K.renderer();
    if (R) { try { if (C.savedPR) R.setPixelRatio(C.savedPR); if (R.shadowMap && C.savedShadow != null) R.shadowMap.enabled = C.savedShadow; } catch (e) {} }
    try { K.cue('cinemaEnd', C.kind + '#' + ((C.spec && C.spec.tok) || 0)); } catch (e) {}
  }
  function curShot() { return C.shots[Math.min(C.si, C.shots.length - 1)]; }
  function speakerRig(who) {
    if (!who) return null;
    var id = who === 'creeper' ? 'creeper_w' : who;
    if (C.cast[id]) return C.cast[id];
    var a = rig(id); if (!a) return null;
    // a speaker who isn't in the shot steps in at the edge of the set
    a.root.visible = true; C.cast[id] = a; reset(a);
    put(a, 0.5, 2.6); faceTo(a, 0, 8);
    if (id === 'dragon') { a._y = 4; a._s = 0.6; }
    if (id === 'allay') a._y = 1.6;
    return a;
  }
  function step(tn, dt) {
    if (!C.on) return;
    try { stepInner(tn, dt); } catch (e) { log('step ' + (e && e.stack || e)); end(); }
  }
  function stepInner(tn, dt) {
    var realMs = dt * 1000; C.t += realMs; C.pt += dt; C.frames++;
    frameAvg = frameAvg * 0.94 + realMs * 0.06;
    if (C.frames > 40 && frameAvg > 22 && Q.pr > 0.8) {
      Q.pr = Math.max(0.75, Q.pr - 0.25); Q.fx = Math.max(0.4, Q.fx - 0.2); C.frames = 0;
      var R = K.renderer && K.renderer(); if (R) { try { R.setPixelRatio(Q.pr); } catch (e) {} }
    }
    var gl = document.getElementById('gl');
    var sp = speech();
    if (sp) { if (sp.who !== C.lastWho || sp.text !== C.lastText) { C.linesSeen++; C.lastWho = sp.who; C.lastText = sp.text; } C.lastSpeakAt = C.t; }
    var tscale = 1;
    for (var rid in C.cast) {
      var ra = C.cast[rid]; if (!ra) continue;
      try { P.reset(ra); } catch (e) {}
      ra.root.scale.setScalar(ra._s || 1); ra.root.rotation.x = 0; ra.root.rotation.z = 0;
      if (ra.browL) { ra.browL.rotation.z = ra.browR.rotation.z = 0; ra.browL.position.y = ra.browR.position.y = 0.3 * ra.s; }
      if (ra.eyeHalo) ra.eyeHalo.scale.setScalar(1);
      if (ra.rA) { if (ra._rAz == null) ra._rAz = ra.rA.position.z; ra.rA.position.z = ra._rAz; }
      if (ra._y != null) ra.root.position.y = ra._y;
    }
    if (C.phase === 'in') {
      if (gl) gl.style.opacity = String(E.io(cl(C.pt / 0.42)));
      if (C.pt >= 0.42) { C.phase = 'shots'; C.pt = 0; if (gl) gl.style.opacity = '1'; }
    }
    if (C.phase === 'shots' || C.phase === 'in') {
      var S = curShot(), k = cl(C.sc / S.d);
      if (S.slow && k >= S.slow[0] && k <= S.slow[1]) tscale = S.slow[2];
      C.sc += dt * tscale;
      k = cl(C.sc / S.d);
      S.act(k, C.t); S.cam(k);
      if (C.sc >= S.d) {
        C.si++; C.sc = 0; C.fired['_cut' + C.si] = true;
        RINGS.forEach(function (m) { m.visible = false; }); SLASH.forEach(function (m) { m.visible = false; });
        if (C.si >= C.shots.length) { C.si = C.shots.length - 1; C.phase = 'talk'; C.pt = 0; C.talkT = 0; }
      }
    } else if (C.phase === 'talk') {
      var L = curShot(); L.act(1, C.t);
      C.talkT += dt;
      var maxTalk = C.big ? 9 : 4.5, wantLines = (C.spec && C.spec.talk) || 0;
      if (sp) {
        var a = speakerRig(sp.who);
        if (a) { if (C.speakRig !== a) { C.speakRig = a; C.speakAt = C.t; } CT.close(cl((C.t - C.speakAt) / 2600), a); }
        else L.cam(1);
      } else L.cam(1);
      var quietFor = (C.t - C.lastSpeakAt) / 1000;
      var waiting = C.linesSeen < wantLines && C.talkT < 3.2;
      if (C.talkT > maxTalk || (!sp && !waiting && (C.lastSpeakAt === 0 ? C.talkT > 0.5 : quietFor > 0.7))) { C.phase = C.big && C.title ? 'title' : 'out'; C.pt = 0; if (C.phase === 'out') seedPixels(true); }
    } else if (C.phase === 'title') {
      var L2 = curShot(); L2.act(1, C.t); if (C.speakRig && C.pt < 0.05) { /* hold */ } L2.cam(1);
      if (C.pt >= 1.5) { C.phase = 'out'; C.pt = 0; seedPixels(true); }
    } else if (C.phase === 'out') {
      var L3 = curShot(); L3.act(1, C.t); L3.cam(1);
      if (gl) gl.style.opacity = String(1 - E.io(cl(C.pt / 0.42)));
      if (C.pt >= 0.42) { end(); return; }
    }
    lipSync(dt, C.t);
    // camera shake + light decay
    if (C.shakeA > 0.001) { cam.position.x += (Math.random() - 0.5) * C.shakeA; cam.position.y += (Math.random() - 0.5) * C.shakeA * 0.7; C.shakeA *= Math.pow(0.02, dt); }
    C.flashA *= Math.pow(0.004, dt); C.glitchA *= Math.pow(0.02, dt); flashL.intensity *= Math.pow(0.01, dt);
    if (C.wx === 'storm' && Math.random() < dt * 0.35) { C.flashA = Math.max(C.flashA, 0.35); C.flashCol = '#dfe8ff'; sfx('thud', 0, 0.3); }
    fx.update(dt * tscale); ambStep(dt, C.t);
    drawOverlay(dt);
  }
  function render(R) {
    if (!C.on || !R) return;
    try { R.render(cs, cam); } catch (e) { log('render ' + e); end(); }
  }

  window.Cinema = {
    cmd: function (raw) {
      var o; try { o = typeof raw === 'string' ? JSON.parse(raw) : raw; } catch (e) { return false; }
      if (!o) return false;
      switch (o.op) {
        case 'play': return play(o);
        case 'skip': if (C.on && C.phase !== 'out') { C.phase = 'out'; C.pt = 0; seedPixels(true); } return true;
        case 'stop': end(true); return true;
        case 'reset': C.used = {}; return true;
        case 'twin': twinProfile = o.twin || null; return true;
      }
      return false;
    },
    active: function () { return C.on; },
    busy: function () { return C.on; },
    step: step,
    render: render,
    resize: function () { if (C.on) sizeOverlay(); },
    kinds: function () { return Object.keys(CUTS); },
    sets: function () { return SET_NAMES.slice(); },
    _state: function () { return { on: C.on, phase: C.phase, kind: C.kind, set: C.setName, wx: C.wx, shots: C.shots.length, si: C.si, title: C.title, tag: C.tag, cast: Object.keys(C.cast), lines: C.linesSeen, pr: Q.pr }; },
    _cam: function () { return cam; },
    _scene: function () { return cs; }
  };
})();
