/* Real Chromium, isolated profile, fixture catalogs/audio, no npm dependencies. */
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { access, readFile, mkdtemp, mkdir, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('../', import.meta.url));
const temporary = await mkdtemp(join(tmpdir(), 'pwa-browser-'));
const screenshots = join(process.env.RUNNER_TEMP || temporary, 'pwa-smoke-screenshots');
await mkdir(screenshots, { recursive: true });
const pause = ms => new Promise(resolve => setTimeout(resolve, ms));
async function until(check, label, timeout = 15000) {
  const deadline = Date.now() + timeout;
  while (Date.now() < deadline) { try { const value = await check(); if (value) return value; } catch (error) { if (error.fatal) throw error; } await pause(100); }
  throw new Error('Timed out: ' + label);
}
let browser, server, ws;
try {
  let chrome = process.env.CHROME_BIN;
  if (!chrome) for (const candidate of ['/usr/bin/chromium', '/usr/bin/google-chrome', '/usr/bin/chromium-browser']) { try { await access(candidate); chrome = candidate; break; } catch { /* Try the next installed browser. */ } }
  if (!chrome) throw new Error('Chromium/Chrome is required for the browser smoke test');
  server = spawn(process.execPath, ['scripts/serve.mjs'], { cwd: root, env: { ...process.env, PORT: '0', PWA_BASE_PATH: '/demo/' }, stdio: ['ignore', 'pipe', 'pipe'] });
  let serverLog = '', serverError = ''; server.stdout.on('data', bytes => { serverLog += bytes; });
  server.stderr.on('data', bytes => { serverError = (serverError + bytes).slice(-4000); });
  const url = await until(() => {
    if (server.exitCode !== null) throw Object.assign(new Error('Preview server exited: ' + serverError), { fatal: true });
    return /Preview: (http:\/\/[^\s]+)/.exec(serverLog)?.[1];
  }, 'preview server');
  let browserLog = '';
  browser = spawn(chrome, ['--headless=new', '--no-sandbox', '--disable-dev-shm-usage', '--disable-background-networking', '--no-first-run', '--no-default-browser-check', '--autoplay-policy=no-user-gesture-required', '--remote-debugging-port=0', '--user-data-dir=' + join(temporary, 'profile'), 'about:blank'], { stdio: ['ignore', 'ignore', 'pipe'] });
  browser.stderr.on('data', bytes => { browserLog = (browserLog + bytes).slice(-8000); });
  const port = await until(async () => {
    if (browser.exitCode !== null) throw Object.assign(new Error(browserLog), { fatal: true });
    return (await readFile(join(temporary, 'profile/DevToolsActivePort'), 'utf8')).split('\n')[0];
  }, 'Chromium launch').catch(error => { throw new Error(error.message + '\n' + browserLog); });
  const targets = await (await fetch('http://127.0.0.1:' + port + '/json/list')).json();
  ws = new WebSocket(targets.find(target => target.type === 'page').webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { ws.addEventListener('open', resolve, { once: true }); ws.addEventListener('error', reject, { once: true }); });
  let sequence = 0;
  const pending = new Map(), listeners = new Map(), errors = [];
  ws.addEventListener('message', event => {
    const message = JSON.parse(event.data);
    if (message.id) { const entry = pending.get(message.id); if (!entry) return; pending.delete(message.id); clearTimeout(entry.timer); if (message.error) entry.reject(new Error(JSON.stringify(message.error))); else entry.resolve(message.result); }
    else for (const handler of listeners.get(message.method) || []) handler(message.params);
  });
  function command(method, params = {}) {
    return new Promise((resolve, reject) => {
      const id = ++sequence;
      const timer = setTimeout(() => { pending.delete(id); reject(new Error('CDP timeout: ' + method)); }, 20000);
      pending.set(id, { resolve, reject, timer }); ws.send(JSON.stringify({ id, method, params }));
    });
  }
  function on(name, handler) { if (!listeners.has(name)) listeners.set(name, []); listeners.get(name).push(handler); }
  async function evaluate(expression) {
    const result = await command('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
    if (result.exceptionDetails) throw new Error(result.exceptionDetails.text + ': ' + result.exceptionDetails.exception?.description);
    return result.result.value;
  }
  await command('Page.enable'); await command('Runtime.enable'); await command('Network.enable');
  on('Runtime.exceptionThrown', event => errors.push(event.exceptionDetails.exception?.description || event.exceptionDetails.text));
  const mp3 = await readFile(join(root, 'test/fixtures/silence.mp3'));
  const records = {
    '424242': { title: 'Тестовая запись', artists: ['Тестовый исполнитель'] },
    '434343': { title: '<img src=x onerror="window.__injected=1">', artists: ['Проверка текста'] }
  };
  on('Fetch.requestPaused', async event => {
    let body, type = 'application/json';
    if (event.request.url.endsWith('/list.json')) body = JSON.stringify({ tracks: { '474747': 'https://raw.githubusercontent.com/Hazzz895/FckCensorData/refs/heads/main/tracks/474747' } });
    else if (event.request.url.endsWith('/list_v2.json')) body = JSON.stringify({ sources: [{ tracks: records, tracksStorages: [{ urlTemplate: 'https://raw.githubusercontent.com/fcensor-data/FkCensorData_01/refs/heads/main/tracks/%%', trackIds: Object.keys(records) }] }] });
    else if (event.request.url.endsWith('/catalog.json')) body = JSON.stringify({ schemaVersion: 1, version: '1.0.0', count: 0, tracks: [] });
    else if (event.request.url.endsWith('/README.md')) { body = '| [Архивная запись](https://music.yandex.ru/track/474747) | [Исполнитель](https://music.yandex.ru/artist/1) |'; type = 'text/plain'; }
    else if (/\/tracks\/424242$/.test(event.request.url)) { body = mp3; type = 'audio/mpeg'; }
    else { await command('Fetch.failRequest', { requestId: event.requestId, errorReason: 'Failed' }); return; }
    await command('Fetch.fulfillRequest', { requestId: event.requestId, responseCode: 200, responseHeaders: [{ name: 'Content-Type', value: type }, { name: 'Access-Control-Allow-Origin', value: '*' }], body: Buffer.from(body).toString('base64') });
  });
  await command('Fetch.enable', { patterns: [{ urlPattern: 'https://raw.githubusercontent.com/*' }] });
  await command('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true });
  await command('Page.navigate', { url });
  await until(() => evaluate("document.getElementById('catalog-status')?.textContent === 'Каталог обновлён'"), 'catalog fixture refresh');
  assert.equal(await evaluate('document.querySelectorAll(".track").length >= 35'), true);
  assert.equal(await evaluate('Boolean(window.__injected)'), false);
  assert.equal(await evaluate('document.querySelectorAll(".track img").length'), 0);
  await evaluate("document.getElementById('search').value='Тестовая запись';document.getElementById('search').dispatchEvent(new Event('input'))");
  assert.equal(await evaluate('document.querySelectorAll(".track").length'), 1);
  await evaluate('document.querySelector(".favorite").click()');
  await until(() => evaluate("import('./lib/storage.js').then(s=>s.readState('favorites')).then(ids=>ids.includes('424242'))"), 'favorite persistence');
  await evaluate('document.querySelector(".track-main").click()');
  await until(() => evaluate("document.getElementById('audio').currentTime > 0 && !document.getElementById('audio').paused"), 'fixture MP3 playback');
  await evaluate("document.getElementById('play').click();document.getElementById('save').click()");
  await until(() => evaluate("import('./lib/storage.js').then(s=>s.readState('downloads')).then(records=>records?.some(r=>r.id==='424242'))"), 'offline MP3 saving');
  await command('Page.navigate', { url: url + '?text=' + encodeURIComponent('https://music.yandex.ru/album/55/track/424242') });
  await until(() => evaluate("document.getElementById('search')?.value.includes('/track/424242') && document.querySelectorAll('.track').length === 1"), 'share target link');
  assert.equal(await evaluate('document.querySelector(".favorite").getAttribute("aria-pressed")'), 'true');
  const manifest = await command('Page.getAppManifest');
  assert.equal(manifest.errors.filter(error => error.critical).length, 0);
  const parsedManifest = JSON.parse(manifest.data);
  assert.equal(new URL(parsedManifest.start_url, manifest.url).href, url);
  await until(() => evaluate('Boolean(navigator.serviceWorker.controller)'), 'service worker activation');
  await command('Fetch.disable');
  await command('Network.emulateNetworkConditions', { offline: true, latency: 0, downloadThroughput: 0, uploadThroughput: 0 });
  await command('Page.reload');
  await until(() => evaluate("document.querySelector('[data-tab=offline]') && document.getElementById('catalog-status').textContent.includes('сохранённые')"), 'offline app shell and cached catalog');
  await evaluate("document.querySelector('[data-tab=offline]').click()");
  assert.equal(await evaluate('document.querySelectorAll(".track").length'), 1);
  await evaluate('document.querySelector(".track-main").click()');
  await until(() => evaluate("document.getElementById('audio').currentTime > 0 && !document.getElementById('audio').paused"), 'offline MP3 playback');
  await evaluate("document.getElementById('play').click()");
  assert.equal(await evaluate('document.documentElement.scrollWidth <= innerWidth'), true, 'mobile layout must fit the viewport');
  const mobile = await command('Page.captureScreenshot', { format: 'png' });
  await writeFile(join(screenshots, 'mobile.png'), Buffer.from(mobile.data, 'base64'));
  await command('Emulation.setDeviceMetricsOverride', { width: 1280, height: 1000, deviceScaleFactor: 1, mobile: false });
  const desktop = await command('Page.captureScreenshot', { format: 'png' });
  await writeFile(join(screenshots, 'desktop.png'), Buffer.from(desktop.data, 'base64'));
  assert.deepEqual(errors, []);
  console.log('Browser smoke: catalog, safe text, search, favorites, share link, manifest, MP3 playback, offline reload/playback, mobile layout: OK');
  console.log('Screenshots: ' + screenshots);
  // Keep screenshots, but never keep the browser profile or any test state.
  if (!process.env.RUNNER_TEMP) {
    const retained = await mkdtemp(join(tmpdir(), 'pwa-screenshots-'));
    for (const name of ['mobile.png', 'desktop.png']) await writeFile(join(retained, name), await readFile(join(screenshots, name)));
    console.log('Retained screenshots: ' + retained);
  }
} finally {
  ws?.close();
  const stop = async process => { if (!process || process.exitCode !== null) return; process.kill('SIGTERM'); await Promise.race([new Promise(resolve => process.once('exit', resolve)), pause(1500)]); if (process.exitCode === null) { process.kill('SIGKILL'); await new Promise(resolve => process.once('exit', resolve)); } };
  await stop(browser); await stop(server);
  await rm(temporary, { recursive: true, force: true });
}
