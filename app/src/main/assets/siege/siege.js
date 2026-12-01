/*
 * ⚔️ SIEGE — phase 1 (core). Runs inside the chat's 3D mob stage (same three.js scene as mobs.js).
 *
 * Kotlin (SiegeEngine) is the brain and the room-sync authority; every phone receives the same
 * seeded commands, so everyone in the room sees the same ambush:
 *   Siege.cmd({op:'ambush', seed, intensity, twin, quality})  instant: 303 slays the Skeleton (bone pile
 *        on the input bar, 💀 SLAIN) while Herobrine kills the Ender Dragon in a lightning storm (Egg relic)
 *   {op:'hit', grade, dmg, from, target, id}      a graded message lands: scanner sweep → grade → projectile
 *   {op:'heal', who, amt, id}                    CAP detected: villains heal
 *   {op:'attack', who, id}                       villain strikes a chat bubble (box + bubble knock-back)
 *   {op:'hp', herobrine, e303}                   HP sync (0..1000)
 *   {op:'forfeit'}                               villains kneel + flee → golden resurrection
 *   {op:'slain', skeleton, dragon}               permadeath state (bone pile / egg relic persist)
 *   {op:'twin', twin}                            Player Twin profile (colours, weapon, Range Mode)
 *   {op:'sync', ...}                             late joiner: villains already on stage, no cinematic
 *   {op:'end'}                                   tidy up
 * Photosensitivity: at most 3 flashes per second. Quality Governor: S/A/B/C tiers from frame time.
 */
(function () {
  'use strict';
  var K = window.Mobs && window.Mobs._k, VK = window.VoxKit;
  if (!K || !VK) { window.Siege = { cmd: function () {}, step: function () {}, busy: function () { return false; }, active: function () { return false; } }; return; }
  var T = K.THREE, scene = K.scene(), E = K.E, rand = K.rand, pick = K.pick, clamp = K.clamp, lerp = K.lerp, now = K.now;
  var Audio = K.Audio;
  function W() { return K.W(); }
  function H() { return K.H(); }
  function world(x, y, z) { return K.world(x, y, z); }

  var S = {
    on: false, phase: 'idle', t0: 0, seed: 1, intensity: 2,
    hp: { herobrine: 1000, e303: 1000 },
    tier: 'A', dtAvg: 16, tierAt: 0,
    flashes: [], fx: [], boxes: [], bonePile: null, egg: null, labels: [],
    villains: {}, twin: null, magin: null, twinProfile: null
  };
  var TIERS = { S: { parts: 1.0, bolts: 7, boxes: 16 }, A: { parts: 0.7, bolts: 5, boxes: 12 }, B: { parts: 0.45, bolts: 3, boxes: 8 }, C: { parts: 0.25, bolts: 2, boxes: 5 } };
  function Q() { return TIERS[S.tier] || TIERS.A; }
  function cue(kind, id) { K.cue(kind, id || ''); }

  // deterministic rng from the shared seed so every phone stages the same beats
  var rs = 1;
  function srand(seed) { rs = (seed | 0) || 1; }
  function rnd() { rs = (rs * 1664525 + 1013904223) | 0; return ((rs >>> 0) % 100000) / 100000; }

  // ------------------------------------------------------------------ helpers
  function flash(c, a) {
    var t = now();
    S.flashes = S.flashes.filter(function (x) { return t - x < 1000; });
    if (S.flashes.length >= 3) return; // ≤ 3 flashes / second
    S.flashes.push(t);
    K.addFx({ k: 'flash', c: c || '#ffffff', a: Math.min(a || 0.35, 0.45), life: 260 });
    cue('siegeFlash', c || '#ffffff');
  }
  function burst(x, y, n, colors, speed, up) { K.burstPixels(x, y, Math.max(4, Math.round(n * Q().parts)), colors, speed || 160, up || 80); }
  function label(text, color, x, y, life, size) {
    var c = document.createElement('canvas'); c.width = 512; c.height = 128; var g = c.getContext('2d');
    g.font = '900 64px monospace'; g.textAlign = 'center'; g.textBaseline = 'middle';
    g.lineWidth = 12; g.strokeStyle = 'rgba(0,0,0,0.85)'; g.strokeText(text, 256, 66);
    g.fillStyle = color || '#ffffff'; g.shadowColor = color || '#ffffff'; g.shadowBlur = 18; g.fillText(text, 256, 66);
    var tex = new T.CanvasTexture(c); if ('colorSpace' in tex) tex.colorSpace = T.SRGBColorSpace;
    var sp = new T.Sprite(new T.SpriteMaterial({ map: tex, transparent: true, depthWrite: false, depthTest: false }));
    var sz = size || 1; sp.scale.set(220 * sz, 55 * sz, 1); sp.renderOrder = 30;
    var p = world(x, y, 80); sp.position.copy(p); scene.add(sp);
    var L = { sp: sp, born: now(), life: life || 1800, y0: p.y, sz: sz };
    S.labels.push(L); K.kick();
    return L;
  }
  function stepLabels(t) {
    for (var i = S.labels.length - 1; i >= 0; i--) {
      var L = S.labels[i], q = (t - L.born) / L.life;
      if (L.life > 0 && q >= 1) { scene.remove(L.sp); L.sp.material.map.dispose(); L.sp.material.dispose(); S.labels.splice(i, 1); continue; }
      var sp = E.spring(Math.min(1, (t - L.born) / 420));
      L.sp.scale.set(220 * L.sz * sp, 55 * L.sz * sp, 1);
      if (L.life > 0) { L.sp.position.y = L.y0 + q * 30; L.sp.material.opacity = q > 0.8 ? 1 - (q - 0.8) / 0.2 : 1; }
    }
  }
  var _v = new T.Vector3();
  function screenOf(o) { return K.screenOf(o); }
  function bubbleRect(id) {
    var P = K.Plat.list;
    for (var i = 0; i < P.length; i++) if (P[i].id === id) return P[i];
    return P.length ? P[P.length - 1] : null;
  }
  function floor() { return K.resFloor(); }
  function header() { return K.Res.header || 90; }

  // ------------------------------------------------------------------ cast (VoxKit rigs, px scale)
  var PX = 46; // 1.95 units tall ≈ 90 px
  function addRig(a, id, scale) {
    a.root.scale.setScalar(scale || 1);
    a.root.traverse(function (o) { if (o.isMesh) { o.castShadow = !K.lowEnd(); } });
    a.root.visible = false; scene.add(a.root);
    a.hx0 = 0;
    K.JawSync.reg(id, { root: a.root, head: a.head, jaw: a.jaw, body: a.body, glow: a.glowMats || (a.eyeMat ? [a.eyeMat] : null) });
    return a;
  }
  function herobrine() {
    if (!S.villains.herobrine) {
      var a = addRig(VK.herobrine(PX), 'herobrine');
      S.villains.herobrine = { a: a, x: W() * 0.24, y: header() + 150, bob: 0, recoil: 0, kneel: 0 };
    }
    return S.villains.herobrine;
  }
  function e303() {
    if (!S.villains.e303) {
      var a = addRig(VK.entity303(PX), 'e303');
      S.villains.e303 = { a: a, x: W() * 0.78, y: header() + 170, bob: 0, recoil: 0, kneel: 0 };
    }
    return S.villains.e303;
  }
  function magin() {
    if (!S.magin) S.magin = { a: addRig(VK.maginx(PX * 0.9), 'magin'), x: 52, y: floor() - 6 };
    return S.magin;
  }
  function twinRig(p) {
    p = p || {};
    var a = VK.humanoid({ kind: 'twin', s: PX, skin: p.skin || 0xC8946E, hair: p.hair || 0x2B1B10, shirt: p.shirt || 0x45E6E0, sleeve: p.shirt || 0x45E6E0, pants: p.pants || 0x1C3C9F, shoes: 0x333333, hand: p.skin || 0xC8946E });
    VK.face(a.head, PX, VK.mat(0xffffff), VK.mat(p.eyes || 0x3B4CC0), 0.22, 0.1);
    var hand = VK.hand(a.rA, PX), wpn = new T.Group(); hand.add(wpn);
    var weapon = p.weapon || 'bow';
    if (weapon === 'bow') {
      var wood = VK.mat(0x7A5230), str = VK.mat(0xEEEEEE, { glow: true });
      for (var i = -3; i <= 3; i++) wpn.add(VK.box(0.05 * PX, 0.13 * PX, 0.05 * PX, wood, 0, i * 0.12 * PX, Math.abs(i) * Math.abs(i) * 0.012 * PX, true));
      wpn.add(VK.box(0.01 * PX, 0.8 * PX, 0.01 * PX, str, 0, 0, 0.13 * PX, true));
      wpn.rotation.x = -Math.PI / 2;
    } else {
      var col = weapon === 'trident' ? 0x2EF2E2 : 0x9FFFFF;
      wpn.add(VK.box(0.06 * PX, 0.22 * PX, 0.06 * PX, VK.mat(0x5A3A1E), 0, 0, 0));
      wpn.add(VK.box(0.1 * PX, 0.95 * PX, 0.05 * PX, VK.mat(col, { emissive: 0x8A5BFF, ei: 1.1 }), 0, 0.62 * PX, 0));
    }
    a.weapon = weapon;
    return addRig(a, 'twin');
  }
  function twin() {
    if (!S.twin) S.twin = { a: twinRig(S.twinProfile), x: W() * 0.5, y: floor() - 4, range: !S.twinProfile || S.twinProfile.range !== false, lunge: null };
    return S.twin;
  }
  function rebuildTwin() {
    if (!S.twin) return;
    var vis = S.twin.a.root.visible;
    scene.remove(S.twin.a.root); K.JawSync.reg('twin', null);
    S.twin = null; var tw = twin(); tw.a.root.visible = vis;
  }
  function place(rig, x, y, z) { rig.root.position.copy(world(x, y, z || 0)); }

  // ------------------------------------------------------------------ props: bones, egg, bolts, arrows
  function bonePile(x) {
    if (S.bonePile) return S.bonePile;
    var g = new T.Group(), bone = VK.mat(0xD9D9D9), dark = VK.mat(0x8A8A8A);
    for (var i = 0; i < 9; i++) {
      var b = VK.box((0.1 + (i % 3) * 0.05) * PX, 0.06 * PX, 0.06 * PX, i % 4 === 0 ? dark : bone, (rand(-0.35, 0.35)) * PX, 0.03 * PX + (i % 2) * 0.05 * PX, rand(-0.1, 0.1) * PX);
      b.rotation.set(rand(-0.4, 0.4), rand(0, 3), rand(-0.6, 0.6)); g.add(b);
    }
    var skull = VK.box(0.22 * PX, 0.22 * PX, 0.22 * PX, bone, 0.12 * PX, 0.11 * PX, 0.05 * PX);
    skull.add(VK.box(0.06 * PX, 0.05 * PX, 0.01 * PX, VK.mat(0x111111), -0.05 * PX, 0.02 * PX, 0.112 * PX, true));
    skull.add(VK.box(0.06 * PX, 0.05 * PX, 0.01 * PX, VK.mat(0x111111), 0.05 * PX, 0.02 * PX, 0.112 * PX, true));
    skull.rotation.set(0.2, -0.5, 0.3); g.add(skull);
    scene.add(g);
    S.bonePile = { g: g, x: x, born: now() };
    return S.bonePile;
  }
  function dragonEgg(x, y) {
    if (S.egg) return S.egg;
    var g = new T.Group(), dk = VK.mat(0x14081E), md = VK.mat(0x2A1240), gl = VK.mat(0xB04DFF, { glow: true });
    [[0.34, 0.12, 0], [0.42, 0.14, 0.12], [0.44, 0.14, 0.26], [0.38, 0.12, 0.4], [0.26, 0.1, 0.52], [0.12, 0.06, 0.6]].forEach(function (r, i) {
      g.add(VK.box(r[0] * PX, r[1] * PX, r[0] * PX, i % 2 ? md : dk, 0, r[2] * PX, 0));
    });
    for (var k = 0; k < 5; k++) g.add(VK.box(0.03 * PX, 0.03 * PX, 0.03 * PX, gl, rand(-0.15, 0.15) * PX, rand(0.1, 0.5) * PX, 0.22 * PX, true));
    scene.add(g);
    S.egg = { g: g, x: x, y: y, born: now() };
    return S.egg;
  }
  var boltMat = new T.MeshBasicMaterial({ color: 0xE8FBFF, transparent: true, opacity: 0.95, blending: T.AdditiveBlending, depthWrite: false });
  var boltMatR = new T.MeshBasicMaterial({ color: 0xFF2442, transparent: true, opacity: 0.95, blending: T.AdditiveBlending, depthWrite: false });
  function bolt(x0, y0, x1, y1, mat, life) {
    var segs = [], n = 9, g = new T.Group();
    for (var i = 0; i < n; i++) { var m = new T.Mesh(VK.boltGeo, mat || boltMat); g.add(m); segs.push(m); }
    VK.bolt(segs, world(x0, y0, 40), world(x1, y1, 40), rand(0, 999), 46, 4);
    scene.add(g);
    S.fx.push({ k: 'bolt', g: g, born: now(), life: life || 220 });
    Audio.crackle(0, 0.25);
    return g;
  }
  function storm(n, x, y) {
    var c = Math.min(n, Q().bolts);
    for (var i = 0; i < c; i++) {
      (function (i) {
        setTimeout(function () {
          var bx = x != null ? x + rand(-30, 30) : rand(W() * 0.1, W() * 0.9);
          bolt(bx + rand(-60, 60), header() - 40, bx, y != null ? y : rand(header() + 60, floor() - 40));
          if (i % 2 === 0) flash('#dff6ff', 0.28);
        }, i * 140 + rand(0, 90));
      })(i);
    }
    Audio.boom(0.05);
  }
  var arrowMat = VK.mat(0x6B4E2C), tipMat = VK.mat(0xCFCFCF), fletch = VK.mat(0xFFFFFF);
  function projectile(kind, x0, y0, x1, y1, ms, onHit) {
    var g = new T.Group();
    if (kind === 'arrow') {
      g.add(VK.box(0.6 * PX, 0.035 * PX, 0.035 * PX, arrowMat, 0, 0, 0, true));
      g.add(VK.box(0.08 * PX, 0.07 * PX, 0.07 * PX, tipMat, 0.32 * PX, 0, 0, true));
      g.add(VK.box(0.1 * PX, 0.1 * PX, 0.01 * PX, fletch, -0.28 * PX, 0, 0, true));
    } else if (kind === 'beam') {
      var m = new T.Mesh(VK.boltGeo, new T.MeshBasicMaterial({ color: 0x2EF2FF, transparent: true, opacity: 0.9, blending: T.AdditiveBlending, depthWrite: false }));
      g.add(m); g.userData.beam = m;
    } else {
      g.add(new T.Mesh(new T.BoxGeometry(14, 14, 14), new T.MeshBasicMaterial({ color: 0xFF2442, transparent: true, opacity: 0.9, blending: T.AdditiveBlending })));
    }
    scene.add(g);
    S.fx.push({ k: 'proj', kind: kind, g: g, born: now(), life: ms || 360, x0: x0, y0: y0, x1: x1, y1: y1, onHit: onHit });
    if (kind === 'arrow') Audio.twang(0); else if (kind === 'beam') Audio.charge(0, 0.25);
    K.kick();
  }

  // ------------------------------------------------------------------ 3D chat boxes (physical boxes on the bubbles)
  var boxEdge = new T.MeshBasicMaterial({ color: 0xff2e9a, transparent: true, opacity: 0.75, blending: T.AdditiveBlending, depthWrite: false });
  var boxBack = new T.MeshBasicMaterial({ color: 0x120a22, transparent: true, opacity: 0.35, depthWrite: false });
  function makeBox() {
    var g = new T.Group(), edges = [];
    for (var i = 0; i < 4; i++) { var e = new T.Mesh(VK.boltGeo, boxEdge); g.add(e); edges.push(e); }
    var back = new T.Mesh(new T.BoxGeometry(1, 1, 1), boxBack); back.renderOrder = -1; g.add(back);
    g.visible = false; scene.add(g);
    return { g: g, edges: edges, back: back, id: null, rz: 0, vz: 0, rx: 0, vx: 0, glow: 0 };
  }
  function stepBoxes(dt) {
    var P = K.Plat.list, max = S.on ? Q().boxes : 0;
    while (S.boxes.length < Math.min(max, P.length)) S.boxes.push(makeBox());
    for (var i = 0; i < S.boxes.length; i++) {
      var B = S.boxes[i], r = P[P.length - 1 - i];
      if (!S.on || !r || i >= max) { B.g.visible = false; B.id = null; continue; }
      B.id = r.id;
      var w = r.r - r.l, h = r.b - r.t, c = world((r.l + r.r) / 2, (r.t + r.b) / 2, -14), d = 16;
      B.g.visible = true; B.g.position.copy(c);
      B.edges[0].position.set(0, h / 2, 0); B.edges[0].scale.set(w + 6, 2.4, d);
      B.edges[1].position.set(0, -h / 2, 0); B.edges[1].scale.set(w + 6, 2.4, d);
      B.edges[2].position.set(-w / 2, 0, 0); B.edges[2].scale.set(2.4, h + 6, d);
      B.edges[3].position.set(w / 2, 0, 0); B.edges[3].scale.set(2.4, h + 6, d);
      B.back.position.set(0, 0, -d / 2); B.back.scale.set(w, h, 2);
      // spring wobble after a hit
      B.vz += (-90 * B.rz - 9 * B.vz) * dt; B.rz += B.vz * dt;
      B.vx += (-90 * B.rx - 9 * B.vx) * dt; B.rx += B.vx * dt;
      B.g.rotation.set(B.rx, 0, B.rz);
      B.glow = Math.max(0, B.glow - dt * 1.5);
    }
    boxEdge.opacity = 0.45 + Math.max.apply(null, S.boxes.map(function (b) { return b.glow; }).concat([0])) * 0.5;
  }
  function knockBox(id, power) {
    for (var i = 0; i < S.boxes.length; i++) if (S.boxes[i].id === id) { var B = S.boxes[i]; B.vz += (rand(0, 1) < 0.5 ? -1 : 1) * 6 * power; B.vx += 4 * power; B.glow = 1; }
  }

  // ------------------------------------------------------------------ the ambush (no prep time)
  function ambush(o) {
    S.on = true; S.phase = 'ambush'; S.t0 = now(); srand(o.seed || 7); S.intensity = o.intensity == null ? 2 : o.intensity;
    if (o.twin) S.twinProfile = o.twin;
    S.hp.herobrine = 1000; S.hp.e303 = 1000;
    K.endSkit();
    var fy = floor();
    K.addFx({ k: 'vignette', c1: 'rgba(80,0,20,0.35)', c2: 'rgba(10,0,10,0.85)', a: 0.7, life: 5200 });
    Audio.siren(0, 1.2); Audio.heartbeat(0.2);
    label('⚠ SIEGE INCOMING', '#ff2442', W() / 2, header() + 90, 1700, 1.15);

    // ① Entity 303 slays the Skeleton on the input bar
    var sk = K.Res.sk, sx = sk ? sk.x : W() * 0.6;
    var v3 = e303(); v3.a.root.visible = false;
    setTimeout(function () {
      v3.x = clamp(sx + 56, 60, W() - 40); v3.y = fy; v3.a.root.visible = true; place(v3.a, v3.x, v3.y, 24);
      v3.a.body.rotation.y = -1.2;
      burst(v3.x, v3.y - 40, 40, ['#ff2442', '#1a0008', '#ff7a8a'], 220, 120); Audio.vwoop(0);
    }, 450);
    setTimeout(function () {
      // blade slash arc
      bolt(sx + 50, fy - 80, sx - 30, fy - 10, boltMatR, 180); Audio.shing(0); flash('#ff2442', 0.3);
      v3.a.rA.rotation.x = -2.2;
      K.shake(0.6, 380);
    }, 1050);
    setTimeout(function () {
      K.Slain.skeleton = true; cue('siegeSlain', 'skeleton');
      burst(sx, fy - 40, 70, ['#d9d9d9', '#ffffff', '#8a8a8a'], 260, 160); Audio.crunch(0); Audio.thud(0.05);
      var bp = bonePile(sx); bp.g.position.copy(world(sx, fy, 18));
      label('💀 SLAIN', '#ffffff', sx, fy - 120, 2600, 1.05);
      v3.a.rA.rotation.x = 0;
    }, 1250);

    // ② Herobrine kills the Ender Dragon in a lightning storm (Egg relic)
    var dragon = K.Slain.dragon ? null : K.mob('dragon');
    var hb = herobrine();
    setTimeout(function () {
      hb.x = W() * 0.26; hb.y = header() + 150; hb.a.root.visible = true; place(hb.a, hb.x, hb.y, 30);
      storm(4, hb.x, hb.y + 40); label('⚡ HEROBRINE', '#e8fbff', hb.x, hb.y - 110, 1500, 0.9);
      if (dragon) { K.show(dragon, W() + 120, header() + 120, -40); dragon.root.rotation.y = -Math.PI / 2; S.dragonFly = { s: now(), m: dragon }; }
    }, 1600);
    setTimeout(function () {
      if (!dragon) return;
      var dp = screenOf(dragon.root);
      for (var i = 0; i < Math.min(5, Q().bolts); i++) setTimeout(function () { bolt(hb.x, hb.y - 40, dp.x + rand(-40, 40), dp.y + rand(-20, 20)); }, i * 90);
      flash('#dff6ff', 0.4); Audio.roar(0.05, 1.1); K.shake(0.8, 700);
    }, 3300);
    setTimeout(function () {
      if (!dragon) return;
      var dp = screenOf(dragon.root);
      S.dragonFly = null; K.hide(dragon);
      K.Slain.dragon = true; cue('siegeSlain', 'dragon');
      burst(dp.x, dp.y, 120, ['#c04dff', '#7a2bd8', '#e7b6ff', '#14081e'], 320, 140); Audio.boom(0); Audio.firework(0.2);
      var ex = clamp(dp.x, 60, W() - 60), ey = header() + 56;
      var egg = dragonEgg(ex, ey); egg.g.position.copy(world(ex, ey, 10));
      label('🐉 DRAGON DOWN · 🥚 RELIC', '#c04dff', W() / 2, header() + 130, 2600, 0.95);
    }, 3800);

    // ③ battle stations: villains take position, MAGIN-X + the Player Twin answer
    setTimeout(function () {
      v3.a.body.rotation.y = -0.4;
      var mg = magin(); mg.x = 52; mg.y = floor() - 4; mg.a.root.visible = true;
      var tw = twin(); tw.x = W() * 0.5; tw.y = floor() - 4; tw.a.root.visible = true;
      burst(tw.x, tw.y - 40, 40, ['#45e6e0', '#ffffff', '#1c9c9f'], 180, 120);
      S.phase = 'battle';
      label('⚔️ DEFEND THE CHAT', '#ffd84d', W() / 2, header() + 90, 2200, 1.05);
      cue('siegeBattle', '');
    }, 4700);
    return 5000;
  }

  /** Late joiner / reopened chat: put everyone where they belong without the cinematic. */
  function sync(o) {
    S.on = true; S.phase = 'battle'; srand(o.seed || 7);
    if (o.twin) S.twinProfile = o.twin;
    if (o.hp) { S.hp.herobrine = o.hp.herobrine; S.hp.e303 = o.hp.e303; }
    slain(o);
    var hb = herobrine(); hb.a.root.visible = S.hp.herobrine > 0;
    var v3 = e303(); v3.a.root.visible = S.hp.e303 > 0; v3.x = W() * 0.78; v3.y = header() + 170;
    magin().a.root.visible = true; twin().a.root.visible = true;
  }

  function slain(o) {
    K.Slain.skeleton = !!o.skeleton; K.Slain.dragon = !!o.dragon;
    if (o.skeleton && !S.bonePile) { var sx = K.Res.sk ? K.Res.sk.x : W() * 0.6, bp = bonePile(sx); bp.g.position.copy(world(sx, floor(), 18)); }
    if (!o.skeleton && S.bonePile) { scene.remove(S.bonePile.g); S.bonePile = null; }
    if (o.dragon && !S.egg) { var eg = dragonEgg(W() * 0.82, header() + 56); eg.g.position.copy(world(eg.x, eg.y, 10)); }
    if (!o.dragon && S.egg) { scene.remove(S.egg.g); S.egg = null; }
    K.kick();
  }

  // ------------------------------------------------------------------ combat beats
  var GRADE_COL = { MID: '#9aa0b4', CAP: '#4dff8c', COOL: '#4da3ff', REAL: '#ffd84d', SAVAGE: '#ff4d6d', GODLIKE: '#ff2e9a' };
  function scanner(r, col, cb) {
    var x = (r.l + r.r) / 2, w = r.r - r.l;
    var m = new T.Mesh(new T.BoxGeometry(w + 12, 3, 2), new T.MeshBasicMaterial({ color: 0x2EF2FF, transparent: true, opacity: 0.9, blending: T.AdditiveBlending, depthWrite: false }));
    scene.add(m);
    S.fx.push({ k: 'scan', g: m, born: now(), life: 420, r: r, done: cb });
    Audio.buttons(0, 3);
  }
  function hit(o) {
    if (!S.on) return;
    var target = o.target === 'e303' ? e303() : herobrine();
    var r = bubbleRect(o.id), col = GRADE_COL[o.grade] || '#ffffff';
    var fire = function () {
      if (r) {
        label(o.grade + (o.dmg ? ' · ' + o.dmg : ''), col, (r.l + r.r) / 2, r.t - 18, 1500, 0.8);
        K.addFx({ k: 'ring', x: (r.l + r.r) / 2, y: (r.t + r.b) / 2, maxR: Math.max(40, (r.r - r.l) * 0.6), w: 4, c: col, life: 600 });
        knockBox(o.id, 0.4);
      }
      if (o.grade === 'MID' || !o.dmg) { Audio.thud(0); return; }
      var tp = screenOf(target.a.head);
      var from = o.from === 'magin' ? magin() : twin();
      from.a.root.visible = true;
      var fp = screenOf(from.a.rA);
      var land = function () {
        target.recoil = 1; burst(tp.x, tp.y, 30 + o.dmg / 4, [col, '#ffffff', '#2a0010'], 200, 60);
        K.addPart({ k: 'aura', x: tp.x, y: tp.y - 40, vx: 0, vy: 0, g: 0, life: 1500, ch: '-' + o.dmg, c: col, drag: 1 });
        K.shake(0.25 + o.dmg / 400, 260); Audio.clank(0);
        if (o.grade === 'GODLIKE') { storm(3, tp.x, tp.y); flash('#ff2e9a', 0.3); Audio.sonic(0.05); }
        cue('siegeLanded', o.target || 'herobrine');
      };
      if (o.from === 'magin' || o.grade === 'GODLIKE') projectile('beam', fp.x, fp.y, tp.x, tp.y, 300, land);
      else if (S.twin && !S.twin.range) { S.twin.lunge = { s: now(), x0: S.twin.x, tx: tp.x }; setTimeout(land, 300); Audio.whoosh(0, 0.3); }
      else projectile('arrow', fp.x, fp.y, tp.x, tp.y, 340, land);
    };
    if (r && o.grade !== 'MID') scanner(r, col, fire); else fire();
  }
  function heal(o) {
    var v = o.who === 'e303' ? e303() : herobrine(), p = screenOf(v.a.head);
    for (var i = 0; i < 18; i++) K.addPart({ k: 'spark', x: p.x + rand(-26, 26), y: p.y + rand(0, 60), vx: rand(-10, 10), vy: rand(-90, -40), g: 0, life: rand(600, 1000), s: 4, c: pick(['#4dff8c', '#b6ffcf']), drag: 0.98 });
    K.addPart({ k: 'aura', x: p.x, y: p.y - 50, vx: 0, vy: 0, g: 0, life: 1500, ch: '+' + (o.amt || 20) + ' CAP HEAL', c: '#4dff8c', drag: 1 });
    Audio.sparkle(0);
  }
  function attack(o) {
    if (!S.on) return;
    var r = bubbleRect(o.id); if (!r) return;
    var cx = (r.l + r.r) / 2, cy = (r.t + r.b) / 2;
    if (o.who === 'e303') {
      var v = e303(), p = screenOf(v.a.rA);
      projectile('slash', p.x, p.y, cx, cy, 260, function () { bolt(r.l - 10, cy - 14, r.r + 10, cy + 14, boltMatR, 200); Audio.shing(0); knockBox(r.id, 1); cue('siegeKick', r.id); K.shake(0.35, 240); });
    } else {
      var hb = herobrine();
      bolt(cx + rand(-30, 30), header() - 30, cx, cy); flash('#dff6ff', 0.25);
      knockBox(r.id, 1.2); cue('siegeKick', r.id); K.shake(0.45, 300); Audio.boom(0.02);
      hb.cast = now();
    }
  }
  function forfeit() {
    if (!S.on) return;
    S.phase = 'forfeit';
    label('🏳️ VILLAINS FORFEIT', '#ffd84d', W() / 2, header() + 100, 2600, 1.1);
    Audio.missionPassed(0.1);
    ['herobrine', 'e303'].forEach(function (k, i) {
      var v = S.villains[k]; if (!v) return;
      v.kneel = now();
      setTimeout(function () { var p = screenOf(v.a.root); burst(p.x, p.y - 40, 50, k === 'e303' ? ['#ff2442', '#1a0008'] : ['#e8fbff', '#2cb5c4'], 220, 120); Audio.vwoop(0); v.a.root.visible = false; }, 1500 + i * 300);
    });
    setTimeout(resurrect, 2300);
  }
  function resurrect() {
    S.phase = 'resurrect';
    Audio.victory(0); Audio.chord(0.1, [523.3, 659.3, 784], 1.6, 0.18);
    if (S.bonePile) {
      var bx = S.bonePile.x, fy = floor();
      var beam = new T.Mesh(new T.BoxGeometry(46, 600, 46), new T.MeshBasicMaterial({ color: 0xffd84d, transparent: true, opacity: 0.5, blending: T.AdditiveBlending, depthWrite: false }));
      beam.position.copy(world(bx, fy - 300, 0)); scene.add(beam);
      S.fx.push({ k: 'beam', g: beam, born: now(), life: 1600 });
      setTimeout(function () {
        if (S.bonePile) { scene.remove(S.bonePile.g); S.bonePile = null; }
        K.Slain.skeleton = false; cue('siegeRevived', 'skeleton');
        burst(bx, fy - 40, 60, ['#ffd84d', '#ffffff', '#ffe9a0'], 220, 160);
        if (K.Res.sk) { K.Res.sk.born = now(); K.pop(K.Res.sk.m, 1); }
      }, 900);
    }
    if (S.egg) {
      var e = S.egg, ep = { x: e.x, y: e.y };
      setTimeout(function () {
        burst(ep.x, ep.y, 70, ['#ffd84d', '#c04dff', '#ffffff'], 260, 120); Audio.crunch(0); Audio.roar(0.1, 0.9);
        scene.remove(e.g); S.egg = null;
        K.Slain.dragon = false; cue('siegeRevived', 'dragon');
        var d = K.mob('dragon'); K.show(d, ep.x, ep.y, -30); d.root.rotation.y = Math.PI / 2;
        S.dragonFly = { s: now(), m: d, out: true, x0: ep.x, y0: ep.y };
      }, 1300);
    }
    label('✨ GOLDEN RESURRECTION', '#ffd84d', W() / 2, header() + 150, 2800, 1.05);
    setTimeout(end, 4200);
  }
  function end() {
    S.on = false; S.phase = 'idle';
    ['herobrine', 'e303'].forEach(function (k) { var v = S.villains[k]; if (v) v.a.root.visible = false; });
    if (S.magin) S.magin.a.root.visible = false;
    if (S.twin) S.twin.a.root.visible = false;
    if (S.dragonFly && !S.dragonFly.out) { K.hide(S.dragonFly.m); S.dragonFly = null; }
    cue('siegeEnded', '');
    K.kick();
  }

  // ------------------------------------------------------------------ per-frame
  function step(t, dt) {
    // quality governor
    S.dtAvg += (dt * 1000 - S.dtAvg) * 0.05;
    if (S.on && t - S.tierAt > 2500) {
      var order = ['S', 'A', 'B', 'C'], i = order.indexOf(S.tier);
      if (S.dtAvg > 24 && i < 3) { S.tier = order[i + 1]; S.tierAt = t; }
      else if (S.dtAvg < 15 && i > 0 && !S.lockTier) { S.tier = order[i - 1]; S.tierAt = t; }
    }
    stepLabels(t);
    stepBoxes(dt);
    var fy = floor();
    // villains hover + crackle + recoil + kneel
    var hb = S.villains.herobrine;
    if (hb && hb.a.root.visible) {
      hb.recoil = Math.max(0, hb.recoil - dt * 3);
      var hy = hb.y + Math.sin(t / 600) * 8 - (hb.kneel ? 0 : 0);
      place(hb.a, hb.x - hb.recoil * 24, hy, 30);
      hb.a.body.rotation.z = hb.recoil * 0.3;
      VK.crackle(hb.a, t / 1000, hb.kneel ? 0.1 : 0.6 + 0.4 * Math.sin(t / 300));
      if (hb.kneel) { var kq = clamp((t - hb.kneel) / 500, 0, 1); hb.a.body.rotation.x = kq * 0.5; hb.a.lL.rotation.x = -kq * 1.2; }
      if (hb.cast && t - hb.cast < 400) hb.a.rA.rotation.x = -2.6 * (1 - (t - hb.cast) / 400); else hb.a.rA.rotation.x = -0.2;
    }
    var v3 = S.villains.e303;
    if (v3 && v3.a.root.visible) {
      v3.recoil = Math.max(0, v3.recoil - dt * 3);
      if (S.phase === 'battle' || S.phase === 'forfeit') {
        // perch on the top-most bubble on the right, else hover upper right
        var tx = W() * 0.78, ty = header() + 170, P = K.Plat.list;
        for (var pi = 0; pi < P.length; pi++) { var pr = P[pi]; if (pr.r > W() * 0.55 && pr.t > header() + 40) { tx = clamp((pr.l + pr.r) / 2 + 20, 60, W() - 40); ty = pr.t; break; } }
        v3.x = lerp(v3.x, tx, Math.min(1, dt * 2.5)); v3.y = lerp(v3.y, ty, Math.min(1, dt * 2.5));
      }
      place(v3.a, v3.x + v3.recoil * 22, v3.y, 26);
      v3.a.body.rotation.z = -v3.recoil * 0.3;
      if (v3.a.blades) v3.a.blades.forEach(function (b, i) { b.rotation.z = Math.sin(t / 400 + i) * 0.15; });
      if (v3.kneel) { var k3 = clamp((t - v3.kneel) / 500, 0, 1); v3.a.body.rotation.x = k3 * 0.5; }
    }
    if (S.magin && S.magin.a.root.visible) {
      var mg = S.magin; mg.y = fy - 4;
      place(mg.a, mg.x, mg.y - 10 - Math.sin(t / 700) * 5, 40);
      if (mg.a.halo) mg.a.halo.rotation.y = t / 600;
      mg.a.body.rotation.y = 0.5;
    }
    if (S.twin && S.twin.a.root.visible) {
      var tw = S.twin; tw.y = fy - 4;
      var x = tw.x;
      if (tw.lunge) {
        var lq = (t - tw.lunge.s) / 600;
        if (lq >= 1) tw.lunge = null; else x = lerp(tw.lunge.x0, tw.lunge.tx, E.bump ? E.bump(lq) : Math.sin(lq * Math.PI));
      }
      place(tw.a, x, tw.y - (tw.lunge ? Math.sin(clamp((t - tw.lunge.s) / 600, 0, 1) * Math.PI) * 120 : 0), 34);
      tw.a.body.rotation.y = Math.sin(t / 1400) * 0.25;
      tw.a.rA.rotation.x = tw.range ? -1.3 : -0.4 + Math.sin(t / 500) * 0.1;
    }
    // dragon fly-in / fly-out
    if (S.dragonFly) {
      var df = S.dragonFly, q = (t - df.s) / 1700;
      if (df.out) {
        if (q >= 1.4) { K.hide(df.m); S.dragonFly = null; }
        else K.place(df.m, df.x0 + q * W() * 0.8, df.y0 - Math.sin(q * 2) * 60, -30);
      } else {
        var qq = clamp(q, 0, 1);
        K.place(df.m, lerp(W() + 120, W() * 0.62, E.outCubic ? E.outCubic(qq) : qq), header() + 110 + Math.sin(t / 400) * 12, -40);
      }
    }
    if (S.bonePile) S.bonePile.g.position.copy(world(S.bonePile.x, fy, 18));
    if (S.egg) { S.egg.g.position.copy(world(S.egg.x, S.egg.y + Math.sin(t / 800) * 3, 10)); S.egg.g.rotation.y = t / 2000; }
    // transient fx
    for (var j = S.fx.length - 1; j >= 0; j--) {
      var f = S.fx[j], fq = (t - f.born) / f.life;
      if (f.k === 'proj') {
        var pq = clamp(fq, 0, 1), px = lerp(f.x0, f.x1, pq), py = lerp(f.y0, f.y1, pq) - Math.sin(pq * Math.PI) * (f.kind === 'arrow' ? 40 : 0);
        if (f.kind === 'beam') { VK.span(f.g.userData.beam, world(f.x0, f.y0, 50), world(px, py, 50), 5); }
        else { f.g.position.copy(world(px, py, 50)); f.g.rotation.z = Math.atan2(-(f.y1 - f.y0), f.x1 - f.x0); }
        if (fq >= 1) { scene.remove(f.g); S.fx.splice(j, 1); if (f.onHit) { try { f.onHit(); } catch (e) {} } }
        continue;
      }
      if (f.k === 'scan') {
        var r = f.r, sq = clamp(fq, 0, 1);
        f.g.position.copy(world((r.l + r.r) / 2, lerp(r.t - 4, r.b + 4, sq), 30));
        if (fq >= 1) { scene.remove(f.g); S.fx.splice(j, 1); if (f.done) f.done(); }
        continue;
      }
      if (f.k === 'beam') { f.g.material.opacity = 0.5 * (1 - fq); f.g.scale.x = 1 + fq; }
      if (f.k === 'bolt') f.g.visible = Math.floor((t - f.born) / 45) % 3 !== 2;
      if (fq >= 1) { scene.remove(f.g); S.fx.splice(j, 1); }
    }
  }

  window.Siege = {
    cmd: function (raw) {
      var o; try { o = typeof raw === 'string' ? JSON.parse(raw) : raw; } catch (e) { return 0; }
      try {
        if (o.quality && TIERS[o.quality]) { S.tier = o.quality; S.lockTier = !!o.lockQuality; }
        switch (o.op) {
          case 'ambush': return ambush(o);
          case 'sync': sync(o); break;
          case 'hit': hit(o); break;
          case 'heal': heal(o); break;
          case 'attack': attack(o); break;
          case 'hp': if (o.herobrine != null) S.hp.herobrine = o.herobrine; if (o.e303 != null) S.hp.e303 = o.e303; break;
          case 'forfeit': forfeit(); break;
          case 'slain': slain(o); break;
          case 'twin': S.twinProfile = o.twin || null; rebuildTwin(); break;
          case 'end': end(); break;
        }
      } catch (e) { K.log('siege ' + o.op + ': ' + (e && e.stack || e)); }
      K.kick();
      return 0;
    },
    step: step,
    busy: function () { return S.on || S.fx.length > 0 || S.labels.length > 0 || !!S.dragonFly; },
    active: function () { return S.on; },
    hidesResident: function (kind) { return kind === 'skeleton' && !!K.Slain.skeleton; },
    state: function () { return { on: S.on, phase: S.phase, tier: S.tier, hp: S.hp, slain: { skeleton: !!K.Slain.skeleton, dragon: !!K.Slain.dragon } }; }
  };
})();
