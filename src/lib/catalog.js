import '../vendor/core.js';

export const Core = globalThis.FKBrowserCore;
const RAW = 'https://raw.githubusercontent.com/';
export const SOURCES = [
  { key: 'legacy', url: RAW + 'Hazzz895/FckCensorData/refs/heads/main/list.json', parse: Core.catalog },
  { key: 'v2', url: RAW + 'fcensor-data/FkCensorData/refs/heads/main/list_v2.json', parse: Core.v2Catalog },
  { key: 'own', url: RAW + 'Iakovyt/Yandex-Music-UnCensored-Data/refs/heads/main/catalog.json', parse: Core.projectCatalog },
  { key: 'legacyNames', url: RAW + 'Hazzz895/FckCensorData/refs/heads/main/README.md', type: 'text', parse: Core.markdownNames },
  { key: 'v2Names', url: RAW + 'fcensor-data/FkCensorData/refs/heads/main/README.md', type: 'text', parse: Core.markdownNames }
];

export function trackId(input) {
  const text = String(input || '').trim();
  if (/^\d{1,20}$/.test(text)) return text;
  // Share intents may contain a title followed by the actual link.
  for (const token of text.match(/https:\/\/[^\s<>"']+/g) || []) {
    try {
      const url = new URL(token);
      if (!/^music\.yandex\.(ru|com|kz|by|uz)$/.test(url.hostname) || url.username || url.password || url.port) continue;
      const match = /^\/(?:album\/\d+\/)?track\/(\d{1,20})\/?$/.exec(url.pathname);
      if (match) return match[1];
    } catch { /* Treat malformed links as a search query. */ }
  }
  return '';
}

export class Catalog {
  constructor(supplemental = [], saved = {}) {
    this.extra = Core.supplementalCatalog(supplemental);
    this.raw = {};
    this.maps = new Map();
    for (const source of SOURCES) {
      const entry = saved?.[source.key];
      if (!entry || !Number.isFinite(entry.updated)) continue;
      try {
        this.maps.set(source.key, source.parse(entry.data));
        this.raw[source.key] = entry;
      } catch { /* Invalid cached records do not enter the catalog. */ }
    }
    this.rebuild();
  }

  rebuild() {
    const names = new Map([...(this.maps.get('legacyNames') || []), ...(this.maps.get('v2Names') || [])]);
    this.fallback = Core.mergeCatalog(this.maps.get('legacy') || new Map(), this.maps.get('v2') || new Map(), names, this.extra);
    this.records = new Map(this.fallback);
    for (const [id, record] of this.maps.get('own') || []) this.records.set(id, record);
  }

  async refresh(loadJson) {
    const results = await Promise.allSettled(SOURCES.map(async source => {
      const data = await loadJson(source.url, source.type || 'json');
      const parsed = source.parse(data);
      if (source.key !== 'own' && !parsed.size) throw new Error('Пустой каталог');
      this.maps.set(source.key, parsed);
      this.raw[source.key] = { data, updated: Date.now() };
      return source.key;
    }));
    this.rebuild();
    return { loaded: results.filter(x => x.status === 'fulfilled').length, total: SOURCES.length };
  }

  urls(id) {
    const urls = [this.records.get(id)?.url, this.fallback.get(id)?.url, this.maps.get('legacy')?.get(id)];
    return [...new Set(urls)].filter(url => typeof url === 'string' && Core.audioUrl(url));
  }

  search(query) {
    const exact = trackId(query);
    if (exact) return this.records.has(exact) ? [this.records.get(exact)] : [];
    if (!query.trim()) return [...this.records.values()].sort((a, b) => (a.title || a.id).localeCompare(b.title || b.id, 'ru'));
    return Core.searchIndex([...this.records.values()], query);
  }
}
