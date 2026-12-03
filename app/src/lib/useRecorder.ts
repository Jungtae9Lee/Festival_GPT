// 탭 시작/탭 정지 녹음. MediaRecorder + 음량(RMS) + (가능하면) 브라우저 실시간 자막.
import { useCallback, useEffect, useRef, useState } from 'react';

export type RecState = 'idle' | 'starting' | 'recording' | 'failed';

export const MAX_SECONDS = 90;
const SILENCE_MS = 2500;

interface SpeechRec {
  lang: string;
  continuous: boolean;
  interimResults: boolean;
  onresult: ((e: { resultIndex: number; results: ArrayLike<{ 0: { transcript: string }; isFinal: boolean }> }) => void) | null;
  onerror: (() => void) | null;
  onend: (() => void) | null;
  start(): void;
  stop(): void;
}

function speechCtor(): (new () => SpeechRec) | undefined {
  const w = window as unknown as { SpeechRecognition?: new () => SpeechRec; webkitSpeechRecognition?: new () => SpeechRec };
  // iOS에서는 녹음과 동시에 돌리면 마이크를 두고 다퉈서 쓰지 않는다
  if (/iPhone|iPad|iPod/.test(navigator.userAgent)) return undefined;
  return w.SpeechRecognition ?? w.webkitSpeechRecognition;
}

function pickMime(): string | undefined {
  const types = ['audio/webm;codecs=opus', 'audio/webm', 'audio/mp4', 'audio/ogg;codecs=opus'];
  return types.find((t) => typeof MediaRecorder !== 'undefined' && MediaRecorder.isTypeSupported?.(t));
}

export interface RecResult {
  audio: Blob | null;
  liveText: string;
  seconds: number;
}

export function useRecorder() {
  const [state, setState] = useState<RecState>('idle');
  const [level, setLevel] = useState(0); // 0~1, 평활화된 음량
  const [elapsed, setElapsed] = useState(0);
  const [silent, setSilent] = useState(false);
  const [finalText, setFinalText] = useState('');
  const [interim, setInterim] = useState('');
  const [error, setError] = useState<string | null>(null);

  const r = useRef<{
    stream?: MediaStream;
    rec?: MediaRecorder;
    chunks: Blob[];
    ctx?: AudioContext;
    raf?: number;
    speech?: SpeechRec;
    startedAt: number;
    lastLoud: number;
    finalText: string;
    stopping?: (res: RecResult) => void;
  }>({ chunks: [], startedAt: 0, lastLoud: 0, finalText: '' });

  const cleanup = useCallback(() => {
    const c = r.current;
    if (c.raf) cancelAnimationFrame(c.raf);
    c.stream?.getTracks().forEach((t) => t.stop());
    c.ctx?.close().catch(() => {});
    try {
      c.speech?.stop();
    } catch {
      /* 이미 멈춤 */
    }
    c.speech = undefined;
    c.stream = undefined;
    c.ctx = undefined;
  }, []);

  useEffect(() => cleanup, [cleanup]);

  const start = useCallback(async (): Promise<boolean> => {
    setError(null);
    setFinalText('');
    setInterim('');
    setElapsed(0);
    setSilent(false);
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === 'undefined') {
      setState('failed');
      setError('unsupported');
      return false;
    }
    setState('starting');
    const c = r.current;
    try {
      c.stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } });
    } catch (e) {
      setState('failed');
      setError((e as Error).name === 'NotAllowedError' ? 'denied' : 'unavailable');
      return false;
    }
    const mime = pickMime();
    c.rec = new MediaRecorder(c.stream, mime ? { mimeType: mime } : undefined);
    c.chunks = [];
    c.finalText = '';
    c.rec.ondataavailable = (e) => e.data.size && c.chunks.push(e.data);
    c.rec.onstop = () => {
      const audio = c.chunks.length ? new Blob(c.chunks, { type: c.rec?.mimeType || 'audio/webm' }) : null;
      const seconds = (performance.now() - c.startedAt) / 1000;
      cleanup();
      c.stopping?.({ audio, liveText: c.finalText, seconds });
      c.stopping = undefined;
    };
    c.rec.start(1000);
    c.startedAt = performance.now();
    c.lastLoud = c.startedAt;

    // 음량 링
    try {
      const AC = window.AudioContext ?? (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      c.ctx = new AC();
      const src = c.ctx.createMediaStreamSource(c.stream);
      const an = c.ctx.createAnalyser();
      an.fftSize = 1024;
      src.connect(an);
      const buf = new Float32Array(an.fftSize);
      let smooth = 0;
      let lastSec = -1;
      const tick = () => {
        an.getFloatTimeDomainData(buf);
        let sum = 0;
        for (const v of buf) sum += v * v;
        const rms = Math.sqrt(sum / buf.length);
        const target = Math.min(1, rms * 6);
        smooth += (target - smooth) * 0.25; // 약 60ms 평활화
        setLevel(smooth);
        const now = performance.now();
        if (rms > 0.02) c.lastLoud = now;
        setSilent(now - c.lastLoud > SILENCE_MS);
        const sec = Math.floor((now - c.startedAt) / 1000);
        if (sec !== lastSec) {
          lastSec = sec;
          setElapsed(sec);
          if (sec >= MAX_SECONDS && c.rec?.state === 'recording') c.rec.stop();
        }
        c.raf = requestAnimationFrame(tick);
      };
      tick();
    } catch {
      /* 음량 없이도 녹음은 된다 */
    }

    // 실시간 자막 (지원하는 브라우저만)
    const SR = speechCtor();
    if (SR) {
      try {
        const sp = new SR();
        sp.lang = 'ko-KR';
        sp.continuous = true;
        sp.interimResults = true;
        sp.onresult = (e) => {
          let fin = '';
          let inter = '';
          for (let i = 0; i < e.results.length; i++) {
            const res = e.results[i];
            if (res.isFinal) fin += res[0].transcript + ' ';
            else inter += res[0].transcript;
          }
          c.finalText = (fin + inter).trim();
          setFinalText(fin.trim());
          setInterim(inter.trim());
        };
        sp.onerror = () => {};
        sp.onend = () => {
          // 크롬은 잠깐 조용하면 끝나 버리므로 녹음 중이면 다시 켠다
          if (c.speech === sp && c.rec?.state === 'recording') {
            try {
              sp.start();
            } catch {
              /* 무시 */
            }
          }
        };
        sp.start();
        c.speech = sp;
      } catch {
        c.speech = undefined;
      }
    }
    setState('recording');
    return true;
  }, [cleanup]);

  const stop = useCallback((): Promise<RecResult> => {
    const c = r.current;
    return new Promise((resolve) => {
      if (!c.rec || c.rec.state !== 'recording') {
        resolve({ audio: null, liveText: c.finalText, seconds: 0 });
        return;
      }
      c.stopping = (res) => {
        setState('idle');
        setLevel(0);
        resolve(res);
      };
      c.rec.stop();
    });
  }, []);

  const cancel = useCallback(() => {
    const c = r.current;
    c.stopping = undefined;
    if (c.rec?.state === 'recording') {
      c.rec.onstop = () => cleanup();
      c.rec.stop();
    } else cleanup();
    setState('idle');
    setLevel(0);
  }, [cleanup]);

  return { state, level, elapsed, silent, finalText, interim, error, start, stop, cancel };
}
