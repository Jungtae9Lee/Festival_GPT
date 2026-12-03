import { useEffect, useState } from 'react';
import { CaretLeft, CaretRight, CaretDown, ShareNetwork, TextAa, X } from '@phosphor-icons/react';
import { PrintCard } from '../components/PrintCard';
import { Sheet } from '../components/Sheet';
import { deleteEntry, getEntry, getPhoto, saveEntry } from '../lib/db';
import { chooseLayout } from '../lib/layout';
import { writeDiary } from '../lib/ai';
import { shareCard } from '../lib/exportCard';
import { FAMILY, FONT_LABEL } from '../lib/fonts';
import { koMonthDay, koWeekday } from '../lib/date';
import { haptic } from '../lib/haptics';
import type { Entry, FontKey, Length, Photo } from '../lib/types';

interface Props {
  id: string;
  fresh?: boolean;
  onClose: () => void;
  onChanged: () => void;
  onDeleted: () => void;
  onSaved: () => void;
  toast: (m: string) => void;
}

const FONTS: FontKey[] = ['serif', 'hand', 'gothic'];
const LENGTHS: [Length, string][] = [
  ['short', '더 짧게'],
  ['normal', '그대로'],
  ['long', '조금 더'],
];

export function EntryScreen({ id, fresh, onClose, onChanged, onDeleted, onSaved, toast }: Props) {
  const [entry, setEntry] = useState<Entry>();
  const [photos, setPhotos] = useState<Photo[]>([]);
  const [developing, setDeveloping] = useState(Boolean(fresh));
  const [editing, setEditing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);

  useEffect(() => {
    (async () => {
      const e = await getEntry(id);
      if (!e) return onClose();
      const ps = (await Promise.all(e.photoIds.map(getPhoto))).filter((p): p is Photo => Boolean(p));
      setPhotos(ps);
      setEntry(e);
    })();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  useEffect(() => {
    if (!developing) return;
    const t = setTimeout(() => setDeveloping(false), 1700);
    return () => clearTimeout(t);
  }, [developing]);

  if (!entry) return <main className="screen" />;
  const bg = photos.find((p) => p.id === entry.bgPhotoId);

  async function update(next: Entry) {
    const e = { ...next, updatedAt: Date.now() };
    setEntry(e);
    await saveEntry(e);
    onChanged();
  }

  function relayout(e: Entry, photo: Photo | undefined): Entry {
    return {
      ...e,
      layout: chooseLayout({ hasPhoto: Boolean(photo), stats: photo?.stats, focus: photo?.aiFocus, overlayText: e.diary.overlay }),
    };
  }

  function shiftPhoto(d: number) {
    if (!entry || photos.length < 2) return;
    haptic('light');
    const i = photos.findIndex((p) => p.id === entry.bgPhotoId);
    const next = photos[(i + d + photos.length) % photos.length];
    update(relayout({ ...entry, bgPhotoId: next.id, pickReason: undefined }, next));
  }

  function cycleFont() {
    if (!entry) return;
    const next = FONTS[(FONTS.indexOf(entry.font) + 1) % FONTS.length];
    update({ ...entry, font: next });
  }

  async function regenerate(length: Length) {
    if (!entry || busy || length === entry.length) return;
    setBusy(true);
    try {
      const d = await writeDiary(entry.transcript, entry.tone, length);
      await update(relayout({ ...entry, length, edited: false, diary: { title: d.title, body: d.body, overlay: d.overlay } }, bg));
    } finally {
      setBusy(false);
    }
  }

  async function share() {
    if (!entry) return;
    try {
      const r = await shareCard(entry, bg);
      if (r === 'downloaded') toast('이미지로 저장했어요');
    } catch (e) {
      console.error(e);
      toast('이미지를 만들지 못했어요');
    }
  }

  async function remove() {
    if (!entry) return;
    if (!confirmDelete) {
      haptic('warning');
      setConfirmDelete(true);
      return;
    }
    await deleteEntry(entry);
    onDeleted();
  }

  return (
    <main className="screen">
      <div className="topbar">
        <button className="icon-btn" aria-label="닫기" onClick={onClose}>
          <X size={24} />
        </button>
        {!fresh && (
          <span className="label num" style={{ color: 'var(--ink-2)' }}>
            {koMonthDay(entry.date)} {koWeekday(entry.date)}
          </span>
        )}
        <button className="icon-btn" aria-label="이미지로 공유" onClick={share}>
          <ShareNetwork size={24} />
        </button>
      </div>

      <PrintCard entry={entry} photo={bg} developing={developing} onClick={() => setEditing(true)} label="일기 카드, 눌러서 본문 보기와 고치기" />
      {/* 사진을 직접 바꾸면 이유 문구는 지우되, 아래 버튼이 움직이지 않게 자리는 남긴다 */}
      <p className="reason" aria-hidden={!entry.pickReason}>
        {entry.pickReason ?? '\u00a0'}
      </p>

      <div className="ctrl">
        <button className="tbtn" onClick={() => shiftPhoto(-1)} disabled={photos.length < 2} style={{ visibility: photos.length < 2 ? 'hidden' : 'visible' }}>
          <CaretLeft size={18} />
          이전 사진
        </button>
        <button className="tbtn" onClick={cycleFont} aria-label={`서체 바꾸기, 지금 ${FONT_LABEL[entry.font]}`}>
          <TextAa size={18} />
          서체
        </button>
        <button className="tbtn" onClick={() => shiftPhoto(1)} disabled={photos.length < 2} style={{ visibility: photos.length < 2 ? 'hidden' : 'visible' }}>
          다음 사진
          <CaretRight size={18} />
        </button>
      </div>
      <div className="seg" role="group" aria-label="글 길이">
        {LENGTHS.map(([k, label]) => (
          <button key={k} aria-pressed={entry.length === k} disabled={busy} onClick={() => regenerate(k)}>
            {label}
          </button>
        ))}
      </div>
      {busy && <p className="caption" style={{ marginTop: 8 }}>글을 다시 다듬는 중이에요</p>}

      <div className="spacer" style={{ minHeight: 24 }} />
      {fresh ? (
        <button className="btn" onClick={onSaved}>
          저장
        </button>
      ) : (
        <>
          <button className="btn" onClick={share}>
            이미지로 저장
          </button>
          <button className="tbtn block danger" onClick={remove}>
            {confirmDelete ? '한 번 더 누르면 지워져요' : '이 일기 지우기'}
          </button>
        </>
      )}

      {editing && <EditSheet entry={entry} onClose={() => setEditing(false)} onSave={(e) => update(relayout(e, bg))} />}
    </main>
  );
}

function EditSheet({ entry, onClose, onSave }: { entry: Entry; onClose: () => void; onSave: (e: Entry) => void }) {
  const [title, setTitle] = useState(entry.diary.title);
  const [body, setBody] = useState(entry.diary.body);
  const [overlay, setOverlay] = useState(entry.diary.overlay);
  const [font, setFont] = useState(entry.font);
  const [showOriginal, setShowOriginal] = useState(false);
  const dirty = title !== entry.diary.title || body !== entry.diary.body || overlay !== entry.diary.overlay || font !== entry.font;

  function done() {
    if (dirty) {
      const textChanged = title !== entry.diary.title || body !== entry.diary.body || overlay !== entry.diary.overlay;
      onSave({ ...entry, font, edited: entry.edited || textChanged, diary: { title: title.trim(), body: body.trim(), overlay: overlay.trim() || entry.diary.overlay } });
    }
    onClose();
  }

  return (
    <Sheet
      onClose={done}
      label="본문 고치기"
      actions={
        <button className="btn" onClick={done}>
          {dirty ? '고친 내용 저장' : '닫기'}
        </button>
      }
    >
      <label className="sr-only" htmlFor="edit-title">
        제목
      </label>
      <input id="edit-title" className="input title-input" value={title} onChange={(e) => setTitle(e.target.value)} />
      <label className="field-label caption" htmlFor="edit-body">
        일기
      </label>
      <textarea
        id="edit-body"
        className="diary-edit"
        style={{ fontFamily: FAMILY[font], fontSize: font === 'hand' ? 24 : font === 'gothic' ? 16 : 17, lineHeight: font === 'hand' ? 1.45 : 1.8 }}
        value={body}
        rows={6}
        onChange={(e) => setBody(e.target.value)}
      />
      <label className="field-label caption" htmlFor="edit-overlay">
        사진 위 한 줄
      </label>
      <textarea id="edit-overlay" className="input" rows={2} value={overlay} maxLength={60} onChange={(e) => setOverlay(e.target.value)} />

      <div className="linkrow">
        <span className="caption">글을 눌러 바로 고칠 수 있어요</span>
        <button className="tbtn" style={{ fontSize: 13, paddingRight: 0 }} onClick={() => setShowOriginal((v) => !v)} aria-expanded={showOriginal}>
          원래 말한 내용 {showOriginal ? <CaretDown size={14} /> : <CaretRight size={14} />}
        </button>
      </div>
      {showOriginal && <p className="original">{entry.transcript}</p>}

      {(entry.people.length > 0 || entry.mood) && (
        <div className="chips">
          {entry.people.map((p) => (
            <span key={p} className="chip">
              {p}
            </span>
          ))}
          {entry.mood && <span className="chip">{entry.mood}</span>}
        </div>
      )}

      <span className="field-label caption">서체</span>
      <div className="fonts" role="group" aria-label="서체">
        {FONTS.map((f) => (
          <button key={f} aria-pressed={font === f} onClick={() => setFont(f)}>
            <span className="sample" style={{ fontFamily: FAMILY[f], fontSize: f === 'hand' ? 26 : 20 }}>
              가
            </span>
            <span className="name">{FONT_LABEL[f]}</span>
          </button>
        ))}
      </div>
      <p className="caption" style={{ marginTop: 16 }}>
        {entry.source === 'mock' ? '목업 모드로 만든 글이에요.' : 'OpenAI로 다듬은 글이에요.'}
      </p>
    </Sheet>
  );
}
