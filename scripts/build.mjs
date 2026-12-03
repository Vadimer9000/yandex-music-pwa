import { mkdir, readFile, writeFile, cp, readdir, rm } from 'node:fs/promises';
import { resolve, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { createHash } from 'node:crypto';
import { iconPng } from './icons.mjs';

const root = fileURLToPath(new URL('../', import.meta.url));
const src = join(root, 'src');
const out = resolve(process.env.PWA_OUT_DIR || join(root, 'dist'));
if (out === root.replace(/\/$/, '') || out === src || out.startsWith(src + '/')) throw new Error('Output must be a separate build directory');
await mkdir(out, { recursive: true });
const existing = await readdir(out);
if (existing.length) {
  if (await readFile(join(out, '.pwa-build'), 'utf8').catch(() => '') !== 'yandex-music-uncensored-pwa') throw new Error('Refusing to overwrite a directory not created by this build');
  for (const name of existing) await rm(join(out, name), { recursive: true, force: true });
}
await writeFile(join(out, '.pwa-build'), 'yandex-music-uncensored-pwa');
for (const name of ['index.html', 'style.css', 'app.js', 'manifest.webmanifest', 'assets', 'lib']) await cp(join(src, name), join(out, name), { recursive: true });
await mkdir(join(out, 'vendor'), { recursive: true });
await cp(join(src, 'vendor/core.js'), join(out, 'vendor/core.js'));
const supplementalSource = await readFile(join(src, 'vendor/supplemental.js'), 'utf8');
const supplemental = JSON.parse(supplementalSource.slice(supplementalSource.indexOf('['), supplementalSource.lastIndexOf(']') + 1));
await writeFile(join(out, 'assets/supplemental.json'), JSON.stringify(supplemental));
for (const [name, size] of [['icon-192.png', 192], ['icon-512.png', 512], ['icon-maskable.png', 512]]) await writeFile(join(out, 'assets', name), iconPng(size));
await writeFile(join(out, '.nojekyll'), '');

async function inventory(directory, prefix = '') {
  const files = [];
  for (const entry of await readdir(directory, { withFileTypes: true })) {
    const name = prefix + entry.name;
    if (entry.isDirectory()) files.push(...await inventory(join(directory, entry.name), name + '/'));
    else if (name !== 'sw.js' && !entry.name.startsWith('.')) files.push(name);
  }
  return files.sort();
}
const files = await inventory(out);
const hash = createHash('sha256');
for (const name of files) { hash.update(name); hash.update(await readFile(join(out, name))); }
const version = hash.digest('hex').slice(0, 16);
const worker = (await readFile(join(src, 'sw.js'), 'utf8')).replace('__BUILD_ID__', version).replace('__APP_SHELL__', JSON.stringify(files.map(x => './' + x)));
await writeFile(join(out, 'sw.js'), worker);
console.log(`Built ${files.length + 1} files (${version}) in ${out}`);
