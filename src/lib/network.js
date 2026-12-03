import { Core } from './catalog.js';

export async function fetchBytes(url, { signal, limit = 2 * 1024 * 1024, timeout = 15000, fetcher = fetch } = {}) {
  if (!Core.allowedUrl(url)) throw new Error('Источник не поддерживается');
  const controller = new AbortController();
  const abort = () => controller.abort();
  if (signal?.aborted) throw new DOMException('Отменено', 'AbortError');
  signal?.addEventListener('abort', abort, { once: true });
  const timer = setTimeout(abort, timeout);
  let reader;
  try {
    const response = await fetcher(url, { signal: controller.signal, credentials: 'omit', referrerPolicy: 'no-referrer', redirect: 'error' });
    if (!response.ok || response.url !== url || !response.body) throw new Error('Источник недоступен');
    if (Number(response.headers.get('content-length')) > limit) throw new Error('Файл слишком большой');
    reader = response.body.getReader();
    const chunks = [];
    let length = 0;
    for (;;) {
      const { value, done } = await reader.read();
      if (done) break;
      length += value.byteLength;
      if (length > limit) { await reader.cancel(); throw new Error('Файл слишком большой'); }
      chunks.push(value);
    }
    const bytes = new Uint8Array(length);
    let offset = 0;
    for (const chunk of chunks) { bytes.set(chunk, offset); offset += chunk.length; }
    return bytes;
  } finally {
    reader?.releaseLock();
    clearTimeout(timer);
    signal?.removeEventListener('abort', abort);
  }
}

export async function fetchJson(url, options) {
  return JSON.parse(new TextDecoder().decode(await fetchBytes(url, options)));
}

export async function fetchText(url, options) {
  return new TextDecoder().decode(await fetchBytes(url, options));
}

export async function fetchAudio(urls, options = {}) {
  let last;
  for (const url of urls) {
    if (!Core.audioUrl(url)) continue;
    try {
      const bytes = await fetchBytes(url, { ...options, limit: 24 * 1024 * 1024, timeout: 20000 });
      if (bytes.length < 128 || !Core.audioType(bytes)) throw new Error('Источник вернул неподдерживаемый аудиофайл');
      return new Blob([bytes], { type: 'audio/mpeg' });
    } catch (error) {
      if (options.signal?.aborted) throw error;
      last = error;
    }
  }
  throw last || new Error('Для этого трека нет доступной замены');
}
