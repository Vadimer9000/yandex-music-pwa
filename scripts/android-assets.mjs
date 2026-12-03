import { mkdir, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { iconPng } from './icons.mjs';

const root = fileURLToPath(new URL('../', import.meta.url));
const resDir = join(root, 'android/app/src/main/res');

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

console.log('Prepared Android mipmap launcher icons.');
