import { cp, mkdir, rm, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { iconPng } from './icons.mjs';

const root = fileURLToPath(new URL('../', import.meta.url));
const distDir = join(root, 'dist');
const assetsWwwDir = join(root, 'android/app/src/main/assets/www');
const resDir = join(root, 'android/app/src/main/res');

await rm(assetsWwwDir, { recursive: true, force: true });
await mkdir(assetsWwwDir, { recursive: true });
await cp(distDir, assetsWwwDir, { recursive: true });

const densities = [
  ['mipmap-mdpi', 48],
  ['mipmap-hdpi', 72],
  ['mipmap-xhdpi', 96],
  ['mipmap-xxhdpi', 144],
  ['mipmap-xxxhdpi', 192]
];

for (const [folder, size] of densities) {
  const dir = join(resDir, folder);
  await mkdir(dir, { recursive: true });
  const png = iconPng(size);
  await writeFile(join(dir, 'ic_launcher.png'), png);
  await writeFile(join(dir, 'ic_launcher_round.png'), png);
}

console.log('Prepared Android www assets and mipmap launcher icons.');
