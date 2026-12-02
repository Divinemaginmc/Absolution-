// 🎬 Render real frames of the cutscene engine without a GPU.
// A small CPU rasteriser walks the exact THREE scene/camera that Cinema builds (meshes, instanced sets, sprites,
// toon bands, inverted-hull ink, hemi/sun/point lights, linear fog, the sky shader) and then composites the real
// 2D overlay canvas (letterbox, subtitles, title cards, HP bar). Needs @napi-rs/canvas:
//   npm i --prefix /tmp/glr @napi-rs/canvas      then
//   NODE_PATH=/tmp/glr/node_modules node tools/mobs3d-harness/cinema-frames.js out/dir kind:seed:ms[,ms...] ...
const path = require('path'), fs = require('fs');
const { createCanvas } = require('@napi-rs/canvas');

// ---- make the harness DOM hand out real canvases (textSprite text, the #cin overlay)
const real = () => { const c = createCanvas(300, 150); c.style = {}; c.addEventListener = () => {}; c.appendChild = () => {}; c.getBoundingClientRect = () => ({ left: 0, top: 0, width: 360, height: 760 }); return c; };
global.__cinemaRealCanvas = real;
const H = require('./cinema-run');
const C = H.C, T = H.window.THREE;

function srgb(x) { x = x <= 0 ? 0 : x >= 1 ? 1 : x; return x < 0.0031308 ? x * 12.92 : 1.055 * Math.pow(x, 1 / 2.4) - 0.055; }
const imgCache = new Map();
function texData(tex) {
  if (!tex || !tex.image) return null;
  let d = imgCache.get(tex.image);
  if (!d) { try { const im = tex.image; const g = im.getContext('2d'); d = { w: im.width, h: im.height, px: g.getImageData(0, 0, im.width, im.height).data }; } catch (e) { d = null; } imgCache.set(tex.image, d); }
  return d;
}

function render(scene, cam, W, Hh) {
  const N = W * Hh, col = new Float32Array(N * 3), zb = new Float32Array(N).fill(0);
  cam.updateMatrixWorld(); scene.updateMatrixWorld(true);
  const view = cam.matrixWorldInverse, proj = cam.projectionMatrix, invP = cam.projectionMatrixInverse;
  // sky / background
  let skyU = null; scene.traverse(o => { if (o.isMesh && o.material && o.material.uniforms && o.material.uniforms.uTop && o.visible) skyU = o.material.uniforms; });
  const bg = scene.background && scene.background.isColor ? scene.background : new T.Color(0);
  const camRot = new T.Matrix4().extractRotation(cam.matrixWorld), v = new T.Vector3();
  for (let y = 0; y < Hh; y++) {
    v.set(0, 1 - (y + 0.5) / Hh * 2, 0.5).applyMatrix4(invP).applyMatrix4(camRot).normalize();
    let c = bg;
    if (skyU) { const h = v.y, a = skyU.uTop.value, m = skyU.uMid.value, b = skyU.uBot.value; c = h > 0 ? m.clone().lerp(a, Math.pow(h, 0.6)) : m.clone().lerp(b, Math.pow(-h, 0.5)); }
    for (let x = 0; x < W; x++) { const i = (y * W + x) * 3; col[i] = c.r; col[i + 1] = c.g; col[i + 2] = c.b; }
  }
  // lights
  const L = { hemi: [], dir: [], pt: [] };
  scene.traverseVisible(o => {
    if (o.isHemisphereLight) L.hemi.push(o); else if (o.isDirectionalLight) L.dir.push(o); else if (o.isPointLight && o.intensity > 0.001) L.pt.push(o);
  });
  const fog = scene.fog;
  // collect drawables
  const opaque = [], trans = [];
  scene.traverseVisible(o => {
    if (o.isSprite) { trans.push({ o, sprite: true }); return; }
    if (!o.isMesh || !o.geometry || !o.material || (o.material.uniforms && o.material.uniforms.uTop)) return;
    const m = o.material; if (m.visible === false || m.opacity === 0) return;
    (m.transparent ? trans : opaque).push({ o });
  });
  const tmpV = new T.Vector3();
  trans.forEach(d => { d.o.getWorldPosition(tmpV); tmpV.applyMatrix4(view); d.z = tmpV.z; });
  trans.sort((a, b) => a.z - b.z || (a.o.renderOrder - b.o.renderOrder));
  opaque.sort((a, b) => a.o.renderOrder - b.o.renderOrder);

  const M = new T.Matrix4(), MV = new T.Matrix4(), IM = new T.Matrix4(), cI = new T.Color();
  const p = [new T.Vector3(), new T.Vector3(), new T.Vector3()], w3 = [new T.Vector3(), new T.Vector3(), new T.Vector3()];
  const nrm = new T.Vector3(), e1 = new T.Vector3(), e2 = new T.Vector3(), tmp = new T.Vector4();

  function shade(mat, base, n, wp) {
    if (mat.isMeshBasicMaterial || mat.isSpriteMaterial) return [base.r, base.g, base.b];
    let r = 0, g = 0, b = 0;
    const toon = mat.isMeshToonMaterial;
    for (const h of L.hemi) { const k = 0.5 * n.y + 0.5, i = h.intensity; r += (h.groundColor.r + (h.color.r - h.groundColor.r) * k) * i; g += (h.groundColor.g + (h.color.g - h.groundColor.g) * k) * i; b += (h.groundColor.b + (h.color.b - h.groundColor.b) * k) * i; }
    for (const dl of L.dir) {
      const dd = new T.Vector3().setFromMatrixPosition(dl.matrixWorld).sub(new T.Vector3().setFromMatrixPosition(dl.target.matrixWorld)).normalize();
      let ndl = n.dot(dd);
      if (toon) { const t = ndl * 0.5 + 0.5; ndl = t < 1 / 3 ? 0.306 : t < 2 / 3 ? 0.659 : 1.0; } else ndl = Math.max(0, ndl);
      r += dl.color.r * dl.intensity * ndl; g += dl.color.g * dl.intensity * ndl; b += dl.color.b * dl.intensity * ndl;
    }
    for (const pl of L.pt) {
      const lp = new T.Vector3().setFromMatrixPosition(pl.matrixWorld), dv = lp.sub(wp), dist = dv.length(); dv.normalize();
      let att = pl.distance > 0 ? Math.pow(Math.max(0, 1 - dist / pl.distance), pl.decay || 2) : 1;
      const ndl = Math.max(0, n.dot(dv)) * att * pl.intensity;
      r += pl.color.r * ndl; g += pl.color.g * ndl; b += pl.color.b * ndl;
    }
    let out = [base.r * r, base.g * g, base.b * b];
    if (mat.emissive) { const ei = mat.emissiveIntensity == null ? 1 : mat.emissiveIntensity; out[0] += mat.emissive.r * ei; out[1] += mat.emissive.g * ei; out[2] += mat.emissive.b * ei; }
    return out;
  }

  // clip-space triangle → raster with z-buffer on 1/w, fog per pixel (view depth = w), optional uv texture
  function raster(cs, rgb, mat, uvs, tex) {
    // near-plane clip (w > near)
    let poly = cs.map((c, i) => ({ x: c.x, y: c.y, z: c.z, w: c.w, u: uvs ? uvs[i][0] : 0, v: uvs ? uvs[i][1] : 0 }));
    const nearW = 0.05, out = [];
    for (let i = 0; i < poly.length; i++) {
      const a = poly[i], b = poly[(i + 1) % poly.length], ia = a.w > nearW, ib = b.w > nearW;
      if (ia) out.push(a);
      if (ia !== ib) { const t = (nearW - a.w) / (b.w - a.w); out.push({ x: a.x + (b.x - a.x) * t, y: a.y + (b.y - a.y) * t, z: a.z + (b.z - a.z) * t, w: nearW, u: a.u + (b.u - a.u) * t, v: a.v + (b.v - a.v) * t }); }
    }
    if (out.length < 3) return;
    const sv = out.map(q => ({ sx: (q.x / q.w * 0.5 + 0.5) * W, sy: (1 - (q.y / q.w * 0.5 + 0.5)) * Hh, iw: 1 / q.w, uw: q.u / q.w, vw: q.v / q.w }));
    for (let k = 1; k + 1 < sv.length; k++) tri(sv[0], sv[k], sv[k + 1], rgb, mat, tex);
  }
  function tri(a, b, c, rgb, mat, tex) {
    const area = (b.sx - a.sx) * (c.sy - a.sy) - (b.sy - a.sy) * (c.sx - a.sx);
    if (Math.abs(area) < 1e-9) return;
    let x0 = Math.max(0, Math.floor(Math.min(a.sx, b.sx, c.sx))), x1 = Math.min(W - 1, Math.ceil(Math.max(a.sx, b.sx, c.sx)));
    let y0 = Math.max(0, Math.floor(Math.min(a.sy, b.sy, c.sy))), y1 = Math.min(Hh - 1, Math.ceil(Math.max(a.sy, b.sy, c.sy)));
    if (x0 > x1 || y0 > y1) return;
    const add = mat.blending === T.AdditiveBlending, alpha = mat.transparent ? (mat.opacity == null ? 1 : mat.opacity) : 1;
    const dTest = mat.depthTest !== false, dWrite = mat.depthWrite !== false && !mat.transparent;
    const fogOn = fog && mat.fog !== false;
    const fc = fogOn ? fog.color : null;
    for (let y = y0; y <= y1; y++) {
      const py = y + 0.5;
      for (let x = x0; x <= x1; x++) {
        const px = x + 0.5;
        let w0 = ((b.sx - px) * (c.sy - py) - (b.sy - py) * (c.sx - px)) / area;
        let w1 = ((c.sx - px) * (a.sy - py) - (c.sy - py) * (a.sx - px)) / area;
        let w2 = 1 - w0 - w1;
        if (w0 < 0 || w1 < 0 || w2 < 0) continue;
        const iw = w0 * a.iw + w1 * b.iw + w2 * c.iw, idx = y * W + x;
        if (dTest && iw <= zb[idx]) continue;
        let r = rgb[0], g = rgb[1], bl = rgb[2], al = alpha;
        if (tex) {
          const u = (w0 * a.uw + w1 * b.uw + w2 * c.uw) / iw, vv = (w0 * a.vw + w1 * b.vw + w2 * c.vw) / iw;
          const tx = Math.min(tex.w - 1, Math.max(0, Math.floor(u * tex.w))), ty = Math.min(tex.h - 1, Math.max(0, Math.floor((1 - vv) * tex.h))), ti = (ty * tex.w + tx) * 4;
          const ta = tex.px[ti + 3] / 255; if (ta < 0.02) continue;
          // canvas textures are sRGB → linear
          const lin = q => { q /= 255; return q <= 0.04045 ? q / 12.92 : Math.pow((q + 0.055) / 1.055, 2.4); };
          r *= lin(tex.px[ti]); g *= lin(tex.px[ti + 1]); bl *= lin(tex.px[ti + 2]); al *= ta;
        }
        if (fogOn) { const depth = 1 / iw, f = Math.min(1, Math.max(0, (depth - fog.near) / (fog.far - fog.near))); r += (fc.r - r) * f; g += (fc.g - g) * f; bl += (fc.b - bl) * f; }
        const i3 = idx * 3;
        if (add) { col[i3] += r * al; col[i3 + 1] += g * al; col[i3 + 2] += bl * al; }
        else if (al < 1) { col[i3] += (r - col[i3]) * al; col[i3 + 1] += (g - col[i3 + 1]) * al; col[i3 + 2] += (bl - col[i3 + 2]) * al; }
        else { col[i3] = r; col[i3 + 1] = g; col[i3 + 2] = bl; }
        if (dWrite) zb[idx] = iw;
      }
    }
  }

  function drawMesh(o) {
    const g = o.geometry, mat = Array.isArray(o.material) ? o.material[0] : o.material;
    const pos = g.attributes.position; if (!pos) return;
    const index = g.index, triCount = index ? index.count / 3 : pos.count / 3;
    const count = o.isInstancedMesh ? o.count : 1;
    const side = mat.side, tex = mat.map ? texData(mat.map) : null, uv = g.attributes.uv;
    for (let n = 0; n < count; n++) {
      M.copy(o.matrixWorld);
      if (o.isInstancedMesh) { o.getMatrixAt(n, IM); if (IM.elements[0] === 0 && IM.elements[5] === 0 && IM.elements[10] === 0) continue; M.multiply(IM); }
      cI.copy(mat.color || new T.Color(1, 1, 1));
      if (o.isInstancedMesh && o.instanceColor) { const ic = new T.Color(); o.getColorAt(n, ic); cI.multiply(ic); }
      MV.multiplyMatrices(view, M);
      for (let t = 0; t < triCount; t++) {
        const ids = index ? [index.getX(t * 3), index.getX(t * 3 + 1), index.getX(t * 3 + 2)] : [t * 3, t * 3 + 1, t * 3 + 2];
        for (let k = 0; k < 3; k++) { w3[k].fromBufferAttribute(pos, ids[k]).applyMatrix4(M); }
        e1.subVectors(w3[1], w3[0]); e2.subVectors(w3[2], w3[0]); nrm.crossVectors(e1, e2);
        if (nrm.lengthSq() < 1e-14) continue; nrm.normalize();
        // facing test in world space against the camera position
        const toCam = new T.Vector3().setFromMatrixPosition(cam.matrixWorld).sub(w3[0]);
        const front = nrm.dot(toCam) > 0;
        if (side === T.FrontSide && !front) continue;
        if (side === T.BackSide && front) continue;
        const nn = front ? nrm : nrm.clone().negate();
        const rgb = shade(mat, cI, nn, w3[0]);
        const cs = w3.map(wp => { tmp.set(wp.x, wp.y, wp.z, 1).applyMatrix4(view).applyMatrix4(proj); return tmp.clone(); });
        const uvs = tex && uv ? ids.map(i => [uv.getX(i), uv.getY(i)]) : null;
        raster(cs, rgb, mat, uvs, uvs ? tex : null);
      }
    }
  }
  function drawSprite(o) {
    const mat = o.material, tex = texData(mat.map);
    const c = new T.Vector3().setFromMatrixPosition(o.matrixWorld).applyMatrix4(view);
    const s = new T.Vector3().setFromMatrixScale(o.matrixWorld);
    const corners = [[-0.5, -0.5, 0, 0], [0.5, -0.5, 1, 0], [0.5, 0.5, 1, 1], [-0.5, 0.5, 0, 1]];
    const cs = corners.map(q => { tmp.set(c.x + q[0] * s.x, c.y + q[1] * s.y, c.z, 1).applyMatrix4(proj); return tmp.clone(); });
    const col3 = [mat.color.r, mat.color.g, mat.color.b];
    const m2 = { blending: mat.blending, transparent: true, opacity: mat.opacity, depthTest: mat.depthTest, depthWrite: false, fog: false };
    raster([cs[0], cs[1], cs[2]], col3, m2, [[0, 0], [1, 0], [1, 1]], tex);
    raster([cs[0], cs[2], cs[3]], col3, m2, [[0, 0], [1, 1], [0, 1]], tex);
  }
  opaque.forEach(d => drawMesh(d.o));
  trans.forEach(d => d.sprite ? drawSprite(d.o) : drawMesh(d.o));
  const rgba = new Uint8ClampedArray(N * 4);
  for (let i = 0; i < N; i++) { rgba[i * 4] = srgb(col[i * 3]) * 255; rgba[i * 4 + 1] = srgb(col[i * 3 + 1]) * 255; rgba[i * 4 + 2] = srgb(col[i * 3 + 2]) * 255; rgba[i * 4 + 3] = 255; }
  return rgba;
}

function snap(file, scale) {
  const W = Math.round(360 * scale), Hh = Math.round(760 * scale);
  const cam = C._cam(); cam.aspect = W / Hh; cam.updateProjectionMatrix();
  const rgba = render(C._scene(), cam, W, Hh);
  const out = createCanvas(W, Hh), g = out.getContext('2d');
  const id = g.createImageData(W, Hh); id.data.set(rgba); g.putImageData(id, 0, 0);
  const ov = H.els.cin || [...Object.values(H.els)].find(e => e.id === 'cin');
  const ovc = global.__cinOverlay;
  if (ovc) g.drawImage(ovc, 0, 0, W, Hh);
  fs.writeFileSync(file, out.toBuffer('image/png'));
}

module.exports = { render, snap, H, C };

if (require.main === module) {
  const outDir = process.argv[2] || '/tmp/cine-frames'; fs.mkdirSync(outDir, { recursive: true });
  const scale = +(process.env.SCALE || 1.5);
  H.M.layout({ w: 360, h: 760, header: 90, input: 680, sound: false, residents: true, bubbles: [] }); H.step(200);
  for (const job of process.argv.slice(3)) {
    const [kind, seed, times, ...rest] = job.split(':');
    const extra = rest.length ? JSON.parse(rest.join(':')) : {};
    C.cmd({ op: 'stop' });
    C.cmd(Object.assign({ op: 'play', kind, seed: +seed, a: 'herobrine', b: 'e303', name: 'Shadow', dmg: 320, text: 'you type like a creeper', hpFrom: 300, hpTo: 240, hpMax: 400 }, extra));
    let t = 0;
    for (const ms of times.split(',').map(Number)) {
      if (extra.say && t <= extra.say.at && ms > extra.say.at) { H.step(extra.say.at - t); t = extra.say.at; H.window.MaginNeuralVoice = { speaking: true, who: extra.say.who, text: extra.say.text, startedAt: H.clock, duration: 3 }; H.window.activeSpeakerId = extra.say.who; H.window.getActiveSpeakerAmplitude = () => 0.6 + 0.4 * Math.sin(H.clock / 60); }
      H.step(ms - t); t = ms;
      const f = path.join(outDir, `${kind}-${seed}-${String(ms).padStart(5, '0')}.png`);
      snap(f, scale); console.log(f, C._state().phase, C._state().set, C._state().title || '');
    }
    H.window.MaginNeuralVoice = null; H.window.activeSpeakerId = null;
  }
}
