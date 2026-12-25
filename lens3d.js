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
  { k: 'hard', sh: 'مقاومة الخدش', warn: 'خدوش',  ic: '💎', ar: 'مقاومة الخدش',          p: 0, col: 0xd6def7, off: 'من غيرها: خدوش بتبان مع الاستعمال وبتشوّش الرؤية' },
  { k: 'blue', sh: 'فلتر الأزرق', warn: 'ضوء أزرق بيدخل عينك',  ic: '🔵', ar: 'فلتر الضوء الأزرق',  p: 1, col: 0x5c9dff, off: 'من غيره: ضوء الشاشات الأزرق بيوصل لعينك ويتعبها' },
  { k: 'uv', sh: 'حماية UV', warn: 'أشعة UV بتوصل لعينك',    ic: '☀️', ar: 'حماية UV',          p: 2, col: 0xb48cff, off: 'من غيرها: أشعة الشمس فوق البنفسجية بتعدّي لعينك' },
  { k: 'ar', sh: 'مقاومة الانعكاس', warn: 'لمعة وانعكاسات',    ic: '✨', ar: 'مضاد الانعكاس',      p: -1, col: 0x63f0a8, off: 'من غيره: لمعة وانعكاسات بتتعب العين، خصوصاً بالليل وقدام الشاشة' },
  { k: 'fog', sh: 'مقاومة الضباب', warn: 'بتغبّش مع الحر والكمامة',   ic: '🌫️', ar: 'مقاومة الضباب',         p: 3, col: 0xeaf4ff, off: 'من غيرها: العدسة بتغبّش كل شوية مع الحر والكمامة، وتفضل تمسحها طول اليوم' },
  { k: 'dust', sh: 'مقاومة التراب', warn: 'تراب بيتجمّع مع اليوم',  ic: '🌪️', ar: 'مقاومة التراب',         p: 4, col: 0xffd59a, off: 'من غيرها: التراب بيتجمّع على العدسة مع اليوم، وتمسحها كتير' },
  { k: 'clean', sh: 'مقاومة البصمات', warn: 'بصمات بتتجمّع مع اللمس', ic: '💧', ar: 'مقاومة البصمات والمية',  p: 5, col: 0x7fe3ff, off: 'من غيرها: البصمات والمية بتتجمّع مع اللمس، وتنضيفها أصعب' },
];
const DESIGN_OFF = 'من غير التصميم ده: عدسة بتصميم عادي، والجناب أضيق ومشوّشة أكتر';
const DESIGN_OFF_SV = 'من غير التصميم ده: عدسة سفريك عادية، الوضوح في النص بس والأطراف مشوّشة';

const $ = id => document.getElementById(id);
const W = 0.054, H = 0.036, R = 0.13;                 // lens size and front curve (metres, as the models)
const inside = (x, y) => Math.pow(Math.abs(x) / (W / 2), 4) + Math.pow(Math.abs(y) / (H / 2), 3.2) <= 1;
const sag = (x, y) => -(x * x + y * y) / (2 * R);

let zoneT = null, zonesOn = (() => { try { return localStorage.getItem('l3Zones') !== '0'; } catch (_) { return true; } })(), viewDirty = true, baseD = 0.1, userMoved = false, API, renderer, scene, camera, controls, lensHolder, layerGroup, running = false, fitted = false;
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
  controls.enableDamping = true; controls.dampingFactor = 0.08; controls.enablePan = true; controls.screenSpacePanning = true;
  controls.touches = { ONE: THREE.TOUCH.ROTATE, TWO: THREE.TOUCH.DOLLY_PAN };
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
  const d = baseD = Math.max(0.05 / 2 / t, 0.075 / 2 / (t * camera.aspect)) * 0.78;
  const dir = viewDir(explode).normalize();
  controls.target.set(0, 0, 0.004 + explode * 0.013); camera.position.copy(dir.multiplyScalar(d * (1 + explode * 0.18))).add(controls.target);
  controls.minDistance = d * 0.35; controls.maxDistance = d * 8; controls.update();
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
  /* the models' front (convex) face points away from the viewer: turn them so the front faces the coatings */
  root.rotation.y = Math.PI; root.updateMatrixWorld(true);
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

/* lens body: glass edge and back face, so the lens has real thickness next to the thin coatings */
const TH = 0.0022, FRONT = 0.003; let BODY = {};
function body(front) {
  const k = Math.round(front * 1e5); if (BODY[k]) return BODY[k];
  const g = new THREE.Group(), N = 160, pos = [], idx = [];
  for (let i = 0; i <= N; i++) {
    const a = i / N * Math.PI * 2, c = Math.cos(a), s = Math.sin(a);
    const x = Math.sign(c) * Math.pow(Math.abs(c), 2 / 4) * W / 2 * 0.995, y = Math.sign(s) * Math.pow(Math.abs(s), 2 / 3.2) * H / 2 * 0.995;
    const zf = front + sag(x, y) - sag(0, 0) - 0.0004;
    pos.push(x, y, zf, x, y, zf - TH);
    if (i < N) { const b = i * 2; idx.push(b, b + 1, b + 2, b + 1, b + 3, b + 2); }
  }
  const eg = new THREE.BufferGeometry(); eg.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3)); eg.setIndex(idx); eg.computeVertexNormals();
  const edge = new THREE.Mesh(eg, new THREE.MeshStandardMaterial({ color: 0xbfe0ff, emissive: 0x3a6fa8, emissiveIntensity: 0.5, transparent: true, opacity: 0.85, side: THREE.DoubleSide, roughness: 0.15, metalness: 0.2, depthWrite: false }));
  const back = new THREE.Mesh(SHEET || (SHEET = sheetGeo()), new THREE.MeshStandardMaterial({ color: 0x9cc8ff, transparent: true, opacity: 0.14, side: THREE.DoubleSide, depthWrite: false }));
  back.position.z = front - sag(0, 0) - 0.0004 - TH;
  const rim2 = new THREE.Line(RIM || (RIM = rimGeo()), new THREE.LineBasicMaterial({ color: 0xd6ecff, transparent: true, opacity: 0.8 }));
  rim2.position.z = back.position.z;
  g.add(edge, back, rim2); return (BODY[k] = g);
}
/* soft colours of the vision zones on the lens: far blue, intermediate green, near amber (as in the simulator) */
let ZONE = null;
function zoneMesh(t) {
  if (!ZONE) {
    const g = new THREE.PlaneGeometry(W, H, 54, 36), p = g.attributes.position;
    for (let i = 0; i < p.count; i++) p.setZ(i, sag(p.getX(i), p.getY(i)));
    g.computeVertexNormals();
    const cv = document.createElement('canvas'); cv.width = 216; cv.height = 144;
    const tex = new THREE.CanvasTexture(cv); tex.colorSpace = THREE.SRGBColorSpace;
    ZONE = new THREE.Mesh(g, new THREE.MeshBasicMaterial({ map: tex, transparent: true, depthWrite: false, side: THREE.DoubleSide }));
    ZONE.renderOrder = 1.5; ZONE.userData.cv = cv; scene.add(ZONE);
  }
  const cv = ZONE.userData.cv, x = cv.getContext('2d'), id = x.createImageData(cv.width, cv.height), d = id.data, Lc = API.L ? API.L() : 14;
  for (let j = 0; j < cv.height; j++) for (let i = 0; i < cv.width; i++) {
    const X = ((i + 0.5) / cv.width - 0.5) * W * 1000, Yc = (0.5 - (j + 0.5) / cv.height) * H * 1000, y = Yc - 3, o = (j * cv.width + i) * 4;
    if (!inside(X / 1000, Yc / 1000) || API.sv()) { d[o + 3] = 0; continue; }
    const hw = API.halfW(t, y), e = Math.max(0, Math.min(1, (hw - Math.abs(X)) / 2.5));
    const c = y > -2 ? [110, 180, 255] : y > -Lc * 0.85 ? [90, 225, 160] : [255, 195, 90];
    d[o] = c[0]; d[o + 1] = c[1]; d[o + 2] = c[2]; d[o + 3] = e * 120;
  }
  x.putImageData(id, 0, 0); ZONE.material.map.needsUpdate = true;
}
/* ---------- state / UI ---------- */
function T() { return API.lenses[idx]; }
function shownDesign() { return st.design ? designOf(T()) : 0; }
function clearPct(di) { return API.sv() ? svModel(di).userData.C : DESIGNS[di].C; }
function refreshLens() {
  $('g3dErr').hidden = true;
  const di = shownDesign();
  if (API.sv()) { $('g3dLoad').hidden = true; lensHolder.clear(); const g = svModel(di); g.position.z = FRONT - g.userData.front; lensHolder.add(g, body(FRONT)); lensFront = FRONT; return; }
  loadDesign(di, g => { if (shownDesign() !== di) return; lensHolder.clear(); g.position.z = FRONT - (g.userData.front || 0.003); lensHolder.add(g, body(FRONT)); lensFront = FRONT; });
}
function chips() {
  const t = T(), html = ['<button data-k="design" class="' + (st.design ? 'on' : '') + '"><b>' + API.desName(t).replace('تصميم ', '') + '</b><small>🎯 ' + '★'.repeat(Math.min(5, designOf(t) + (API.sv() ? 2 : 1))) + '</small></button>'];
  ['hard', 'ar', 'blue', 'uv', 'fog', 'dust', 'clean'].map(k => LAYERS.find(L => L.k === k)).forEach(L => {
    const lv = levelOf(t, L), has = lv >= 2;
    html.push('<button data-k="' + L.k + '" class="' + (!has ? 'no' : st[L.k] ? 'on' : '') + '"' + (has ? '' : ' disabled') + '><b>' + L.sh + '</b><small>' + L.ic + ' ' +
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
  /* price step from the tier just below in the same brand, spread over the warranty days */
  const same = API.lenses.filter(x => x.b === t.b), k = same.indexOf(t), yrs = (t.w || '').indexOf('سنتين') >= 0 ? 2 : 1, el = $('l3Price');
  if (k > 0 && t.pr && same[k - 1].pr) {
    const d = t.pr - same[k - 1].pr, day = d / (yrs * 365), dayT = day < 1 ? Math.round(day * 100) + ' هللة' : day.toFixed(1) + ' ريال';
    el.innerHTML = '💰 أعلى من ' + same[k - 1].ar + ' بـ ' + d + ' ريال = <b>' + dayT + ' في اليوم</b>';
    el.hidden = false;
  } else el.hidden = true;
  $('l3Flag').textContent = ['🇰🇷', '🇯🇵', '🇩🇪'][t.b];
  const ad = API.adapt ? API.adapt(t) : ''; $('g3dAdW').hidden = !ad; $('g3dAd').textContent = ad;
}
function caption(k) {
  if (!k) { $('l3Cap').textContent = 'دوس على أي طبقة أو على التصميم عشان تشيله، وشوف هيحصل إيه في رؤيتك 👇'; return; }
  if (k === 'design') { $('l3Cap').textContent = st.design ? '✓ التصميم رجع: مجال أوسع وجناب أوضح' : (API.sv() ? DESIGN_OFF_SV : DESIGN_OFF); return; }
  const L = LAYERS.find(x => x.k === k);
  $('l3Cap').textContent = st[k] ? '✓ ' + L.ar + ' رجعت تحميك' : L.off;
}
function toggle(k) { st[k] = !st[k]; if (CYC[k]) dayT0 = performance.now(); chips(); caption(k); if (k === 'design') { refreshLens(); stats(); } }
function setLens(i) {
  zoneT = null;
  userMoved = false; viewDirty = true;
  dayT0 = performance.now();
  idx = (i + API.lenses.length) % API.lenses.length;
  st = { design: true }; LAYERS.forEach(L => st[L.k] = true);
  chips(); stats(); caption(); refreshLens();
}
export function step(d) { setLens(idx + d); }
export function toggleSplit() {
  split = split >= 0 ? -1 : 0.5;
  $('l3Split').classList.toggle('on', split >= 0); $('l3Sides').hidden = split < 0;
}
function dragSplit(e) { if (split < 0) return; const r = $('l3Prev').getBoundingClientRect(); split = Math.min(0.97, Math.max(0.03, (e.clientX - r.left) / r.width)); }
let splitWired = false;
function wireSplit() {
  if (splitWired) return; splitWired = true;
  const c = $('l3Prev'); let down = false;
  c.addEventListener('pointerdown', e => { if (split < 0) return; down = true; c.setPointerCapture(e.pointerId); dragSplit(e); });
  c.addEventListener('pointermove', e => { if (down) dragSplit(e); });
  c.addEventListener('pointerup', () => { down = false; });
}
export function toggleZones() { zonesOn = !zonesOn; try { localStorage.setItem('l3Zones', zonesOn ? '1' : '0'); } catch (_) {} $('l3Zn').classList.toggle('on', zonesOn); }
export function zonesState() { return zonesOn; }
export function toggleExplode() { userMoved = false; explodeTo = explodeTo ? 0 : 1; document.body.classList.toggle('l3x', !!explodeTo); $('l3Exp').textContent = explodeTo ? '🧩 ركّب الطبقات' : '🧩 فكّ الطبقات'; }

/* straight-on view when assembled; turned about 55° to the side when the layers come apart */
function viewDir(e) { const a = e * 90 * Math.PI / 180; return new THREE.Vector3(-Math.sin(a), 0.06 * (1 - e) + e * 0.03, Math.cos(a)).normalize(); }
/* ---------- animation ---------- */
const P = new THREE.Vector3();
function frame(now) {
  if (!running) return;
  requestAnimationFrame(frame);
  const pe = explode; explode += (explodeTo - explode) * 0.12;
  if ((Math.abs(explode - pe) > 1e-4 || viewDirty) && !userMoved) { viewDirty = false;
    /* side view with a long lens: every layer is seen edge-on, like a true profile */
    const fov = 32 - 22 * explode; camera.fov = fov; camera.updateProjectionMatrix();
    /* fit the whole exploded stack (lens + 7 coatings) inside the view, whatever the screen shape */
    const tf = Math.tan(fov / 2 * Math.PI / 180), z0 = -0.012, z1 = FRONT + 0.0062 + 6 * 0.0096 + 0.004;
    const dSide = Math.max(0.021 / tf, (z1 - z0) / 2 / (tf * camera.aspect)) * 1.12;
    const d = baseD * (1 - explode) * Math.tan(16 * Math.PI / 180) / tf + dSide * explode, dir = viewDir(explode).normalize();
    controls.target.set(0, 0, 0.004 * (1 - explode) + explode * ((z0 + z1) / 2));
    camera.position.copy(dir.multiplyScalar(d)).add(controls.target);
  }
  const t = T(), lab = $('l3Labels'), r = renderer.domElement.getBoundingClientRect(), wr = $('g3dView').getBoundingClientRect();
  let html = '';
  meshes.forEach((g, i) => {
    const L = LAYERS[i], lv = levelOf(t, L), has = lv >= 2, on = has && st[L.k];
    const zt = lensFront + 0.00012 + i * (0.00007 + explode * 0.0096) + explode * 0.006 + (has && !on ? 0.035 : 0);
    const at = has ? (on ? 1 : 0) : 0;
    g.userData.z += (zt - g.userData.z) * 0.14; g.userData.a += (at - g.userData.a) * 0.14;
    g.position.z = g.userData.z;
    const a = g.userData.a;
    g.userData.m.material.opacity = (0.035 + explode * (0.12 + 0.14 * lv / 5)) * a;
    g.userData.m.material.emissiveIntensity = 0.1 + explode * 0.3;
    g.userData.m.visible = a > 0.02; g.userData.rim.visible = a > 0.02;
    g.userData.rim.material.opacity = a * (0.35 + 0.65 * explode);
    g.userData.ghost.visible = !has && explode > 0.3;
    if (explode > 0.3 && (a > 0.5 || !has)) {
      const up = i % 2 === 0, yy = up ? H / 2 : -H / 2;
      P.set(0, yy, sag(0, yy) + g.userData.z).project(camera);
      const x = Math.min(wr.width - 52, Math.max(52, (P.x + 1) / 2 * r.width + (r.left - wr.left))), y = (1 - P.y) / 2 * r.height + (r.top - wr.top);
      html += '<span class="' + (has ? '' : 'no') + '" style="left:' + x + 'px;top:' + Math.min(wr.height - 12, Math.max(12, y + (up ? -1 : 1) * (14 + (i % 4 >= 2 ? 22 : 0)))) + 'px;opacity:' + Math.min(1, (explode - 0.3) * 2) + '">' + L.ic + ' ' + L.ar + '</span>';
    }
  });
  if (!API.sv() && zoneT !== t) { zoneT = t; zoneMesh(t); }
  if (ZONE) { ZONE.visible = !API.sv() && zonesOn && explode < 0.25; ZONE.position.z = FRONT + 0.00005; ZONE.material.opacity = Math.max(0, 1 - explode * 4); }
  /* names of the vision zones with their distances, on the lens itself */
  if (zonesOn && explode < 0.25) {
    const Z = API.sv() ? [[0, '🎯 منطقة الوضوح', 'لمسافة واحدة حسب مقاسك']]
      : [[10.5, '🚗 بعيد', 'أكتر من 2 متر'], [-3.5, '💻 متوسط', 'من 60 سم لمتر'], [-12.5, '📖 قريب', 'من 35 لـ 40 سم']];
    Z.forEach(([yy, t, d]) => {
      P.set(0, yy / 1000, FRONT + 0.0004).project(camera);
      const x = (P.x + 1) / 2 * r.width + (r.left - wr.left), y = (1 - P.y) / 2 * r.height + (r.top - wr.top);
      html += '<span class="zl" style="left:' + x + 'px;top:' + y + 'px;opacity:' + (1 - explode * 4) + '"><b>' + t + '</b><small>' + d + '</small></span>';
    });
  }
  lab.innerHTML = html;
  controls.update();
  renderer.render(scene, camera);
  if (now - prevT > 66) { prevT = now; preview(); }
}

/* ---------- "what you see" preview with the effects of missing layers ---------- */
const PC = document.createElement('canvas'), TMP = document.createElement('canvas'), BL = document.createElement('canvas'), MK = document.createElement('canvas'), PB = document.createElement('canvas');
let split = -1;
let specks = null;
function rnd(seed) { let s = seed; return () => (s = (s * 16807) % 2147483647) / 2147483647; }
/* fog, dust and smudges are not there all the time: they build up with use and get wiped off, again and again */
/* a day with this lens: fog, dust and smudges build up and get wiped.
   How many wipes a day depends on the lens' coatings, and the count starts again whenever the lens changes */
const CYC = { fog: 1, dust: 1, clean: 1 }, DAY = 45;
let dayT0 = performance.now();
function wipesPerDay() {
  const t = T(), base = { fog: 3, dust: 2, clean: 3 };
  let n = 0;
  for (const k in base) { const L = LAYERS.find(l => l.k === k), lv = levelOf(t, L);
    n += lv < 2 || !st[k] ? base[k] : Math.max(0, Math.round(base[k] * (5 - lv) / 4)); }
  return Math.max(1, n);
}
function dayState() {
  const e = (performance.now() - dayT0) / 1000, p = (e % DAY) / DAY, N = wipesPerDay();
  if (!N) return { a: 0, wx: -1, done: 0, N, p };
  const seg = p * N, i = Math.floor(seg), f = seg - i, ss = v => v * v * (3 - 2 * v);
  return { a: ss(Math.min(1, f / 0.8)), wx: f > 0.86 ? (f - 0.86) / 0.14 : -1, done: i, N, p };
}
function cyc() { return dayState(); }
function clock(p) { const m = Math.round((8 + p * 15) * 60), h = Math.floor(m / 60), mm = String(m % 60 - m % 15).padStart(2, '0');
  return (h % 12 || 12) + ':' + mm + (h < 12 ? ' ص' : ' م'); }
/* run an effect only on the part the cloth has not wiped yet, and draw the cloth */
function wiped(x, W2, H2, dpr, c, draw) {
  if (c.a <= 0.01) return;
  x.save();
  if (c.wx >= 0) { x.beginPath(); x.rect(W2 * c.wx, 0, W2, H2); x.clip(); }
  draw(c.a); x.restore();
  if (c.wx >= 0) {
    const bx = W2 * c.wx, g = x.createLinearGradient(bx - W2 * 0.06, 0, bx + W2 * 0.02, 0);
    g.addColorStop(0, 'rgba(255,255,255,0)'); g.addColorStop(1, 'rgba(255,255,255,.55)');
    x.globalAlpha = 1; x.globalCompositeOperation = 'source-over'; x.fillStyle = g; x.fillRect(bx - W2 * 0.06, 0, W2 * 0.08, H2);
    x.font = (18 * dpr) + 'px sans-serif'; x.textAlign = 'center'; x.textBaseline = 'middle'; x.fillText('🧻', bx, H2 * 0.55);
  }
}
/* progressive lens over the picture: top = far, middle = intermediate, bottom = reading, blurred sides.
   Each point is blurred by the gap between its real distance (depth map) and the distance that part of the lens is made for */
const ZM = document.createElement('canvas'); ZM.width = 72; ZM.height = 40;
function progZones(x, W2, H2, dw, dh, T) {
  const m = ZM.getContext('2d'), id = m.createImageData(72, 40), d = id.data, ox = (W2 - dw) / 2, oy = (H2 - dh) / 2;
  for (let j = 0; j < 40; j++) for (let i = 0; i < 72; i++) {
    const px = (i + 0.5) / 72 * W2, py = (j + 0.5) / 40 * H2;
    const X = ((i + 0.5) / 72 - 0.5) * 52, y = (0.5 - (j + 0.5) / 40) * 36 - 3;
    const q = API.depthAt((px - ox) / dw, (py - oy) / dh);
    let b = Math.min(1, Math.max(0, (Math.abs(API.need(y) - q) - 0.14) * 1.9));
    const hw = API.halfW(T, y), side = Math.min(1, Math.max(0, (Math.abs(X) - hw) / 4));
    b = Math.max(b, side * 0.95);
    const o = (j * 72 + i) * 4; d[o] = d[o + 1] = d[o + 2] = 0; d[o + 3] = b * 255;
  }
  m.putImageData(id, 0, 0);
  BL.width = W2; BL.height = H2;
  const bx = BL.getContext('2d'); bx.globalCompositeOperation = 'source-over'; bx.clearRect(0, 0, W2, H2); bx.drawImage(TMP, 0, 0, W2, H2);
  bx.globalCompositeOperation = 'destination-in'; bx.imageSmoothingEnabled = true; bx.drawImage(ZM, 0, 0, W2, H2); bx.globalCompositeOperation = 'source-over';
  x.globalAlpha = 1; x.drawImage(BL, 0, 0);
}
function paintFX(cv, x, W2, H2, dpr, src, dw, dh, I, C, TZ) {
  x.globalAlpha = 1; x.globalCompositeOperation = 'source-over'; x.filter = 'none';
  x.drawImage(src, (W2 - dw) / 2, (H2 - dh) / 2, dw, dh);
  TMP.width = W2 >> 2; TMP.height = H2 >> 2;
  const tx = TMP.getContext('2d'); tx.filter = 'blur(3px)'; tx.drawImage(cv, 0, 0, TMP.width, TMP.height); tx.filter = 'none';
  if (!API.sv() && TZ) progZones(x, W2, H2, dw, dh, TZ);
  else {
  /* lens design: soft blur that starts at the edge of the clear zone and grows toward the sides */
  const cw = W2 * (API.sv() ? Math.min(0.9, 0.55 + 0.6 * (C - 0.4)) : Math.min(0.85, 0.3 + 0.48 * (C - 0.55) / 0.25));
  const edgeA = API.sv() ? Math.min(0.9, 0.35 + 0.9 * (0.85 - C)) : Math.min(0.95, 0.45 + 1.4 * (0.82 - C));
  BL.width = W2; BL.height = H2;
  const bx = BL.getContext('2d'); bx.globalCompositeOperation = 'source-over'; bx.clearRect(0, 0, W2, H2); bx.drawImage(TMP, 0, 0, W2, H2);
  const gm = bx.createLinearGradient(0, 0, W2, 0), e0 = (W2 - cw) / 2 / W2, e1 = 1 - e0;
  gm.addColorStop(0, 'rgba(0,0,0,' + edgeA + ')'); gm.addColorStop(Math.max(0.01, e0 - 0.12), 'rgba(0,0,0,' + edgeA * 0.85 + ')'); gm.addColorStop(e0 + 0.03, 'rgba(0,0,0,0)');
  gm.addColorStop(e1 - 0.03, 'rgba(0,0,0,0)'); gm.addColorStop(Math.min(0.99, e1 + 0.12), 'rgba(0,0,0,' + edgeA * 0.85 + ')'); gm.addColorStop(1, 'rgba(0,0,0,' + edgeA + ')');
  bx.globalCompositeOperation = 'destination-in'; bx.fillStyle = gm; bx.fillRect(0, 0, W2, H2); bx.globalCompositeOperation = 'source-over';
  x.drawImage(BL, 0, 0);
  }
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
  /* blue light missing: blue light coming out of the screens */
  const bl = I('blue');
  if (bl > 0.05) {
    const sc0 = API.screens(), dx0 = (W2 - dw) / 2, dy0 = (H2 - dh) / 2;
    x.globalCompositeOperation = 'screen';
    if (sc0) sc0.forEach(([u, v, w0, h0]) => {
      /* soft, natural blue glow around the screen, no hard rays */
      const rx = dx0 + u * dw, ry = dy0 + v * dh, rw = w0 * dw, rh = h0 * dh, cx = rx + rw / 2, cy = ry + rh / 2, R0 = Math.max(rw, rh) * 0.85;
      x.save(); x.translate(cx, cy); x.scale(rw / Math.max(rw, rh), rh / Math.max(rw, rh));
      const g = x.createRadialGradient(0, 0, 0, 0, 0, R0 * 1.15);
      g.addColorStop(0, 'rgba(90,145,255,' + 0.42 * bl + ')'); g.addColorStop(0.45, 'rgba(90,145,255,' + 0.3 * bl + ')'); g.addColorStop(1, 'rgba(90,145,255,0)');
      x.globalAlpha = 1; x.fillStyle = g; x.fillRect(-R0 * 1.2, -R0 * 1.2, R0 * 2.4, R0 * 2.4); x.restore();
    });
    else { /* live camera: glow only the brightest spots (screens, lamps) */
      const m = MK.getContext('2d', { willReadFrequently: true }); MK.width = 96; MK.height = 54;
      m.drawImage(cv, 0, 0, 96, 54); const d = m.getImageData(0, 0, 96, 54);
      for (let k = 0; k < d.data.length; k += 4) { const l = (0.3 * d.data[k] + 0.59 * d.data[k + 1] + 0.11 * d.data[k + 2]) / 255, a = Math.min(1, Math.max(0, (l - 0.78) / 0.15));
        d.data[k] = 60; d.data[k + 1] = 125; d.data[k + 2] = 255; d.data[k + 3] = a * 255; }
      m.putImageData(d, 0, 0);
      x.globalAlpha = 0.5 * bl; x.filter = 'blur(' + (6 * dpr) + 'px)'; x.drawImage(MK, 0, 0, W2, H2); x.filter = 'none';
      x.globalAlpha = 0.22 * bl; x.drawImage(MK, 0, 0, W2, H2);
    }
    x.globalCompositeOperation = 'source-over';
  }
  /* UV missing: UV is invisible, so it is drawn as violet rays reaching the eye */
  const uv = I('uv');
  if (uv > 0.05) {
    const ph = (performance.now() / 1000) % 1;
    x.globalCompositeOperation = 'screen';
    for (let k = 0; k < 7; k++) { const u = (k / 7 + ph / 7);
      const g = x.createLinearGradient(W2, 0, W2 * (0.1 + u * 0.8), H2);
      g.addColorStop(0, 'rgba(190,110,255,' + 0.9 * uv + ')'); g.addColorStop(1, 'rgba(190,110,255,0)');
      x.globalAlpha = 1; x.strokeStyle = g; x.lineWidth = (5 + (k % 3) * 3) * dpr; x.beginPath(); x.moveTo(W2 * 1.02, -H2 * 0.05); x.lineTo(W2 * (0.05 + u * 0.8), H2 * 1.05); x.stroke(); }
    x.globalAlpha = 0.22 * uv; x.fillStyle = '#a45cff'; x.fillRect(0, 0, W2, H2); x.globalCompositeOperation = 'source-over';
  }
  /* fog missing: milky haze */
  const fg0 = I('fog');
  if (fg0 > 0.05) wiped(x, W2, H2, dpr, cyc('fog'), e => { const fg = fg0 * e; x.globalAlpha = 0.5 * fg; x.drawImage(TMP, 0, 0, W2, H2);
    const g = x.createRadialGradient(W2 / 2, H2 / 2, H2 * 0.1, W2 / 2, H2 / 2, W2 * 0.7);
    g.addColorStop(0, 'rgba(235,242,250,' + 0.18 * fg + ')'); g.addColorStop(1, 'rgba(235,242,250,' + 0.55 * fg + ')');
    x.globalAlpha = 1; x.fillStyle = g; x.fillRect(0, 0, W2, H2); });
  /* scratches, dust, smudges and drops */
  specks = specks || (() => { const r = rnd(7), o = { sc: [], du: [], sm: [], sw: [] };
    for (let gy = 0; gy < 5; gy++) for (let gx = 0; gx < 8; gx++) o.sc.push([(gx + r()) / 8, (gy + r()) / 5, (r() - 0.5) * (0.12 + r() * 0.3), (r() - 0.5) * (0.08 + r() * 0.2), r()]);
    for (let k = 0; k < 6; k++) o.sw.push([0.1 + r() * 0.8, 0.15 + r() * 0.7, 0.05 + r() * 0.08, r() * 6]);
    for (let k = 0; k < 40; k++) o.du.push([r(), r(), r()]);
    for (let k = 0; k < 6; k++) o.sm.push([r(), r(), 0.035 + r() * 0.05, r()]); return o; })();
  const sc = I('hard');
  if (sc > 0.05) { x.globalAlpha = 0.45 * sc; x.strokeStyle = '#fff'; x.lineWidth = 1 * dpr;
    specks.sc.forEach(([u, v, a, b, q]) => { x.globalAlpha = (0.3 + 0.35 * q) * sc; x.lineWidth = (q > 0.7 ? 1.4 : 0.8) * dpr;
      x.beginPath(); x.moveTo((u - a / 2) * W2, (v - b / 2) * H2); x.quadraticCurveTo(u * W2, (v + 0.02) * H2, (u + a / 2) * W2, (v + b / 2) * H2); x.stroke(); });
    specks.sw.forEach(([u, v, r0, a0]) => { x.globalAlpha = 0.3 * sc; x.lineWidth = 0.7 * dpr;
      for (let k = 0; k < 3; k++) { x.beginPath(); x.arc(u * W2, v * H2, (r0 + k * 0.012) * W2, a0 + k, a0 + k + 1.6); x.stroke(); } }); }
  const du0 = I('dust');
  if (du0 > 0.05) wiped(x, W2, H2, dpr, cyc('dust'), e => { x.fillStyle = '#5b5145'; specks.du.forEach(([u, v, r0], k) => { if (k / specks.du.length > e) return; x.globalAlpha = 0.45 * du0; x.beginPath(); x.arc(u * W2, v * H2, (0.5 + r0 * 1.2) * dpr, 0, 7); x.fill(); }); });
  const cl0 = I('clean');
  if (cl0 > 0.05) wiped(x, W2, H2, dpr, cyc('clean'), e => specks.sm.forEach(([u, v, r0, q], k) => { if (k / specks.sm.length > e) return; const cl = cl0;
    const R0 = r0 * W2, cx = u * W2, cy = v * H2;
    x.save(); x.beginPath(); x.arc(cx, cy, R0, 0, 7); x.clip();
    x.globalAlpha = 0.55 * cl; x.drawImage(TMP, 0, 0, W2, H2);
    x.globalAlpha = 0.12 * cl; x.fillStyle = q > 0.5 ? '#e9eef7' : '#cfe8ff'; x.fillRect(cx - R0, cy - R0, R0 * 2, R0 * 2); x.restore();
    x.globalAlpha = 0.6 * cl; x.strokeStyle = 'rgba(255,255,255,.7)'; x.lineWidth = 1 * dpr; x.beginPath(); x.arc(cx - R0 * 0.3, cy - R0 * 0.3, R0 * 0.35, Math.PI, Math.PI * 1.6); x.stroke();
  }));
  x.globalAlpha = 1; x.globalCompositeOperation = 'source-over';
  x.globalAlpha = 1; x.globalCompositeOperation = 'source-over'; x.filter = 'none';
}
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
  const t = T(), I = k => { const L = LAYERS.find(l => l.k === k), lv = levelOf(t, L); return lv < 2 || !st[k] ? 1 : (5 - lv) * 0.08; };
  if (split >= 0) {
    /* before / after: one side an ordinary lens (basic design, no coatings), the other this lens */
    if (PB.width !== W2 || PB.height !== H2) { PB.width = W2; PB.height = H2; }
    paintFX(PB, PB.getContext('2d'), W2, H2, dpr, src, dw, dh, () => 1, clearPct(0) / 100, API.lenses[0]);
  }
  paintFX(cv, x, W2, H2, dpr, src, dw, dh, I, clearPct(shownDesign()) / 100, st.design ? t : API.lenses[0]);
  if (split >= 0) {
    const sx = split * W2;
    x.save(); x.beginPath(); x.rect(sx, 0, W2 - sx, H2); x.clip(); x.globalAlpha = 1; x.drawImage(PB, 0, 0); x.restore();
    x.fillStyle = '#fff'; x.fillRect(sx - 1.5 * dpr, 0, 3 * dpr, H2);
    x.beginPath(); x.arc(sx, H2 / 2, 13 * dpr, 0, 7); x.fill();
    x.fillStyle = '#0d1430'; x.font = '700 ' + (13 * dpr) + 'px sans-serif'; x.textAlign = 'center'; x.textBaseline = 'middle'; x.fillText('⇆', sx, H2 / 2 + dpr);
  }
  const warn = LAYERS.filter(L => I(L.k) > 0.5).map(L => L.ic + ' ' + L.warn).join('|');
  const D = dayState(), dt = '🧻 ' + (D.N === 1 ? 'مسحة واحدة' : D.N === 2 ? 'مسحتين' : D.N + (D.N <= 10 ? ' مسحات' : ' مسحة')) + ' في اليوم تقريباً';
  if (dt !== lastDay) { lastDay = dt; $('l3Day').textContent = dt; }
  if (warn !== lastWarn) { lastWarn = warn; const ws = warn ? warn.split('|') : []; $('l3Warn').className = ws.length > 1 ? 'many' : ''; $('l3Warn').innerHTML = ws.map(w => '<span>⚠️ ' + w + '</span>').join(''); }
}
let lastWarn = null, lastDay = null;

/* ---------- open / close ---------- */
export function open(api) {
  API = api;
  if (!renderer) { setup(); buildLayers(); }
  running = true; resize(); wireSplit();
  setLens(API.idx());
  requestAnimationFrame(frame);
}
export function close() { running = false; }

/* ---------- picture of the lens taken apart, for the lens card ---------- */
export async function snapshot(api, t, w = 960, h = 440) {
  API = api;
  SHEET = SHEET || sheetGeo(); RIM = RIM || rimGeo();
  const di = designOf(t);
  const lens = api.sv() ? svModel(di) : await new Promise(res => loadDesign(di, res));
  const sc = new THREE.Scene();
  sc.add(new THREE.HemisphereLight(0xffffff, 0x334466, 1.7));
  const key = new THREE.DirectionalLight(0xffffff, 1.3); key.position.set(-1, 0.6, 0.4); sc.add(key);
  const L0 = lens.clone(); L0.position.z = FRONT - (lens.userData.front || 0.003); sc.add(L0, body(FRONT).clone());
  const zs = [];
  LAYERS.forEach((L, i) => {
    const lv = levelOf(t, L), has = lv >= 2, z = FRONT + 0.00012 + i * 0.00967 + 0.006; zs.push(z);
    const g = new THREE.Group(); g.position.z = z;
    if (has) {
      g.add(new THREE.Mesh(SHEET, new THREE.MeshStandardMaterial({ color: L.col, emissive: L.col, emissiveIntensity: 0.4, transparent: true, opacity: 0.12 + 0.14 * lv / 5, depthWrite: false, side: THREE.DoubleSide })));
      g.add(new THREE.Line(RIM, new THREE.LineBasicMaterial({ color: L.col })));
    } else {
      const gh = new THREE.LineLoop(RIM, new THREE.LineDashedMaterial({ color: 0x8d98bf, dashSize: 0.002, gapSize: 0.0015 })); gh.computeLineDistances(); g.add(gh);
    }
    sc.add(g);
  });
  const cam = new THREE.PerspectiveCamera(10, w / h, 0.001, 10);
  const tf = Math.tan(5 * Math.PI / 180), z0 = -0.012, z1 = FRONT + 0.0062 + 6 * 0.0096 + 0.004;
  const d = Math.max(0.024 / tf, (z1 - z0) / 2 / (tf * cam.aspect)) * 1.08, tg = new THREE.Vector3(0, 0, (z0 + z1) / 2);
  cam.position.copy(viewDir(1).multiplyScalar(d)).add(tg); cam.lookAt(tg); cam.updateMatrixWorld(true);
  const r = new THREE.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true });
  r.setPixelRatio(1); r.setSize(w, h, false); r.outputColorSpace = THREE.SRGBColorSpace; r.render(sc, cam);
  const out = document.createElement('canvas'); out.width = w; out.height = h;
  const x = out.getContext('2d'); x.drawImage(r.domElement, 0, 0);
  r.dispose(); r.forceContextLoss && r.forceContextLoss();
  /* names over each layer, alternating above and below */
  x.font = '700 19px "IBM Plex Sans Arabic",Tahoma,sans-serif'; x.textAlign = 'center'; x.textBaseline = 'middle'; x.direction = 'rtl';
  LAYERS.forEach((L, i) => {
    const up = i % 2 === 0, yy = up ? H / 2 : -H / 2, p = new THREE.Vector3(0, yy, sag(0, yy) + zs[i]).project(cam);
    const px = (p.x + 1) / 2 * w, py = (1 - p.y) / 2 * h + (up ? -18 - (i % 4 >= 2 ? 26 : 0) : 18 + (i % 4 >= 2 ? 26 : 0));
    const has = levelOf(t, L) >= 2, txt = L.ic + ' ' + L.sh, tw = x.measureText(txt).width + 18;
    x.fillStyle = has ? 'rgba(13,20,48,.85)' : 'rgba(13,20,48,.6)'; x.strokeStyle = has ? 'rgba(232,196,106,.7)' : '#5a6385';
    x.beginPath(); x.roundRect ? x.roundRect(px - tw / 2, py - 14, tw, 28, 10) : x.rect(px - tw / 2, py - 14, tw, 28); x.fill(); x.stroke();
    x.fillStyle = has ? '#fff' : '#8d98bf'; x.fillText(txt, px, py + 1);
  });
  return out;
}
