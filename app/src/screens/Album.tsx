import { CaretLeft, CaretRight } from '@phosphor-icons/react';
import { ContactSheet, useThumbs } from '../components/ContactSheet';
import { monthKey, shiftMonth, stampText } from '../lib/date';
import type { Entry } from '../lib/types';

interface Props {
  month: string;
  today: string;
  entries: Entry[];
  onMonth: (m: string) => void;
  onOpen: (id: string) => void;
  onBack: () => void;
}

export function AlbumScreen({ month, today, entries, onMonth, onOpen, onBack }: Props) {
  const list = entries.filter((e) => e.date.startsWith(month));
  const thumbs = useThumbs(list);
  const [y, m] = month.split('-').map(Number);
  const isCurrent = month === monthKey(today);

  return (
    <main className="screen">
      <div className="topbar">
        <button className="icon-btn" aria-label="뒤로" onClick={onBack}>
          <CaretLeft size={24} />
        </button>
      </div>
      <div className="monthnav">
        <button className="icon-btn" aria-label="이전 달" onClick={() => onMonth(shiftMonth(month, -1))}>
          <CaretLeft size={20} />
        </button>
        <span className="heading num">
          {y}년 {m}월
        </span>
        <button
          className="icon-btn"
          aria-label="다음 달"
          onClick={() => onMonth(shiftMonth(month, 1))}
          disabled={isCurrent}
          style={{ opacity: isCurrent ? 0.3 : 1 }}
        >
          <CaretRight size={20} />
        </button>
      </div>

      <div style={{ display: 'flex', alignItems: 'baseline', gap: 8, marginTop: 16 }}>
        <span className="bignum">{list.length}</span>
        <span className="label" style={{ color: 'var(--ink-2)' }}>
          장
        </span>
        <span className="caption" style={{ marginLeft: 'auto' }}>
          {isCurrent ? '이번 달' : `${m}월`}
        </span>
      </div>

      <ContactSheet month={month} entries={entries} todayKey={today} onOpen={onOpen} big />

      <div style={{ marginTop: 24 }}>
        {list.length === 0 ? (
          <div className="slot" style={{ aspectRatio: 'auto', minHeight: 96 }}>
            <span className="label">이 달에는 남긴 한 장이 없어요</span>
          </div>
        ) : (
          list.map((e) => (
            <button key={e.id} className="row" onClick={() => onOpen(e.id)}>
              {thumbs[e.id] ? (
                <img className="th" src={thumbs[e.id]} alt="" />
              ) : (
                <span className="th" aria-hidden="true">
                  {[...e.diary.overlay][0]}
                </span>
              )}
              <span className="meta">
                <span className="stamp-inline">{stampText(e.date)}</span>
                <span className="label" style={{ display: 'block' }}>
                  {e.diary.title}
                </span>
                <span className="one" style={{ display: 'block' }}>
                  {e.diary.overlay}
                </span>
              </span>
            </button>
          ))
        )}
      </div>
    </main>
  );
}
