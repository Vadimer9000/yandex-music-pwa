import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFile, mkdtemp, rm, readdir, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { spawn, spawnSync } from 'node:child_process';
import { once } from 'node:events';
import { runInNewContext } from 'node:vm';
import { Catalog, SOURCES, trackId } from '../src/lib/catalog.js';
import { fetchBytes, fetchAudio } from '../src/lib/network.js';
import { TrackPlayer } from '../src/lib/player.js';
import { stopChild } from '../scripts/process.mjs';

const legacyUrl = 'https://raw.githubusercontent.com/Hazzz895/FckCensorData/refs/heads/main/tracks/123';
const legacy = { tracks: { '123': legacyUrl } };
const v2Url = 'https://raw.githubusercontent.com/fcensor-data/FkCensorData_01/refs/heads/main/tracks/123';
const v2 = { sources: [{ tracks: { '123': { title: 'Ёлки', artists: ['Исполнитель'] } }, tracksStorages: [{ urlTemplate: v2Url.replace(/123$/, '%%'), trackIds: ['123'] }] }] };
const emptyOwn = { schemaVersion: 1, version: '1.0.0', count: 0, tracks: [] };
const supplementalSource = await readFile(new URL('../src/vendor/supplemental.js', import.meta.url), 'utf8');
const supplemental = JSON.parse(supplementalSource.slice(supplementalSource.indexOf('['), supplementalSource.lastIndexOf(']') + 1));
const deferred = () => { let resolve, reject; const promise = new Promise((yes, no) => { resolve = yes; reject = no; }); return { promise, resolve, reject }; };

test('shared Yandex links resolve exact IDs and reject lookalike domains', () => {
  assert.equal(trackId('123'), '123');
  assert.equal(trackId('Мой трек https://music.yandex.ru/album/55/track/123?utm=share'), '123');
  assert.equal(trackId('https://music.yandex.kz/track/123'), '123');
  for (const input of ['https://music.yandex.ru.evil.com/track/123', 'https://music.yandex.ru@evil.com/track/123', 'https://evil.com/track/123', 'https://music.yandex.ru:444/track/123', 'https://music.yandex.ru/album/123']) assert.equal(trackId(input), '');
});

test('bundled catalog bootstraps offline and searches IDs without metadata', () => {
  const catalog = new Catalog(supplemental);
  assert.equal(catalog.records.size, 33);
  const record = [...catalog.records.values()].find(x => !x.title);
  assert.equal(catalog.search(record.id)[0].id, record.id);
  assert.equal(catalog.search('https://music.yandex.ru/track/' + record.id)[0].id, record.id);
});

test('partial refresh retains cached sources and preserves audio fallback order', async () => {
  const catalog = new Catalog([], { legacy: { data: legacy, updated: 1 }, v2: { data: v2, updated: 1 } });
  const result = await catalog.refresh(async url => { if (url === SOURCES[2].url) return emptyOwn; throw new Error('offline'); });
  assert.equal(result.loaded, 1);
  assert.equal(catalog.search('елки')[0].id, '123');
  assert.deepEqual(catalog.urls('123'), [v2Url, legacyUrl]);
  assert.equal(new Catalog([], catalog.raw).records.get('123').title, 'Ёлки');
});

test('invalid refresh does not replace a usable cached catalog', async () => {
  const catalog = new Catalog([], { legacy: { data: legacy, updated: 1 } });
  await catalog.refresh(async () => ({}));
  assert.equal(catalog.records.get('123').url, legacyUrl);
  assert.equal(new Catalog([], { own: { data: { tracks: [{ url: 'https://evil.com' }] }, updated: 1 } }).records.size, 0);
});

test('legacy README metadata makes ID-only recordings searchable by title', async () => {
  const catalog = new Catalog([], { legacy: { data: legacy, updated: 1 } });
  const markdown = '| [Полная версия](https://music.yandex.ru/track/123) | [Артист](https://music.yandex.ru/artist/1) |';
  await catalog.refresh(async (url, type) => { if (type === 'text') return markdown; throw new Error('offline'); });
  assert.equal(catalog.search('полная версия')[0].id, '123');
  assert.equal(new Catalog([], catalog.raw).search('Артист')[0].id, '123');
});

function response(url, bytes, headers = {}) {
  const result = new Response(bytes, { headers });
  Object.defineProperty(result, 'url', { value: url });
  return result;
}
test('stream size limit works even without Content-Length', async () => {
  let cancelled = false;
  const stream = new ReadableStream({ pull(controller) { controller.enqueue(new Uint8Array(5)); }, cancel() { cancelled = true; } });
  await assert.rejects(fetchBytes(legacyUrl, { limit: 4, fetcher: async () => response(legacyUrl, stream) }), /слишком большой/);
  assert.equal(cancelled, true);
});

test('audio loading rejects HTML and tries the next allowed source', async () => {
  const calls = [];
  const mp3 = new Uint8Array(128); mp3.set([73, 68, 51]);
  const blob = await fetchAudio([legacyUrl, v2Url], { fetcher: async url => { calls.push(url); return response(url, url === legacyUrl ? new TextEncoder().encode('<html>error</html>') : mp3); } });
  assert.deepEqual(calls, [legacyUrl, v2Url]);
  assert.equal(blob.type, 'audio/mpeg');
});

test('cancellation aborts network work instead of trying further sources', async () => {
  const controller = new AbortController(); let calls = 0;
  const pending = fetchAudio([legacyUrl, v2Url], { signal: controller.signal, fetcher: async (url, options) => { calls++; return new Promise((resolve, reject) => options.signal.addEventListener('abort', () => reject(new DOMException('aborted', 'AbortError')), { once: true })); } });
  controller.abort();
  await assert.rejects(pending, { name: 'AbortError' });
  assert.equal(calls, 1);
});

function fakeAudio() { return { paused: true, src: '', play() { this.paused = false; return Promise.resolve(); }, pause() { this.paused = true; }, load() {}, removeAttribute() { this.src = ''; } }; }
test('late download from a previous track cannot replace the current track', async () => {
  const first = deferred(), second = deferred(), signals = [], created = [], revoked = [];
  const player = new TrackPlayer(fakeAudio(), (record, signal) => { signals.push(signal); return record.id === '1' ? first.promise : second.promise; }, { createURL: blob => { created.push(blob); return 'blob:' + created.length; }, revokeURL: url => revoked.push(url) });
  const a = player.select({ id: '1' }); const b = player.select({ id: '2' });
  second.resolve('second'); await b; first.resolve('first'); await a;
  assert.equal(signals[0].aborted, true); assert.equal(player.record.id, '2'); assert.deepEqual(created, ['second']);
  player.stop(); assert.deepEqual(revoked, ['blob:1']); assert.equal(player.audio.src, '');
});

test('stopping a pending track prevents it from starting later', async () => {
  const pending = deferred(); let urls = 0;
  const player = new TrackPlayer(fakeAudio(), () => pending.promise, { createURL: () => { urls++; }, revokeURL() {} });
  const task = player.select({ id: '1' }); player.stop(); pending.resolve(new Blob()); await task;
  assert.equal(urls, 0); assert.equal(player.status, 'idle');
});

test('autoplay denial leaves a ready track that can be started by another tap', async () => {
  const audio = fakeAudio(); let attempts = 0;
  audio.play = async () => { if (++attempts === 1) throw new DOMException('gesture required', 'NotAllowedError'); audio.paused = false; };
  const player = new TrackPlayer(audio, async () => new Blob(), { createURL: () => 'blob:ready', revokeURL() {} });
  await player.select({ id: '1' }); assert.equal(player.status, 'ready');
  await player.toggle(); assert.equal(player.status, 'playing');
});

test('build works under a Pages subpath and worker cleanup preserves saved audio', async () => {
  const temp = await mkdtemp(join(tmpdir(), 'pwa-build-test-'));
  try {
    const out = join(temp, 'site');
    const result = spawnSync(process.execPath, ['scripts/build.mjs'], { env: { ...process.env, PWA_OUT_DIR: out }, encoding: 'utf8' });
    assert.equal(result.status, 0, result.stderr);
    const manifest = JSON.parse(await readFile(join(out, 'manifest.webmanifest'), 'utf8'));
    assert.equal(new URL(manifest.start_url, 'https://example.github.io/music/manifest.webmanifest').href, 'https://example.github.io/music/');
    for (const icon of manifest.icons) {
      const bytes = await readFile(join(out, icon.src)); assert.equal(bytes.subarray(1, 4).toString(), 'PNG');
      assert.equal(bytes.readUInt32BE(16), Number(icon.sizes.split('x')[0]));
    }
    const worker = await readFile(join(out, 'sw.js'), 'utf8');
    assert.equal(worker.includes('./.nojekyll'), false);
    assert.equal(worker.includes('./.pwa-build'), false);
    const events = new Map(), deleted = [];
    runInNewContext(worker, { URL, self: { registration: { scope: 'https://example.github.io/music/' }, clients: { claim: async () => {} }, addEventListener: (name, listener) => events.set(name, listener) }, caches: { keys: async () => ['uncensored-shell:/music/:old', 'uncensored-user-audio-v1:/music/', 'uncensored-shell:/other/:old'], delete: async name => deleted.push(name) } });
    let finished; events.get('activate')({ waitUntil: promise => { finished = promise; } }); await finished;
    assert.deepEqual(deleted, ['uncensored-shell:/music/:old']);
    const before = await readFile(join(out, 'sw.js'), 'utf8');
    await writeFile(join(out, 'stale.txt'), 'old output');
    const rebuild = spawnSync(process.execPath, ['scripts/build.mjs'], { env: { ...process.env, PWA_OUT_DIR: out }, encoding: 'utf8' });
    assert.equal(rebuild.status, 0, rebuild.stderr);
    assert.equal((await readdir(out)).includes('stale.txt'), false);
    assert.equal(await readFile(join(out, 'sw.js'), 'utf8'), before);
  } finally { await rm(temp, { recursive: true, force: true }); }
});

test('browser test process cleanup handles children terminated by signals', async () => {
  const child = spawn(process.execPath, ['-e', "console.log('ready');setInterval(()=>{},1000)"], { stdio: ['ignore', 'pipe', 'ignore'] });
  try {
    await once(child.stdout, 'data');
    await stopChild(child);
    assert.equal(child.signalCode, 'SIGTERM');
    await stopChild(child); // An already reaped child must not wait for a second exit.
  } finally { await stopChild(child); }
});

test('browser test process cleanup kills a child that ignores SIGTERM', async () => {
  const child = spawn(process.execPath, ['-e', "process.on('SIGTERM',()=>{});console.log('ready');setInterval(()=>{},1000)"], { stdio: ['ignore', 'pipe', 'ignore'] });
  try {
    await once(child.stdout, 'data');
    await stopChild(child);
    assert.equal(child.signalCode, 'SIGKILL');
  } finally { await stopChild(child); }
});
