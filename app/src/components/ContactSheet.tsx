import { useEffect, useState } from 'react';
import { monthCells } from '../lib/date';
import { blobUrl } from '../lib/image';
import { getPhoto } from '../lib/db';
import type { Entry } from '../lib/types';

interface Props {
  month: string;
  entries: Entry[];
  todayKey: string;
  onOpen: (id: string) => void;
  big?: boolean;
}

const WEEK = ['일', '월', '화', '수', '목', '금', '토'];

/** 월간 밀착 인화지: 7열, 칸 사이 2px, 반경 0 */
export function ContactSheet({ month, entries, todayKey, onOpen, big }: Props) {
  const byDay = new Map<string, Entry>();
  for (const e of entries) if (e.date.startsWith(month) && !byDay.has(e.date)) byDay.set(e.date, e);
  const thumbs = useThumbs([...byDay.values()]);

  return (
    <>
      {big && (
        <div className="weekhead caption" aria-hidden="true">
          {WEEK.map((w) => (
            <span key={w} style={{ paddingLeft: 3 }}>
              {w}
            </span>
          ))}
        </div>
      )}
      <div className={`contact${big ? ' big' : ''}`} role="grid" aria-label={`${month} 밀착 인화지`}>
        {monthCells(month).map((key, i) => {
          if (!key) return <span key={`x${i}`} className="cell empty" aria-hidden="true" />;
          const e = byDay.get(key);
          const day = Number(key.slice(8));
          const thumb = e ? thumbs[e.id] : undefined;
          const cls = ['cell', key === todayKey && 'today', e && (thumb ? 'has-photo' : 'written')].filter(Boolean).join(' ');
          if (!e)
            return (
              <span key={key} className={cls} role="gridcell" aria-label={`${day}일, 기록 없음`}>
                <span className="d">{day}</span>
              </span>
            );
          return (
            <button key={key} className={cls} role="gridcell" aria-label={`${day}일 일기: ${e.diary.title}`} onClick={() => onOpen(e.id)}>
              {thumb ? <img src={thumb} alt="" /> : <span className="w">{[...e.diary.overlay][0]}</span>}
              <span className="d">{day}</span>
            </button>
          );
        })}
      </div>
    </>
  );
}

/** 일기별 배경 사진 썸네일 URL */
export function useThumbs(entries: Entry[]): Record<string, string> {
  const [map, setMap] = useState<Record<string, string>>({});
  const key = entries.map((e) => `${e.id}:${e.bgPhotoId ?? ''}`).join(',');
  useEffect(() => {
    let alive = true;
    (async () => {
      const out: Record<string, string> = {};
      for (const e of entries) {
        if (!e.bgPhotoId) continue;
        const p = await getPhoto(e.bgPhotoId);
        if (p) out[e.id] = blobUrl(p.thumb);
      }
      if (alive) setMap(out);
    })();
    return () => {
      alive = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);
  return map;
}
