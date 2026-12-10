// Service worker: keeps a copy of every file of the web app on the phone, so it opens with no internet.
//
// How updates work: all the files are saved together as one set, named by VERSION. The page is always
// served from one complete set, so a new app.js can never be mixed with an old engine.js.
// When you change any file, run `node scripts/stamp-sw.js`: it sets VERSION to a fingerprint of the
// files, so the browser sees a new sw.js, downloads the new set in the background, and uses it from
// the next visit. (The web tests fail if you forget.) If you add or remove a file, update FILES too.

const VERSION = 'acalc-fd72768902a2';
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
  'icons/icon.svg',
  'icons/icon-192.png',
  'icons/icon-512.png',
  'icons/icon-maskable-192.png',
  'icons/icon-maskable-512.png',
  'icons/apple-touch-icon.png',
  'icons/favicon-32.png',
];

// A new version: download the whole set. cache: 'reload' skips the browser's own short-term cache,
// so we don't save a stale file into the new set.
self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(VERSION)
      .then((cache) => cache.addAll(FILES.map((file) => new Request(file, { cache: 'reload' }))))
      .then(() => self.skipWaiting()),
  );
});

// The new set is complete: delete the old ones
self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((names) => Promise.all(names.filter((name) => name !== VERSION).map((name) => caches.delete(name))))
      .then(() => self.clients.claim()),
  );
});

// Every request from the page: answer from the saved set; only fall back to the internet for
// anything not in it. Opening the app (a page load) always gets the saved index.html.
self.addEventListener('fetch', (event) => {
  const request = event.request;
  if (request.method !== 'GET' || new URL(request.url).origin !== location.origin) return;
  event.respondWith(
    caches.open(VERSION).then(async (cache) => {
      const saved = await cache.match(request, { ignoreSearch: true })
        || (request.mode === 'navigate' ? await cache.match('./') : undefined);
      return saved || fetch(request);
    }),
  );
});
