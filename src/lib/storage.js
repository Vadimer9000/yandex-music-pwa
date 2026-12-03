const scope = new URL('./', document.baseURI).pathname;
let database;
function open() {
  if (!database) database = new Promise((resolve, reject) => {
    const request = indexedDB.open('uncensored-pwa:' + scope, 1);
    request.onupgradeneeded = () => request.result.createObjectStore('state');
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
  return database;
}
export async function readState(key) {
  const db = await open();
  return new Promise((resolve, reject) => {
    const request = db.transaction('state').objectStore('state').get(key);
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}
export async function writeState(key, value) {
  const db = await open();
  return new Promise((resolve, reject) => {
    const transaction = db.transaction('state', 'readwrite');
    transaction.objectStore('state').put(value, key);
    transaction.oncomplete = resolve;
    transaction.onerror = () => reject(transaction.error);
    transaction.onabort = () => reject(transaction.error);
  });
}

const AUDIO_CACHE = 'uncensored-user-audio-v1:' + scope;
const audioKey = id => new URL('./offline-audio/' + id, document.baseURI).href;
export async function savedAudio(id) {
  if (!('caches' in globalThis)) return null;
  const cache = await caches.open(AUDIO_CACHE);
  const response = await cache.match(audioKey(id));
  return response ? response.blob() : null;
}
export async function saveAudio(id, blob) {
  const cache = await caches.open(AUDIO_CACHE);
  await cache.put(audioKey(id), new Response(blob, { headers: { 'Content-Type': 'audio/mpeg' } }));
}
export async function removeAudio(id) {
  const cache = await caches.open(AUDIO_CACHE);
  await cache.delete(audioKey(id));
}
