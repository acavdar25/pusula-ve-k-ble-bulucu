const CACHE_NAME = 'ikra-v6';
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
  './audio/ezan_sabah_kisa.mp3',
  './audio/ezan_sabah_uzun.mp3',
  './audio/ezan_ogle_kisa.mp3',
  './audio/ezan_ogle_uzun.mp3',
  './audio/ezan_ikindi_kisa.mp3',
  './audio/ezan_ikindi_uzun.mp3',
  './audio/ezan_aksam_kisa.mp3',
  './audio/ezan_aksam_uzun.mp3',
  './audio/ezan_yatsi_kisa.mp3',
  './audio/ezan_yatsi_uzun.mp3'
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
