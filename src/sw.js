/* Build injects the scoped cache name and complete list of application files. */
const PREFIX = 'uncensored-shell:' + new URL(self.registration.scope).pathname + ':';
const CACHE = PREFIX + '__BUILD_ID__';
const FILES = __APP_SHELL__;
self.addEventListener('install', event => {
  event.waitUntil(caches.open(CACHE).then(cache => cache.addAll(FILES.map(path => new URL(path, self.registration.scope).href))));
});
self.addEventListener('activate', event => {
  event.waitUntil((async () => {
    for (const name of await caches.keys()) if (name.startsWith(PREFIX) && name !== CACHE) await caches.delete(name);
    await self.clients.claim();
  })());
});
self.addEventListener('fetch', event => {
  const request = event.request;
  if (request.method !== 'GET' || new URL(request.url).origin !== self.location.origin) return;
  event.respondWith((async () => {
    const cache = await caches.open(CACHE);
    const key = request.mode === 'navigate' ? new URL('./index.html', self.registration.scope).href : request;
    // A version uses its own cached shell until the next worker activates.
    return await cache.match(key, { ignoreSearch: true }) || fetch(request);
  })());
});
