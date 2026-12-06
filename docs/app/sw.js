// Service worker: keeps a copy of every file of the web app on the phone, so it opens with no internet.
// How it works: show the saved copy straight away, and quietly fetch a fresh copy in the background
// for next time ("stale-while-revalidate"). So after you push an update, people get it on their next visit.
// If you add, rename or remove a file, update FILES below and change VERSION (e.g. v2 → v3).

const VERSION = 'acalc-v1';
const FILES = [
  './',
  'index.html',
  'style.css',
  'decimal.js',
  'engine.js',
  'calculator.js',
  'history.js',
  'app.js',
  'manifest.webmanifest',
  'icons/icon-192.png',
  'icons/icon-512.png',
  'icons/icon-maskable-192.png',
  'icons/icon-maskable-512.png',
  'icons/apple-touch-icon.png',
  'icons/favicon-32.png',
];

// First visit: download and save every file
self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(VERSION).then((cache) => cache.addAll(FILES)).then(() => self.skipWaiting()));
});

// A new VERSION took over: delete the old saved copies
self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((names) => Promise.all(names.filter((name) => name !== VERSION).map((name) => caches.delete(name))))
      .then(() => self.clients.claim()),
  );
});

// Every request from the page: answer from the saved copy, and refresh that copy in the background
self.addEventListener('fetch', (event) => {
  if (event.request.method !== 'GET' || new URL(event.request.url).origin !== location.origin) return;
  event.respondWith(
    caches.open(VERSION).then(async (cache) => {
      const saved = await cache.match(event.request, { ignoreSearch: true });
      const fresh = fetch(event.request)
        .then((response) => { if (response.ok) cache.put(event.request, response.clone()); return response; })
        .catch(() => saved); // offline: fall back to the saved copy
      return saved || fresh;
    }),
  );
});
