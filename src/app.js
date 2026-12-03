import { Catalog, Core, trackId } from './lib/catalog.js';
import { fetchAudio, fetchJson, fetchText } from './lib/network.js';
import { TrackPlayer } from './lib/player.js';
import { readState, writeState, savedAudio, saveAudio, removeAudio } from './lib/storage.js';

const $ = id => document.getElementById(id);
const audio = $('audio');
let catalog, tab = 'all', shown = 80, queue = [], installPrompt, toastTimer;
let favorites = new Set(), downloads = new Map(), saving = false;
const icons = name => './assets/ui.svg#' + name;
function icon(name) { const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg'); const use = document.createElementNS(svg.namespaceURI, 'use'); use.setAttribute('href', icons(name)); svg.setAttribute('aria-hidden', 'true'); svg.append(use); return svg; }
function toast(message) { $('toast').textContent = message; $('toast').hidden = false; clearTimeout(toastTimer); toastTimer = setTimeout(() => { $('toast').hidden = true; }, 4500); }
function remember(key, value) { return writeState(key, value).catch(() => { toast('Не удалось сохранить данные на устройстве. Проверь свободное место.'); }); }
function title(record) { return record.title || 'Трек ' + record.id; }
function time(value) { const seconds = Math.max(0, Math.floor(Number(value) || 0)); return Math.floor(seconds / 60) + ':' + String(seconds % 60).padStart(2, '0'); }

const player = new TrackPlayer(audio, async (record, signal) => {
  const saved = await savedAudio(record.id).catch(() => null);
  if (signal.aborted) throw new DOMException('Отменено', 'AbortError');
  return saved || fetchAudio(catalog.urls(record.id).length ? catalog.urls(record.id) : [record.url], { signal });
}, { changed: updatePlayer });

function updatePlayer() {
  const record = player.record;
  $('player').hidden = !record;
  if (!record) { if ('mediaSession' in navigator) { navigator.mediaSession.metadata = null; navigator.mediaSession.playbackState = 'none'; } render(); return; }
  $('now-title').textContent = title(record);
  $('now-artist').textContent = record.artists || 'Запись из каталога';
  $('player-status').textContent = player.status === 'loading' ? 'Загружаем полную версию…' : player.message;
  $('play').disabled = player.status === 'loading' || !player.url;
  $('play').setAttribute('aria-label', player.status === 'playing' ? 'Пауза' : 'Воспроизвести');
  $('play-icon').setAttribute('href', icons(player.status === 'playing' ? 'pause' : 'play'));
  $('save').disabled = saving || !('caches' in globalThis);
  const saved = downloads.has(record.id);
  $('save').setAttribute('aria-label', saved ? 'Удалить сохранённую копию' : 'Сохранить для прослушивания без сети');
  $('save-icon').setAttribute('href', icons(saved ? 'check' : 'download'));
  if ('mediaSession' in navigator && 'MediaMetadata' in globalThis) {
    navigator.mediaSession.metadata = new MediaMetadata({ title: title(record), artist: record.artists || '', album: 'Без купюр', artwork: [{ src: new URL('./assets/icon-512.png', location.href).href, sizes: '512x512', type: 'image/png' }] });
    navigator.mediaSession.playbackState = player.status === 'playing' ? 'playing' : 'paused';
  }
  render();
}

function render() {
  if (!catalog) return;
  const query = $('search').value;
  $('clear').hidden = !query;
  const records = new Map(catalog.records);
  for (const [id, record] of downloads) if (!records.has(id)) records.set(id, record);
  const exact = trackId(query);
  let matches = exact ? (records.has(exact) ? [records.get(exact)] : []) : query.trim() ? Core.searchIndex([...records.values()], query) : [...records.values()].sort((a, b) => title(a).localeCompare(title(b), 'ru'));
  if (tab === 'favorites') matches = matches.filter(x => favorites.has(x.id));
  if (tab === 'offline') matches = matches.filter(x => downloads.has(x.id));
  const fragment = document.createDocumentFragment();
  for (const [index, record] of matches.slice(0, shown).entries()) {
    const row = document.createElement('li'); row.className = 'track' + (player.record?.id === record.id ? ' active' : '');
    const button = document.createElement('button'); button.className = 'track-main'; button.setAttribute('aria-label', 'Воспроизвести: ' + title(record));
    const number = document.createElement('span'); number.className = 'track-number';
    if (player.record?.id === record.id) number.append(icon(player.status === 'playing' ? 'pause' : 'play')); else number.textContent = String(index + 1).padStart(2, '0');
    const meta = document.createElement('span'); meta.className = 'track-meta';
    const name = document.createElement('span'); name.className = 'track-title'; name.textContent = title(record);
    const artist = document.createElement('span'); artist.className = 'track-artist'; artist.textContent = record.artists || 'ID ' + record.id;
    meta.append(name, artist); button.append(number, meta);
    button.addEventListener('click', () => { queue = matches; if (player.record?.id === record.id && player.url) player.toggle(); else player.select(record); });
    row.append(button);
    if (downloads.has(record.id)) { const mark = icon('download'); mark.classList.add('downloaded-mark'); row.append(mark); }
    const favorite = document.createElement('button'); favorite.className = 'icon-button favorite'; favorite.setAttribute('aria-pressed', String(favorites.has(record.id))); favorite.setAttribute('aria-label', (favorites.has(record.id) ? 'Убрать из избранного: ' : 'В избранное: ') + title(record)); favorite.append(icon('heart'));
    favorite.addEventListener('click', () => { if (favorites.has(record.id)) favorites.delete(record.id); else favorites.add(record.id); remember('favorites', [...favorites]); render(); });
    row.append(favorite); fragment.append(row);
  }
  $('tracks').replaceChildren(fragment);
  $('count').textContent = matches.length.toLocaleString('ru') + ' в каталоге' + (query.trim() ? ' по запросу' : '');
  $('more').hidden = matches.length <= shown;
  $('empty').hidden = matches.length !== 0;
  $('empty-title').textContent = tab === 'offline' && !query ? 'Музыка будет рядом' : tab === 'favorites' && !query ? 'Собери свою коллекцию' : exact ? 'Этого трека пока нет в базе' : 'Ничего не найдено';
  $('empty-text').textContent = tab === 'offline' && !query ? 'Открой трек и нажми «Сохранить без сети» в плеере.' : tab === 'favorites' && !query ? 'Отмечай любимые записи сердечком рядом с названием.' : 'Попробуй другое название, исполнителя или ссылку на трек.';
}

async function refresh() {
  if (!catalog || $('refresh').disabled) return;
  $('refresh').disabled = true;
  $('catalog-status').textContent = 'Обновляем каталог…';
  try {
    const result = await catalog.refresh((url, type) => type === 'text' ? fetchText(url) : fetchJson(url));
    await remember('catalog', catalog.raw);
    $('catalog-status').textContent = result.loaded === result.total ? 'Каталог обновлён' : result.loaded ? 'Часть источников недоступна. Доступные записи сохранены.' : 'Не удалось обновить каталог. Показаны сохранённые записи.';
    render();
  } finally { $('refresh').disabled = false; }
}

function move(direction) {
  const index = queue.findIndex(x => x.id === player.record?.id);
  if (index < 0 || !queue.length) return;
  const next = index + direction;
  if (next >= 0 && next < queue.length) player.select(queue[next]);
}
function seekTo(position) { if (Number.isFinite(audio.duration) && audio.duration > 0) audio.currentTime = Math.max(0, Math.min(audio.duration, position)); }
function updatePosition() {
  const valid = Number.isFinite(audio.duration) && audio.duration > 0;
  $('seek').disabled = !valid; $('seek').value = valid ? String(Math.min(1000, Math.max(0, audio.currentTime / audio.duration * 1000))) : '0';
  $('elapsed').textContent = time(audio.currentTime); $('duration').textContent = time(valid ? audio.duration : 0);
  if (valid && 'mediaSession' in navigator && navigator.mediaSession.setPositionState) {
    try { navigator.mediaSession.setPositionState({ duration: audio.duration, position: Math.min(audio.duration, Math.max(0, audio.currentTime)), playbackRate: audio.playbackRate }); } catch { /* Optional platform capability. */ }
  }
}

async function toggleSaved() {
  if (!player.record || saving) return;
  const record = player.record;
  saving = true; updatePlayer();
  try {
    if (downloads.has(record.id)) { await removeAudio(record.id); downloads.delete(record.id); toast('Сохранённая копия удалена'); }
    else {
      toast('Сохраняем трек для прослушивания без сети…');
      const blob = await savedAudio(record.id) || await fetchAudio(catalog.urls(record.id).length ? catalog.urls(record.id) : [record.url]);
      await saveAudio(record.id, blob); downloads.set(record.id, record); toast('Трек сохранён на устройстве');
    }
    await remember('downloads', [...downloads.values()]);
  } catch { toast('Не удалось сохранить трек. Проверь соединение и свободное место.'); }
  finally { saving = false; updatePlayer(); }
}

$('search-form').addEventListener('submit', event => { event.preventDefault(); $('search').blur(); });
$('search').addEventListener('input', () => { shown = 80; render(); });
$('clear').addEventListener('click', () => { $('search').value = ''; shown = 80; render(); $('search').focus(); });
for (const button of document.querySelectorAll('[data-tab]')) button.addEventListener('click', () => { tab = button.dataset.tab; shown = 80; for (const other of document.querySelectorAll('[data-tab]')) other.setAttribute('aria-pressed', String(other === button)); render(); });
$('more').addEventListener('click', () => { shown += 80; render(); });
$('refresh').addEventListener('click', refresh);
$('play').addEventListener('click', () => player.toggle());
$('previous').addEventListener('click', () => move(-1)); $('next').addEventListener('click', () => move(1));
$('close-player').addEventListener('click', () => player.stop());
$('save').addEventListener('click', toggleSaved);
$('seek').addEventListener('input', () => seekTo(Number($('seek').value) / 1000 * audio.duration));
for (const event of ['timeupdate', 'loadedmetadata', 'durationchange', 'emptied']) audio.addEventListener(event, updatePosition);
audio.addEventListener('ended', () => { player.emit('paused'); move(1); });
audio.addEventListener('pause', () => { if (player.status === 'playing') player.emit('paused'); });
audio.addEventListener('playing', () => { if (player.url) player.emit('playing'); });
audio.addEventListener('error', () => { if (player.url) player.emit('error', 'Аудиофайл не удалось воспроизвести'); });
if ('mediaSession' in navigator) for (const [action, handler] of Object.entries({ play: () => player.resume(), pause: () => { audio.pause(); player.emit('paused'); }, previoustrack: () => move(-1), nexttrack: () => move(1), seekto: event => seekTo(event.seekTime) })) { try { navigator.mediaSession.setActionHandler(action, handler); } catch { /* Optional platform capability. */ } }
function connection() { $('connection').hidden = navigator.onLine; }
window.addEventListener('online', connection); window.addEventListener('offline', connection); connection();
window.addEventListener('beforeinstallprompt', event => { event.preventDefault(); installPrompt = event; $('install').hidden = false; });
$('install').addEventListener('click', async () => { if (!installPrompt) return; await installPrompt.prompt(); installPrompt = null; $('install').hidden = true; });
window.addEventListener('appinstalled', () => { $('install').hidden = true; });

async function boot() {
  const safeRead = key => readState(key).catch(() => undefined);
  const [extra, cached, liked, saved] = await Promise.all([fetch('./assets/supplemental.json').then(r => { if (!r.ok) throw new Error(); return r.json(); }), safeRead('catalog'), safeRead('favorites'), safeRead('downloads')]);
  catalog = new Catalog(extra, cached);
  favorites = new Set(Array.isArray(liked) ? liked.filter(x => /^\d{1,20}$/.test(x)) : []);
  if (Array.isArray(saved)) for (const record of saved) if (record && Core.id(record.id) === record.id && Core.audioUrl(record.url)) downloads.set(record.id, record);
  const params = new URLSearchParams(location.search);
  $('search').value = (params.get('url') || params.get('text') || params.get('title') || params.get('q') || '').slice(0, 2048);
  if (location.search) history.replaceState(null, '', location.pathname);
  render();
  if ('serviceWorker' in navigator) navigator.serviceWorker.register('./sw.js').catch(() => toast('Офлайн-режим пока недоступен. Проверь подключение.'));
  await refresh();
}
boot().catch(() => { $('catalog-status').textContent = 'Не удалось открыть каталог. Обнови страницу или проверь подключение.'; $('count').textContent = 'Каталог недоступен'; });
