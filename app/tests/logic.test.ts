import { describe, expect, it } from 'vitest';
import { excludedNotice, sortTray } from '../src/lib/photoSort';
import { chooseLayout, estimateLines } from '../src/lib/layout';
import { BANNED, mockDiary, mockPick, toTone } from '../src/lib/mock';
import { monthCells, stampText } from '../src/lib/date';
import type { PhotoStats } from '../src/lib/types';

const at = (s: string) => new Date(s).toISOString();

describe('sortTray (EXIF 정렬)', () => {
  const photos = [
    { id: 'y1', takenAt: at('2026-12-02T18:00:00'), order: 0 },
    { id: 't1', takenAt: at('2026-12-03T09:00:00'), order: 1 },
    { id: 'n1', order: 2 },
    { id: 't2', takenAt: at('2026-12-03T20:30:00'), order: 3 },
    { id: 'o1', takenAt: at('2026-11-29T12:00:00'), order: 4 },
  ];

  it('오늘 사진을 최신순으로 맨 위에, 날짜 모르는 사진 다음, 다른 날은 뺀다', () => {
    const items = sortTray(photos, '2026-12-03');
    expect(items.map((i) => i.photo.id)).toEqual(['t2', 't1', 'n1', 'y1', 'o1']);
    expect(items.map((i) => i.included)).toEqual([true, true, true, false, false]);
    expect(items[3].label).toBe('어제');
    expect(items[4].label).toBe('11월 29일');
  });

  it('오늘 사진이 하나도 없으면 전부 넣는다', () => {
    const items = sortTray([photos[0], photos[4]], '2026-12-03');
    expect(items.every((i) => i.included)).toBe(true);
  });

  it('뺀 사진 안내 문구', () => {
    expect(excludedNotice(sortTray([photos[0], photos[1]], '2026-12-03'))).toBe(
      '어제 찍은 사진 1장은 뺐어요. 다시 누르면 넣을 수 있어요.',
    );
    expect(excludedNotice(sortTray([photos[1]], '2026-12-03'))).toBeNull();
  });
});

const stats = (o: Partial<PhotoStats>): PhotoStats => ({
  topLuma: 0.3,
  topComplexity: 0.3,
  bottomLuma: 0.3,
  bottomComplexity: 0.3,
  focus: { x: 0.5, y: 0.4 },
  vivid: 0.5,
  ...o,
});

describe('chooseLayout (카드 레이아웃 규칙)', () => {
  const short = '세 판 내리 졌다. 그래도 웃었다.';

  it('사진이 없으면 blank', () => {
    expect(chooseLayout({ hasPhoto: false, overlayText: short }).kind).toBe('blank');
  });

  it('아래가 단순하고 피사체가 위면 overlay 아래 글', () => {
    expect(chooseLayout({ hasPhoto: true, stats: stats({}), overlayText: short })).toEqual({
      kind: 'overlay',
      textPos: 'bottom',
      scrim: 0.58,
    });
  });

  it('피사체가 아래쪽이면 글을 위로', () => {
    const l = chooseLayout({ hasPhoto: true, stats: stats({ focus: { x: 0.5, y: 0.8 } }), overlayText: short });
    expect(l.kind).toBe('overlay');
    expect(l.textPos).toBe('top');
  });

  it('아래가 복잡하면 margin', () => {
    expect(chooseLayout({ hasPhoto: true, stats: stats({ bottomComplexity: 0.8 }), overlayText: short }).kind).toBe('margin');
  });

  it('글 자리가 밝으면 scrim을 진하게, 너무 밝으면 margin', () => {
    expect(chooseLayout({ hasPhoto: true, stats: stats({ bottomLuma: 0.6 }), overlayText: short }).scrim).toBe(0.7);
    expect(chooseLayout({ hasPhoto: true, stats: stats({ bottomLuma: 0.9 }), overlayText: short }).kind).toBe('margin');
  });

  it('글이 2줄을 넘으면 margin', () => {
    const long = '야근하고 나오니 비가 그쳐 있었다. 편의점에서 붕어빵 아이스크림 하나를 사서 천천히 걸어왔다.';
    expect(estimateLines(long)).toBeGreaterThan(2);
    expect(chooseLayout({ hasPhoto: true, stats: stats({}), overlayText: long }).kind).toBe('margin');
  });

  it('비전 모델 focus가 있으면 그걸 쓴다', () => {
    const l = chooseLayout({ hasPhoto: true, stats: stats({}), focus: { x: 0.5, y: 0.9 }, overlayText: short });
    expect(l.textPos).toBe('top');
  });
});

describe('목업 모드', () => {
  const t = '음 오늘 저녁 먹고 아들이랑 보드게임을 했는데 세 판을 다 졌어. 아들이 이겼다고 방방 뛰는 게 너무 웃겨서 나도 같이 웃었어.';

  it('말투를 바꾼다', () => {
    expect(toTone('세 판을 다 졌어', 'haeta')).toBe('세 판을 다 졌다.');
    expect(toTone('같이 웃었어요', 'haeta')).toBe('같이 웃었다.');
    expect(toTone('세 판을 다 졌어', 'haeyo')).toBe('세 판을 다 졌어요.');
  });

  it('일기 글: 상투어 없음, 사람 추출, 카드 글 40자 이하', () => {
    const d = mockDiary(t);
    expect(d.body).toContain('졌다.');
    expect(d.body).not.toMatch(/^음/);
    expect(BANNED.some((b) => d.body.includes(b))).toBe(false);
    expect(d.overlay.length).toBeGreaterThan(0);
    expect(d.overlay.length).toBeLessThanOrEqual(40);
    expect(d.people).toEqual(['아들']);
    expect(d.title.length).toBeLessThanOrEqual(10);
  });

  it('상투 문장은 걸러낸다', () => {
    const d = mockDiary('공원에 갔어. 정말 소중한 하루였다.');
    expect(d.body).toBe('공원에 갔다.');
  });

  it('짧게는 문장 수가 줄어든다', () => {
    const long = mockDiary(t + ' 내일은 꼭 이기고 싶다. 라면도 먹었어.', 'haeta', 'long');
    const short = mockDiary(t + ' 내일은 꼭 이기고 싶다. 라면도 먹었어.', 'haeta', 'short');
    expect(short.body.length).toBeLessThan(long.body.length);
  });

  it('사진 고르기: 오늘 사진 중 또렷한 것', () => {
    const r = mockPick([
      { id: 'a', isToday: false, stats: stats({ vivid: 0.9 }) },
      { id: 'b', isToday: true, stats: stats({ vivid: 0.4 }) },
      { id: 'c', isToday: true, stats: stats({ vivid: 0.6 }) },
    ]);
    expect(r.index).toBe(2);
    expect(r.reason).toBe('사진 3장 중 오늘 찍은 가장 또렷한 사진을 골랐어요');
  });
});

describe('날짜', () => {
  it('각인 형식', () => expect(stampText('2026-12-03')).toBe("'26 12 03"));
  it('2026년 12월은 화요일 시작, 31일', () => {
    const c = monthCells('2026-12');
    expect(c.slice(0, 3)).toEqual([null, null, '2026-12-01']);
    expect(c.filter(Boolean)).toHaveLength(31);
  });
});

describe('목업 카드 글', () => {
  it('긴 문장은 마지막 절만 남겨 두 줄 안에 들어간다', () => {
    const d = mockDiary('오늘 저녁 먹고 아들이랑 보드게임을 했는데 세 판을 다 졌어.');
    expect(d.overlay).toBe('세 판을 다 졌다.');
    expect(estimateLines(d.overlay)).toBeLessThanOrEqual(2);
  });
});
