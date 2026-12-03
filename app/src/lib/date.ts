const pad = (n: number) => String(n).padStart(2, '0');

/** 로컬 시간 기준 YYYY-MM-DD */
export function dayKey(d: Date): string {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export function parseDayKey(key: string): Date {
  const [y, m, d] = key.split('-').map(Number);
  return new Date(y, m - 1, d);
}

/** 필름 날짜 각인: '26 12 03 */
export function stampText(key: string): string {
  const [y, m, d] = key.split('-');
  return `'${y.slice(2)} ${m} ${d}`;
}

const WEEK = ['일요일', '월요일', '화요일', '수요일', '목요일', '금요일', '토요일'];

export function koMonthDay(key: string): string {
  const d = parseDayKey(key);
  return `${d.getMonth() + 1}월 ${d.getDate()}일`;
}

export function koWeekday(key: string): string {
  return WEEK[parseDayKey(key).getDay()];
}

/** 기준일과 비교한 짧은 이름: 오늘 / 어제 / 11월 29일 */
export function relativeDayLabel(key: string, todayKey: string): string {
  if (key === todayKey) return '오늘';
  const t = parseDayKey(todayKey);
  t.setDate(t.getDate() - 1);
  if (key === dayKey(t)) return '어제';
  return koMonthDay(key);
}

export function monthKey(key: string): string {
  return key.slice(0, 7);
}

export function shiftMonth(month: string, delta: number): string {
  const [y, m] = month.split('-').map(Number);
  const d = new Date(y, m - 1 + delta, 1);
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}`;
}

/** 월간 밀착 인화지 칸: 앞쪽 빈칸(null) + 1일부터 말일까지 */
export function monthCells(month: string): (string | null)[] {
  const [y, m] = month.split('-').map(Number);
  const first = new Date(y, m - 1, 1).getDay();
  const days = new Date(y, m, 0).getDate();
  const cells: (string | null)[] = Array(first).fill(null);
  for (let d = 1; d <= days; d++) cells.push(`${month}-${pad(d)}`);
  return cells;
}
