import { deflateSync } from 'node:zlib';

function crc(bytes) {
  let value = 0xffffffff;
  for (const byte of bytes) { value ^= byte; for (let i = 0; i < 8; i++) value = value & 1 ? 0xedb88320 ^ (value >>> 1) : value >>> 1; }
  return (value ^ 0xffffffff) >>> 0;
}
function chunk(type, data) {
  const label = Buffer.from(type), size = Buffer.alloc(4), check = Buffer.alloc(4);
  size.writeUInt32BE(data.length); check.writeUInt32BE(crc(Buffer.concat([label, data])));
  return Buffer.concat([size, label, data, check]);
}
export function iconPng(size) {
  const row = size * 4 + 1, bytes = Buffer.alloc(row * size);
  for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
    const radius = Math.hypot(x + .5 - size / 2, y + .5 - size / 2) / size;
    let color = [184, 66, 34];
    if (radius < .324) color = [34, 40, 31];
    if (Math.abs(radius - .279) < .004 || Math.abs(radius - .242) < .004) color = [75, 80, 68];
    if (radius < .148) color = [245, 242, 235];
    if (radius < .031) color = [184, 66, 34];
    const offset = y * row + 1 + x * 4;
    bytes.set([...color, 255], offset);
  }
  const header = Buffer.alloc(13); header.writeUInt32BE(size, 0); header.writeUInt32BE(size, 4); header[8] = 8; header[9] = 6;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', header), chunk('IDAT', deflateSync(bytes)), chunk('IEND', Buffer.alloc(0))]);
}
