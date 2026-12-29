const CACHE_NAME = 'ikra-v8';
const ASSETS = [
  './',
  './index.html',
  './styles.css',
  './manifest.json',
  './icon.svg',
  './js/app.js',
  './js/cities.js',
  './js/qibla.js',
  './js/prayer-calc.js',
  './js/sensors.js',
  './js/islamic-content.js',
  './audio/ezan_mishary_kisa.mp3',
  './audio/ezan_mekke_kisa.mp3',
  './audio/ezan_sobhi_kisa.mp3',
  './audio/ezan_medine_kisa.mp3',
  './audio/ezan_saba_kisa.mp3',
  './audio/ezan_segah_kisa.mp3',
  './audio/ton_tekbir_mishary.mp3',
  './audio/ton_tekbir_mekke.mp3',
  './audio/ton_ney_saba.mp3',
  './audio/ton_ney_seher.mp3',
  './audio/ton_kanun_seher.mp3',
  './audio/ton_su_kase.mp3'
];

self.addEventListener('install', event => {
  event.waitUntil(
    caches.open(CACHE_NAME).then(cache => cache.addAll(ASSETS))
  );
});

self.addEventListener('message', event => {
  if (event.data === 'SKIP_WAITING') {
    self.skipWaiting();
  }
});

self.addEventListener('activate', event => {
  event.waitUntil(
    caches.keys().then(keys =>
      Promise.all(keys.filter(k => k !== CACHE_NAME).map(k => caches.delete(k)))
    ).then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', event => {
  if (event.request.method !== 'GET') return;
  const url = new URL(event.request.url);
  if (url.origin === self.location.origin) {
    event.respondWith(
      caches.match(event.request).then(cached => cached || fetch(event.request))
    );
  }
});
