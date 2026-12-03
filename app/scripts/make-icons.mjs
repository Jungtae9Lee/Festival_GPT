// 앱 아이콘: 종이색 바탕 위 인화 카드 한 장 + 주황 날짜 각인. 사각형만 써서 의존성 없이 PNG를 만든다.
import { deflateSync } from 'node:zlib';
import { writeFileSync } from 'node:fs';

const C = { paper: [246, 243, 236], print: [251, 250, 247], rule: [216, 209, 193], ink: [43, 40, 36], warm: [92, 74, 56], stamp: [217, 84, 30] };
// 512 기준 좌표 [x, y, w, h, color]
const SHAPES = [
  [120, 88, 272, 340, 'rule'],
  [122, 90, 268, 336, 'print'],
  [140, 108, 232, 262, 'ink'],
  [140, 300, 232, 70, 'warm'],
  [292, 340, 12, 12, 'stamp'],
  [312, 340, 12, 12, 'stamp'],
  [332, 340, 12, 12, 'stamp'],
];

function png(size) {
  const s = size / 512;
  const px = Buffer.alloc(size * size * 3);
  for (let i = 0; i < size * size; i++) px.set(C.paper, i * 3);
  for (const [x, y, w, h, c] of SHAPES) {
    for (let yy = Math.round(y * s); yy < Math.round((y + h) * s); yy++)
      for (let xx = Math.round(x * s); xx < Math.round((x + w) * s); xx++) px.set(C[c], (yy * size + xx) * 3);
  }
  const raw = Buffer.alloc((size * 3 + 1) * size);
  for (let y = 0; y < size; y++) px.copy(raw, y * (size * 3 + 1) + 1, y * size * 3, (y + 1) * size * 3);
  const crcTable = Array.from({ length: 256 }, (_, n) => {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    return c >>> 0;
  });
  const crc = (b) => {
    let c = 0xffffffff;
    for (const x of b) c = crcTable[(c ^ x) & 255] ^ (c >>> 8);
    return (c ^ 0xffffffff) >>> 0;
  };
  const chunk = (type, data) => {
    const len = Buffer.alloc(4);
    len.writeUInt32BE(data.length);
    const td = Buffer.concat([Buffer.from(type), data]);
    const c = Buffer.alloc(4);
    c.writeUInt32BE(crc(td));
    return Buffer.concat([len, td, c]);
  };
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(size, 0);
  ihdr.writeUInt32BE(size, 4);
  ihdr[8] = 8;
  ihdr[9] = 2;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]);
}

writeFileSync('public/icon-192.png', png(192));
writeFileSync('public/icon-512.png', png(512));
writeFileSync('public/apple-touch-icon.png', png(180));
const hex = (c) => '#' + C[c].map((v) => v.toString(16).padStart(2, '0')).join('');
writeFileSync(
  'public/icon.svg',
  `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512"><rect width="512" height="512" rx="96" fill="${hex('paper')}"/>` +
    SHAPES.map(([x, y, w, h, c]) => `<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="${hex(c)}"/>`).join('') +
    '</svg>\n',
);
console.log('icons written');
