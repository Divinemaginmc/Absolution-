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
 *   phase 2 (ultimate edition):
 *   {op:'ability', who: golem|warden|creeper|allay|villager|shades, target, dmg}   squad hero moves
 *   {op:'enrage', who}  Null Form (Herobrine) / 3 shadow clones (Entity 303)
 *   {op:'ultimate', dmg} Last Stand aura nova · {op:'taunt', id} counter-roast bait
 *   hit extras: megaphone wave, Overcharge triple beam, CRIT ×2, voxel stamps, supply crates (AABB physics)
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
  // boxes: 0 everywhere. The 3D crates floated at z −14, so perspective drew them OFFSET from the bubbles
  // (the grey / pink "glitch panels" with yellow studs). Hits now glow on the real Compose bubble instead.
  // back: how many squad mobs patrol the background row (weak phones show fewer).
  var TIERS = { S: { parts: 1.0, bolts: 7, boxes: 0, back: 6 }, A: { parts: 0.7, bolts: 5, boxes: 0, back: 4 }, B: { parts: 0.45, bolts: 3, boxes: 0, back: 3 }, C: { parts: 0.25, bolts: 2, boxes: 0, back: 2 } };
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
  // 🧍 Battle lane: villains stand on the strip right above the composer (Herobrine left, Entity 303
  // right), never over the messages at the top.
  //   Fighting-game arrangement (fractions of screen width), so nobody stacks on anybody:
  //   [wolf .08] [MAGIN-X .19] [Twin .32] [heroes summon .40-.50] · battlefield · [Herobrine .72] [Entity 303 .88]
  //   Final battle: MAGIN-X walks over to .60 and joins the Villain Council beside Herobrine.
  var LANE = { magin: 0.19, maginCouncil: 0.60, twin: 0.32, golem: 0.42, warden: 0.46, villager: 0.50, relic: 0.55 };
  var LANE_HB = 0.72, LANE_E3 = 0.88;
  function lane() { return floor() - 2; }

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
      S.villains.herobrine = { a: a, x: W() * LANE_HB, y: lane(), bob: 0, recoil: 0, kneel: 0 };
    }
    return S.villains.herobrine;
  }
  function e303() {
    if (!S.villains.e303) {
      var a = addRig(VK.entity303(PX), 'e303');
      S.villains.e303 = { a: a, x: W() * LANE_E3, y: lane(), bob: 0, recoil: 0, kneel: 0 };
    }
    return S.villains.e303;
  }
  function magin() {
    if (!S.magin) S.magin = { a: addRig(VK.maginx(PX * 0.9), 'magin'), x: W() * LANE.magin, y: floor() - 6 };
    return S.magin;
  }
  function twinRig(p) {
    p = p || {};
    var a = VK.humanoid({ kind: 'twin', s: PX, skin: p.skin || 0xC8946E, hair: p.hair || 0x2B1B10, shirt: p.shirt || 0x45E6E0, sleeve: p.shirt || 0x45E6E0, pants: p.pants || 0x1C3C9F, shoes: 0x333333, hand: p.skin || 0xC8946E });
    VK.face(a.head, PX, VK.mat(0xffffff), VK.mat(p.eyes || 0x3B4CC0), 0.22, 0.1);
    // 👩 the Twin is a she: long hair to the shoulder blades, side strands, a fringe (same as the cutscene rig)
    var hm = VK.mat(p.hair || 0x2B1B10);
    a.head.add(VK.box(0.5 * PX, 0.95 * PX, 0.1 * PX, hm, 0, -0.02 * PX, -0.24 * PX));
    a.head.add(VK.box(0.08 * PX, 0.62 * PX, 0.36 * PX, hm, -0.25 * PX, 0.12 * PX, -0.04 * PX, true));
    a.head.add(VK.box(0.08 * PX, 0.62 * PX, 0.36 * PX, hm, 0.25 * PX, 0.12 * PX, -0.04 * PX, true));
    a.head.add(VK.box(0.5 * PX, 0.08 * PX, 0.1 * PX, hm, 0, 0.44 * PX, 0.2 * PX, true));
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
    if (!S.twin) S.twin = { a: twinRig(S.twinProfile), x: W() * LANE.twin, y: floor() - 4, range: !S.twinProfile || S.twinProfile.range !== false, lunge: null };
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
  function bolt(x0, y0, x1, y1, mat, life, silent) {
    var segs = [], n = 9, g = new T.Group();
    for (var i = 0; i < n; i++) { var m = new T.Mesh(VK.boltGeo, mat || boltMat); g.add(m); segs.push(m); }
    VK.bolt(segs, world(x0, y0, 40), world(x1, y1, 40), rand(0, 999), 46, 4);
    scene.add(g);
    S.fx.push({ k: 'bolt', g: g, born: now(), life: life || 220 });
    if (!silent) Audio.crackle(0, 0.25);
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
      g.add(new T.Mesh(new T.BoxGeometry(7, 7, 7), new T.MeshBasicMaterial({ color: 0xff5a7a, transparent: true, opacity: 0.55, blending: T.AdditiveBlending, depthWrite: false })));
    }
    scene.add(g);
    S.fx.push({ k: 'proj', kind: kind, g: g, born: now(), life: ms || 360, x0: x0, y0: y0, x1: x1, y1: y1, onHit: onHit });
    if (kind === 'arrow') Audio.twang(0); else if (kind === 'beam') Audio.charge(0, 0.25);
    K.kick();
  }

  // ------------------------------------------------------------------ 3D chat boxes (physical boxes on the bubbles)
  var boxEdge = new T.MeshBasicMaterial({ color: 0xff2e9a, transparent: true, opacity: 0.75, blending: T.AdditiveBlending, depthWrite: false });
  var boxBack = new T.MeshBasicMaterial({ color: 0x120a22, transparent: true, opacity: 0.35, depthWrite: false });
  var boxStud = new T.MeshBasicMaterial({ color: 0xffd84d, transparent: true, opacity: 0.9, blending: T.AdditiveBlending, depthWrite: false });
  function makeBox() {
    var g = new T.Group(), edges = [];
    for (var i = 0; i < 4; i++) { var e = new T.Mesh(VK.boltGeo, boxEdge); g.add(e); edges.push(e); }
    var back = new T.Mesh(new T.BoxGeometry(1, 1, 1), boxBack); back.renderOrder = -1; g.add(back);
    // 8 glowing voxel corner studs: reads as a real 3D crate around the bubble
    var studs = [];
    for (var k = 0; k < 8; k++) { var st = new T.Mesh(VK.boltGeo, boxStud); st.scale.setScalar(6); g.add(st); studs.push(st); }
    g.visible = false; scene.add(g);
    return { g: g, edges: edges, back: back, studs: studs, id: null, rz: 0, vz: 0, rx: 0, vx: 0, glow: 0 };
  }
  function stepBoxes(dt) {
    var P = K.Plat.list, max = S.on ? Q().boxes : 0;
    if (!max) { for (var z = 0; z < S.boxes.length; z++) { S.boxes[z].g.visible = false; S.boxes[z].id = null; } return; }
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
      for (var si = 0; si < 8; si++) B.studs[si].position.set((si & 1 ? 1 : -1) * (w / 2 + 2), (si & 2 ? 1 : -1) * (h / 2 + 2), (si & 4 ? 1 : -1) * d / 2);
      // spring wobble after a hit
      B.vz += (-90 * B.rz - 9 * B.vz) * dt; B.rz += B.vz * dt;
      B.vx += (-90 * B.rx - 9 * B.vx) * dt; B.rx += B.vx * dt;
      B.g.rotation.set(B.rx, 0, B.rz);
      B.glow = Math.max(0, B.glow - dt * 1.5);
    }
    boxEdge.opacity = 0.45 + Math.max.apply(null, S.boxes.map(function (b) { return b.glow; }).concat([0])) * 0.5;
  }
  function knockBox(id, power) {
    if (id) cue('siegeGlow', id); // Compose pulses the real bubble (pink glow), no 3D crate
    for (var i = 0; i < S.boxes.length; i++) if (S.boxes[i].id === id) { var B = S.boxes[i]; B.vz += (rand(0, 1) < 0.5 ? -1 : 1) * 6 * power; B.vx += 4 * power; B.glow = 1; }
  }

  // ------------------------------------------------------------------ the ambush (no prep time)
  function ambush(o) {
    S.on = true; S.phase = 'ambush'; S.t0 = now(); srand(o.seed || 7); S.intensity = o.intensity == null ? 2 : o.intensity;
    if (o.twin) S.twinProfile = o.twin;
    S.hp.herobrine = 1000; S.hp.e303 = 1000;
    phase2Clear();
    K.endSkit();
    var fy = floor();
    K.addFx({ k: 'vignette', c1: 'rgba(80,0,20,0.35)', c2: 'rgba(10,0,10,0.85)', a: 0.7, life: 5200 });
    Audio.siren(0, 1.2); Audio.heartbeat(0.2);
    label('⚠ SIEGE INCOMING', '#ff2442', W() / 2, header() + 90, 1700, 1.15);

    // ① Entity 303 lunges at the Skeleton on the input bar, which DODGES (it fights first, dies later)
    var sk = K.Res.sk, sx = sk ? sk.x : W() * 0.6;
    var v3 = e303(); v3.a.root.visible = false;
    setTimeout(function () {
      v3.x = clamp(sx + 56, 60, W() - 40); v3.y = fy; v3.a.root.visible = true; place(v3.a, v3.x, v3.y, 24);
      v3.a.body.rotation.y = -1.2;
      burst(v3.x, v3.y - 40, 40, ['#ff2442', '#1a0008', '#ff7a8a'], 220, 120); Audio.vwoop(0);
    }, 450);
    setTimeout(function () {
      bolt(sx + 50, fy - 80, sx - 30, fy - 10, boltMatR, 180); Audio.shing(0); flash('#ff2442', 0.22);
      v3.a.rA.rotation.x = -2.2; K.shake(0.4, 300);
    }, 1050);
    setTimeout(function () {
      if (!K.Slain.skeleton) { burst(sx - 30, fy - 30, 20, ['#d9d9d9', '#ffffff'], 160, 80); label('💀 DODGED!', '#ffffff', sx, fy - 120, 1600, 0.9); }
      v3.a.rA.rotation.x = 0;
    }, 1250);

    // ② Herobrine strikes at the Ender Dragon; it shrugs off the lightning and takes YOUR side
    var dragon = K.Slain.dragon ? null : K.mob('dragon');
    var hb = herobrine();
    setTimeout(function () {
      hb.x = W() * LANE_HB; hb.y = lane(); hb.a.root.visible = true; place(hb.a, hb.x, hb.y, 30);
      storm(4, hb.x, hb.y + 40); label('⚡ HEROBRINE', '#e8fbff', hb.x, hb.y - 110, 1500, 0.9);
      if (dragon) { K.show(dragon, W() + 120, header() + 120, -40); dragon.root.rotation.y = -Math.PI / 2; S.dragonFly = { s: now(), m: dragon }; }
    }, 1600);
    setTimeout(function () {
      if (!dragon) return;
      var dp = screenOf(dragon.root);
      for (var i = 0; i < Math.min(3, Q().bolts); i++) setTimeout(function () { bolt(hb.x, hb.y - 40, dp.x + rand(-60, 60), dp.y + rand(-40, 40)); }, i * 90);
      Audio.roar(0.05, 1.1); K.shake(0.5, 500);
    }, 3300);
    setTimeout(function () {
      if (!dragon || K.Slain.dragon) return;
      S.dragonFly = null; allyOn(dragon);
      label('🐉 THE DRAGON FIGHTS FOR YOU', '#c04dff', W() / 2, header() + 120, 2200, 0.9);
    }, 3800);

    // ③ battle stations: villains take position, MAGIN-X + the Player Twin answer
    setTimeout(function () {
      v3.a.body.rotation.y = -0.4;
      var mg = magin(); mg.x = W() * LANE.magin; mg.y = floor() - 4; mg.a.root.visible = true;
      var tw = twin(); tw.x = W() * LANE.twin; tw.y = floor() - 4; tw.a.root.visible = true;
      burst(tw.x, tw.y - 40, 40, ['#45e6e0', '#ffffff', '#1c9c9f'], 180, 120);
      S.phase = 'battle';
      backOn();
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
    var v3 = e303(); v3.a.root.visible = S.hp.e303 > 0; v3.x = W() * LANE_E3; v3.y = lane();
    magin().a.root.visible = true; twin().a.root.visible = true;
    if (!o.dragon && !S.ally) { try { allyOn(K.mob('dragon')); } catch (e) {} }
    backOn();
    S.enrH = !!o.enrH; S.enrE = !!o.enrE;
    if (o.clones > 0 && S.clones.length !== o.clones) makeClones(o.clones); else if (!o.clones) clearClones();
    if (o.shield) shieldOn(); else if (S.shield) { scene.remove(S.shield.m); S.shield = null; }
    if (o.wall) wallOn(true); else if (S.wall) { scene.remove(S.wall.m); S.wall = null; }
    if (o.armorMs > 0) armorOn(o.armorMs); else armorOff(true);
  }

  function slain(o) {
    K.Slain.skeleton = !!o.skeleton; K.Slain.dragon = !!o.dragon;
    if (o.skeleton && !S.bonePile) { var sx = W() * LANE.relic - 22, bp = bonePile(sx); /* relics rest in the middle of the lane */ bp.g.position.copy(world(sx, floor(), 18)); }
    if (!o.skeleton && S.bonePile) { scene.remove(S.bonePile.g); S.bonePile = null; }
    if (o.dragon && !S.egg) { var eg = dragonEgg(W() * LANE.relic + 18, floor() - 8); /* on the lane, not up by the HUD */ eg.g.position.copy(world(eg.x, eg.y, 10)); }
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
    if (o.blocked) {
      var ev = o.who === 'e303' ? e303() : herobrine(), ep = screenOf(ev.a.rA), tw0 = twin(), tp0 = screenOf(tw0.a.head);
      if (!S.shield) shieldOn();
      projectile(o.who === 'e303' ? 'slash' : 'beam', ep.x, ep.y, tp0.x, tp0.y - 20, 280, shieldBreak);
      return;
    }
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
  function forfeit(o) {
    if (!S.on) return;
    S.phase = 'forfeit';
    o = o || {};
    clearClones(); if (S.shield) shieldBreak(); if (S.wall) wallBreak(false); armorOff(false);
    if (o.mvpName) setTimeout(function () {
      var tw = S.twin; var p = tw ? screenOf(tw.a.root) : { x: W() / 2, y: floor() };
      stamp('MVP', '#ffd84d', W() / 2, header() + 200, 1.1);
      label('👑 ' + String(o.mvpName).slice(0, 16) + ' · ' + (o.mvpDmg || 0) + ' DMG · +500 AURA', '#ffd84d', W() / 2, header() + 250, 3200, 0.8);
      if (tw) { S.boost.twin = now() + 3000; burst(p.x, p.y - 120, 50, ['#ffd84d', '#fff3b0', '#ffffff'], 200, 160); }
    }, 900);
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
    phase2Clear(); phase3Clear();
    ['herobrine', 'e303'].forEach(function (k) { var v = S.villains[k]; if (v) v.a.root.visible = false; });
    if (S.magin) S.magin.a.root.visible = false;
    if (S.twin) S.twin.a.root.visible = false;
    if (S.dragonFly && !S.dragonFly.out) { K.hide(S.dragonFly.m); S.dragonFly = null; }
    allyOff(true); backOff();
    cue('siegeEnded', '');
    K.kick();
  }

  // ==================================================================================================
  // ⚔️ PHASE 2 — ULTIMATE EDITION: aura flames, voxel grade stamps, speed lines, megaphone wave,
  // physical supply crates (tiny AABB physics on the chat bubbles), squad abilities, enrage forms,
  // shadow clones, Allay shield, counter-roast bait, Last Stand ULTIMATE, MVP crown.
  // Everything is pooled and scaled by the Quality Governor tier (S/A/B/C).
  // ==================================================================================================
  var TAU = Math.PI * 2;
  var CRATE_MAX = { S: 14, A: 10, B: 6, C: 4 };
  var AURA_N = { S: 16, A: 13, B: 8, C: 5 };
  S.crates = []; S.heroes = []; S.clones = []; S.enrH = false; S.enrE = false; S.shield = null;
  S.auras = {}; S.boost = { twin: 0, herobrine: 0, e303: 0 }; S.nextZap = 0;

  var cubeGeo = new T.BoxGeometry(1, 1, 1);
  var GLOW = null;
  function glowTexture() {
    if (GLOW) return GLOW;
    var c = document.createElement('canvas'); c.width = c.height = 64; var g = c.getContext('2d');
    var gr = g.createRadialGradient(32, 32, 0, 32, 32, 32);
    gr.addColorStop(0, 'rgba(255,255,255,1)'); gr.addColorStop(0.35, 'rgba(255,255,255,0.5)'); gr.addColorStop(1, 'rgba(255,255,255,0)');
    g.fillStyle = gr; g.fillRect(0, 0, 64, 64);
    GLOW = new T.CanvasTexture(c);
    return GLOW;
  }

  // ---------------------------------------------------------------- aura flames (additive sprites)
  function aura(key, colors) {
    var A = S.auras[key];
    if (A && A.colors.join() === colors.join()) return A;
    if (A) { A.list.forEach(function (f, i) { f.sp.material.color.set(colors[i % colors.length]); }); A.colors = colors; return A; }
    var g = new T.Group(), list = [];
    for (var i = 0; i < 16; i++) {
      var m = new T.SpriteMaterial({ map: glowTexture(), color: new T.Color(colors[i % colors.length]), transparent: true, blending: T.AdditiveBlending, depthWrite: false, depthTest: false, opacity: 0 });
      var sp = new T.Sprite(m); sp.renderOrder = 4; g.add(sp);
      list.push({ sp: sp, ph: i / 16 + rand(0, 0.05), sx: rand(-1, 1) });
    }
    g.visible = false; scene.add(g);
    A = S.auras[key] = { g: g, list: list, colors: colors };
    return A;
  }
  function stepAura(key, colors, rig, t, power, on) {
    var A = aura(key, colors);
    if (!on || !rig || !rig.root.visible) { A.g.visible = false; return; }
    A.g.visible = true;
    var p = screenOf(rig.root), n = AURA_N[S.tier] || 8;
    for (var i = 0; i < A.list.length; i++) {
      var f = A.list[i];
      if (i >= n) { f.sp.visible = false; continue; }
      f.sp.visible = true;
      var q = ((t / 950) + f.ph) % 1;
      var x = p.x + f.sx * 24 * (1 - q * 0.6) + Math.sin(t / 190 + f.ph * 9) * 5;
      var y = p.y - 8 - q * 64 * power; // short flames: they used to paint a red column over the header
      f.sp.position.copy(world(x, y, 22));
      var s = (24 - q * 14) * power;
      f.sp.scale.set(s, s * 1.4, 1);
      f.sp.material.opacity = Math.sin(q * Math.PI) * 0.22 * Math.min(1.2, power);
    }
  }

  // ---------------------------------------------------------------- anime speed lines (pooled planes)
  var linePool = [];
  function speedLines(x, y, col, life) {
    var n = clamp(Math.round(26 * (Q().parts / 0.7)), 6, 30);
    for (var i = 0; i < n; i++) {
      var m = linePool.pop() || new T.Mesh(new T.PlaneGeometry(1, 1), new T.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.8, blending: T.AdditiveBlending, depthWrite: false, depthTest: false }));
      m.material.color.set(col || '#ffffff'); m.renderOrder = 25;
      var a = rand(0, TAU), r0 = rand(70, 150), len = rand(120, 280), mid = r0 + len / 2;
      m.position.copy(world(x + Math.cos(a) * mid, y + Math.sin(a) * mid, 70));
      m.rotation.set(0, 0, -a);
      m.scale.set(len, rand(1.5, 3.5), 1);
      scene.add(m);
      S.fx.push({ k: 'line', g: m, born: now() + rand(0, 60), life: life || 380 });
    }
  }

  // ---------------------------------------------------------------- 3D voxel grade stamps (InstancedMesh)
  function stamp(text, col, x, y, size) {
    var cw = 128, ch = 32, c = document.createElement('canvas'); c.width = cw; c.height = ch;
    var g = c.getContext('2d'); g.fillStyle = '#fff'; g.font = '900 24px sans-serif'; g.textAlign = 'center'; g.textBaseline = 'middle';
    var tw = g.measureText(text).width; if (tw > cw - 4) g.font = '900 ' + Math.floor(24 * (cw - 4) / tw) + 'px sans-serif';
    g.fillText(text, cw / 2, ch / 2 + 1);
    var data; try { data = g.getImageData(0, 0, cw, ch).data; } catch (e) { return label(text, col, x, y, 1500, 1.1); }
    var step = S.tier === 'C' ? 2 : 1, pts = [];
    for (var py = 0; py < ch; py += step) for (var px = 0; px < cw; px += step) if (data[(py * cw + px) * 4 + 3] > 120) pts.push(px, py);
    var count = pts.length / 2;
    if (!count) return null;
    var v = 2.6 * (size || 1) * step;
    var mesh = new T.InstancedMesh(cubeGeo, VK.mat(new T.Color(col).getHex(), { emissive: new T.Color(col).getHex(), ei: 0.55 }), count);
    mesh.renderOrder = 28; mesh.frustumCulled = false;
    var base = new Float32Array(count * 3), vel = new Float32Array(count * 3), m4 = new T.Matrix4();
    for (var i = 0; i < count; i++) {
      var bx = (pts[i * 2] - cw / 2) * v / step, by = -(pts[i * 2 + 1] - ch / 2) * v / step;
      base[i * 3] = bx; base[i * 3 + 1] = by; base[i * 3 + 2] = 0;
      vel[i * 3] = bx * rand(2, 5) + rand(-80, 80); vel[i * 3 + 1] = by * rand(2, 5) + rand(-40, 160); vel[i * 3 + 2] = rand(-200, 300);
      m4.makeScale(v * 0.92, v * 0.92, v * 2.2); m4.setPosition(bx, by, 0); mesh.setMatrixAt(i, m4);
    }
    mesh.instanceMatrix.needsUpdate = true;
    var grp = new T.Group(); grp.add(mesh); grp.position.copy(world(x, y, 120)); scene.add(grp);
    S.fx.push({ k: 'stamp', g: grp, mesh: mesh, base: base, vel: vel, n: count, v: v, born: now(), life: 1750 });
    Audio.pound ? Audio.pound(0) : Audio.thud(0);
    return grp;
  }
  var _m4 = new T.Matrix4();
  function stepStamp(f, t) {
    var age = t - f.born;
    if (age < 0) return;
    if (age < 1100) {
      var sp = E.spring(Math.min(1, age / 420));
      var s = 2.4 - 1.4 * sp;
      f.g.scale.setScalar(s);
      f.g.rotation.y = Math.sin(age / 90) * 0.5 * Math.max(0, 1 - age / 700);
      f.g.rotation.x = -0.25 + Math.sin(age / 300) * 0.05;
      return;
    }
    var q = (age - 1100) / 650, v = f.v * (1 - q);
    for (var i = 0; i < f.n; i++) {
      _m4.makeScale(v * 0.92, v * 0.92, v * 2.2);
      _m4.setPosition(f.base[i * 3] + f.vel[i * 3] * q, f.base[i * 3 + 1] + f.vel[i * 3 + 1] * q - 300 * q * q, f.vel[i * 3 + 2] * q);
      f.mesh.setMatrixAt(i, _m4);
    }
    f.mesh.instanceMatrix.needsUpdate = true;
  }

  // ---------------------------------------------------------------- megaphone wave (Twin → your bubble)
  var coneGeo = new T.ConeGeometry(1, 1, 20, 1, true);
  function megaphone(r, col) {
    if (!S.twin || !r) return;
    var tp = screenOf(S.twin.a.head), bx = (r.l + r.r) / 2, by = (r.t + r.b) / 2;
    var dx = tp.x - bx, dy = tp.y - by, len = Math.hypot(dx, dy);
    if (len < 30) return;
    var cone = new T.Mesh(coneGeo, new T.MeshBasicMaterial({ color: col, transparent: true, opacity: 0.32, blending: T.AdditiveBlending, depthWrite: false, depthTest: false, side: T.DoubleSide }));
    cone.renderOrder = 6;
    cone.position.copy(world((tp.x + bx) / 2, (tp.y + by) / 2, 40));
    cone.rotation.z = Math.atan2(-dy, dx) - Math.PI / 2;
    var rad = Math.max(30, (r.r - r.l) * 0.42);
    cone.scale.set(rad, len, rad);
    scene.add(cone);
    S.fx.push({ k: 'cone', g: cone, born: now(), life: 520 });
    for (var i = 0; i < 3; i++) K.addFx({ k: 'ring', x: bx, y: by, maxR: Math.max(50, (r.r - r.l) * 0.7), w: 4 - i, c: col, life: 600, delay: 80 + i * 110 });
    knockBox(r.id, 0.6); cue('siegeKick', r.id);
    Audio.whoosh(0, 0.25);
  }

  // ---------------------------------------------------------------- physical supply crates
  var crateMat = null, obsMat = null;
  function crateMats() {
    if (crateMat) return;
    function tex(fill, line, mark) {
      var c = document.createElement('canvas'); c.width = c.height = 16; var g = c.getContext('2d');
      g.fillStyle = fill; g.fillRect(0, 0, 16, 16);
      g.fillStyle = line; g.fillRect(0, 0, 16, 2); g.fillRect(0, 14, 16, 2); g.fillRect(0, 0, 2, 16); g.fillRect(14, 0, 2, 16);
      g.fillRect(0, 5, 16, 1); g.fillRect(0, 10, 16, 1);
      if (mark) { g.fillStyle = mark; for (var i = 2; i < 14; i++) g.fillRect(i, i, 2, 1); }
      var t = new T.CanvasTexture(c); t.magFilter = T.NearestFilter; t.minFilter = T.NearestFilter; if ('colorSpace' in t) t.colorSpace = T.SRGBColorSpace;
      return t;
    }
    crateMat = VK.mat(0xffffff, { map: tex('#a0703f', '#5a3a1e', '#7a5230') });
    obsMat = VK.mat(0xffffff, { map: tex('#1a1026', '#3a1f5c', '#8a5bff'), emissive: 0x2a1240, ei: 0.6 });
  }
  function spawnCrate(x, y, kind, vx, vy) {
    crateMats();
    var max = CRATE_MAX[S.tier] || 8;
    while (S.crates.length >= max) removeCrate(S.crates[0], true);
    var s = kind === 'obsidian' ? 30 : rand(26, 34);
    var m = new T.Mesh(cubeGeo, kind === 'obsidian' ? obsMat : crateMat);
    m.castShadow = !K.lowEnd(); m.renderOrder = 3; scene.add(m);
    var c = { m: m, x: x, y: y, vx: vx || rand(-60, 60), vy: vy || 0, s: s, rot: rand(0, TAU), vr: rand(-6, 6), sleep: false, on: null, born: now(), kind: kind || 'crate', thrown: null };
    S.crates.push(c); K.kick();
    return c;
  }
  function removeCrate(c, poof) {
    var i = S.crates.indexOf(c); if (i >= 0) S.crates.splice(i, 1);
    scene.remove(c.m);
    if (poof) burst(c.x, c.y, 14, c.kind === 'obsidian' ? ['#3a1f5c', '#8a5bff'] : ['#a0703f', '#5a3a1e', '#d9b07a'], 160, 80);
  }
  function supplyDrop(n) {
    for (var i = 0; i < n; i++) spawnCrate(rand(W() * 0.15, W() * 0.85), header() + 10 - i * 40, rnd() < 0.25 ? 'obsidian' : 'crate', rand(-80, 80), rand(0, 80));
    K.addPart({ k: 'aura', x: W() / 2, y: header() + 70, vx: 0, vy: 0, g: 0, life: 1400, ch: '📦 SUPPLY DROP', c: '#ffd84d', drag: 1 });
    Audio.chest ? Audio.chest(0) : Audio.pop(0);
  }
  function nearestCrate(x, y) {
    var best = null, bd = 1e9;
    S.crates.forEach(function (c) { if (c.thrown) return; var d = Math.hypot(c.x - x, c.y - y); if (d < bd) { bd = d; best = c; } });
    return bd < W() * 0.6 ? best : null;
  }
  function throwCrate(fx, fy, tx, ty, ms, onHit) {
    var c = nearestCrate(fx, fy) || spawnCrate(fx, fy, 'crate', 0, 0);
    c.thrown = { s: now(), ms: ms || 650, x0: c.x, y0: c.y, x1: tx, y1: ty, onHit: onHit };
    c.sleep = false; c.on = null;
    Audio.whoosh(0, 0.35);
  }
  function shoveCrates(cx, cy, power) {
    S.crates.forEach(function (c) {
      if (c.thrown) return;
      var dx = c.x - cx, dy = c.y - cy, d = Math.max(40, Math.hypot(dx, dy));
      c.vx += (dx / d) * 700 * power; c.vy -= 380 * power; c.vr += rand(-10, 10); c.sleep = false; c.on = null;
    });
  }
  function rectById(id) { var P = K.Plat.list; for (var i = 0; i < P.length; i++) if (P[i].id === id) return P[i]; return null; }
  function stepCrates(t, dt) {
    if (!S.crates.length) return;
    var P = K.Plat.list, fy = floor(), hd = header(), G = 1500;
    for (var i = S.crates.length - 1; i >= 0; i--) {
      var c = S.crates[i], half = c.s / 2;
      if (c.thrown) {
        var q = (t - c.thrown.s) / c.thrown.ms, th = c.thrown;
        if (q >= 1) { var cb = th.onHit; removeCrate(c, true); if (cb) { try { cb(); } catch (e) {} } continue; }
        c.x = lerp(th.x0, th.x1, q); c.y = lerp(th.y0, th.y1, q) - Math.sin(q * Math.PI) * 170; c.rot += dt * 14;
      } else if (c.sleep) {
        if (c.on === 'floor') c.y = fy - half;
        else {
          var sr = rectById(c.on);
          if (!sr || c.x < sr.l || c.x > sr.r) { c.sleep = false; c.on = null; }
          else { c.y = sr.t - half; if (sr.t < hd + 10) { removeCrate(c, true); continue; } }
        }
      } else {
        var prevBottom = c.y + half;
        c.vy += G * dt; c.x += c.vx * dt; c.y += c.vy * dt; c.rot += c.vr * dt;
        if (c.x < half) { c.x = half; c.vx = Math.abs(c.vx) * 0.5; }
        if (c.x > W() - half) { c.x = W() - half; c.vx = -Math.abs(c.vx) * 0.5; }
        var landed = null, top = fy;
        if (c.vy > 0) {
          for (var k = 0; k < P.length; k++) {
            var r = P[k];
            if (c.x > r.l + 4 && c.x < r.r - 4 && prevBottom <= r.t + 2 && c.y + half >= r.t && r.t > hd) { landed = r; top = r.t; break; }
          }
          // stack on a resting crate
          if (!landed) for (var j = 0; j < S.crates.length; j++) {
            var d = S.crates[j]; if (d === c || !d.sleep) continue;
            var dt2 = d.y - d.s / 2;
            if (Math.abs(c.x - d.x) < (c.s + d.s) / 2 - 4 && prevBottom <= dt2 + 2 && c.y + half >= dt2) { landed = { id: d.on, t: dt2, crate: d }; top = dt2; break; }
          }
        }
        if (landed || c.y + half >= fy) {
          var impact = c.vy;
          c.y = (landed ? top : fy) - half;
          c.vy = -c.vy * 0.33; c.vx *= 0.78; c.vr *= 0.55;
          if (landed && landed.id && !landed.crate && impact > 260) { knockBox(landed.id, Math.min(1.5, impact / 600)); cue('siegeKick', landed.id); Audio.thud(0); }
          if (Math.abs(c.vy) < 70) {
            c.vy = 0; c.vx = 0; c.vr = 0; c.sleep = true; c.on = landed ? (landed.crate ? landed.crate.on : landed.id) : 'floor';
            c.rot = Math.round(c.rot / (Math.PI / 2)) * (Math.PI / 2);
          }
        }
        if (c.y < -200 || c.y > H() + 200) { removeCrate(c, false); continue; }
      }
      // crates expire after 30 s so the chat never gets buried
      var age = t - c.born, sc = age > 30000 ? Math.max(0, 1 - (age - 30000) / 600) : 1;
      if (sc <= 0) { removeCrate(c, true); continue; }
      c.m.position.copy(world(c.x, c.y, 30));
      c.m.rotation.set(0.32, 0.55, -c.rot);
      c.m.scale.setScalar(c.s * sc);
    }
    // keep resting crates from overlapping sideways
    for (var a = 0; a < S.crates.length; a++) for (var b = a + 1; b < S.crates.length; b++) {
      var A = S.crates[a], B = S.crates[b];
      if (A.thrown || B.thrown) continue;
      var ox = (A.s + B.s) / 2 - Math.abs(A.x - B.x), oy = (A.s + B.s) / 2 - Math.abs(A.y - B.y);
      if (ox > 0 && oy > 0 && oy > ox) { var push = ox / 2 * (A.x < B.x ? -1 : 1); A.x += push; B.x -= push; }
    }
  }

  // ---------------------------------------------------------------- 🐉 ally dragon (sky band, on YOUR side)
  // Small and far away (deep z) so it reads as "in the sky", looping under the HUD strip; it swoops
  // down to breathe a beam on a villain when its ability fires, and dies later (Herobrine's Null Form).
  S.ally = null;
  function allyOn(m) {
    if (!m || S.ally) return;
    var o = m.root || m;
    if (o.userData.s0 == null) o.userData.s0 = o.scale.x;
    K.show(m, W() * 0.8, header() + 100, -70);
    S.ally = { m: m, s: now(), swoop: 0, x: W() * 0.8, y: header() + 100, dir: -1 };
  }
  function allyOff(fly) {
    var A = S.ally; if (!A) return; S.ally = null;
    if (fly) S.dragonFly = { s: now(), m: A.m, out: true, x0: A.x, y0: A.y }; else K.hide(A.m);
  }
  function stepAlly(t, dt) {
    var A = S.ally; if (!A) return;
    var ph = (t - A.s) / 5200, hd = header();
    var tx = W() * (0.5 + Math.sin(ph * Math.PI * 2) * 0.36);
    var ty = hd + 92 + Math.sin(t / 700) * 10;
    if (A.swoop && t - A.swoop < 900) { var q = (t - A.swoop) / 900; ty += Math.sin(q * Math.PI) * 70; }
    A.dir = tx < A.x ? -1 : 1;
    A.x = tx; A.y = ty;
    K.place(A.m, A.x, A.y, -70);
    (A.m.root || A.m).rotation.y = A.dir < 0 ? -Math.PI / 2 : Math.PI / 2;
  }

  // ---------------------------------------------------------------- 🧱 background squad (back row)
  // Golem, Warden, Villager, Allay and both Creepers stroll in a smaller, dimmer back row behind the
  // lane. When their event fires they JUMP forward into the chat (full size), act, then hop back and
  // shrink into the background again. One rig per mob, shared with hero(); fewer on weak phones.
  var BACK_ORDER = ['golem', 'allay', 'warden', 'villager', 'creeper', 'shades'];
  var BACK_Z = -34, BACK_S = 0.58;
  S.back = [];
  function rigScale(m, k) { var o = m.root || m; if (o.userData.s0 == null) o.userData.s0 = o.scale.x; o.scale.setScalar(o.userData.s0 * k); }
  function backOn() {
    if (S.back.length) return;
    var n = Math.min(BACK_ORDER.length, Q().back || 0);
    for (var i = 0; i < n; i++) {
      var name = BACK_ORDER[i], m;
      try { m = K.mob(name); } catch (e) { m = null; }
      if (!m) continue;
      var x0 = W() * (0.06 + rand(0, 0.5));
      K.show(m, x0, floor() - 26, BACK_Z); rigScale(m, BACK_S);
      S.back.push({ name: name, m: m, x: x0, v: rand(14, 26) * (rnd() < 0.5 ? -1 : 1), out: false, ret: 0, rx: 0, ry: 0, ph: rand(0, 6) });
    }
  }
  function backOff() {
    S.back.forEach(function (B) { rigScale(B.m, 1); if (!heroActive(B.m)) K.hide(B.m); });
    S.back = [];
  }
  function backOf(name) { for (var i = 0; i < S.back.length; i++) if (S.back[i].name === name) return S.back[i]; return null; }
  function heroActive(m) { for (var i = 0; i < S.heroes.length; i++) if (S.heroes[i].m === m) return true; return false; }
  function stepBack(t, dt) {
    var by = floor() - 26, lo = W() * 0.05, hi = W() * 0.58;
    for (var i = 0; i < S.back.length; i++) {
      var B = S.back[i];
      if (B.out) continue; // in the chat right now (hero() owns it)
      var o = B.m.root || B.m, fly = B.name === 'allay';
      if (B.ret && !o.visible) {
        // blew up (creeper): respawn straight into the back row with a pop
        B.ret = 0; o.visible = true; o.position.copy(world(B.x, by - (fly ? 50 : 0), BACK_Z)); rigScale(B.m, BACK_S); K.pop(B.m, 1);
        continue;
      }
      if (B.ret) {
        // hop back + shrink into the back row
        var q = clamp((t - B.ret) / 380, 0, 1);
        var x = lerp(B.rx, B.x, q), y = lerp(B.ry, by - (fly ? 50 : 0), q) - Math.sin(q * Math.PI) * 46;
        o.position.copy(world(x, y, lerp(36, BACK_Z, q))); rigScale(B.m, lerp(1, BACK_S, q));
        if (q >= 1) B.ret = 0;
        continue;
      }
      B.x += B.v * dt;
      if (B.x < lo) { B.x = lo; B.v = Math.abs(B.v); } else if (B.x > hi) { B.x = hi; B.v = -Math.abs(B.v); }
      var bob = fly ? Math.sin(t / 380 + B.ph) * 8 : Math.abs(Math.sin(t / 170 + B.ph)) * -2.5;
      o.position.copy(world(B.x, by + bob - (fly ? 50 : 0), BACK_Z));
      o.rotation.y = B.v < 0 ? -1.1 : 1.1;
      var P = B.m.parts || {};
      if (P.legL && P.legR) { var sw = Math.sin(t / 150 + B.ph) * 0.5; P.legL.rotation.x = sw; P.legR.rotation.x = -sw; }
    }
  }

  // ---------------------------------------------------------------- 💀 delayed deaths (mid-battle)
  // The Skeleton and the Dragon fight first. Entity 303's rage kills the Skeleton; Herobrine's Null Form
  // brings the Dragon down (bone pile / egg relic as before).
  function slay(o) {
    if (o.who === 'skeleton' && !K.Slain.skeleton) {
      var fy = floor(), sk = K.Res.sk, sx = sk ? sk.x : W() * 0.5, v3 = e303();
      label('🩸 ENTITY 303 HUNTS THE SKELETON', '#ff5a6e', W() / 2, header() + 110, 1600, 0.85);
      setTimeout(function () { v3.x = clamp(sx + 50, 60, W() - 40); burst(v3.x, fy - 40, 30, ['#ff2442', '#1a0008'], 200, 100); Audio.vwoop(0); }, 200);
      setTimeout(function () { bolt(sx + 50, fy - 80, sx - 30, fy - 10, boltMatR, 180); Audio.shing(0); v3.a.rA.rotation.x = -2.2; K.shake(0.5, 340); }, 700);
      setTimeout(function () {
        K.Slain.skeleton = true; cue('siegeSlain', 'skeleton');
        burst(sx, fy - 40, 60, ['#d9d9d9', '#ffffff', '#8a8a8a'], 240, 140); Audio.crunch(0);
        if (!S.bonePile) { var bp = bonePile(W() * LANE.relic - 22); bp.g.position.copy(world(bp.x, fy, 18)); }
        label('💀 SKELETON SLAIN', '#ffffff', sx, fy - 120, 2200, 0.95);
        v3.a.rA.rotation.x = 0;
      }, 900);
    }
    if (o.who === 'dragon' && !K.Slain.dragon) {
      var A = S.ally, hb = herobrine();
      var dp = A ? { x: A.x, y: A.y } : { x: W() * 0.6, y: header() + 100 };
      label('⚡ NULL FORM · THE SKY FALLS', '#b04dff', W() / 2, header() + 110, 1600, 0.85);
      for (var i = 0; i < Math.min(5, Q().bolts); i++) setTimeout(function () { bolt(hb.x, hb.y - 40, dp.x + rand(-30, 30), dp.y + rand(-20, 20)); }, 250 + i * 90);
      setTimeout(function () { Audio.roar(0, 1.1); K.shake(0.7, 600); }, 400);
      setTimeout(function () {
        allyOff(false); K.Slain.dragon = true; cue('siegeSlain', 'dragon');
        burst(dp.x, dp.y, 100, ['#c04dff', '#7a2bd8', '#e7b6ff', '#14081e'], 300, 140); Audio.boom(0);
        if (!S.egg) { var eg = dragonEgg(W() * LANE.relic + 18, floor() - 8); eg.g.position.copy(world(eg.x, eg.y, 10)); }
        label('🐉 DRAGON DOWN · 🥚 RELIC', '#c04dff', W() / 2, header() + 130, 2400, 0.9);
      }, 1100);
    }
  }

  // ---------------------------------------------------------------- squad heroes (resident rigs from mobs.js)
  function hero(name, x, y, ms, face) {
    var m;
    try { m = K.mob(name); } catch (e) { return null; }
    if (!m) return null;
    var B = backOf(name), jump = null;
    if (B && !B.out) { var bp = screenOf(m.root || m); jump = { s: now(), fx: bp.x, fy: bp.y }; B.out = true; B.ret = 0; }
    K.show(m, x, y, 36); rigScale(m, 1);
    if (jump) { (m.root || m).position.copy(world(jump.fx, jump.fy, BACK_Z)); rigScale(m, BACK_S); }
    (m.root || m).rotation.y = face == null ? (x < W() / 2 ? 0.8 : -0.8) : face;
    S.heroes.push({ m: m, until: now() + (ms || 2000), x: x, y: y, path: null, jump: jump, back: B });
    burst(x, y - 30, 18, ['#ffffff', '#45e6e0'], 140, 80);
    return m;
  }
  function heroPath(m, x0, x1, y, ms) {
    for (var i = 0; i < S.heroes.length; i++) if (S.heroes[i].m === m) S.heroes[i].path = { s: now(), ms: ms, x0: x0, x1: x1, y: y };
  }
  function stepHeroes(t) {
    for (var i = S.heroes.length - 1; i >= 0; i--) {
      var h = S.heroes[i];
      if (h.jump && !h.path) {
        // 🦘 jump from the back row into the chat, growing to full size
        var jq = clamp((t - h.jump.s) / 280, 0, 1), o = h.m.root || h.m;
        o.position.copy(world(lerp(h.jump.fx, h.x, jq), lerp(h.jump.fy, h.y, jq) - Math.sin(jq * Math.PI) * 40, lerp(BACK_Z, 36, jq)));
        rigScale(h.m, lerp(BACK_S, 1, jq));
        if (jq >= 1) h.jump = null;
      } else if (h.path) {
        var q = clamp((t - h.path.s) / h.path.ms, 0, 1);
        K.place(h.m, lerp(h.path.x0, h.path.x1, q), h.path.y + Math.abs(Math.sin(q * 18)) * -4, 36);
      }
      if (t > h.until) {
        S.heroes.splice(i, 1);
        if (h.back && S.back.indexOf(h.back) >= 0) {
          // hop back + shrink into the background row
          var sp = screenOf(h.m.root || h.m); h.back.out = false; h.back.ret = t; h.back.rx = sp.x; h.back.ry = sp.y;
        } else K.hide(h.m);
      }
    }
  }
  function villainOf(key) { return key === 'e303' ? e303() : herobrine(); }
  function landDamage(target, dmg, col) {
    var v = villainOf(target); if (!v.a.root.visible) return;
    var tp = screenOf(v.a.head);
    v.recoil = 1;
    burst(tp.x, tp.y, 24 + dmg / 3, [col, '#ffffff'], 220, 60);
    if (dmg > 0) K.addPart({ k: 'aura', x: tp.x, y: tp.y - 40, vx: 0, vy: 0, g: 0, life: 1500, ch: '-' + dmg, c: col, drag: 1 });
    K.shake(0.3 + dmg / 300, 280); Audio.clank(0);
    cue('siegeLanded', target);
  }

  function ability(o) {
    if (!S.on) return;
    var fy = floor() - 4, tgt = villainOf(o.target), tp = screenOf(tgt.a.head), dmg = o.dmg || 0;
    switch (o.who) {
      case 'dragon': {
        // 🐉 swoop from the sky band and breathe an End beam
        var A = S.ally; if (!A) { landDamage(o.target, dmg, '#c04dff'); break; }
        A.swoop = now(); Audio.roar(0, 0.8);
        setTimeout(function () {
          if (!S.ally) return;
          projectile('beam', S.ally.x, S.ally.y + 30, tp.x, tp.y, 420, function () { landDamage(o.target, dmg, '#c04dff'); });
          label('🐉 DRAGON BEAM · ' + dmg, '#e7b6ff', tp.x, tp.y - 90, 1300, 0.8);
        }, 420);
        break;
      }
      case 'skeleton': {
        // 🏹 three arrows from the Skeleton on the lane
        var sk2 = K.Res.sk, ax0 = sk2 ? sk2.x : W() * 0.5, ay0 = fy - 60;
        for (var ai = 0; ai < 3; ai++) (function (k) {
          setTimeout(function () {
            projectile('arrow', ax0, ay0, tp.x + rand(-14, 14), tp.y + rand(-10, 10), 320, k === 2 ? function () { landDamage(o.target, dmg, '#e6e6e6'); } : null);
          }, k * 140);
        })(ai);
        label('🏹 VOLLEY · ' + dmg, '#ffffff', ax0, ay0 - 70, 1200, 0.75);
        break;
      }
      case 'golem': {
        var gx = clamp(W() * LANE.golem, 50, W() - 50), g = hero('golem', gx, fy, 2400);
        Audio.pound ? Audio.pound(0) : Audio.thud(0);
        if (!S.crates.length) spawnCrate(gx + 30, header() + 20, 'crate', 0, 0);
        setTimeout(function () {
          throwCrate(gx + 20, fy - 90, tp.x, tp.y, 640, function () { landDamage(o.target, dmg, '#ffd84d'); });
          label('🛡️ GOLEM CRATE · ' + dmg, '#d9d9d9', gx + 40, fy - 150, 1400, 0.8);
        }, 520);
        break;
      }
      case 'warden': {
        var wx = clamp(W() * LANE.warden, 60, W() - 60); hero('warden', wx, fy, 2600);
        setTimeout(function () {
          var wy = fy - 70;
          for (var i = 0; i < 4; i++) K.addFx({ k: 'ring', x: wx, y: wy, maxR: Math.hypot(W(), H()) * (0.5 + i * 0.12), w: 6 - i, c: i % 2 ? '#7ffbff' : '#2ef2ff', life: 800 + i * 120, delay: i * 80 });
          projectile('beam', wx, wy, tp.x, tp.y, 260, function () { landDamage(o.target, dmg, '#2ef2ff'); });
          shoveCrates(wx, wy, 1);
          S.boxes.forEach(function (B) { if (B.id) knockBox(B.id, 1.1); });
          K.Plat.list.slice(-4).forEach(function (r) { cue(r.l + r.r < W() ? 'siegeShoveL' : 'siegeShoveR', r.id); });
          Audio.sonic(0); speedLines(wx, wy, '#7ffbff', 360);
          label('🫀 SONIC BOOM · ' + dmg, '#7ffbff', wx, wy - 110, 1400, 0.85);
        }, 650);
        break;
      }
      case 'creeper': {
        /* run up to the target, stopping just short of it (never inside Herobrine) */
        var cx = clamp(tp.x - 54, 60, W() - 60); var cm = hero('creeper', cx, fy, 900);
        Audio.hiss(0);
        setTimeout(function () {
          if (cm) K.hide(cm);
          burst(cx, fy - 30, 80, ['#ffffff', '#ffd84d', '#ff7a1a', '#4dff8c'], 320, 180); Audio.boom(0); K.shake(0.8, 500); flash('#ffe9a0', 0.25);
          shoveCrates(cx, fy, 1.3);
          throwCrate(cx, fy - 30, tp.x, tp.y, 560, function () { landDamage(o.target, dmg, '#4dff8c'); });
          label('💥 TNT KNOCKBACK · ' + dmg, '#4dff8c', cx, fy - 140, 1400, 0.85);
        }, 820);
        break;
      }
      case 'allay': {
        var tw = twin(), ax = clamp(tw.x + 50, 40, W() - 40), am = hero('allay', ax, fy - 120, 2600, 0);
        Audio.giggle ? Audio.giggle(0) : Audio.sparkle(0);
        setTimeout(function () { shieldOn(); label('💙 ALLAY SHIELD', '#7fd8ff', tw.x, fy - 170, 1500, 0.85); }, 500);
        break;
      }
      case 'villager': {
        var vx = clamp(W() * LANE.villager, 60, W() - 60); hero('villager', vx, fy, 2400);
        Audio.hrmm ? Audio.hrmm(0) : Audio.chime(0);
        setTimeout(function () {
          for (var i = 0; i < 16; i++) K.addPart({ k: 'spark', x: vx + rand(-20, 20), y: fy - 60, vx: rand(-120, 120), vy: rand(-260, -120), g: 420, life: rand(700, 1100), s: 5, c: pick(['#4dff8c', '#17c964', '#b6ffcf']), drag: 0.99 });
          label('🗿 TOTEM OF UNDYING', '#4dff8c', vx - 30, fy - 150, 1600, 0.85);
          Audio.xp(0);
        }, 500);
        break;
      }
      case 'shades': {
        var sm = hero('shades', -40, fy, 1900, Math.PI / 2);
        if (sm) heroPath(sm, -40, W() + 40, fy, 1800);
        K.addFx({ k: 'vignette', c1: 'rgba(255,216,77,0.10)', c2: 'rgba(255,216,77,0.38)', a: 0.65, life: 2200, sparkles: ['#ffd84d', '#ffffff'] });
        Audio.bounceBeat ? Audio.bounceBeat(0) : Audio.radio(0);
        label('😎 DRIVE-BY · DAMAGE ×1.5', '#ffd84d', W() / 2, header() + 120, 1800, 0.9);
        if (dmg) setTimeout(function () { landDamage(o.target, dmg, '#ffd84d'); }, 900);
        break;
      }
    }
  }

  // ---------------------------------------------------------------- Allay shield (hex bubble around the Twin)
  function shieldOn() {
    if (S.shield) return;
    var m = new T.Mesh(new T.IcosahedronGeometry(1, 1), new T.MeshBasicMaterial({ color: 0x7fd8ff, wireframe: true, transparent: true, opacity: 0.55, blending: T.AdditiveBlending, depthWrite: false }));
    m.renderOrder = 7; scene.add(m);
    S.shield = { m: m, born: now() };
    Audio.chime(0);
  }
  function shieldBreak() {
    if (!S.shield) return;
    var p = S.twin ? screenOf(S.twin.a.root) : { x: W() / 2, y: floor() };
    burst(p.x, p.y - 50, 50, ['#7fd8ff', '#ffffff', '#45e6e0'], 260, 100);
    scene.remove(S.shield.m); S.shield.m.geometry.dispose(); S.shield.m.material.dispose(); S.shield = null;
    label('🛡️ BLOCKED', '#7fd8ff', p.x, p.y - 150, 1400, 0.9);
    Audio.clank(0); K.shake(0.3, 220);
  }

  // ---------------------------------------------------------------- enrage forms + shadow clones
  var cloneMat = new T.MeshBasicMaterial({ color: 0xc8324e, transparent: true, opacity: 0.16, blending: T.AdditiveBlending, depthWrite: false });
  function makeClones(n) {
    clearClones();
    var v = e303();
    for (var i = 0; i < n; i++) {
      var g = v.a.root.clone(true);
      g.traverse(function (o) { if (o.isMesh) { o.material = cloneMat; o.castShadow = false; } });
      g.visible = v.a.root.visible; scene.add(g);
      S.clones.push({ g: g, ph: i / n });
    }
  }
  function clearClones() { S.clones.forEach(function (c) { scene.remove(c.g); }); S.clones = []; }
  function popClone() {
    var c = S.clones.pop(); if (!c) return;
    var p = screenOf(c.g);
    burst(p.x, p.y - 40, 40, ['#ff2442', '#1a0008', '#ff7a8a'], 240, 100);
    scene.remove(c.g);
    label('CLONE!', '#ff7a8a', p.x, p.y - 110, 1100, 0.75);
    Audio.vwoop(0);
  }
  function enrage(o) {
    if (!S.on) return;
    if (o.who === 'e303') {
      S.enrE = true; makeClones(3);
      var p3 = screenOf(e303().a.root);
      stamp('ENRAGED', '#ff2442', W() / 2, header() + 150, 1);
      speedLines(p3.x, p3.y - 40, '#ff2442', 420);
      Audio.roar(0, 0.8); K.shake(0.6, 420);
    } else {
      S.enrH = true;
      var hb = herobrine(), ph = screenOf(hb.a.root);
      stamp('NULL FORM', '#b04dff', W() / 2, header() + 150, 1);
      K.addFx({ k: 'vignette', c1: 'rgba(255,255,255,0.10)', c2: 'rgba(70,0,120,0.55)', a: 0.8, life: 2600 });
      flash('#ffffff', 0.35); storm(4, ph.x, ph.y + 40);
      Audio.sub808(0, 70, 26, 1.1);
    }
  }

  // ---------------------------------------------------------------- counter-roast bait
  function taunt(o) {
    if (!S.on) return;
    var r = rectById(o.id); if (!r) return;
    var cx = (r.l + r.r) / 2;
    label('🎣 CLAP BACK · 20s · ×2', '#ff7a8a', cx, r.t - 40, 2400, 0.8);
    K.addFx({ k: 'ring', x: cx, y: (r.t + r.b) / 2, maxR: Math.max(50, (r.r - r.l) * 0.7), w: 3, c: '#ff2442', life: 900 });
    knockBox(r.id, 0.5);
  }

  // ---------------------------------------------------------------- Last Stand ULTIMATE (aura nova)
  var boltMatG = new T.MeshBasicMaterial({ color: 0xFFD84D, transparent: true, opacity: 0.95, blending: T.AdditiveBlending, depthWrite: false });
  function ultimate(o) {
    if (!S.on) return;
    var tw = twin(); tw.a.root.visible = true;
    var p = screenOf(tw.a.root), cy = p.y - 60;
    S.boost.twin = now() + 5000;
    stamp('ULTIMATE', '#ffd84d', W() / 2, header() + 160, 1.25);
    K.addFx({ k: 'vignette', c1: 'rgba(46,242,255,0.18)', c2: 'rgba(255,216,77,0.55)', a: 0.8, life: 3200, sparkles: ['#ffd84d', '#2ef2ff', '#ffffff'] });
    for (var i = 0; i < 6; i++) K.addFx({ k: 'ring', x: p.x, y: cy, maxR: Math.hypot(W(), H()) * (0.7 + i * 0.1), w: 8 - i, c: i % 2 ? '#2ef2ff' : '#ffd84d', life: 900 + i * 120, delay: i * 90 });
    speedLines(p.x, cy, '#ffd84d', 520);
    Audio.charge(0, 0.6); Audio.sub808(0.35, 70, 26, 1.3);
    setTimeout(function () {
      ['herobrine', 'e303'].forEach(function (k) {
        var v = S.villains[k]; if (!v || !v.a.root.visible) return;
        var vp = screenOf(v.a.head);
        for (var j = 0; j < Math.min(3, Q().bolts); j++) bolt(p.x, cy, vp.x + rand(-20, 20), vp.y + rand(-20, 20), boltMatG, 260);
        landDamage(k, o.dmg || 250, '#ffd84d');
      });
      flash('#fff3b0', 0.35); cue('siegeUltimate', '');
    }, 700);
  }

  // ---------------------------------------------------------------- per-frame (called from step)
  function stepPhase2(t, dt) {
    stepCrates(t, dt);
    stepHeroes(t);
    var tw = S.twin, hb = S.villains.herobrine, v3 = S.villains.e303;
    var tb = t < S.boost.twin ? 1.9 : 1;
    stepAura('twin', tb > 1 ? ['#ffd84d', '#fff3b0', '#45e6e0'] : ['#45e6e0', '#ffd84d', '#ffffff'], tw && tw.a, t, tb, S.on && S.phase !== 'forfeit');
    stepAura('herobrine', S.enrH ? ['#ffffff', '#b04dff', '#e8fbff'] : ['#e8fbff', '#2cb5c4'], hb && hb.a, t, S.enrH ? 1.35 : 0.9, S.on && hb && !hb.kneel);
    stepAura('e303', S.enrE ? ['#ff2442', '#6a0018', '#ff7a8a'] : ['#ff2442', '#ff7a8a'], v3 && v3.a, t, S.enrE ? 1.3 : 0.85, S.on && v3 && !v3.kneel);
    // Null Form: random sky zaps while Herobrine is enraged
    if (S.on && S.enrH && hb && hb.a.root.visible && t > S.nextZap) {
      S.nextZap = t + rand(2200, 3600);
      var hp = screenOf(hb.a.root); bolt(hp.x + rand(-80, 80), header() - 30, hp.x + rand(-40, 40), hp.y + rand(0, 60));
    }
    // shadow clones orbit Entity 303
    if (S.clones.length && v3) {
      var vp = v3.a.root.position;
      S.clones.forEach(function (c, i) {
        var a = t / 900 + c.ph * TAU;
        c.g.visible = v3.a.root.visible;
        c.g.position.set(vp.x + Math.cos(a) * 74, vp.y + Math.sin(a * 1.3) * 22, vp.z - 10 + Math.sin(a) * 20);
        c.g.rotation.copy(v3.a.root.rotation);
      });
      cloneMat.opacity = 0.3 + 0.12 * Math.sin(t / 160);
    }
    if (S.shield && tw) {
      var sp = tw.a.root.position, pulse = 1 + 0.04 * Math.sin(t / 180);
      S.shield.m.position.set(sp.x, sp.y + 46, sp.z + 6);
      S.shield.m.scale.setScalar(62 * pulse * E.spring(Math.min(1, (t - S.shield.born) / 400)));
      S.shield.m.rotation.y = t / 1400; S.shield.m.rotation.x = t / 2300;
    }
    boxEdge.color.set(S.enrH || S.enrE ? 0xff2442 : 0xff2e9a);
  }
  function phase2Clear() {
    S.crates.slice().forEach(function (c) { removeCrate(c, true); });
    S.heroes.forEach(function (h) { K.hide(h.m); }); S.heroes = [];
    clearClones();
    if (S.shield) { scene.remove(S.shield.m); S.shield = null; }
    S.enrH = false; S.enrE = false; S.boost.twin = 0;
    Object.keys(S.auras).forEach(function (k) { S.auras[k].g.visible = false; });
  }

  /** Extra beats layered on top of a graded hit (megaphone, overcharge, crit, stamps, supply drops). */
  function hitExtras(o) {
    if (!S.on) return;
    var r = bubbleRect(o.id), col = GRADE_COL[o.grade] || '#ffffff', strong = o.grade === 'REAL' || o.grade === 'SAVAGE' || o.grade === 'GODLIKE';
    if (o.blocked === 'totem') { var vb = villainOf(o.target), pb = screenOf(vb.a.head); label('🗿 TOTEM: NO HEAL', '#4dff8c', pb.x, pb.y - 90, 1500, 0.8); return; }
    if (o.clone) { setTimeout(popClone, 380); return; }
    if (o.wall) { setTimeout(function () { wallBreak(true); }, 380); return; }
    if (o.armored && o.dmg > 0) { var ap = screenOf(villainOf(o.target).a.head); setTimeout(function () { label('🌩️ ARMOUR ½', '#b39dff', ap.x, ap.y - 120, 1100, 0.6); }, 420); }
    if (strong && r) megaphone(r, col);
    var target = villainOf(o.target), tp = screenOf(target.a.head);
    if (o.over) {
      stamp('OVERCHARGE', '#ffd84d', W() / 2, header() + 150, 1);
      S.boost.twin = now() + 4000;
      var fp = S.twin ? screenOf(S.twin.a.rA) : { x: W() / 2, y: floor() - 60 };
      for (var i = 1; i <= 2; i++) (function (i) { setTimeout(function () { projectile('beam', fp.x + i * 8, fp.y, tp.x + rand(-20, 20), tp.y + rand(-14, 14), 260); }, 120 * i); })(i);
      setTimeout(function () { speedLines(tp.x, tp.y, '#ffd84d', 400); }, 300);
    }
    if (o.crit) { setTimeout(function () { stamp('CRIT ×2', '#ff2442', tp.x, tp.y - 80, 0.8); speedLines(tp.x, tp.y, '#ff2442', 380); }, 340); }
    if (o.grade === 'GODLIKE') { stamp('GODLIKE', '#ff2e9a', W() / 2, header() + 190, 1.15); Audio.sub808(0.25, 60, 28, 0.9); setTimeout(function () { supplyDrop(2); }, 600); }
    else if (o.grade === 'SAVAGE' && !o.over) stamp('SAVAGE', '#ff4d6d', W() / 2, header() + 190, 0.9);
    else if (o.grade === 'REAL' && rnd() < 0.3) setTimeout(function () { supplyDrop(1); }, 500);
  }

  // ==================================================================================================
  // 🎭 PHASE 3: villain teamwork + ghosts. Herobrine's lightning wall shields Entity 303, storm
  // armour shells, the DOUBLE TEAM strike, and soul wisps rising from the fallen heroes' relics.
  // ==================================================================================================
  var wallMat = new T.MeshBasicMaterial({ color: 0x9fe8ff, transparent: true, opacity: 0.22, blending: T.AdditiveBlending, depthWrite: false, side: T.DoubleSide });
  var armorMat = new T.MeshBasicMaterial({ color: 0xb39dff, wireframe: true, transparent: true, opacity: 0.26, blending: T.AdditiveBlending, depthWrite: false });
  function wallOn(quiet) {
    if (S.wall) return;
    var m = new T.Mesh(new T.PlaneGeometry(1, 1), wallMat);
    m.renderOrder = 7; scene.add(m);
    S.wall = { m: m, born: now(), nextBolt: 0 };
    if (quiet) return;
    var v = e303(), p = screenOf(v.a.root), hb = herobrine();
    hb.cast = now();
    stamp('LIGHTNING WALL', '#9fe8ff', W() / 2, header() + 150, 0.9);
    storm(3, p.x - 60, p.y);
    Audio.boom(0.02); K.shake(0.3, 260);
  }
  function wallBreak(absorbed) {
    if (!S.wall) return;
    var v = e303(), p = screenOf(v.a.root), wx = p.x - 62;
    burst(wx, p.y - 50, 46, ['#9fe8ff', '#ffffff', '#2cb5c4'], 240, 90);
    label(absorbed ? '⚡ ABSORBED' : '⚡ WALL DOWN', '#9fe8ff', wx, p.y - 150, 1400, 0.85);
    scene.remove(S.wall.m); S.wall.m.geometry.dispose(); S.wall = null;
    Audio.clank(0); Audio.crackle(0.05, 0.3);
  }
  function armorOn(ms) {
    armorOff(true);
    S.armor = { until: now() + Math.max(1000, ms || 20000), shells: [], born: now() };
    ['herobrine', 'e303'].forEach(function (k) {
      var v = S.villains[k]; if (!v || !v.a.root.visible) return;
      var m = new T.Mesh(new T.IcosahedronGeometry(1, 1), armorMat);
      m.renderOrder = 7; scene.add(m);
      S.armor.shells.push({ m: m, k: k });
    });
    if (ms >= 15000) {
      stamp('STORM ARMOUR', '#b39dff', W() / 2, header() + 150, 0.9);
      flash('#d6ccff', 0.25); Audio.sub808(0, 55, 30, 0.9);
    }
  }
  function armorOff(silent) {
    if (!S.armor) return;
    S.armor.shells.forEach(function (s) {
      if (!silent) { var p = screenOf(s.m); burst(p.x, p.y, 24, ['#b39dff', '#ffffff'], 180, 60); }
      scene.remove(s.m); s.m.geometry.dispose();
    });
    S.armor = null;
  }
  function doubleTeam(o) {
    if (!S.on) return;
    var r = bubbleRect(o.id);
    stamp('DOUBLE TEAM', '#ff2442', W() / 2, header() + 150, 1);
    if (r) speedLines((r.l + r.r) / 2, (r.t + r.b) / 2, '#ff2442', 360);
    attack({ who: 'herobrine', id: o.id });
    setTimeout(function () { attack({ who: 'e303', id: o.id }); }, 260);
    if (r) setTimeout(function () { label('×2 VILLAIN COMBO', '#ff7a8a', (r.l + r.r) / 2, r.t - 40, 1600, 0.8); }, 520);
  }
  function ghost(o) {
    var src = o.who === 'dragon' ? S.egg : S.bonePile;
    if (!src) return;
    var p = screenOf(src.g), cols = o.who === 'dragon' ? ['#e8c8ff', '#c04dff', '#ffffff'] : ['#dff6ff', '#9fe8ff', '#ffffff'];
    var n = Math.round(14 * Q().parts) + 4;
    for (var i = 0; i < n; i++) K.addPart({ k: 'spark', x: p.x + rand(-18, 18), y: p.y - rand(0, 20), vx: rand(-12, 12), vy: rand(-70, -30), g: 0, life: rand(1400, 2200), s: rand(3, 6), c: pick(cols), drag: 0.99 });
    label(o.who === 'dragon' ? '👻 DRAGON WHISPERS' : '👻 SKELETON WHISPERS', cols[1], p.x, p.y - 70, 1800, 0.6);
    Audio.chime(0);
  }
  function stepPhase3(t) {
    if (S.wall) {
      var v = S.villains.e303;
      if (!v || !v.a.root.visible) { scene.remove(S.wall.m); S.wall = null; }
      else {
        var vp = v.a.root.position, grow = E.spring ? E.spring(Math.min(1, (t - S.wall.born) / 450)) : 1;
        S.wall.m.position.set(vp.x - 62, vp.y + 50, vp.z + 14);
        S.wall.m.scale.set(16, 150 * grow, 1);
        wallMat.opacity = 0.16 + 0.1 * Math.abs(Math.sin(t / 90));
        if (t > S.wall.nextBolt) {
          S.wall.nextBolt = t + rand(380, 700);
          var sp = screenOf(v.a.root);
          bolt(sp.x - 62 + rand(-4, 4), sp.y - 130, sp.x - 62 + rand(-4, 4), sp.y + 10, boltMat, 160, true);
        }
      }
    }
    if (S.armor) {
      if (t > S.armor.until) armorOff(false);
      else S.armor.shells.forEach(function (s, i) {
        var v = S.villains[s.k];
        if (!v || !v.a.root.visible) { s.m.visible = false; return; }
        s.m.visible = true;
        var vp = v.a.root.position, pulse = 1 + 0.05 * Math.sin(t / 150 + i);
        s.m.position.set(vp.x, vp.y + 46, vp.z + 4);
        s.m.scale.setScalar(70 * pulse * (E.spring ? E.spring(Math.min(1, (t - S.armor.born) / 400)) : 1));
        s.m.rotation.y = t / 900 + i; s.m.rotation.z = t / 1700;
      });
    }
  }
  function phase3Clear() {
    if (S.wall) { scene.remove(S.wall.m); S.wall = null; }
    armorOff(true);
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
    K.Plat.lane = !!S.on;
    stepBoxes(dt);
    stepPhase2(t, dt);
    stepPhase3(t);
    var fy = floor();
    // villains hover + crackle + recoil + kneel
    var hb = S.villains.herobrine;
    if (hb && hb.a.root.visible) {
      hb.recoil = Math.max(0, hb.recoil - dt * 3);
      // follow the lane (the keyboard opening moves the composer up)
      if (S.phase === 'battle' || S.phase === 'forfeit') { hb.x = lerp(hb.x, W() * LANE_HB, Math.min(1, dt * 2.5)); hb.y = lerp(hb.y, lane(), Math.min(1, dt * 2.5)); }
      var hy = hb.y + Math.sin(t / 600) * 4;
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
        // stand in the lane above the composer (right side); no more perching on message text
        var tx = W() * LANE_E3, ty = lane();
        v3.x = lerp(v3.x, tx, Math.min(1, dt * 2.5)); v3.y = lerp(v3.y, ty, Math.min(1, dt * 2.5));
      }
      place(v3.a, v3.x + v3.recoil * 22, v3.y, 26);
      v3.a.body.rotation.z = -v3.recoil * 0.3;
      if (v3.a.blades) v3.a.blades.forEach(function (b, i) { b.rotation.z = Math.sin(t / 400 + i) * 0.15; });
      if (v3.kneel) { var k3 = clamp((t - v3.kneel) / 500, 0, 1); v3.a.body.rotation.x = k3 * 0.5; }
    }
    if (S.magin && S.magin.a.root.visible) {
      var mg = S.magin; mg.y = fy - 4;
      // 👁️ Final battle: MAGIN-X crosses the battlefield and stands with the villains.
      var mgx = W() * (S.on && S.enrH && S.enrE ? LANE.maginCouncil : LANE.magin);
      mg.x = lerp(mg.x, mgx, Math.min(1, dt * 1.6)); mg.a.body.rotation.y = mg.x > W() * 0.5 ? -0.5 : 0.5;
      place(mg.a, mg.x, mg.y - 10 - Math.sin(t / 700) * 5, 40);
      if (mg.a.halo) mg.a.halo.rotation.y = t / 600;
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
    if (S.on) { stepAlly(t, dt); stepBack(t, dt); }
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
      if (f.k === 'line') {
        if (fq < 0) { f.g.visible = false; continue; }
        f.g.visible = true; f.g.material.opacity = 0.85 * (1 - fq);
        if (fq >= 1) { scene.remove(f.g); linePool.push(f.g); S.fx.splice(j, 1); }
        continue;
      }
      if (f.k === 'stamp') {
        stepStamp(f, t);
        if (fq >= 1) { scene.remove(f.g); f.mesh.dispose && f.mesh.dispose(); S.fx.splice(j, 1); }
        continue;
      }
      if (f.k === 'cone') { f.g.material.opacity = 0.32 * (1 - fq); f.g.scale.x *= 1 + 0.01; f.g.scale.z = f.g.scale.x; }
      if (f.k === 'beam') { f.g.material.opacity = 0.5 * (1 - fq); f.g.scale.x = 1 + fq; }
      if (f.k === 'bolt') f.g.visible = Math.floor((t - f.born) / 45) % 3 !== 2;
      if (fq >= 1) { scene.remove(f.g); if (f.k === 'cone') f.g.material.dispose(); S.fx.splice(j, 1); }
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
          case 'hit': hit(o); hitExtras(o); break;
          case 'ability': if (o.who === 'warden' && S.wall) setTimeout(function () { wallBreak(false); }, 500); ability(o); break;
          case 'enrage': enrage(o); break;
          case 'ultimate': ultimate(o); break;
          case 'taunt': taunt(o); break;
          case 'pattern':
            if (o.kind === 'wall') wallOn(false);
            else if (o.kind === 'armor') armorOn(20000);
            else if (o.kind === 'double') doubleTeam(o);
            break;
          case 'ghost': ghost(o); break;
          case 'heal': heal(o); break;
          case 'attack': attack(o); break;
          case 'hp': if (o.herobrine != null) S.hp.herobrine = o.herobrine; if (o.e303 != null) S.hp.e303 = o.e303; break;
          case 'forfeit': forfeit(o); break;
          case 'slain': slain(o); break;
          case 'slay': slay(o); break;
          case 'twin': S.twinProfile = o.twin || null; rebuildTwin(); break;
          case 'end': end(); break;
        }
      } catch (e) { K.log('siege ' + o.op + ': ' + (e && e.stack || e)); }
      K.kick();
      return 0;
    },
    step: step,
    busy: function () { return S.on || !!S.armor || S.fx.length > 0 || S.labels.length > 0 || !!S.dragonFly || S.crates.length > 0 || S.heroes.length > 0; },
    active: function () { return S.on; },
    hidesResident: function (kind) { return kind === 'skeleton' && !!K.Slain.skeleton; },
    state: function () { return { on: S.on, phase: S.phase, tier: S.tier, hp: S.hp, slain: { skeleton: !!K.Slain.skeleton, dragon: !!K.Slain.dragon }, crates: S.crates.length, crateList: S.crates.map(function (c) { return { x: Math.round(c.x), bottom: Math.round(c.y + c.s / 2), on: c.on, sleep: c.sleep }; }), clones: S.clones.length, shield: !!S.shield, wall: !!S.wall, armor: !!S.armor, enrH: S.enrH, enrE: S.enrE, fx: S.fx.length }; }
  };
})();
