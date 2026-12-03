import { dayKey, relativeDayLabel } from './date';

export interface SortablePhoto {
  id: string;
  takenAt?: string; // ISO
  order: number; // 고른 순서
}

export interface TrayItem<T extends SortablePhoto> {
  photo: T;
  included: boolean;
  /** 오늘이 아닌 사진에 붙는 캡션: "어제", "11월 29일" */
  label?: string;
}

/**
 * EXIF 촬영일로 오늘 사진을 위로 정렬한다.
 * 1) 오늘 찍은 사진 (최근 것 먼저)  2) 날짜를 모르는 사진 (고른 순서)  3) 다른 날 사진 (최근 것 먼저, 기본으로 뺌)
 * 오늘 사진도 날짜 모르는 사진도 없으면 다 뺄 수는 없으니 전부 넣는다.
 */
export function sortTray<T extends SortablePhoto>(photos: T[], todayKey: string): TrayItem<T>[] {
  const time = (p: T) => (p.takenAt ? new Date(p.takenAt).getTime() : NaN);
  const today: T[] = [];
  const unknown: T[] = [];
  const other: T[] = [];
  for (const p of photos) {
    const t = time(p);
    if (Number.isNaN(t)) unknown.push(p);
    else if (dayKey(new Date(t)) === todayKey) today.push(p);
    else other.push(p);
  }
  today.sort((a, b) => time(b) - time(a));
  unknown.sort((a, b) => a.order - b.order);
  other.sort((a, b) => time(b) - time(a));

  const keepOthers = today.length === 0 && unknown.length === 0;
  return [
    ...today.map((photo) => ({ photo, included: true })),
    ...unknown.map((photo) => ({ photo, included: true })),
    ...other.map((photo) => ({
      photo,
      included: keepOthers,
      label: relativeDayLabel(dayKey(new Date(time(photo))), todayKey),
    })),
  ];
}

/** "어제 찍은 사진 2장은 뺐어요" 같은 안내 문구 */
export function excludedNotice(items: TrayItem<SortablePhoto>[]): string | null {
  const out = items.filter((i) => !i.included && i.label);
  if (out.length === 0) return null;
  const labels = new Set(out.map((i) => i.label));
  const when = labels.size === 1 && labels.has('어제') ? '어제' : '다른 날';
  return `${when} 찍은 사진 ${out.length}장은 뺐어요. 다시 누르면 넣을 수 있어요.`;
}
