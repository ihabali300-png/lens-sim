/* Progressive lens generations — 3D viewer (loaded only when the viewer is opened) */
import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';

export const GENS = [
  { id: 'G1', f: 'G1_Hard_Classic',       ar: 'هارد كلاسيك',     sub: 'الجيل الأول',  L: 18, A: 2.30, C: 55 },
  { id: 'G2', f: 'G2_Soft_Multi',         ar: 'سوفت مالتي',      sub: 'الجيل التاني', L: 16, A: 1.90, C: 64 },
  { id: 'G3', f: 'G3_Freeform_Back',      ar: 'فري فورم خلفي',   sub: 'الجيل التالت', L: 15, A: 1.55, C: 69 },
  { id: 'G4', f: 'G4_Digital_Individual', ar: 'ديجيتال مخصص',    sub: 'الجيل الرابع', L: 14, A: 1.30, C: 75 },
  { id: 'G5', f: 'G5_Binocular_Personal', ar: 'بينوكيولر شخصي',  sub: 'الجيل الخامس', L: 14, A: 1.05, C: 79 },
];

const $ = id => document.getElementById(id);
let fitted = false, renderer, scene, camera, controls, holder, running = false, current = null, home = null;
const cache = {};                 // loaded generations, kept after the first load
const loader = new GLTFLoader();

function setup() {
  const wrap = $('g3dView');
  renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  wrap.appendChild(renderer.domElement);

  scene = new THREE.Scene();
  camera = new THREE.PerspectiveCamera(32, 1, 0.001, 10);
  camera.position.set(0, 0, 0.13);

  scene.add(new THREE.HemisphereLight(0xffffff, 0x334466, 1.6));
  const key = new THREE.DirectionalLight(0xffffff, 1.4); key.position.set(0.3, 0.5, 1); scene.add(key);

  /* a faint grid behind the lens so its see-through areas read as glass */
  const grid = new THREE.GridHelper(0.16, 32, 0x52608f, 0x2a3560);
  grid.rotation.x = Math.PI / 2; grid.position.z = -0.025;
  grid.material.transparent = true; grid.material.opacity = 0.55;
  scene.add(grid);

  holder = new THREE.Group(); scene.add(holder);

  controls = new OrbitControls(camera, renderer.domElement);
  controls.enableDamping = true; controls.dampingFactor = 0.08;
  controls.enablePan = false;
  controls.minDistance = 0.05; controls.maxDistance = 0.3;
  controls.touches = { ONE: THREE.TOUCH.ROTATE, TWO: THREE.TOUCH.DOLLY_ROTATE };
  home = { p: camera.position.clone(), t: controls.target.clone() };

  new ResizeObserver(resize).observe(wrap);
  resize();
}

function resize() {
  const wrap = $('g3dView'), w = wrap.clientWidth, h = wrap.clientHeight;
  if (!w || !h) return;
  renderer.setSize(w, h, false);
  camera.aspect = w / h; camera.updateProjectionMatrix();
  if (!fitted) { fit(); fitted = true; }
}

function loop() {
  if (!running) return;
  requestAnimationFrame(loop);
  controls.update();
  renderer.render(scene, camera);
}

function isWhite(a) {
  const n = Math.min(a.count, 400);
  for (let i = 0; i < n; i++) if (a.getX(i) < 0.99 || a.getY(i) < 0.99 || a.getZ(i) < 0.99) return false;
  return true;
}

/* place the camera so the whole lens fits the view, whatever the screen shape */
function fit() {
  const w = 0.062, h = 0.042, t = Math.tan(THREE.MathUtils.degToRad(camera.fov / 2));
  const d = Math.max(h / 2 / t, w / 2 / (t * camera.aspect)) * 1.08;
  camera.position.set(0, 0, d); controls.target.set(0, 0, 0); controls.update();
  controls.maxDistance = d * 2.2; controls.minDistance = d * 0.35;
  home = { p: camera.position.clone(), t: controls.target.clone() };
}

function prepare(gltf) {
  const root = gltf.scene;
  root.traverse(o => {
    if (o.isMesh) {
      /* the colours live in the second colour set when the first one is plain white */
      const g = o.geometry, c1 = g.getAttribute('color_1'), c0 = g.getAttribute('color');
      if (c1 && (!c0 || isWhite(c0))) g.setAttribute('color', c1);
      o.material = new THREE.MeshStandardMaterial({
        vertexColors: true, transparent: true, depthWrite: false,
        side: THREE.DoubleSide, roughness: 0.45, metalness: 0,
      });
      o.renderOrder = 1;
    }
  });
  /* centre the lens on the origin */
  const box = new THREE.Box3().setFromObject(root), c = box.getCenter(new THREE.Vector3());
  root.position.sub(c);
  const g = new THREE.Group(); g.add(root);
  return g;
}

function progress(p) {
  const el = $('g3dLoad');
  if (p == null) { el.hidden = true; return; }
  el.hidden = false; $('g3dPct').textContent = Math.round(p) + '%';
}

export function resetView() {
  camera.position.copy(home.p); controls.target.copy(home.t); controls.update();
}

export function select(i) {
  const G = GENS[i]; current = i;
  document.querySelectorAll('#g3dGens button').forEach((b, k) => b.setAttribute('aria-pressed', k === i));
  $('g3dL').textContent = G.L + ' مم';
  $('g3dA').textContent = G.A.toFixed(2) + ' ديوبتر';
  $('g3dC').textContent = G.C + '%';
  $('g3dName').textContent = G.id + ' · ' + G.ar;
  $('g3dErr').hidden = true;
  holder.clear();
  if (cache[G.f]) { holder.add(cache[G.f]); progress(null); return; }
  progress(0);
  loader.load('models/' + G.f + '.glb', gltf => {
    cache[G.f] = prepare(gltf);
    if (current === i) { holder.clear(); holder.add(cache[G.f]); progress(null); }
  }, e => { if (e.total) progress(e.loaded / e.total * 100); }, () => {
    if (current === i) { progress(null); $('g3dErr').hidden = false; }
  });
}

export function open() {
  if (!renderer) setup();
  running = true; resize(); loop();
  if (current == null) select(2); else select(current);
}

export function close() { running = false; }
