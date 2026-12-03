import { useEffect, useRef, useState } from 'react';
import { Microphone } from '@phosphor-icons/react';
import { useRecorder, MAX_SECONDS } from '../lib/useRecorder';
import { haptic } from '../lib/haptics';

interface Props {
  keyboard?: boolean;
  onDone: (audio: Blob | null, text: string) => void;
  onCancel: () => void;
  onKeyboard: () => void;
}

const fmt = (s: number) => `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;

export function RecordScreen({ keyboard, onDone, onCancel, onKeyboard }: Props) {
  const rec = useRecorder();
  const [text, setText] = useState('');
  const startedOnce = useRef(false);
  const reduced = typeof matchMedia !== 'undefined' && matchMedia('(prefers-reduced-motion: reduce)').matches;

  // 화면에 들어오면 바로 녹음 시작 (홈에서 이미 "녹음 시작"을 눌렀으므로)
  useEffect(() => {
    if (keyboard || startedOnce.current) return;
    startedOnce.current = true;
    rec.start().then((ok) => ok && haptic('medium'));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [keyboard]);

  useEffect(() => {
    if (rec.state === 'failed' && !keyboard) onKeyboard();
  }, [rec.state, keyboard, onKeyboard]);

  // 최대 시간에 자동으로 멈춘 경우
  useEffect(() => {
    if (rec.elapsed >= MAX_SECONDS && rec.state === 'recording') void finish();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [rec.elapsed]);

  async function finish() {
    const r = await rec.stop();
    haptic('success');
    onDone(r.audio, r.liveText);
  }

  function cancel() {
    rec.cancel();
    onCancel();
  }

  if (keyboard) {
    return (
      <main className="screen">
        <div className="topbar" />
        <h1 className="title">오늘 어땠어요?</h1>
        <label className="sr-only" htmlFor="diary-text">
          오늘 있었던 일
        </label>
        <textarea
          id="diary-text"
          className="ta"
          autoFocus
          value={text}
          onChange={(e) => setText(e.target.value)}
          placeholder="아들이랑 보드게임 세 판 다 짐. 이겼다고 방방 뛰는 게 웃겼다"
        />
        <p className="caption" style={{ marginTop: 8, fontSize: 13 }}>
          {rec.error === 'denied' ? '마이크를 쓸 수 없어서 글로 받을게요. ' : ''}
          키보드의 <Microphone size={14} style={{ verticalAlign: -2 }} /> 버튼으로 말해도 돼요. 대충 써도 다듬어 드려요.
        </p>
        <div className="spacer" />
        <button className="btn" disabled={text.trim().length < 2} onClick={() => onDone(null, text)}>
          다 썼어요
        </button>
        <button className="tbtn block" onClick={onCancel}>
          그만두기
        </button>
      </main>
    );
  }

  const recording = rec.state === 'recording';
  const scale = 1 + Math.min(1, rec.level) * 0.28;
  const ringStyle = reduced ? { opacity: 0.5 + rec.level * 0.5 } : rec.silent ? undefined : { transform: `scale(${scale})` };
  const words = rec.interim || rec.finalText ? `${rec.finalText} ${rec.interim}`.trim() : '';
  const lastSpace = words.lastIndexOf(' ');

  return (
    <main className="screen">
      <div className="topbar" />
      <h1 className="title">오늘 어땠어요?</h1>
      <div className="transcript" aria-live="polite">
        {words ? (
          <p style={{ margin: 0 }}>
            {words.slice(0, lastSpace + 1)}
            <b>{words.slice(lastSpace + 1)}</b>
            <span className="caret" />
          </p>
        ) : (
          <p className="ph" style={{ margin: 0 }}>
            {recording ? '듣고 있어요. 있었던 일을 편하게 말해 주세요.' : '마이크를 켜는 중이에요'}
          </p>
        )}
      </div>
      <div className="spacer" />
      <div className="rec-area" style={{ gap: 8 }}>
        <span className="hint" style={{ opacity: rec.silent && recording ? 1 : 0 }}>
          다 말했으면 눌러 주세요
        </span>
        <span className={`timer${rec.elapsed >= 80 ? ' late' : ''}`} aria-label={`경과 시간 ${rec.elapsed}초`}>
          {fmt(rec.elapsed)}
        </span>
        <div className="ring-wrap">
          <span className={`ring${rec.silent || !recording ? ' breathe' : ''}`} style={ringStyle} />
          <button className="recbtn big" aria-label="녹음 끝내기" onClick={finish} disabled={!recording}>
            <span className="stopsq" />
          </button>
        </div>
        <span className="sr-only" aria-live="polite">
          {recording ? '녹음 중' : ''}
        </span>
        <button className="tbtn" onClick={cancel}>
          그만두기
        </button>
      </div>
    </main>
  );
}
