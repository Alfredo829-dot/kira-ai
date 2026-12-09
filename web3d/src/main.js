// Kira 3D (v1.5): personaje 3D con huesos reales, animación procedural suave, pelo con resortes. Siempre de frente.
import * as THREE from 'three';
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js';
import { RoomEnvironment } from 'three/examples/jsm/environments/RoomEnvironment.js';

const DEG = Math.PI / 180;
const Native = window.KiraNative || null;           // puente con Android (si existe)
window.addEventListener('error', (e) => { try { window.KiraNative && window.KiraNative.error(String(e.message)); } catch (x) {} });
const log = (m) => { try { Native ? Native.log(String(m)) : console.log(m); } catch (e) {} };

// ---------------- escena ----------------
const canvas = document.getElementById('c');
const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true, preserveDrawingBuffer: !!window.__capture, powerPreference: 'high-performance' });
let PR = Math.min(window.devicePixelRatio || 1, 1.75);
renderer.setPixelRatio(PR);
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.toneMapping = THREE.ACESFilmicToneMapping; renderer.toneMappingExposure = 1.05;
renderer.setClearColor(0x000000, 0);
const scene = new THREE.Scene();
const pmrem = new THREE.PMREMGenerator(renderer);
scene.environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
scene.environmentIntensity = 0.35;
if (window.__capture || !window.KiraNative) {
  const cv = document.createElement('canvas'); cv.width = 64; cv.height = 128; const g = cv.getContext('2d');
  const gr = g.createRadialGradient(32, 48, 4, 32, 56, 90); gr.addColorStop(0, '#3a1c48'); gr.addColorStop(0.6, '#160b1e'); gr.addColorStop(1, '#0a060e');
  g.fillStyle = gr; g.fillRect(0, 0, 64, 128); const tx = new THREE.CanvasTexture(cv); tx.colorSpace = THREE.SRGBColorSpace; scene.background = tx;
}
const camera = new THREE.PerspectiveCamera(24, 9 / 19, 0.05, 20);
const hemi = new THREE.HemisphereLight(0xc8b0ff, 0x1a0f24, 1.1); scene.add(hemi);
const key = new THREE.DirectionalLight(0xfff1e6, 2.3); key.position.set(1.4, 2.6, 3.0); scene.add(key);
const rim = new THREE.DirectionalLight(0xa45cff, 3.0); rim.position.set(-2.2, 2.2, -2.0); scene.add(rim);
const rim2 = new THREE.DirectionalLight(0xff7ad9, 1.2); rim2.position.set(2.4, 1.4, -1.6); scene.add(rim2);
const fill = new THREE.DirectionalLight(0xb9a6ff, 0.55); fill.position.set(-2.0, 1.0, 2.2); scene.add(fill);
const eyeLight = new THREE.PointLight(0xb65cff, 0.0, 0.6, 2); scene.add(eyeLight);

let W = 1, H = 1, frameY = 0;
function resize() {
  W = window.innerWidth; H = window.innerHeight; renderer.setSize(W, H, false);
  camera.aspect = W / H; camera.updateProjectionMatrix(); placeCamera(true);
}
const camT = new THREE.Vector3(0, 1.24, 0), camP = new THREE.Vector3(0, 1.26, 2.6);
let camLiftNow = 0;
function placeCamera(snap) {
  // plano medio (muslos pa arriba). Pantallas muy angostas: un poco más lejos.
  const a = camera.aspect; const span = 1.2;           // metros visibles en vertical
  const dV = span / (2 * Math.tan(camera.fov * DEG / 2));
  const dH = 0.62 / (2 * Math.tan(camera.fov * DEG / 2) * a);
  const d = Math.max(dV, dH);
  camP.set(0, 1.36 + frameY + camLiftNow, d); camT.set(0, 1.31 + frameY + camLiftNow, 0);
  camera.position.copy(camP); camera.lookAt(camT);
}
window.addEventListener('resize', resize);

// ---------------- estado ----------------
const MOODS = {
  auto:       { eye: 0xb65cff, glow: 1.0, breath: 4.6, sway: 1.0, look: 1.0, every: [3.2, 6.5], spin: 0.35, wind: 1.0 },
  traviesa:   { eye: 0xff4fd8, glow: 1.15, breath: 4.2, sway: 1.25, look: 1.25, every: [2.2, 4.5], spin: 0.55, wind: 1.2 },
  intensa:    { eye: 0xff3b6b, glow: 1.35, breath: 3.8, sway: 1.1, look: 0.8, every: [3.5, 6.5], spin: 0.9, wind: 1.0 },
  tierna:     { eye: 0xff8ad8, glow: 0.95, breath: 5.0, sway: 0.85, look: 0.9, every: [3.5, 7.0], spin: 0.25, wind: 0.8 },
  sarcastica: { eye: 0xb0ff6b, glow: 1.0, breath: 4.6, sway: 0.9, look: 1.1, every: [2.5, 5.5], spin: 0.4, wind: 0.9 },
  misteriosa: { eye: 0x6a5cff, glow: 0.8, breath: 5.6, sway: 0.6, look: 0.55, every: [4.5, 9.0], spin: 0.18, wind: 0.7 },
  celosa:     { eye: 0x4dff9a, glow: 1.15, breath: 3.9, sway: 1.0, look: 1.2, every: [2.0, 4.2], spin: 0.7, wind: 1.1 },
  mandona:    { eye: 0xff8a3d, glow: 1.2, breath: 4.4, sway: 0.7, look: 0.6, every: [4.0, 7.5], spin: 0.45, wind: 0.8 },
  chismosa:   { eye: 0x5ce1ff, glow: 1.1, breath: 4.1, sway: 1.2, look: 1.35, every: [1.8, 3.8], spin: 0.6, wind: 1.2 },
};
const S = { mood: 'auto', M: MOODS.auto, motion: 1.0, animate: true, talking: false, busy: false, t: 0, running: true,
  eyeCol: new THREE.Color(0xb65cff), eyeTarget: new THREE.Color(0xb65cff), excite: 0 };

// ---------------- modelo ----------------
const bones = {}; let model = null, ready = false;
const rest = new Map();
const meshes = []; const eyes = {};
const chains = []; const colliders = [];
function loadModel(url) {
  new GLTFLoader().load(url, (g) => {
    model = g.scene; scene.add(model);
    model.traverse((o) => {
      if (o.isBone) bones[o.name] = o;
      if (o.isMesh) {
        meshes.push(o); o.frustumCulled = false;
        const m = o.material;
        if (/^Eye/.test(o.name)) {
          const mat = new THREE.MeshBasicMaterial({ map: m.map, color: 0xffffff, transparent: true, blending: THREE.AdditiveBlending, depthWrite: false, toneMapped: false });
          if (/Core/.test(o.name)) { mat.map = m.map.clone(); mat.map.center.set(0.5, 0.5); mat.map.needsUpdate = true; }
          o.material = mat; o.renderOrder = 10; eyes[o.name] = o;
        } else if (/Hair_hair/.test(o.name)) {
          m.alphaTest = 0.4; m.transparent = false; m.side = THREE.DoubleSide; m.roughness = 0.62; m.metalness = 0; m.envMapIntensity = 0.25;
        } else if (/Hair_cap/.test(o.name)) { m.transparent = false; m.alphaTest = 0; m.roughness = 0.5; }
        else if (/Hair_braid/.test(o.name)) { m.roughness = 0.55; }
        else { // piel: material físico con brillo suave tipo piel (sheen) para que no se vea plana
          const pm = new THREE.MeshPhysicalMaterial({ map: m.map, roughness: 0.5, metalness: 0, envMapIntensity: 0.55,
            sheen: 0.2, sheenRoughness: 0.6, sheenColor: new THREE.Color(0xffb8a8), specularIntensity: 0.6 });
          o.material = pm; }
      }
    });
    model.updateMatrixWorld(true);
    for (const [n, b] of Object.entries(bones)) rest.set(b, { q: b.quaternion.clone(), p: b.position.clone(), wq: b.getWorldQuaternion(new THREE.Quaternion()) });
    buildOrder(); initSprings(); ready = true; log('modelo listo: ' + Object.keys(bones).length + ' huesos');
    if (Native) try { Native.ready(); } catch (e) {}
  }, undefined, (e) => { log('error modelo ' + e); try { Native && Native.error('modelo'); } catch (x) {} });
}

// ---------------- pose (rotaciones en ejes del mundo: X su izquierda, Y arriba, Z hacia la cámara) ----------------
const pose = new Map(); const root = new THREE.Vector3();
function R(name, x, y, z) {
  const b = bones[name]; if (!b) return; let v = pose.get(b); if (!v) { v = [0, 0, 0]; pose.set(b, v); }
  v[0] += x; v[1] += y; v[2] += z;
}
const _e = new THREE.Euler(), _q = new THREE.Quaternion(), _qi = new THREE.Quaternion();
let order = []; const wqNow = new Map();
function buildOrder() {
  const depth = (b) => { let d = 0; for (let p = b.parent; p && p.isBone; p = p.parent) d++; return d; };
  order = [...rest.keys()].sort((a, b) => depth(a) - depth(b));
}
// Cada rotación D va en ejes del MUNDO sobre la orientación actual del hueso (no hereda raro del papá).
function applyPose() {
  model.position.copy(root); model.updateMatrixWorld(true);
  wqNow.clear();
  for (const b of order) {
    const r = rest.get(b); b.position.copy(r.p); b.quaternion.copy(r.q);
    let pw = wqNow.get(b.parent); if (!pw) { pw = b.parent.getWorldQuaternion(new THREE.Quaternion()); wqNow.set(b.parent, pw); }
    const v = pose.get(b);
    if (v) {
      _e.set(v[0] * DEG, v[1] * DEG, v[2] * DEG, 'YXZ'); _q.setFromEuler(_e);
      _qi.copy(pw).invert(); _q.premultiply(_qi).multiply(pw);   // pw^-1 * D * pw
      b.quaternion.copy(_q).multiply(r.q);
    }
    wqNow.set(b, pw.clone().multiply(b.quaternion));
  }
}

// ---------------- utilidades de tiempo ----------------
const ss = (a, b, x) => { const t = Math.min(1, Math.max(0, (x - a) / (b - a))); return t * t * (3 - 2 * t); };
const env = (u, a = 0.2, b = 0.8) => ss(0, a, u) * (1 - ss(b, 1, u));
const easeIO = (u) => 0.5 - 0.5 * Math.cos(Math.PI * Math.min(1, Math.max(0, u)));
function noise1(t, seed) { return Math.sin(t * 1.0 + seed) * 0.5 + Math.sin(t * 2.31 + seed * 1.7) * 0.3 + Math.sin(t * 4.13 + seed * 2.3) * 0.2; }
let rnd = Math.random;

// mirada: va a un punto (siempre cerca del frente), se queda y regresa
const look = { from: [0, 0, 0], to: [0, 0, 0], t0: 0, dur: 1, next: 1.5 };
function updLook(t) {
  if (t >= look.next) {
    const u = easeIO((t - look.t0) / look.dur);
    look.from = look.from.map((f, i) => f + (look.to[i] - f) * u);
    const A = S.M.look * (0.55 + 0.45 * S.motion);
    const center = rnd() < 0.4;
    look.to = center ? [0, 0, 0] : [(rnd() * 2 - 1) * 3.0 * A, (rnd() * 2 - 1) * 6.5 * A, (rnd() * 2 - 1) * 4.0 * A];
    look.t0 = t; look.dur = 1.1 + rnd() * 0.9;
    const [lo, hi] = S.M.every; look.next = t + look.dur + lo + rnd() * (hi - lo);
  }
  const u = easeIO((t - look.t0) / look.dur);
  return look.from.map((f, i) => f + (look.to[i] - f) * u);
}

// ---------------- gestos (un tiro, entran y salen suave) ----------------
const gs = []; let loop = null; // loop: {id, t0, w, on}
const DUR = { saludo: 2.8, risa: 2.4, timida: 3.4, coqueta: 3.2, celosa: 2.6, triste: 3.2, atencion: 1.6, reaccion: 1.1, hombros: 1.5, estirarse: 3.4, mirar: 4.0, caminar: 5.6, tap_cabeza: 1.3, tap_pelo: 1.6, tap_cuerpo: 1.8 };
function gesture(id, side) {
  if (id === 'baile' || id === 'sentarse') { if (loop && loop.id === id) { loop.on = false; } else { loop = { id, t0: S.t, w: loop ? loop.w : 0, on: true }; } return; }
  if (!DUR[id]) return;
  for (let i = gs.length - 1; i >= 0; i--) if (gs[i].id === id) gs.splice(i, 1);
  while (gs.length > 2) gs.shift();
  gs.push({ id, t0: S.t, dur: DUR[id], sd: side || (rnd() < 0.5 ? 1 : -1) });
  if (id === 'tap_pelo') kickHair(side || 1, 1.0);
  if (id === 'tap_cabeza' || id === 'risa' || id === 'atencion') flash(0.7);
  lastEvent = S.t;
}
let lastEvent = 0, nextBored = 26;
function doGesture(g, t) {
  const u = (t - g.t0) / g.dur, tl = t - g.t0, sd = g.sd; if (u >= 1) return false; if (u < 0) return true;
  let e;
  switch (g.id) {
    case 'saludo': e = env(u, 0.22, 0.78);
      R('upperarm_r', -62 * e, 0, 2 * e); R('lowerarm_r', -88 * e, 0, 16 * Math.sin(tl * 2 * Math.PI * 1.9) * env(u, 0.3, 0.75));
      R('hand_r', 0, 0, -8 * e); R('spine_03', 0, 0, 2.5 * e); R('head', 0, 4 * e, -4 * e); break;
    case 'risa': { e = env(u, 0.12, 0.7); const b = Math.abs(Math.sin(tl * 2 * Math.PI * 4.6)) * (1 - u);
      R('head', -7 * e + 2.5 * b, 0, 3 * e * sd); R('spine_03', -2.5 * e, 0, 0); R('spine_02', 1.5 * b * e, 0, 0);
      R('clavicle_l', 0, 0, 3.5 * b * e); R('clavicle_r', 0, 0, -3.5 * b * e); R('lowerarm_l', -18 * e, 0, 0); R('lowerarm_r', -18 * e, 0, 0); break; }
    case 'timida': e = env(u, 0.25, 0.75);
      R('head', 11 * e, -7 * e * sd, 8 * e * sd); R('neck_01', 4 * e, 0, 0); R('spine_03', 3 * e, 0, 0);
      R('upperarm_l', -22 * e, -14 * e, 6 * e); R('upperarm_r', -22 * e, 14 * e, -6 * e); R('lowerarm_l', -42 * e, 0, 0); R('lowerarm_r', -42 * e, 0, 0);
      R('clavicle_l', 0, 0, -2.5 * e); R('clavicle_r', 0, 0, 2.5 * e); break;
    case 'coqueta': e = env(u, 0.25, 0.7);
      R('pelvis', 0, 0, 5 * Math.sin(2 * Math.PI * u) * e); R('spine_02', 0, 0, -3 * Math.sin(2 * Math.PI * u) * e); R('head', 3 * e, 0, 7 * e * sd);
      R('clavicle_l', 0, 0, 3 * e * (sd > 0 ? 1 : 0)); R('clavicle_r', 0, 0, -3 * e * (sd < 0 ? 1 : 0)); root.x += 0.012 * Math.sin(2 * Math.PI * u) * e; break;
    case 'celosa': e = env(u, 0.1, 0.75);
      R('head', -4 * e, -12 * e * sd, -5 * e * sd); R('spine_03', 0, -4 * e * sd, 0); R('upperarm_l', -14 * e, -10 * e, 4 * e); R('upperarm_r', -14 * e, 10 * e, -4 * e);
      R('lowerarm_l', -55 * e, -38 * e, 0); R('lowerarm_r', -55 * e, 38 * e, 0); break;
    case 'triste': e = env(u, 0.3, 0.7);
      R('head', 13 * e, 0, 3 * e * sd); R('spine_03', 4 * e, 0, 0); R('clavicle_l', 0, 0, -3 * e); R('clavicle_r', 0, 0, 3 * e); break;
    case 'atencion': e = Math.sin(Math.PI * u);
      R('head', -5 * e, 0, 2 * e * sd); R('clavicle_l', 0, 0, 2.5 * e); R('clavicle_r', 0, 0, -2.5 * e); R('spine_03', -1.5 * e, 0, 0); break;
    case 'reaccion': e = Math.sin(Math.PI * u); R('head', -4 * e, 0, 0); R('clavicle_l', 0, 0, 2 * e); R('clavicle_r', 0, 0, -2 * e); break;
    case 'hombros': e = Math.sin(Math.PI * u) ** 2;
      R('clavicle_l', 0, 0, 9 * e); R('clavicle_r', 0, 0, -9 * e); R('head', 0, 0, 3 * e * sd); R('lowerarm_l', -20 * e, 0, 6 * e); R('lowerarm_r', -20 * e, 0, -6 * e); break;
    case 'estirarse': e = env(u, 0.35, 0.7);
      R('upperarm_l', 0, 0, 135 * e); R('upperarm_r', 0, 0, -135 * e); R('lowerarm_l', 0, 0, 25 * e); R('lowerarm_r', 0, 0, -25 * e);
      R('spine_02', -4 * e, 0, 0); R('spine_03', -3 * e, 0, 0); R('head', -6 * e, 0, 0); root.y += 0.01 * e; break;
    case 'mirar': { const a = ss(0.05, 0.3, u) * (1 - ss(0.45, 0.6, u)), b = ss(0.5, 0.7, u) * (1 - ss(0.85, 1, u));
      R('head', 0, 10 * sd * (a - b), 3 * sd * (a - b)); R('neck_01', 0, 4 * sd * (a - b), 0); break; }
    case 'caminar': { // dos pasitos hacia ti y de regreso, siempre de frente
      const fw = ss(0.05, 0.42, u) * (1 - ss(0.55, 0.95, u)); root.z += 0.22 * fw;
      const moving = env(u, 0.05, 0.95) * (Math.abs(ss(0.05, 0.42, u) - ss(0.06, 0.43, u)) > 0 || (u > 0.55 && u < 0.95) ? 1 : 0.25);
      const ph = tl * 2 * Math.PI * 0.9, sw = Math.sin(ph) * moving;
      R('thigh_l', -18 * sw, 0, 0); R('thigh_r', 18 * sw, 0, 0); R('calf_l', 22 * Math.max(0, -Math.cos(ph)) * moving, 0, 0); R('calf_r', 22 * Math.max(0, Math.cos(ph)) * moving, 0, 0);
      R('upperarm_l', 9 * sw, 0, 0); R('upperarm_r', -9 * sw, 0, 0); R('pelvis', 0, 4 * sw, 2 * sw); R('spine_03', 0, -4 * sw, 0);
      root.y -= 0.012 * Math.abs(Math.cos(ph)) * moving; break; }
    case 'tap_cabeza': e = ss(0, 0.08, u) * (1 - ss(0.25, 1, u));
      R('head', -3 * e, 9 * Math.sin(tl * 2 * Math.PI * 2.3) * (1 - u), -4 * e * sd); R('clavicle_l', 0, 0, 4 * e); R('clavicle_r', 0, 0, -4 * e); break;
    case 'tap_pelo': e = env(u, 0.15, 0.5); R('head', 0, 0, 4 * e * sd); break;
    case 'tap_cuerpo': e = env(u, 0.1, 0.6);
      R('head', 7 * e, -5 * e * sd, 6 * e * sd); R('clavicle_l', 0, 0, 5 * e); R('clavicle_r', 0, 0, -5 * e); R('spine_03', 2 * e, 0, 0);
      R('upperarm_l', -12 * e, -8 * e, 0); R('upperarm_r', -12 * e, 8 * e, 0); R('lowerarm_l', -30 * e, 0, 0); R('lowerarm_r', -30 * e, 0, 0); break;
  }
  return true;
}
function doLoop(t, dt) {
  if (!loop) return;
  loop.w += ((loop.on ? 1 : 0) - loop.w) * Math.min(1, dt * 1.6);
  if (!loop.on && loop.w < 0.01) { loop = null; return; }
  const w = easeIO(loop.w), tl = t - loop.t0;
  if (loop.id === 'baile') {
    const b = tl * 1.85, s1 = Math.sin(Math.PI * b), s2 = Math.sin(Math.PI * b / 2);
    R('pelvis', 0, 6 * s2 * w, 6 * s1 * w); R('spine_02', 0, -4 * s2 * w, -4 * s1 * w); R('spine_03', 0, 0, -2 * s1 * w);
    R('head', 4 * Math.sin(2 * Math.PI * b) * w, 0, 3 * s1 * w);
    R('upperarm_l', -20 * w, 0, (24 + 14 * s1) * w); R('upperarm_r', -20 * w, 0, -(24 - 14 * s1) * w);
    R('lowerarm_l', -60 * w, 0, 0); R('lowerarm_r', -60 * w, 0, 0); R('hand_l', 0, 0, 10 * s1 * w); R('hand_r', 0, 0, 10 * s1 * w);
    R('thigh_l', -6 * Math.max(0, s1) * w, 0, 0); R('thigh_r', -6 * Math.max(0, -s1) * w, 0, 0); R('calf_l', 10 * Math.max(0, s1) * w, 0, 0); R('calf_r', 10 * Math.max(0, -s1) * w, 0, 0);
    root.y -= 0.018 * Math.abs(s1) * w; root.x += 0.025 * s2 * w;
  } else if (loop.id === 'sentarse') {
    R('thigh_l', -82 * w, 0, -4 * w); R('thigh_r', -82 * w, 0, 4 * w); R('calf_l', 84 * w, 0, 0); R('calf_r', 84 * w, 0, 0); R('foot_l', -4 * w, 0, 0); R('foot_r', -4 * w, 0, 0);
    R('spine_01', 6 * w, 0, 0); R('upperarm_l', -28 * w, -6 * w, 2 * w); R('upperarm_r', -28 * w, 6 * w, -2 * w); R('lowerarm_l', -34 * w, 0, 0); R('lowerarm_r', -34 * w, 0, 0);
    root.y -= 0.43 * w; root.z += 0.05 * w;
    if (tl > 14 && loop.on) loop.on = false;
  }
}

// ---------------- base + idle (Idle_Stand_Front) ----------------
let breathPh = 0;
function basePose(t, dt) {
  const M = S.M, mo = S.motion, E = mo * M.sway;
  // brazos relajados a los lados, codos tantito doblados, manos sueltas
  R('upperarm_l', 2, 0, -37); R('upperarm_r', 2, 0, 37);
  R('lowerarm_l', -11, 0, 2); R('lowerarm_r', -11, 0, -2);
  R('hand_l', 0, 0, -4); R('hand_r', 0, 0, 4);
  for (const f of ['index', 'middle', 'ring', 'pinky']) for (const k of ['01', '02', '03']) { R(`${f}_${k}_l`, 0, 0, -9); R(`${f}_${k}_r`, 0, 0, 9); }
  // respiración lenta (pecho/costillas y hombros)
  breathPh += dt * 2 * Math.PI / (M.breath - 0.7 * S.excite);
  const br = 0.5 - 0.5 * Math.cos(breathPh), deep = 0.85 + 0.15 * Math.sin(breathPh * 0.21);
  const B = br * deep * (0.8 + 0.2 * mo);
  R('spine_02', -0.9 * B, 0, 0); R('spine_03', -1.4 * B, 0, 0); R('neck_01', 1.1 * B, 0, 0); R('head', 0.9 * B, 0, 0);
  R('clavicle_l', 0, 0, 1.6 * B); R('clavicle_r', 0, 0, -1.6 * B); R('upperarm_l', 0, 0, -1.2 * B); R('upperarm_r', 0, 0, 1.2 * B);
  root.y += 0.0025 * B;
  // vaivén muy sutil de peso (cadera) con el torso compensando
  const sw = Math.sin(t * 2 * Math.PI / 9.5) * 0.7 + Math.sin(t * 2 * Math.PI / 23 + 1.1) * 0.3;
  R('pelvis', 0, 0.8 * E * sw, 1.3 * E * sw); R('spine_01', 0, 0, -0.8 * E * sw); R('spine_03', 0, -0.5 * E * sw, -0.4 * E * sw); R('head', 0, 0, 0.6 * E * sw);
  R('thigh_l', 0, 0, -1.3 * E * sw); R('thigh_r', 0, 0, -1.3 * E * sw);
  root.x += 0.006 * E * sw;
  // micro-movimiento orgánico
  const n1 = noise1(t * 0.35, 1.3), n2 = noise1(t * 0.3, 4.1);
  R('spine_03', 0.35 * n1 * mo, 0.5 * n2 * mo, 0); R('hand_l', 0, 0, 1.5 * n2 * mo); R('hand_r', 0, 0, -1.5 * n1 * mo);
  // cabeza: miradas chiquitas que siempre regresan al frente
  const lk = updLook(t); R('head', lk[0] * 0.65, lk[1] * 0.6, lk[2] * 0.7); R('neck_01', lk[0] * 0.35, lk[1] * 0.4, lk[2] * 0.3);
  // hablando: cabeceo y ritmo
  if (S.talking) { const k = 1.3 + 0.8 * S.M.glow; R('head', k * noise1(t * 3.1, 2.2), 1.2 * noise1(t * 1.7, 7.7), 1.0 * noise1(t * 1.3, 3.3)); R('spine_03', 0.5 * noise1(t * 2.0, 9.1), 0, 0); }
  // aburrida: de vez en cuando un gesto suavecito
  if (!S.talking && !S.busy && gs.length === 0 && !loop && t - lastEvent > nextBored) { gesture(['mirar', 'estirarse', 'hombros', 'coqueta'][Math.floor(rnd() * 4)]); nextBored = 24 + rnd() * 22; }
}

// ---------------- resortes del pelo (cadena tipo VRM) ----------------
const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _wq = new THREE.Quaternion(), _pq = new THREE.Quaternion(), _m = new THREE.Matrix4();
const SPR = { pony: { stiff: 1.15, drag: 0.42, grav: 0.35, r: 0.035 }, braid: { stiff: 1.7, drag: 0.5, grav: 0.45, r: 0.024 }, frame: { stiff: 3.0, drag: 0.55, grav: 0.2, r: 0.015 } };
function initSprings() {
  for (const name of ['ponyL', 'ponyR', 'braidL', 'braidR', 'frameL', 'frameR']) {
    const joints = [];
    for (let i = 0; bones[`${name}_${i}`]; i++) {
      const b = bones[`${name}_${i}`]; const child = bones[`${name}_${i + 1}`];
      const axisL = child ? child.position.clone() : (joints.length ? joints[joints.length - 1].axisL.clone() : new THREE.Vector3(0, 0.1, 0));
      const len = axisL.length(); axisL.normalize();
      const tail = b.localToWorld(axisL.clone().multiplyScalar(len));
      joints.push({ b, axisL, len, cur: tail.clone(), prev: tail.clone() });
    }
    chains.push({ name, kind: name.replace(/[LR]$/, ''), side: name.endsWith('L') ? 1 : -1, joints });
  }
  // colisionadores (esferas) en coords del mundo en reposo -> locales del hueso
  const C = [['head', [0, 1.59, 0.035], 0.112], ['neck_01', [0, 1.46, 0.0], 0.06], ['spine_03', [0, 1.27, 0.0], 0.125], ['spine_03', [0.08, 1.21, 0.09], 0.055], ['spine_03', [-0.08, 1.21, 0.09], 0.055],
    ['spine_01', [0, 1.06, 0.0], 0.11], ['pelvis', [0, 0.93, 0.0], 0.15], ['pelvis', [0.07, 0.84, -0.05], 0.1], ['pelvis', [-0.07, 0.84, -0.05], 0.1]];
  for (const [bn, p, r] of C) { const b = bones[bn]; if (!b) continue; colliders.push({ b, local: b.worldToLocal(new THREE.Vector3(...p)), r, w: new THREE.Vector3() }); }
}
let wind = 0;
function kickHair(side, k) { for (const c of chains) if (c.side === side || c.kind === 'pony') for (let i = 0; i < c.joints.length; i++) { const j = c.joints[i]; j.prev.x -= side * 0.02 * k * (i + 1) / c.joints.length; j.prev.z += 0.01 * k; } }
function updSprings(dt, t) {
  for (const c of colliders) c.w.copy(c.local).applyMatrix4(c.b.matrixWorld);
  dt = Math.min(dt, 1 / 30);
  const wx = (Math.sin(t * 0.7) * 0.6 + Math.sin(t * 1.9 + 1.3) * 0.4) * 0.0035 * S.M.wind * (0.6 + 0.4 * S.motion);
  const wz = Math.sin(t * 0.53 + 0.4) * 0.0025 * S.M.wind;
  for (const ch of chains) {
    const P = SPR[ch.kind];
    for (const j of ch.joints) {
      const b = j.b; b.parent.updateMatrixWorld(true); b.parent.getWorldQuaternion(_pq);
      const restQ = rest.get(b).q;
      const head = _v.setFromMatrixPosition(b.parent.matrixWorld.clone().multiply(_m.compose(b.position, restQ, b.scale)));
      const dirRest = j.axisL.clone().applyQuaternion(restQ).applyQuaternion(_pq);
      const inertia = _v2.copy(j.cur).sub(j.prev).multiplyScalar(1 - P.drag);
      const next = j.cur.clone().add(inertia).addScaledVector(dirRest, P.stiff * dt * j.len * 8).add(new THREE.Vector3(wx * ch.side * 0.5 + wx * 0.5, -P.grav * dt * 0.05, wz).multiplyScalar(dt * 30));
      next.sub(head).normalize().multiplyScalar(j.len).add(head);
      for (const c of colliders) { const d = next.distanceTo(c.w), m = c.r + P.r; if (d < m) { next.sub(c.w).normalize().multiplyScalar(m).add(c.w); next.sub(head).normalize().multiplyScalar(j.len).add(head); } }
      j.prev.copy(j.cur); j.cur.copy(next);
      // rotar el hueso hacia la nueva punta
      const to = next.clone().sub(head).normalize().applyQuaternion(_wq.copy(_pq).multiply(restQ).invert());
      b.quaternion.copy(restQ).multiply(new THREE.Quaternion().setFromUnitVectors(j.axisL, to));
      b.updateMatrixWorld(true);
    }
  }
}

// ---------------- ojos de la máscara ----------------
let blinkAt = -1, nextBlink = 3, flashK = 0, spin = 0;
function flash(k) { flashK = Math.max(flashK, k); }
function updEyes(t, dt) {
  S.eyeCol.lerp(S.eyeTarget, Math.min(1, dt * 2.0));
  if (blinkAt < 0 && t > nextBlink) { blinkAt = t; nextBlink = t + 2.8 + rnd() * 4.5; }
  let dim = 0; if (blinkAt >= 0) { const e = t - blinkAt; if (e < 0.09) dim = e / 0.09; else if (e < 0.16) dim = 1; else if (e < 0.34) dim = 1 - (e - 0.16) / 0.18; else blinkAt = -1; dim = dim * dim * (3 - 2 * dim); }
  flashK = Math.max(0, flashK - dt * 1.4);
  const pulse = 0.5 + 0.5 * Math.sin(t * 2 * Math.PI / (2.6 - S.excite));
  const talk = S.talking ? 0.35 * Math.max(0, noise1(t * 9.0, 1.1)) : 0;
  const k = S.M.glow * (0.55 + 0.25 * pulse + 0.3 * S.excite + talk + flashK) * (1 - 0.92 * dim);
  for (const n in eyes) { const m = eyes[n].material; m.color.copy(S.eyeCol).multiplyScalar(k * (/Core/.test(n) ? 1.25 : 1.0)); }
  spin += dt * S.M.spin * (1 + S.excite) * (0.6 + 0.4 * S.motion);
  if (eyes.EyeSpiralCore) eyes.EyeSpiralCore.material.map.rotation = -spin;
  if (eyes.EyeStarCore) eyes.EyeStarCore.material.map.rotation = 0.15 * Math.sin(spin * 0.8);
  if (bones.head) { eyeLight.position.setFromMatrixPosition(bones.head.matrixWorld).add(_v.set(0, 0.06, 0.16)); eyeLight.color.copy(S.eyeCol); eyeLight.intensity = 0.06 * k; }
}

// ---------------- bucle ----------------
let last0 = performance.now(), last = performance.now(), fpsN = 0, fpsT = 0, bbT = 0;
function step(dt) {
  if (!ready) return;
  S.t += dt; const t = S.t;
  S.excite += (((S.busy || S.talking) ? 1 : 0) - S.excite) * Math.min(1, dt * 2.5);
  pose.clear(); root.set(0, 0, 0);
  if (S.animate) {
    basePose(t, dt);
    for (let i = gs.length - 1; i >= 0; i--) if (!doGesture(gs[i], t)) gs.splice(i, 1);
    doLoop(t, dt);
    if (window.__extra) for (const k in window.__extra) R(k, ...window.__extra[k]);
  } else { R('upperarm_l', 2, 0, -37); R('upperarm_r', 2, 0, 37); R('lowerarm_l', -11, 0, 2); R('lowerarm_r', -11, 0, -2); }
  applyPose(); model.updateMatrixWorld(true);
  if (S.animate) updSprings(dt, t);
  updEyes(t, dt);
  // la cámara sigue tantito al sentarse
  const lift = loop && loop.id === 'sentarse' ? -0.3 * easeIO(loop.w) : 0; camLiftNow += (lift - camLiftNow) * Math.min(1, dt * 2); placeCamera();
  renderer.render(scene, camera);
}
function frame(now) {
  const dt = Math.min(0.06, (now - last) / 1000); last = now;
  const wall = Math.min(1, (now - last0) / 1000); last0 = now;
  if (S.running) { step(dt); fpsN++; fpsT += wall; bbT += dt;
    if (fpsT > 5) { const f = fpsN / fpsT; log('fps ' + f.toFixed(1) + ' PR ' + PR);
      const floor = f < 14 ? 0.75 : 1;   // cel lento: baja resolución interna hasta 0.75 pa que siga fluida
      if (f < 24 && PR > floor) { PR = Math.max(floor, PR - 0.25); renderer.setPixelRatio(PR); resize(); log('baja calidad PR ' + PR); } fpsN = 0; fpsT = 0; }
    if (bbT > 0.5 && Native && Native.bbox) { bbT = 0; try { Native.bbox(window.kira.bbox().map((v) => v.toFixed(3)).join(',')); } catch (e) {} } }
  if (!window.__capture) requestAnimationFrame(frame);
}

// ---------------- toques ----------------
const ray = new THREE.Raycaster();
function tap(nx, ny) {
  if (!ready) return 'none';
  ray.setFromCamera(new THREE.Vector2(nx * 2 - 1, -(ny * 2 - 1)), camera);
  const hits = ray.intersectObjects(meshes.filter((m) => !/^Eye/.test(m.name)), false);
  if (!hits.length) return 'none';
  const h = hits[0], side = h.point.x >= 0 ? 1 : -1;
  const id = /Hair_(hair|braid)/.test(h.object.name) ? 'tap_pelo' : (h.point.y > 1.45 ? 'tap_cabeza' : 'tap_cuerpo');
  gesture(id, side); return id;
}
canvas.addEventListener('pointerup', (e) => { if (!Native) tap(e.clientX / W, e.clientY / H); });

// ---------------- API pública (Android la llama con evaluateJavascript) ----------------
window.kira = {
  setMood(id) { S.mood = MOODS[id] ? id : 'auto'; S.M = MOODS[S.mood]; S.eyeTarget.set(S.M.eye); },
  setMotion(l) { S.motion = l <= 0 ? 0.6 : l >= 2 ? 1.4 : 1.0; },
  setAnimate(a) { S.animate = !!a; },
  setTalk(on) { S.talking = !!on; },
  setBusy(on) { S.busy = !!on; },
  setRunning(on) { S.running = !!on; last = last0 = performance.now(); fpsN = 0; fpsT = 0; },
  setFrameY(y) { frameY = y; placeCamera(); },
  setQuality(q) { PR = Math.min(window.devicePixelRatio || 1, q); renderer.setPixelRatio(PR); resize(); },
  gesture, tap, step, flash,
  bbox() { // caja aproximada del personaje en pantalla (0..1)
    if (!ready) return [0.3, 0.1, 0.7, 0.9];
    const pts = ['head', 'hand_l', 'hand_r', 'pelvis', 'ponyL_2', 'ponyR_2'].map((n) => bones[n] && _v.setFromMatrixPosition(bones[n].matrixWorld).project(camera).clone()).filter(Boolean);
    const xs = pts.map((p) => (p.x + 1) / 2), ys = pts.map((p) => (1 - p.y) / 2);
    return [Math.min(...xs) - 0.06, Math.min(...ys) - 0.08, Math.max(...xs) + 0.06, Math.max(...ys) + 0.15];
  },
  seed(s) { let x = s >>> 0; rnd = () => ((x = (x * 1664525 + 1013904223) >>> 0) / 4294967296); },
  isReady: () => ready,
  pos(n) { const v = new THREE.Vector3(); bones[n].getWorldPosition(v); return [v.x, v.y, v.z].map((x) => +x.toFixed(3)); },
};
resize();
loadModel(window.__glb || 'kira.glb');
requestAnimationFrame(frame);
