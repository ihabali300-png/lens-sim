/* offline support: keeps the app, the 3D viewer and its models on the phone */
const CACHE = 'ivl-offline-v3';
const CORE = [
  './', 'index.html', 'lens3d.js', 'depth-worker.js', 'manifest.json', 'icon-512.png',
  'vendor/three/three.module.min.js',
  'vendor/three/addons/loaders/GLTFLoader.js',
  'vendor/three/addons/controls/OrbitControls.js',
  'vendor/three/addons/utils/BufferGeometryUtils.js',
  'models/G1_Hard_Classic.glb', 'models/G2_Soft_Multi.glb', 'models/G3_Freeform_Back.glb',
  'models/G4_Digital_Individual.glb', 'models/G5_Binocular_Personal.glb',
  'scenes/office.jpg', 'scenes/car.jpg', 'scenes/home.jpg', 'scenes/door.jpg',
  'scenes/office_depth.png', 'scenes/car_depth.png', 'scenes/home_depth.png', 'scenes/door_depth.png',
];

self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => Promise.all(CORE.map(u => c.add(u).catch(() => {})))).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim()));
});

const keyOf = url => new Request(url.origin + url.pathname);   // one copy per file, whatever the ?query

self.addEventListener('fetch', e => {
  const req = e.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);
  const same = url.origin === self.location.origin;

  /* models and the 3D library: from the phone first (they rarely change) */
  if (same && /\/(models|vendor|scenes)\//.test(url.pathname)) {
    e.respondWith(caches.open(CACHE).then(c => c.match(keyOf(url)).then(hit => hit || fetch(req).then(r => {
      if (r.ok) c.put(keyOf(url), r.clone()); return r;
    }))));
    return;
  }
  /* the app itself: newest from the internet, saved copy when offline */
  if (same) {
    e.respondWith(fetch(req).then(r => {
      if (r.ok) { const cp = r.clone(); caches.open(CACHE).then(c => c.put(keyOf(url), cp)); }
      return r;
    }).catch(() => caches.open(CACHE).then(c => c.match(keyOf(url)).then(hit => hit || c.match('index.html')))));
    return;
  }
  /* fonts and the AI depth library/model: keep a copy after the first use */
  if (/fonts\.(googleapis|gstatic)\.com|cdn\.jsdelivr\.net|huggingface\.co|hf\.co/.test(url.hostname)) {
    e.respondWith(caches.open(CACHE).then(c => c.match(req).then(hit => hit || fetch(req).then(r => {
      if (r.ok || r.type === 'opaque') c.put(req, r.clone()); return r;
    }))));
  }
});
