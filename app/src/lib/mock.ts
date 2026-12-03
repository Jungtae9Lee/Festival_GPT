// 목업 모드: API 키 없이도 앱 전체를 시연할 수 있게 하는 가짜 받아쓰기·일기·사진 고르기.
import type { Diary, Length, PhotoStats, Tone } from './types';

export const SAMPLE_TRANSCRIPTS = [
  '오늘 저녁 먹고 아들이랑 보드게임을 했는데 세 판을 다 졌어. 아들이 이겼다고 방방 뛰는 게 너무 웃겨서 나도 같이 웃었어. 내일은 꼭 이기고 싶다.',
  '퇴근하고 나오니까 비가 그쳐 있었어. 편의점에서 붕어빵 아이스크림 하나 사서 걸어왔어. 공기가 차가워서 좋았어.',
  '점심에 회사 사람들이랑 새로 생긴 국숫집에 갔는데 줄이 엄청 길었어. 기다린 보람이 있게 국물이 진했어.',
];

export function mockTranscript(seed = Date.now()): string {
  return SAMPLE_TRANSCRIPTS[Math.abs(seed) % SAMPLE_TRANSCRIPTS.length];
}

/** 일기 글에 쓰면 안 되는 상투어 (서버 프롬프트와 같은 목록) */
export const BANNED = ['소중한 하루', '행복한 시간이었다', '하루였다', '뜻깊은', '잊지 못할'];

const JONG_SS = 20; // 종성 ㅆ

function hasJong(ch: string, jong: number): boolean {
  const c = ch.charCodeAt(0) - 0xac00;
  return c >= 0 && c < 11172 && c % 28 === jong;
}

/** 말투 바꾸기: "졌어" → "졌다" / "졌어요" (규칙 기반이라 대충 맞는 수준) */
export function toTone(sentence: string, tone: Tone): string {
  let s = sentence.trim().replace(/[.!?~…]+$/, '');
  if (!s) return s;
  s = s.replace(/요$/, '');
  const chars = [...s];
  const last = chars[chars.length - 1];
  const prev = chars[chars.length - 2] ?? '';
  const pastEnding = (last === '어' || last === '아') && hasJong(prev, JONG_SS);
  if (tone === 'haeta') {
    if (pastEnding) chars[chars.length - 1] = '다';
    else if (last === '야') chars[chars.length - 1] = '이다';
    s = chars.join('');
    return s + '.';
  }
  if (pastEnding) {
    chars[chars.length - 1] = '어요';
  } else if (last === '다' && hasJong(prev, JONG_SS)) {
    chars[chars.length - 1] = '어요';
  } else if (!/[요다]$/.test(s)) {
    return s + '.';
  }
  return chars.join('') + '.';
}

export function splitSentences(text: string): string[] {
  return text
    .replace(/\s+/g, ' ')
    .split(/(?<=[.!?。])\s+|(?<=(?:었어|았어|였어|했어|었다|았다|였다|했다|어요|에요|거든|싶다))\s+/)
    .map((s) => s.trim())
    .filter((s) => s.length > 1);
}

const FILLER = /^(음+|어+|그+|아+|그니까|그래서|근데|그리고|오늘은?|있잖아)\s+/;

function cleanSentence(s: string): string {
  let out = s;
  for (let i = 0; i < 3; i++) out = out.replace(FILLER, '');
  return out.replace(/\s*(너무|진짜|엄청)\s+/g, ' ').trim();
}

const LIMIT: Record<Length, number> = { short: 2, normal: 4, long: 8 };

/** 카드 위 한두 문장. 32자 안팎, 최대 40자, 어절 단위로 자른다. */
export function pickOverlay(sentences: string[]): string {
  const candidates = sentences.filter((s) => s.length >= 6);
  const pool = candidates.length ? candidates : sentences;
  // 가장 구체적인 장면 ≈ 숫자나 사람 호칭이 들어간 문장, 없으면 마지막에서 두 번째(마무리 다짐보다 장면일 확률이 높다)
  const concrete = pool.find((s) => /\d|[한두세네]\s?(판|번|개|잔)|아들|딸|엄마|아빠|친구|남편|아내|동생/.test(s));
  let pick = concrete ?? pool[Math.max(0, pool.length - 2)] ?? '';
  // 긴 문장은 "~했는데 / ~해서 / ~고" 뒤의 마지막 절만 남긴다: "보드게임을 했는데 세 판을 다 졌다." → "세 판을 다 졌다."
  if (pick.length > 22) {
    const parts = pick.split(/(?<=는데|어서|아서|해서|워서|겨서|고)\s+/);
    const tail = parts[parts.length - 1];
    if (parts.length > 1 && tail.length >= 6) pick = tail;
  }
  if (pick.length > 40) {
    const words = pick.split(' ');
    let acc = '';
    for (const w of words) {
      if ((acc + ' ' + w).trim().length > 32) break;
      acc = (acc + ' ' + w).trim();
    }
    pick = acc.replace(/[,.]$/, '') + '.';
  }
  return pick;
}

function pickTitle(sentences: string[]): string {
  const first = sentences[0] ?? '';
  const noun = first.match(/([가-힣]{2,6})(을|를|에서|에)\s/);
  if (noun) return noun[1];
  return first.split(' ').slice(0, 2).join(' ').replace(/[.,]$/, '').slice(0, 10) || '오늘';
}

const PEOPLE = ['아들', '딸', '엄마', '아빠', '남편', '아내', '친구', '동생', '언니', '오빠', '형', '누나', '팀장님', '회사 사람들'];

export interface MockDiaryResult extends Diary {
  people: string[];
  mood: string;
}

export function mockDiary(transcript: string, tone: Tone = 'haeta', length: Length = 'normal'): MockDiaryResult {
  const sentences = splitSentences(transcript)
    .map(cleanSentence)
    .filter(Boolean)
    .map((s) => toTone(s, tone))
    .filter((s) => !BANNED.some((b) => s.includes(b)));
  const kept = sentences.slice(0, LIMIT[length]);
  const body = kept.join(' ');
  return {
    title: pickTitle(kept),
    body,
    overlay: pickOverlay(kept),
    people: PEOPLE.filter((p) => transcript.includes(p)),
    mood: /웃|좋았|재밌|신났/.test(transcript) ? '즐거움' : /힘들|피곤|지쳤/.test(transcript) ? '지침' : '',
  };
}

export interface PickCandidate {
  id: string;
  isToday: boolean;
  stats: PhotoStats;
}

export interface PickResult {
  index: number;
  reason: string;
}

/** 규칙 기반 사진 고르기: 오늘 찍은 사진 중 가장 또렷하고 색이 살아 있는 사진 */
export function mockPick(candidates: PickCandidate[]): PickResult {
  if (candidates.length === 0) return { index: -1, reason: '' };
  const todayCount = candidates.filter((c) => c.isToday).length;
  let best = 0;
  let bestScore = -Infinity;
  candidates.forEach((c, i) => {
    // 오늘 사진 가산점, 글 놓을 자리(아래가 단순함)가 있으면 조금 더
    const score = c.stats.vivid + (c.isToday ? 0.5 : 0) + (1 - c.stats.bottomComplexity) * 0.15;
    if (score > bestScore) {
      bestScore = score;
      best = i;
    }
  });
  const n = candidates.length;
  const reason =
    n === 1
      ? '고른 사진 한 장으로 만들었어요'
      : todayCount > 0 && candidates[best].isToday
        ? `사진 ${n}장 중 오늘 찍은 가장 또렷한 사진을 골랐어요`
        : `사진 ${n}장 중 색이 가장 또렷한 사진을 골랐어요`;
  return { index: best, reason };
}
