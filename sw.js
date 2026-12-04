/* Rosario: aplicación local disponible tras la primera carga con conexión. */
const CACHE_NAME = 'rosario-offline-v0.1.167';
const CORE = [
  './','./index.html','./manifest.webmanifest','./icon.png',
  './app.js','./focus.js','./immersive.js','./meditations-full.js',
  './rosario-pouch.css','./rosario-pouch.js','./rosary-android.js',
  './rosary-chaplet.css','./rosary-chaplet.js',
  './rosary-colors.css','./rosary-colors.js',
  './rosary-design-system.css','./rosary-enhancements.js',
  './rosary-experience.css','./rosary-experience.js',
  './rosary-lamb-art.js','./rosary-liturgical-marks.js',
  './rosary-onboarding.css','./rosary-onboarding.js',
  './rosary-physical.css','./rosary-physical.js',
  './rosary-polish.css','./rosary-polish.js',
  './rosary-selectors.js','./rosary-settings-refinement.css',
  './rosary-tips.css','./rosary-tips.js','./rosary-ui.css','./rosary-ui.js',
  './rosary-updates.css','./rosary-updates.js',
  './assets/rosary-lamb-256.png',
  './assets/rosary-lamb-approved-master.png',
  './assets/rosary-lamb-approved-outline.png',
  './assets/rosary-lamb-approved.webp',
  './assets/rosary-lamb-illustration.png',
  './assets/rosary-lamb-outline-256.png',
  './assets/rosary-lamb-reference-outline.png',
  './assets/rosary-lamb-reference.webp'
];
const localURL = path => new URL(path, self.registration.scope).href;
self.addEventListener('install', event => {
  event.waitUntil((async () => {
    const cache = await caches.open(CACHE_NAME);
    // No activar una versión incompleta si falta cualquier archivo esencial.
    await cache.addAll(CORE.map(localURL));
    await self.skipWaiting();
  })());
});
self.addEventListener('activate', event => {
  event.waitUntil((async () => {
    const names = await caches.keys();
    await Promise.all(names.filter(n => n.startsWith('rosario-offline-') && n !== CACHE_NAME)
      .map(n => caches.delete(n)));
    await self.clients.claim();
  })());
});
self.addEventListener('fetch', event => {
  const request = event.request;
  if (request.method !== 'GET') return;
  const url = new URL(request.url);
  if (url.origin !== self.location.origin ||
      !url.pathname.startsWith(new URL(self.registration.scope).pathname)) return;
  event.respondWith((async () => {
    const cache = await caches.open(CACHE_NAME);
    // Ignorar ?v= de los recursos versionados, conservando el archivo precargado.
    const canonical = new URL(url.pathname, self.location.origin).href;
    const cached = await cache.match(canonical);
    if (cached) return cached;
    try {
      const response = await fetch(request);
      if (response.ok && response.type === 'basic') {
        // Guardar también ilustraciones/paletas consultadas durante el uso.
        await cache.put(canonical, response.clone()).catch(() => {});
      }
      return response;
    } catch (error) {
      if (request.mode === 'navigate') {
        const fallback = await cache.match(localURL('./index.html'));
        if (fallback) return fallback;
      }
      throw error;
    }
  })());
});
