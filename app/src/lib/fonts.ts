import type { FontKey, LayoutKind } from './types';

export const FAMILY: Record<FontKey, string> = {
  serif: '"Gowun Batang", "Nanum Myeongjo", serif',
  hand: '"Nanum Pen Script", cursive',
  gothic: '"Pretendard Variable", Pretendard, -apple-system, sans-serif',
};

export const FONT_LABEL: Record<FontKey, string> = { serif: '바탕', hand: '손글씨', gothic: '고딕' };

/** 카드 위 글 크기 (cqw = 카드 폭의 %) */
export const CARD_TYPE: Record<LayoutKind, Record<FontKey, { size: number; lh: number; weight: number }>> = {
  overlay: {
    serif: { size: 6.1, lh: 1.5, weight: 700 },
    hand: { size: 8.4, lh: 1.15, weight: 400 },
    gothic: { size: 5.6, lh: 1.45, weight: 600 },
  },
  margin: {
    serif: { size: 4.3, lh: 1.5, weight: 400 },
    hand: { size: 6.2, lh: 1.05, weight: 400 },
    gothic: { size: 4.2, lh: 1.5, weight: 500 },
  },
  blank: {
    serif: { size: 6.8, lh: 1.55, weight: 700 },
    hand: { size: 9.4, lh: 1.2, weight: 400 },
    gothic: { size: 6.2, lh: 1.5, weight: 600 },
  },
};

export const AI_NOTE = '말한 내용을 AI가 다듬었어요';
