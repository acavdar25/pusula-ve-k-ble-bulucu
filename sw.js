const CACHE_NAME = 'ikra-v12';
const ASSETS = [
  './',
  './index.html',
  './styles.css',
  './manifest.json',
  './icon-192.png',
  './icon-512.png',
  './apple-touch-icon.png',
  './fonts/AmiriQuran-Regular.ttf',
  './js/app.js',
  './js/ikra-v3.js',
  './js/cities.js',
  './js/qibla.js',
  './js/prayer-calc.js',
  './js/sensors.js',
  './js/islamic-content.js',
  './data/quran/meta.json',
  './data/daily_verses.json',
  './data/cevsen_full.json',
  './data/hadiths_full.json',
  './data/tesbihat_full.json',
  './audio/ezan_kisa_segah.mp3',
  './audio/ezan_kisa_mishary.mp3',
  './audio/ezan_kisa_sobhi.mp3',
  './audio/ton_tekbir_mishary.mp3',
  './audio/ton_tekbir_mekke.mp3',
  './audio/ton_ney_saba.mp3',
  './audio/ton_ud_taksim.mp3',
  './audio/ton_kanun_seher.mp3',
  './audio/ton_bendir_kanun.mp3',
  './audio/ton_santur_seher.mp3',
  './audio/ton_su_kase.mp3',
  './audio/ton_sadirvan_huzur.mp3'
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
