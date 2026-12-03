import { useRef, useState } from 'react';
import { CaretLeft, ImagesSquare, Plus } from '@phosphor-icons/react';
import { excludedNotice, sortTray, type TrayItem } from '../lib/photoSort';
import { blobUrl, processFile } from '../lib/image';
import { haptic } from '../lib/haptics';
import type { Photo } from '../lib/types';

type P = Photo & { order: number };

interface Props {
  today: string;
  tray: TrayItem<P>[];
  onTray: (t: TrayItem<P>[]) => void;
  onPick: () => void;
  onNoPhoto: () => void;
  onBack: () => void;
  toast: (m: string) => void;
}

export function PhotosScreen({ today, tray: initial, onTray, onPick, onNoPhoto, onBack, toast }: Props) {
  const [tray, setTrayState] = useState(initial);
  const [busy, setBusy] = useState(false);
  const input = useRef<HTMLInputElement>(null);

  const setTray = (t: TrayItem<P>[]) => {
    setTrayState(t);
    onTray(t);
  };

  async function onFiles(files: FileList | null) {
    if (!files?.length) return;
    setBusy(true);
    const base = tray.length;
    const added: P[] = [];
    let failed = 0;
    for (const [i, f] of [...files].entries()) {
      try {
        added.push({ ...(await processFile(f)), order: base + i });
      } catch (e) {
        console.warn('사진 읽기 실패', f.name, e);
        failed++;
      }
    }
    setBusy(false);
    if (failed) toast(`사진 ${failed}장은 열 수 없었어요`);
    // 이미 고른 사진의 포함 여부는 그대로 두고, 전체를 다시 정렬한다
    const prev = new Map(tray.map((t) => [t.photo.id, t.included]));
    const sorted = sortTray([...tray.map((t) => t.photo), ...added], today).map((t) =>
      prev.has(t.photo.id) ? { ...t, included: prev.get(t.photo.id)! } : t,
    );
    setTray(sorted);
    if (input.current) input.current.value = '';
  }

  function toggle(id: string) {
    haptic('light');
    setTray(tray.map((t) => (t.photo.id === id ? { ...t, included: !t.included } : t)));
  }

  const included = tray.filter((t) => t.included).length;
  const notice = excludedNotice(tray);

  return (
    <main className="screen">
      <div className="topbar">
        <button className="icon-btn" aria-label="그만두고 홈으로" onClick={onBack}>
          <CaretLeft size={24} />
        </button>
      </div>
      <h1 className="title">{tray.length ? `고른 사진 ${included}장` : '오늘 사진을 대충 골라 주세요'}</h1>
      <p className="sub" style={{ fontSize: 13 }}>
        {tray.length ? '이 중에서 오늘 이야기에 맞는 한 장을 골라요' : '몇 장만 집어 주면 어울리는 한 장을 골라 드려요'}
      </p>

      <input
        ref={input}
        type="file"
        accept="image/*"
        multiple
        className="sr-only"
        onChange={(e) => onFiles(e.target.files)}
        aria-label="사진 고르기"
      />

      {tray.length === 0 ? (
        <button className="pick-empty" onClick={() => input.current?.click()} disabled={busy}>
          <ImagesSquare size={32} />
          <span className="label">{busy ? '사진을 읽는 중이에요' : '사진 고르기'}</span>
        </button>
      ) : (
        <div className="tray">
          {tray.map((t) => (
            <button
              key={t.photo.id}
              className={`tile${t.included ? '' : ' dim'}`}
              onClick={() => toggle(t.photo.id)}
              aria-pressed={t.included}
              aria-label={`${t.label ?? '오늘'} 사진${t.included ? ', 포함됨' : ', 빠짐'}`}
            >
              <img src={blobUrl(t.photo.thumb)} alt="" />
              {t.label && <span className="tag">{t.label}</span>}
            </button>
          ))}
          <button className="tile add" onClick={() => input.current?.click()} aria-label="사진 더 고르기" disabled={busy}>
            <Plus size={24} />
          </button>
        </div>
      )}

      {notice && <div className="info">{notice}</div>}
      {busy && tray.length > 0 && <p className="caption" style={{ marginTop: 8 }}>사진을 읽는 중이에요</p>}

      <div className="spacer" style={{ minHeight: 24 }} />
      {tray.length === 0 ? (
        <button className="btn" onClick={() => input.current?.click()} disabled={busy}>
          오늘 사진 대충 고르기
        </button>
      ) : (
        <button className="btn" onClick={onPick} disabled={busy || included === 0}>
          {included === 1 ? '이 사진으로 만들기' : '이 중에서 골라 줘'}
        </button>
      )}
      <button className="tbtn block" onClick={onNoPhoto} disabled={busy}>
        사진 없이 만들기
      </button>
    </main>
  );
}
