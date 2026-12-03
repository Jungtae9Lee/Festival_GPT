// 일기 카드를 1080×1350 이미지로 그린다. 화면의 PrintCard와 같은 비율(CARD, CARD_TYPE)을 쓴다.
// 카드 안쪽은 라이트/다크와 상관없이 늘 같은 색이다.
import { CARD, focusPosition } from './layout';
import { AI_NOTE, CARD_TYPE, FAMILY } from './fonts';
import { stampText } from './date';
import type { Entry, Photo } from './types';

const W = 1080;
const H = Math.round(W * CARD.ratio);
const u = W / 100;

const C = { print: '#FBFAF7', blankPaper: '#F3EEE3', ink: '#1E1C19', ink3: '#6E695F', stamp: '#D9541E' };

function wrap(ctx: CanvasRenderingContext2D, text: string, maxW: number): string[] {
  const lines: string[] = [];
  for (const para of text.split('\n')) {
    let cur = '';
    for (const word of para.split(/\s+/).filter(Boolean)) {
      const next = cur ? `${cur} ${word}` : word;
      if (ctx.measureText(next).width <= maxW) {
        cur = next;
        continue;
      }
      if (cur) lines.push(cur);
      cur = word;
      while (ctx.measureText(cur).width > maxW && cur.length > 1) {
        let i = cur.length - 1;
        while (i > 1 && ctx.measureText(cur.slice(0, i)).width > maxW) i--;
        lines.push(cur.slice(0, i));
        cur = cur.slice(i);
      }
    }
    lines.push(cur);
  }
  return lines.filter((l, i) => l || i < lines.length - 1);
}

function clampLines(ctx: CanvasRenderingContext2D, lines: string[], max: number, maxW: number): string[] {
  if (lines.length <= max) return lines;
  const out = lines.slice(0, max);
  let last = out[max - 1];
  while (last.length > 1 && ctx.measureText(last + '…').width > maxW) last = last.slice(0, -1);
  out[max - 1] = last + '…';
  return out;
}

function drawSpaced(ctx: CanvasRenderingContext2D, text: string, x: number, y: number, spacing: number, alignRight: boolean) {
  const widths = [...text].map((ch) => ctx.measureText(ch).width);
  const total = widths.reduce((a, b) => a + b, 0) + spacing * (widths.length - 1);
  let cx = alignRight ? x - total : x;
  ctx.textAlign = 'left';
  [...text].forEach((ch, i) => {
    ctx.fillText(ch, cx, y);
    cx += widths[i] + spacing;
  });
}

function drawStamp(ctx: CanvasRenderingContext2D, date: string, x: number, y: number, alignRight: boolean) {
  const size = CARD.stampFont * u;
  ctx.save();
  ctx.font = `600 ${size}px ${FAMILY.gothic}`;
  ctx.fillStyle = C.stamp;
  ctx.textBaseline = 'alphabetic';
  ctx.shadowColor = 'rgba(217,84,30,.6)';
  ctx.shadowBlur = (1 * W) / 335;
  drawSpaced(ctx, stampText(date), x, y, size * 0.12, alignRight);
  ctx.restore();
}

function drawCover(ctx: CanvasRenderingContext2D, img: ImageBitmap, x: number, y: number, w: number, h: number, pos: string) {
  const [px, py] = pos.split(' ').map((v) => parseFloat(v) / 100);
  const s = Math.max(w / img.width, h / img.height);
  const sw = w / s;
  const sh = h / s;
  const sx = (img.width - sw) * px;
  const sy = (img.height - sh) * py;
  ctx.drawImage(img, sx, sy, sw, sh, x, y, w, h);
}

async function ensureFonts(entry: Entry) {
  if (!document.fonts) return;
  const t = CARD_TYPE[entry.layout.kind][entry.font];
  const text = entry.diary.overlay + AI_NOTE + "'0123456789";
  await Promise.all([
    document.fonts.load(`${t.weight} ${Math.round(t.size * u)}px ${FAMILY[entry.font]}`, text),
    document.fonts.load(`600 ${Math.round(CARD.stampFont * u)}px ${FAMILY.gothic}`, "'0123456789"),
    document.fonts.load(`500 ${Math.round(2.7 * u)}px ${FAMILY.gothic}`, AI_NOTE),
  ]).catch(() => {});
}

export async function renderCard(entry: Entry, photo?: Photo): Promise<Blob> {
  await ensureFonts(entry);
  const c = document.createElement('canvas');
  c.width = W;
  c.height = H;
  const ctx = c.getContext('2d')!;
  const pad = CARD.pad * u;
  const footer = CARD.footer * u;
  const innerW = W - pad * 2;
  const kind = photo ? entry.layout.kind : 'blank';
  const t = CARD_TYPE[kind][entry.font];
  const fontSize = t.size * u;
  const lh = fontSize * t.lh;

  ctx.fillStyle = C.print;
  ctx.fillRect(0, 0, W, H);

  if (kind === 'blank') {
    const bh = H - pad - footer;
    ctx.fillStyle = C.blankPaper;
    ctx.fillRect(pad, pad, innerW, bh);
    drawStamp(ctx, entry.date, pad + 5 * u, pad + 5 * u + CARD.stampFont * u, false);
    ctx.font = `${t.weight} ${fontSize}px ${FAMILY[entry.font]}`;
    ctx.fillStyle = C.ink;
    ctx.textBaseline = 'middle';
    ctx.textAlign = 'left';
    const lines = clampLines(ctx, wrap(ctx, entry.diary.overlay, innerW - 12 * u), 7, innerW - 12 * u);
    lines.forEach((l, i) => ctx.fillText(l, pad + 6 * u, pad + 14 * u + lh * (i + 0.5)));
  } else if (photo) {
    const img = await createImageBitmap(photo.blob);
    const pos = focusPosition(photo.aiFocus ?? photo.stats.focus);
    const ph = kind === 'margin' ? innerW : H - pad - footer;
    drawCover(ctx, img, pad, pad, innerW, ph, pos);
    img.close();

    if (kind === 'overlay') {
      const s = entry.layout.scrim || 0.58;
      const top = entry.layout.textPos === 'top';
      const g = top ? ctx.createLinearGradient(0, pad, 0, pad + ph) : ctx.createLinearGradient(0, pad + ph, 0, pad);
      g.addColorStop(0, `rgba(0,0,0,${s})`);
      g.addColorStop(0.28, `rgba(0,0,0,${(s * 0.48).toFixed(3)})`);
      g.addColorStop(0.46, 'rgba(0,0,0,0)');
      g.addColorStop(1, 'rgba(0,0,0,0)');
      ctx.fillStyle = g;
      ctx.fillRect(pad, pad, innerW, ph);

      ctx.font = `${t.weight} ${fontSize}px ${FAMILY[entry.font]}`;
      ctx.fillStyle = '#FFFFFF';
      ctx.textBaseline = 'middle';
      ctx.textAlign = 'left';
      const side = CARD.overlaySide * u;
      const lines = clampLines(ctx, wrap(ctx, entry.diary.overlay, innerW - side * 2), CARD.overlayMaxLines, innerW - side * 2);
      const y0 = top ? pad + side : pad + ph - CARD.overlayBottom * u - lines.length * lh;
      lines.forEach((l, i) => ctx.fillText(l, pad + side, y0 + lh * (i + 0.5)));
    } else {
      ctx.font = `${t.weight} ${fontSize}px ${FAMILY[entry.font]}`;
      ctx.fillStyle = C.ink;
      ctx.textBaseline = 'middle';
      ctx.textAlign = 'left';
      const mw = innerW - 2 * u;
      const lines = clampLines(ctx, wrap(ctx, entry.diary.overlay, mw), CARD.marginMaxLines, mw);
      lines.forEach((l, i) => ctx.fillText(l, pad + u, pad + ph + CARD.memoTop * u + lh * (i + 0.5)));
    }
    drawStamp(ctx, entry.date, pad + innerW - 4 * u, pad + ph - 3.5 * u, true);
  }

  ctx.font = `500 ${2.7 * u}px ${FAMILY.gothic}`;
  ctx.fillStyle = C.ink3;
  ctx.textBaseline = 'middle';
  ctx.textAlign = 'left';
  ctx.fillText(AI_NOTE, pad + 0.6 * u, H - footer / 2);

  return new Promise((res, rej) => c.toBlob((b) => (b ? res(b) : rej(new Error('toBlob'))), 'image/jpeg', 0.92));
}

/** Web Share API로 공유하고, 안 되면 파일로 내려받는다. */
export async function shareCard(entry: Entry, photo?: Photo): Promise<'shared' | 'downloaded' | 'cancelled'> {
  const blob = await renderCard(entry, photo);
  const file = new File([blob], `malhanjang-${entry.date}.jpg`, { type: 'image/jpeg' });
  const nav = navigator as Navigator & { canShare?: (d: ShareData) => boolean };
  if (nav.share && nav.canShare?.({ files: [file] })) {
    try {
      await nav.share({ files: [file], title: entry.diary.title || '오늘의 한 장' });
      return 'shared';
    } catch (e) {
      if ((e as Error).name === 'AbortError') return 'cancelled';
    }
  }
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = file.name;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 4000);
  return 'downloaded';
}
