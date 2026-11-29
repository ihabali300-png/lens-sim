/* "Your lens from the inside": the lens design (bottom) with its coating layers on top, in 3D.
   Take a layer away and the preview shows the problem that layer protects you from. */
import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';

/* lens designs (illustrative models): basic → most advanced */
const DESIGNS = [
  { f: 'G1_Hard_Classic', C: 55 }, { f: 'G2_Soft_Multi', C: 64 }, { f: 'G3_Freeform_Back', C: 69 },
  { f: 'G4_Digital_Individual', C: 75 }, { f: 'G5_Binocular_Personal', C: 79 },
];
/* single vision designs: spherical, aspheric, double aspheric, freeform —
   wider clear centre and softer edges as the design improves (illustrative) */
const SV_DES = [
  { rc: 0.54, amax: 1.8, soft: 0.10 }, { rc: 0.60, amax: 1.5, soft: 0.35 },
  { rc: 0.63, amax: 1.25, soft: 0.6 }, { rc: 0.65, amax: 1.0, soft: 0.85 },
];
const svCache = {};
function svColour(a) {
  const ss = (e0, e1, v) => { const t = Math.min(1, Math.max(0, (v - e0) / (e1 - e0))); return t * t * (3 - 2 * t); };
  const t1 = ss(0.35, 0.65, a), t2 = ss(0.85, 1.35, a);
  const clear = [0.55, 0.8, 1, 0.18], yel = [1, 0.85, 0.1, 0.75], red = [0.95, 0.1, 0.1, 0.9];
  return clear.map((c, k) => (c * (1 - t1) + yel[k] * t1) * (1 - t2) + red[k] * t2);
}
function svModel(di) {
  if (svCache[di]) return svCache[di];
  const D = SV_DES[di], N = 90, M = 60, pos = [], col = [], idxs = [], id = [];
  let n = 0, clr = 0;
  for (let j = 0; j <= M; j++) for (let i = 0; i <= N; i++) {
    const x = (i / N - 0.5) * W, y = (j / M - 0.5) * H, ok = inside(x, y);
    id.push(ok ? pos.length / 3 : -1);
    if (!ok) continue;
    /* blur grows with distance from the optical centre, outside the clear radius */
    const r = Math.hypot(x / (W / 2), y / (H / 2) * 0.8), d = Math.max(0, r - D.rc), ramp = 0.15 + 0.3 * D.soft;
    let a = D.amax * Math.min(1, Math.pow(d / ramp, 1.3));
    const mark = (Math.abs(y) < 0.00045 && Math.abs(x) < 0.003) || (Math.abs(x) < 0.00045 && Math.abs(y) < 0.003);
    const c = mark ? [0.05, 0.05, 0.08, 1] : svColour(a);
    pos.push(x, y, sag(x, y)); col.push(...c); n++; if (a < 0.5) clr++;
  }
  for (let j = 0; j < M; j++) for (let i = 0; i < N; i++) {
    const a = id[j * (N + 1) + i], b = id[j * (N + 1) + i + 1], c = id[(j + 1) * (N + 1) + i + 1], d = id[(j + 1) * (N + 1) + i];
    if (a < 0 || b < 0 || c < 0 || d < 0) continue;
    idxs.push(a, b, c, a, c, d);
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
  g.setAttribute('color', new THREE.Float32BufferAttribute(col, 4));
  g.setIndex(idxs); g.computeVertexNormals();
  const m = new THREE.Mesh(g, new THREE.MeshStandardMaterial({ vertexColors: true, transparent: true, depthWrite: false,
    side: THREE.DoubleSide, roughness: 0.45, metalness: 0 }));
  m.renderOrder = 1;
  const rim = new THREE.Line(rimGeo(), new THREE.LineBasicMaterial({ color: 0xc9d3f2 }));
  const grp = new THREE.Group(); grp.add(m, rim); grp.userData.front = 0.0008; grp.userData.C = Math.round(clr / n * 100);
  return (svCache[di] = grp);
}

/* coating layers, from the lens surface outward */
export const LAYERS = [
  { k: 'hard',  ic: '💎', ar: 'ضد الخدش',          p: 0, col: 0xd6def7, off: 'من غيرها: خدوش بتبان مع الاستعمال وبتشوّش الرؤية' },
  { k: 'blue',  ic: '🔵', ar: 'فلتر الضوء الأزرق',  p: 1, col: 0x5c9dff, off: 'من غيره: ضوء الشاشات الأزرق بيوصل لعينك ويتعبها' },
  { k: 'uv',    ic: '☀️', ar: 'حماية UV',          p: 2, col: 0xb48cff, off: 'من غيرها: أشعة الشمس فوق البنفسجية بتعدّي لعينك' },
  { k: 'ar',    ic: '✨', ar: 'مضاد الانعكاس',      p: -1, col: 0x63f0a8, off: 'من غيره: لمعة وانعكاسات بتتعب العين، خصوصاً بالليل وقدام الشاشة' },
  { k: 'fog',   ic: '🌫️', ar: 'ضد الضباب',         p: 3, col: 0xeaf4ff, off: 'من غيرها: العدسة بتغبّش لما تخرج من التكييف للحر' },
  { k: 'dust',  ic: '🌪️', ar: 'ضد التراب',         p: 4, col: 0xffd59a, off: 'من غيرها: التراب بيلزق في العدسة' },
  { k: 'clean', ic: '💧', ar: 'ضد البصمات والمية',  p: 5, col: 0x7fe3ff, off: 'من غيرها: بصمات وبقع مية بتفضل على العدسة' },
];
const DESIGN_OFF = 'من غير التصميم ده: عدسة بتصميم عادي، والجناب أضيق ومشوّشة أكتر';
const DESIGN_OFF_SV = 'من غير التصميم ده: عدسة سفريك عادية، الوضوح في النص بس والأطراف مشوّشة';

const $ = id => document.getElementById(id);
const W = 0.054, H = 0.036, R = 0.13;                 // lens size and front curve (metres, as the models)
const inside = (x, y) => Math.pow(Math.abs(x) / (W / 2), 4) + Math.pow(Math.abs(y) / (H / 2), 3.2) <= 1;
const sag = (x, y) => -(x * x + y * y) / (2 * R);

let baseD = 0.1, userMoved = false, API, renderer, scene, camera, controls, lensHolder, layerGroup, running = false, fitted = false;
let lensFront = 0.003, explode = 0, explodeTo = 0, idx = 0, st = null, meshes = [], prevT = 0;
const cache = {}, loader = new GLTFLoader();

/* ---------- lens data ---------- */
function designOf(T) {
  if (API.sv()) return Math.min(3, T.d || 0);
  const k = API.lenses.filter(x => x.b === T.b).indexOf(T);
  return Math.min(4, [0, 1, 2][T.b] + Math.max(0, k));
}
function levelOf(T, L) {
  if (L.p >= 0) return T.p ? T.p[L.p] : 3;
  return T.lv === 'متقدمة جداً' ? 5 : T.lv === 'متقدمة' ? 4 : 3;   // anti-reflection: every lens has it
}

/* ---------- 3D setup ---------- */
function setup() {
  const wrap = $('g3dView');
  renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  wrap.prepend(renderer.domElement);
  scene = new THREE.Scene();
  camera = new THREE.PerspectiveCamera(32, 1, 0.001, 10);
  scene.add(new THREE.HemisphereLight(0xffffff, 0x334466, 1.7));
  const key = new THREE.DirectionalLight(0xffffff, 1.3); key.position.set(0.4, 0.6, 1); scene.add(key);
  lensHolder = new THREE.Group(); scene.add(lensHolder);
  layerGroup = new THREE.Group(); scene.add(layerGroup);
  controls = new OrbitControls(camera, renderer.domElement);
  controls.enableDamping = true; controls.dampingFactor = 0.08; controls.enablePan = false;
  controls.touches = { ONE: THREE.TOUCH.ROTATE, TWO: THREE.TOUCH.DOLLY_ROTATE };
  controls.addEventListener('start', () => { userMoved = true; });
  new ResizeObserver(resize).observe(wrap);
  resize();
}
function resize() {
  const wrap = $('g3dView'), w = wrap.clientWidth, h = wrap.clientHeight;
  if (!w || !h) return;
  renderer.setSize(w, h, false); camera.aspect = w / h; camera.updateProjectionMatrix();
  if (!fitted) { resetView(); fitted = true; }
}
export function resetView() {
  userMoved = false;
  const t = Math.tan(THREE.MathUtils.degToRad(camera.fov / 2));
  const d = baseD = Math.max(0.05 / 2 / t, 0.075 / 2 / (t * camera.aspect)) * 1.05;
  const dir = new THREE.Vector3(0.62 + explode * 0.75, 0.38 - explode * 0.1, 1 - explode * 0.45).normalize();
  controls.target.set(0, 0, 0.012 + explode * 0.022); camera.position.copy(dir.multiplyScalar(d * (1 + explode * 0.3))).add(controls.target);
  controls.minDistance = d * 0.35; controls.maxDistance = d * 2.2; controls.update();
}

/* curved thin sheet following the lens front surface */
function sheetGeo() {
  const N = 72, M = 48, pos = [], idxs = [], id = [];
  for (let j = 0; j <= M; j++) for (let i = 0; i <= N; i++) {
    const x = (i / N - 0.5) * W, y = (j / M - 0.5) * H;
    id.push(inside(x, y) ? pos.length / 3 : -1);
    if (inside(x, y)) pos.push(x, y, sag(x, y));
  }
  for (let j = 0; j < M; j++) for (let i = 0; i < N; i++) {
    const a = id[j * (N + 1) + i], b = id[j * (N + 1) + i + 1], c = id[(j + 1) * (N + 1) + i + 1], d = id[(j + 1) * (N + 1) + i];
    if (a < 0 || b < 0 || c < 0 || d < 0) continue;
    idxs.push(a, b, c, a, c, d);
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3)); g.setIndex(idxs); g.computeVertexNormals();
  return g;
}
function rimGeo() {
  const pts = [];
  for (let k = 0; k <= 160; k++) {
    const a = k / 160 * Math.PI * 2, c = Math.cos(a), s = Math.sin(a);
    const x = Math.sign(c) * Math.pow(Math.abs(c), 2 / 4) * W / 2, y = Math.sign(s) * Math.pow(Math.abs(s), 2 / 3.2) * H / 2;
    pts.push(new THREE.Vector3(x, y, sag(x, y)));
  }
  return new THREE.BufferGeometry().setFromPoints(pts);
}
let SHEET, RIM;
function buildLayers() {
  layerGroup.clear(); meshes = [];
  SHEET = SHEET || sheetGeo(); RIM = RIM || rimGeo();
  LAYERS.forEach((L, i) => {
    const g = new THREE.Group();
    const m = new THREE.Mesh(SHEET, new THREE.MeshStandardMaterial({
      color: L.col, emissive: L.col, emissiveIntensity: 0.25, transparent: true, opacity: 0.32,
      depthWrite: false, side: THREE.DoubleSide, roughness: 0.25, metalness: 0.1 }));
    const rim = new THREE.Line(RIM, new THREE.LineBasicMaterial({ color: L.col, transparent: true, opacity: 0.95 }));
    const ghost = new THREE.LineLoop(RIM, new THREE.LineDashedMaterial({ color: 0x8d98bf, dashSize: 0.002, gapSize: 0.0015, transparent: true, opacity: 0.7 }));
    ghost.computeLineDistances();
    g.add(m, rim, ghost); g.userData = { m, rim, ghost, i, z: 0, a: 1 };
    m.renderOrder = 2 + i;
    layerGroup.add(g); meshes.push(g);
  });
}

/* ---------- lens model ---------- */
function isWhite(a) {
  const n = Math.min(a.count, 400);
  for (let i = 0; i < n; i++) if (a.getX(i) < 0.99 || a.getY(i) < 0.99 || a.getZ(i) < 0.99) return false;
  return true;
}
function prepare(gltf) {
  const root = gltf.scene;
  root.traverse(o => {
    if (!o.isMesh) return;
    const g = o.geometry, c1 = g.getAttribute('color_1'), c0 = g.getAttribute('color');
    if (c1 && (!c0 || isWhite(c0))) g.setAttribute('color', c1);
    o.material = new THREE.MeshStandardMaterial({ vertexColors: true, transparent: true, depthWrite: false,
      side: THREE.DoubleSide, roughness: 0.45, metalness: 0 });
    o.renderOrder = 1;
  });
  const box = new THREE.Box3().setFromObject(root), c = box.getCenter(new THREE.Vector3());
  root.position.set(-c.x, -c.y, 0);
  const g = new THREE.Group(); g.add(root); g.userData.front = box.max.z;
  return g;
}
function loadDesign(di, done) {
  const D = DESIGNS[di];
  if (cache[D.f]) { done(cache[D.f]); return; }
  $('g3dLoad').hidden = false; $('g3dPct').textContent = '0%';
  loader.load('models/' + D.f + '.glb', gltf => { cache[D.f] = prepare(gltf); $('g3dLoad').hidden = true; done(cache[D.f]); },
    e => { if (e.total) $('g3dPct').textContent = Math.round(e.loaded / e.total * 100) + '%'; },
    () => { $('g3dLoad').hidden = true; $('g3dErr').hidden = false; });
}

/* ---------- state / UI ---------- */
function T() { return API.lenses[idx]; }
function shownDesign() { return st.design ? designOf(T()) : 0; }
function clearPct(di) { return API.sv() ? svModel(di).userData.C : DESIGNS[di].C; }
function refreshLens() {
  $('g3dErr').hidden = true;
  const di = shownDesign();
  if (API.sv()) { $('g3dLoad').hidden = true; lensHolder.clear(); const g = svModel(di); lensHolder.add(g); lensFront = g.userData.front; return; }
  loadDesign(di, g => { if (shownDesign() !== di) return; lensHolder.clear(); lensHolder.add(g); lensFront = g.userData.front || 0.003; });
}
function chips() {
  const t = T(), html = ['<button data-k="design" class="' + (st.design ? 'on' : '') + '"><b>🎯 التصميم</b><small>' + API.desName(t) + '</small></button>'];
  LAYERS.forEach(L => {
    const lv = levelOf(t, L), has = lv >= 2;
    html.push('<button data-k="' + L.k + '" class="' + (!has ? 'no' : st[L.k] ? 'on' : '') + '"' + (has ? '' : ' disabled') + '><b>' + L.ic + ' ' + L.ar + '</b><small>' +
      (has ? '★'.repeat(lv) : 'مش موجودة') + '</small></button>');
  });
  $('l3Chips').innerHTML = html.join('');
  $('l3Chips').querySelectorAll('button').forEach(b => b.onclick = () => toggle(b.dataset.k));
}
function stats() {
  const t = T(), n = LAYERS.filter(L => levelOf(t, L) >= 2).length;
  $('g3dC').textContent = clearPct(shownDesign()) + '%';
  $('g3dL').textContent = n + ' من ' + LAYERS.length;
  $('g3dA').textContent = (t.w || '').indexOf('سنتين') >= 0 ? 'سنتين' : 'سنة';
  $('l3Name').innerHTML = API.nameHTML(t);
  $('l3Flag').textContent = ['🇰🇷', '🇯🇵', '🇩🇪'][t.b];
}
function caption(k) {
  if (!k) { $('l3Cap').textContent = 'دوس على أي طبقة أو على التصميم عشان تشيله، وشوف هيحصل إيه في رؤيتك 👇'; return; }
  if (k === 'design') { $('l3Cap').textContent = st.design ? '✓ التصميم رجع: مجال أوسع وجناب أوضح' : (API.sv() ? DESIGN_OFF_SV : DESIGN_OFF); return; }
  const L = LAYERS.find(x => x.k === k);
  $('l3Cap').textContent = st[k] ? '✓ ' + L.ar + ' رجعت تحميك' : L.off;
}
function toggle(k) { st[k] = !st[k]; chips(); caption(k); if (k === 'design') { refreshLens(); stats(); } }
function setLens(i) {
  idx = (i + API.lenses.length) % API.lenses.length;
  st = { design: true }; LAYERS.forEach(L => st[L.k] = true);
  chips(); stats(); caption(); refreshLens();
}
export function step(d) { setLens(idx + d); }
export function toggleExplode() { explodeTo = explodeTo ? 0 : 1; $('l3Exp').textContent = explodeTo ? '🧩 ركّب الطبقات' : '🧩 فكّ الطبقات'; }

/* ---------- animation ---------- */
const P = new THREE.Vector3();
function frame(now) {
  if (!running) return;
  requestAnimationFrame(frame);
  const pe = explode; explode += (explodeTo - explode) * 0.12;
  if (Math.abs(explode - pe) > 1e-4 && !userMoved) {
    const d = baseD * (1 + explode * 0.3), dir = new THREE.Vector3(0.62 + explode * 0.75, 0.38 - explode * 0.1, 1 - explode * 0.45).normalize();
    controls.target.set(0, 0, 0.012 + explode * 0.022);
    camera.position.copy(dir.multiplyScalar(d)).add(controls.target);
  }
  const t = T(), lab = $('l3Labels'), r = renderer.domElement.getBoundingClientRect(), wr = $('g3dView').getBoundingClientRect();
  let html = '';
  meshes.forEach((g, i) => {
    const L = LAYERS[i], lv = levelOf(t, L), has = lv >= 2, on = has && st[L.k];
    const zt = lensFront + 0.0005 + i * (0.0004 + explode * 0.0072) + explode * 0.006 + (has && !on ? 0.035 : 0);
    const at = has ? (on ? 1 : 0) : 0;
    g.userData.z += (zt - g.userData.z) * 0.14; g.userData.a += (at - g.userData.a) * 0.14;
    g.position.z = g.userData.z;
    const a = g.userData.a;
    g.userData.m.material.opacity = (0.035 + explode * (0.12 + 0.14 * lv / 5)) * a;
    g.userData.m.material.emissiveIntensity = 0.1 + explode * 0.3;
    g.userData.m.visible = a > 0.02; g.userData.rim.visible = a > 0.02;
    g.userData.rim.material.opacity = a;
    g.userData.ghost.visible = !has && explode > 0.3;
    if (explode > 0.3 && (a > 0.5 || !has)) {
      const up = i % 2 === 0, yy = up ? H / 2 : -H / 2;
      P.set(0, yy, sag(0, yy) + g.userData.z).project(camera);
      const x = (P.x + 1) / 2 * r.width + (r.left - wr.left), y = (1 - P.y) / 2 * r.height + (r.top - wr.top);
      html += '<span class="' + (has ? '' : 'no') + '" style="left:' + x + 'px;top:' + (y + (up ? -1 : 1) * (14 + (i % 4 >= 2 ? 22 : 0))) + 'px;opacity:' + Math.min(1, (explode - 0.3) * 2) + '">' + L.ic + ' ' + L.ar + '</span>';
    }
  });
  lab.innerHTML = html;
  controls.update();
  renderer.render(scene, camera);
  if (now - prevT > 66) { prevT = now; preview(); }
}

/* ---------- "what you see" preview with the effects of missing layers ---------- */
const PC = document.createElement('canvas'), TMP = document.createElement('canvas');
let specks = null;
function rnd(seed) { let s = seed; return () => (s = (s * 16807) % 2147483647) / 2147483647; }
function preview() {
  const cv = $('l3Prev'), w = cv.clientWidth, h = cv.clientHeight;
  if (!w || !h) return;
  const dpr = Math.min(2, window.devicePixelRatio || 1);
  if (cv.width !== Math.round(w * dpr)) { cv.width = Math.round(w * dpr); cv.height = Math.round(h * dpr); }
  const x = cv.getContext('2d'), W2 = cv.width, H2 = cv.height, src = API.src();
  if (!src) return;
  const sw = src.videoWidth || src.width, sh = src.videoHeight || src.height;
  if (!sw || !sh) return;
  const s = Math.max(W2 / sw, H2 / sh), dw = sw * s, dh = sh * s;
  x.globalAlpha = 1; x.globalCompositeOperation = 'source-over'; x.filter = 'none';
  x.drawImage(src, (W2 - dw) / 2, (H2 - dh) / 2, dw, dh);
  const t = T(), I = k => { const L = LAYERS.find(l => l.k === k), lv = levelOf(t, L); return lv < 2 || !st[k] ? 1 : (5 - lv) * 0.08; };
  /* lens design: blurred sides, wider clear zone for better designs */
  const C = clearPct(shownDesign()) / 100, cw = W2 * Math.min(0.95, API.sv() ? 0.35 + 0.9 * (C - 0.4) : 0.18 + 0.55 * (C - 0.5) / 0.3);
  TMP.width = W2 >> 2; TMP.height = H2 >> 2;
  const tx = TMP.getContext('2d'); tx.filter = 'blur(2px)'; tx.drawImage(cv, 0, 0, TMP.width, TMP.height); tx.filter = 'none';
  ['L', 'R'].forEach(side => {
    const g = x.createLinearGradient(side === 'L' ? W2 / 2 - cw / 2 : W2 / 2 + cw / 2, 0, side === 'L' ? W2 / 2 - cw / 2 - W2 * 0.12 : W2 / 2 + cw / 2 + W2 * 0.12, 0);
    x.save(); x.beginPath(); side === 'L' ? x.rect(0, 0, W2 / 2 - cw / 2, H2) : x.rect(W2 / 2 + cw / 2, 0, W2, H2); x.clip();
    x.globalAlpha = 1; x.drawImage(TMP, 0, 0, W2, H2); x.restore();
    void g;
  });
  /* anti-reflection missing: glare spots, washed-out contrast, ghost image */
  const ar = I('ar');
  if (ar > 0.05) {
    x.globalAlpha = 0.3 * ar; x.globalCompositeOperation = 'lighter'; x.drawImage(cv, W2 * 0.035, H2 * 0.05); x.globalCompositeOperation = 'source-over';
    x.globalAlpha = 0.24 * ar; x.fillStyle = '#fff'; x.fillRect(0, 0, W2, H2);
    [[0.72, 0.22, 0.16], [0.3, 0.68, 0.1], [0.55, 0.4, 0.06]].forEach(([u, v, r0]) => {
      const g = x.createRadialGradient(u * W2, v * H2, 0, u * W2, v * H2, r0 * W2);
      g.addColorStop(0, 'rgba(255,255,255,' + 0.85 * ar + ')'); g.addColorStop(1, 'rgba(255,255,255,0)');
      x.globalAlpha = 1; x.fillStyle = g; x.fillRect(0, 0, W2, H2);
    });
  }
  /* blue light missing: harsh blue glare */
  const bl = I('blue');
  if (bl > 0.05) { x.globalAlpha = 0.28 * bl; x.globalCompositeOperation = 'screen'; x.fillStyle = '#3d7dff'; x.fillRect(0, 0, W2, H2); x.globalCompositeOperation = 'source-over';
    x.globalAlpha = 0.5 * bl; x.strokeStyle = '#8fb8ff'; x.lineWidth = 2 * dpr;
    for (let k = 0; k < 5; k++) { x.beginPath(); x.moveTo(W2 * (0.1 + k * 0.2), 0); x.lineTo(W2 * (0.35 + k * 0.12), H2); x.stroke(); } }
  /* UV missing: violet rays from the corner */
  const uv = I('uv');
  if (uv > 0.05) { x.globalAlpha = 0.55 * uv; x.strokeStyle = '#b06cff'; x.lineWidth = 3 * dpr;
    for (let k = 0; k < 6; k++) { x.beginPath(); x.moveTo(W2 * 0.95, -5); x.lineTo(W2 * (0.15 + k * 0.13), H2 * 1.05); x.stroke(); }
    x.globalAlpha = 0.12 * uv; x.fillStyle = '#9b5cff'; x.fillRect(0, 0, W2, H2); }
  /* fog missing: milky haze */
  const fg = I('fog');
  if (fg > 0.05) { x.globalAlpha = 0.75 * fg; x.drawImage(TMP, 0, 0, W2, H2);
    const g = x.createRadialGradient(W2 / 2, H2 / 2, H2 * 0.1, W2 / 2, H2 / 2, W2 * 0.7);
    g.addColorStop(0, 'rgba(235,242,250,' + 0.35 * fg + ')'); g.addColorStop(1, 'rgba(235,242,250,' + 0.8 * fg + ')');
    x.globalAlpha = 1; x.fillStyle = g; x.fillRect(0, 0, W2, H2); }
  /* scratches, dust, smudges and drops */
  specks = specks || (() => { const r = rnd(7), o = { sc: [], du: [], sm: [] };
    for (let k = 0; k < 14; k++) o.sc.push([r(), r(), (r() - 0.5) * 0.5, (r() - 0.5) * 0.25]);
    for (let k = 0; k < 90; k++) o.du.push([r(), r(), r()]);
    for (let k = 0; k < 9; k++) o.sm.push([r(), r(), 0.05 + r() * 0.08, r()]); return o; })();
  const sc = I('hard');
  if (sc > 0.05) { x.globalAlpha = 0.6 * sc; x.strokeStyle = '#fff'; x.lineWidth = 1 * dpr;
    specks.sc.forEach(([u, v, a, b]) => { x.beginPath(); x.moveTo(u * W2, v * H2); x.quadraticCurveTo((u + a / 2) * W2, (v + b / 2 + 0.03) * H2, (u + a) * W2, (v + b) * H2); x.stroke(); }); }
  const du = I('dust');
  if (du > 0.05) { x.fillStyle = '#5b5145'; specks.du.forEach(([u, v, r0]) => { x.globalAlpha = 0.55 * du; x.beginPath(); x.arc(u * W2, v * H2, (0.6 + r0 * 1.6) * dpr, 0, 7); x.fill(); }); }
  const cl = I('clean');
  if (cl > 0.05) specks.sm.forEach(([u, v, r0, q]) => {
    const R0 = r0 * W2, cx = u * W2, cy = v * H2;
    x.save(); x.beginPath(); x.arc(cx, cy, R0, 0, 7); x.clip();
    x.globalAlpha = 0.85 * cl; x.drawImage(TMP, 0, 0, W2, H2);
    x.globalAlpha = 0.25 * cl; x.fillStyle = q > 0.5 ? '#e9eef7' : '#cfe8ff'; x.fillRect(cx - R0, cy - R0, R0 * 2, R0 * 2); x.restore();
    x.globalAlpha = 0.6 * cl; x.strokeStyle = 'rgba(255,255,255,.7)'; x.lineWidth = 1 * dpr; x.beginPath(); x.arc(cx - R0 * 0.3, cy - R0 * 0.3, R0 * 0.35, Math.PI, Math.PI * 1.6); x.stroke();
  });
  x.globalAlpha = 1; x.globalCompositeOperation = 'source-over';
}

/* ---------- open / close ---------- */
export function open(api) {
  API = api;
  if (!renderer) { setup(); buildLayers(); }
  running = true; resize();
  setLens(API.idx());
  requestAnimationFrame(frame);
}
export function close() { running = false; }
