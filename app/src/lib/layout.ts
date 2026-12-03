import type { CardLayout, PhotoStats, Point } from './types';

/** 카드 폭 대비 비율 (cqw 단위와 같다). 화면 렌더링과 이미지 내보내기가 같은 값을 쓴다. */
export const CARD = {
  ratio: 1.25, // 4:5
  pad: 3.5,
  footer: 6.5,
  memoTop: 2.4,
  overlayFont: 6.1,
  overlaySide: 5,
  overlayBottom: 9,
  stampFont: 3.7,
  overlayMaxLines: 2,
  marginMaxLines: 3,
} as const;

/** 한 줄에 들어가는 대략의 글자 폭 단위 (한글 1, 공백 .3, 그 밖 .55) */
const OVERLAY_LINE_UNITS = (100 - CARD.pad * 2 - CARD.overlaySide * 2) / (CARD.overlayFont * 0.98);

function charUnits(ch: string): number {
  if (ch === ' ') return 0.3;
  if (/[ᄀ-ᇿ㄰-㆏가-힯]/.test(ch)) return 1;
  return 0.55;
}

/** 어절 단위(keep-all)로 줄바꿈했을 때 몇 줄이 되는지 추정한다. */
export function estimateLines(text: string, lineUnits = OVERLAY_LINE_UNITS): number {
  let lines = 0;
  for (const para of text.split('\n')) {
    let cur = 0;
    lines += 1;
    for (const word of para.split(/\s+/).filter(Boolean)) {
      const w = [...word].reduce((s, c) => s + charUnits(c), 0);
      const add = cur === 0 ? w : w + 0.3;
      if (cur > 0 && cur + add > lineUnits) {
        lines += 1;
        cur = w;
      } else cur += add;
      while (cur > lineUnits) {
        lines += 1;
        cur -= lineUnits;
      }
    }
  }
  return lines;
}

export interface LayoutInput {
  hasPhoto: boolean;
  stats?: PhotoStats;
  focus?: Point; // 비전 모델이 준 피사체 위치가 있으면 우선
  overlayText: string;
}

const COMPLEX = 0.5;
const FOCUS_LOW = 0.62;
const BRIGHT = 0.45;
const TOO_BRIGHT = 0.72;

/**
 * DESIGN.md 3장 규칙. 레이아웃은 GPT가 아니라 이 함수가 고른다.
 * - 사진 없음 → blank
 * - 글이 2줄을 넘음 → margin
 * - 아래 1/3이 단순하고 피사체가 0.62보다 위 → overlay(아래 글)
 * - 피사체가 아래쪽이면 위 1/3이 단순할 때 overlay(위 글)
 * - 글 자리 밝기 > .45 → scrim .70, 그래도 너무 밝으면 margin
 * - 나머지 → margin
 */
export function chooseLayout(input: LayoutInput): CardLayout {
  if (!input.hasPhoto || !input.stats) return { kind: 'blank', textPos: 'top', scrim: 0 };
  const s = input.stats;
  const focus = input.focus ?? s.focus;
  const margin: CardLayout = { kind: 'margin', textPos: 'bottom', scrim: 0 };

  if (estimateLines(input.overlayText) > CARD.overlayMaxLines) return margin;

  let textPos: 'top' | 'bottom' | null = null;
  if (s.bottomComplexity <= COMPLEX && focus.y <= FOCUS_LOW) textPos = 'bottom';
  else if (focus.y > FOCUS_LOW && s.topComplexity <= COMPLEX) textPos = 'top';
  if (!textPos) return margin;

  const luma = textPos === 'bottom' ? s.bottomLuma : s.topLuma;
  if (luma > TOO_BRIGHT) return margin;
  return { kind: 'overlay', textPos, scrim: luma > BRIGHT ? 0.7 : 0.58 };
}

/** 사진을 카드 칸에 꽉 채울 때 피사체가 잘리지 않도록 하는 object-position (%) */
export function focusPosition(focus: Point | undefined): string {
  const f = focus ?? { x: 0.5, y: 0.5 };
  const clamp = (v: number) => Math.round(Math.min(1, Math.max(0, v)) * 100);
  return `${clamp(f.x)}% ${clamp(f.y)}%`;
}
