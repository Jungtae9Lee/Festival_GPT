// 사진 처리: EXIF 촬영일, 리사이즈, 레이아웃용 밝기·복잡도·피사체 위치 계산. 전부 기기 안에서 한다.
import exifr from 'exifr';
import type { Photo, PhotoStats, Point } from './types';
import { uid } from './db';

async function readTakenAt(file: File): Promise<string | undefined> {
  try {
    // ArrayBuffer로 넘기면 다른 realm(iframe 등)에서 온 File도 문제없이 읽는다
    const tags = await exifr.parse(await file.slice(0, 256 * 1024).arrayBuffer(), ['DateTimeOriginal', 'CreateDate']);
    const d: unknown = tags?.DateTimeOriginal ?? tags?.CreateDate;
    if (d instanceof Date && !Number.isNaN(d.getTime())) return d.toISOString();
  } catch {
    /* EXIF 없음 */
  }
  return undefined;
}

function canvas(w: number, h: number) {
  const c = document.createElement('canvas');
  c.width = w;
  c.height = h;
  return c;
}

function toBlob(c: HTMLCanvasElement, quality = 0.86): Promise<Blob> {
  return new Promise((res, rej) => c.toBlob((b) => (b ? res(b) : rej(new Error('toBlob'))), 'image/jpeg', quality));
}

async function decode(file: Blob): Promise<ImageBitmap> {
  try {
    return await createImageBitmap(file, { imageOrientation: 'from-image' });
  } catch {
    // 일부 브라우저는 옵션을 모른다
    const url = URL.createObjectURL(file);
    try {
      const img = new Image();
      img.src = url;
      await img.decode();
      return await createImageBitmap(img);
    } finally {
      URL.revokeObjectURL(url);
    }
  }
}

function scaled(bmp: ImageBitmap, maxSide: number) {
  const s = Math.min(1, maxSide / Math.max(bmp.width, bmp.height));
  const w = Math.max(1, Math.round(bmp.width * s));
  const h = Math.max(1, Math.round(bmp.height * s));
  const c = canvas(w, h);
  c.getContext('2d')!.drawImage(bmp, 0, 0, w, h);
  return c;
}

/** 작은 회색조 이미지로 위·아래 1/3의 밝기와 복잡도(경계 밀도), 피사체 위치를 추정한다. */
export function analyzePixels(data: Uint8ClampedArray, w: number, h: number): PhotoStats {
  const lum = new Float32Array(w * h);
  let sat = 0;
  for (let i = 0; i < w * h; i++) {
    const r = data[i * 4] / 255;
    const g = data[i * 4 + 1] / 255;
    const b = data[i * 4 + 2] / 255;
    lum[i] = 0.2126 * r + 0.7152 * g + 0.0722 * b;
    sat += Math.max(r, g, b) - Math.min(r, g, b);
  }
  const grad = new Float32Array(w * h);
  for (let y = 1; y < h - 1; y++)
    for (let x = 1; x < w - 1; x++) {
      const i = y * w + x;
      grad[i] = Math.abs(lum[i + 1] - lum[i - 1]) + Math.abs(lum[i + w] - lum[i - w]);
    }

  const region = (y0: number, y1: number) => {
    let l = 0;
    let g = 0;
    let n = 0;
    for (let y = Math.floor(y0 * h); y < Math.ceil(y1 * h); y++)
      for (let x = 0; x < w; x++) {
        l += lum[y * w + x];
        g += grad[y * w + x];
        n++;
      }
    return { luma: l / n, complexity: Math.min(1, g / n / 0.18) };
  };

  // 피사체: 경계가 몰린 곳 + 가운데 가중치
  let fx = 0;
  let fy = 0;
  let fw = 0;
  let total = 0;
  for (let y = 0; y < h; y++)
    for (let x = 0; x < w; x++) {
      const g = grad[y * w + x];
      total += g;
      const cx = x / w - 0.5;
      const cy = y / h - 0.5;
      const wgt = g * g * (1.2 - Math.hypot(cx, cy));
      fx += (x / w) * wgt;
      fy += (y / h) * wgt;
      fw += wgt;
    }
  const focus: Point = fw > 0 ? { x: fx / fw, y: fy / fw } : { x: 0.5, y: 0.45 };
  const top = region(0, 1 / 3);
  const bottom = region(2 / 3, 1);
  const sharp = Math.min(1, total / (w * h) / 0.12);
  const colorful = Math.min(1, sat / (w * h) / 0.35);
  return {
    topLuma: top.luma,
    topComplexity: top.complexity,
    bottomLuma: bottom.luma,
    bottomComplexity: bottom.complexity,
    focus,
    vivid: sharp * 0.6 + colorful * 0.4,
  };
}

export async function processFile(file: File): Promise<Photo> {
  const [takenAt, bmp] = await Promise.all([readTakenAt(file), decode(file)]);
  const big = scaled(bmp, 1440);
  const small = scaled(bmp, 480);
  // 카드 칸(세로로 조금 긴 직사각형) 기준으로 분석하면 좋겠지만, 원본 전체로 해도 차이는 작다
  const tiny = scaled(bmp, 64);
  const px = tiny.getContext('2d')!.getImageData(0, 0, tiny.width, tiny.height);
  const stats = analyzePixels(px.data, tiny.width, tiny.height);
  const photo: Photo = {
    id: uid(),
    name: file.name,
    blob: await toBlob(big),
    thumb: await toBlob(small, 0.8),
    width: big.width,
    height: big.height,
    takenAt,
    stats,
  };
  bmp.close();
  return photo;
}

export function blobToDataUrl(b: Blob): Promise<string> {
  return new Promise((res, rej) => {
    const r = new FileReader();
    r.onload = () => res(String(r.result));
    r.onerror = () => rej(r.error);
    r.readAsDataURL(b);
  });
}

const urlCache = new WeakMap<Blob, string>();
/** Blob → object URL (같은 Blob이면 재사용) */
export function blobUrl(b: Blob): string {
  let u = urlCache.get(b);
  if (!u) {
    u = URL.createObjectURL(b);
    urlCache.set(b, u);
  }
  return u;
}
