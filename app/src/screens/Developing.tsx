import { WaitingCard } from '../components/PrintCard';

type S = 'done' | 'now' | 'next';
export interface StepState {
  transcribe: S;
  write: S;
  pick: S;
}

const LABELS: [keyof StepState, string][] = [
  ['transcribe', '받아쓰는 중'],
  ['write', '글 다듬는 중'],
  ['pick', '사진 고르는 중'],
];

/** 스피너 대신 빈 인화지가 현상되는 화면 */
export function DevelopingScreen({ steps }: { steps: StepState }) {
  const now = LABELS.find(([k]) => steps[k] === 'now');
  return (
    <main className="screen">
      <div className="topbar" />
      <WaitingCard />
      <div className="steps" aria-live="polite">
        {LABELS.map(([k, label]) => (
          <span key={k} className={steps[k]}>
            {label}
          </span>
        ))}
      </div>
      <span className="sr-only">{now ? now[1] : '거의 다 됐어요'}</span>
    </main>
  );
}
