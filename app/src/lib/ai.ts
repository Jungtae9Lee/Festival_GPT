// AI 호출. 서버(api/)에 키가 있으면 OpenAI, 없거나 실패하면 목업으로 조용히 대체한다.
import { mockDiary, mockPick, mockTranscript, type MockDiaryResult } from './mock';
import { blobToDataUrl } from './image';
import type { Length, Photo, Point, Tone } from './types';

export type AiMode = 'ai' | 'mock';

let forceMock = false;
let healthy: Promise<boolean> | null = null;

export function setForceMock(v: boolean) {
  forceMock = v;
}

export function serverHasKey(): Promise<boolean> {
  // GitHub Pages 정적 빌드(--mode pages)에는 서버 함수가 없다 → 요청하지 않고 바로 목업.
  if (import.meta.env.MODE === 'pages') return Promise.resolve(false);
  healthy ??= fetch('/api/health', { signal: AbortSignal.timeout(2500) })
    .then((r) => (r.ok ? r.json() : { ai: false }))
    .then((j: { ai?: boolean }) => Boolean(j.ai))
    .catch(() => false);
  return healthy;
}

export async function currentMode(): Promise<AiMode> {
  if (forceMock) return 'mock';
  return (await serverHasKey()) ? 'ai' : 'mock';
}

const wait = (ms: number) => new Promise((r) => setTimeout(r, ms));

async function post<T>(path: string, body: BodyInit, json = true): Promise<T> {
  const res = await fetch(path, {
    method: 'POST',
    body,
    headers: json ? { 'content-type': 'application/json' } : undefined,
    signal: AbortSignal.timeout(45000),
  });
  if (!res.ok) throw new Error(`${path} ${res.status}`);
  return res.json() as Promise<T>;
}

export interface Transcribed {
  text: string;
  source: AiMode;
}

/** 받아쓰기. 목업이면 브라우저 실시간 자막(있으면)이나 예시 문장을 쓴다. */
export async function transcribe(audio: Blob | null, liveText: string): Promise<Transcribed> {
  if (audio && (await currentMode()) === 'ai') {
    try {
      const fd = new FormData();
      const ext = audio.type.includes('mp4') ? 'mp4' : audio.type.includes('ogg') ? 'ogg' : 'webm';
      fd.append('audio', audio, `voice.${ext}`);
      const r = await post<{ text: string }>('/api/transcribe', fd, false);
      if (r.text.trim()) return { text: r.text.trim(), source: 'ai' };
    } catch (e) {
      console.warn('[ai] 받아쓰기 실패, 목업으로 대체', e);
    }
  }
  await wait(700);
  return { text: liveText.trim() || mockTranscript(), source: 'mock' };
}

export interface Generated extends MockDiaryResult {
  source: AiMode;
}

export async function writeDiary(transcript: string, tone: Tone, length: Length): Promise<Generated> {
  if ((await currentMode()) === 'ai') {
    try {
      const r = await post<Partial<MockDiaryResult>>('/api/diary', JSON.stringify({ transcript, tone, length }));
      if (r.body && r.overlay) {
        return {
          title: r.title ?? '',
          body: r.body,
          overlay: r.overlay,
          people: Array.isArray(r.people) ? r.people : [],
          mood: r.mood ?? '',
          source: 'ai',
        };
      }
    } catch (e) {
      console.warn('[ai] 일기 생성 실패, 목업으로 대체', e);
    }
  }
  await wait(900);
  return { ...mockDiary(transcript, tone, length), source: 'mock' };
}

export interface Picked {
  index: number;
  reason: string;
  focus?: Point;
  captions?: string[];
  source: AiMode;
}

export async function pickPhoto(diaryBody: string, photos: Photo[], todayIds: Set<string>): Promise<Picked> {
  if (photos.length === 0) return { index: -1, reason: '', source: 'mock' };
  if (photos.length > 1 && (await currentMode()) === 'ai') {
    try {
      const urls = await Promise.all(photos.slice(0, 8).map((p) => blobToDataUrl(p.thumb)));
      const r = await post<{ index: number; reason: string; focus?: Point; captions?: string[] }>(
        '/api/pick-photo',
        JSON.stringify({ diary: diaryBody, photos: urls }),
      );
      if (Number.isInteger(r.index) && r.index >= 0 && r.index < photos.length) {
        return { ...r, source: 'ai' };
      }
    } catch (e) {
      console.warn('[ai] 사진 고르기 실패, 규칙으로 대체', e);
    }
  }
  await wait(600);
  const m = mockPick(photos.map((p) => ({ id: p.id, isToday: todayIds.has(p.id), stats: p.stats })));
  return { ...m, source: 'mock' };
}
