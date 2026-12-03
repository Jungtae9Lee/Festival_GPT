import { useEffect, useState } from 'react';
import { GearSix, ImagesSquare, Microphone } from '@phosphor-icons/react';
import { ContactSheet } from '../components/ContactSheet';
import { PrintCard } from '../components/PrintCard';
import { koMonthDay, koWeekday, monthKey, relativeDayLabel } from '../lib/date';
import { getPhoto } from '../lib/db';
import type { Entry, Photo } from '../lib/types';

interface Props {
  today: string;
  entries: Entry[];
  onRecord: () => void;
  onType: () => void;
  onOpen: (id: string) => void;
  onAlbum: () => void;
  onSettings: () => void;
}

export function HomeScreen({ today, entries, onRecord, onType, onOpen, onAlbum, onSettings }: Props) {
  const todayEntry = entries.find((e) => e.date === today);
  const recent = todayEntry ? undefined : entries[0];
  const month = monthKey(today);
  const count = entries.filter((e) => e.date.startsWith(month)).length;
  const photo = usePhoto(todayEntry?.bgPhotoId);

  return (
    <main className="screen">
      <div className="topbar">
        <span />
        <div className="group">
          <button className="icon-btn" aria-label="앨범" onClick={onAlbum}>
            <ImagesSquare size={24} />
          </button>
          <button className="icon-btn" aria-label="설정" onClick={onSettings}>
            <GearSix size={24} />
          </button>
        </div>
      </div>

      <h1 className="display">{koMonthDay(today)}</h1>
      <p className="sub" style={{ fontSize: 13, marginTop: 2 }}>
        {koWeekday(today)}
      </p>

      {todayEntry ? (
        <div style={{ marginTop: 16 }}>
          <PrintCard entry={todayEntry} photo={photo} onClick={() => onOpen(todayEntry.id)} />
        </div>
      ) : (
        <button className="slot" onClick={onRecord}>
          <span className="label">아직 오늘 한 장이 없어요</span>
          <span className="caption">말 한마디와 사진 몇 장이면 돼요</span>
        </button>
      )}

      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'baseline', marginTop: 24, marginBottom: 8 }}>
        <span className="label">{Number(month.slice(5))}월</span>
        <span className="caption num">{count}장</span>
      </div>
      <ContactSheet month={month} entries={entries} todayKey={today} onOpen={onOpen} />

      {recent && (
        <button className="row" style={{ marginTop: 16 }} onClick={() => onOpen(recent.id)}>
          <span className="meta">
            <span className="caption">최근 · {relativeDayLabel(recent.date, today)}</span>
            <span className="one" style={{ display: 'block' }}>
              {recent.diary.overlay}
            </span>
          </span>
        </button>
      )}

      <div className="spacer" />
      <div className="rec-area">
        <button className="recbtn" aria-label="녹음 시작" onClick={onRecord}>
          <Microphone size={32} weight="fill" />
        </button>
        <span className="label" style={{ color: 'var(--ink-2)' }}>
          눌러서 말하기
        </span>
        <button className="tbtn" style={{ minHeight: 36, fontSize: 13, color: 'var(--ink-3)' }} onClick={onType}>
          글로 쓰기
        </button>
      </div>
    </main>
  );
}

export function usePhoto(id?: string): Photo | undefined {
  const [p, setP] = useState<Photo>();
  useEffect(() => {
    let alive = true;
    if (!id) setP(undefined);
    else getPhoto(id).then((x) => alive && setP(x));
    return () => {
      alive = false;
    };
  }, [id]);
  return p;
}
