import { useEffect, useState } from 'react';
import { CaretLeft } from '@phosphor-icons/react';
import { serverHasKey } from '../lib/ai';
import { FONT_LABEL } from '../lib/fonts';
import type { FontKey, Settings } from '../lib/types';

interface Props {
  settings: Settings;
  onChange: (s: Settings) => void;
  onBack: () => void;
}

export function SettingsScreen({ settings, onChange, onBack }: Props) {
  const [hasKey, setHasKey] = useState<boolean | null>(null);
  useEffect(() => {
    serverHasKey().then(setHasKey);
  }, []);
  const set = (p: Partial<Settings>) => onChange({ ...settings, ...p });

  const modeText =
    hasKey === null
      ? '서버를 확인하는 중이에요'
      : !hasKey
        ? '서버에 OpenAI 키가 없어서 목업 모드로 돌아가요. 받아쓰기·일기 글·사진 고르기가 모두 기기 안의 규칙으로 만들어져요.'
        : settings.forceMock
          ? '키가 있지만 목업 모드로 쓰고 있어요.'
          : 'OpenAI로 받아쓰고, 글을 다듬고, 사진을 골라요. 사진은 고를 때만 작게 줄여서 보내고 저장하지 않아요.';

  return (
    <main className="screen">
      <div className="topbar">
        <button className="icon-btn" aria-label="뒤로" onClick={onBack}>
          <CaretLeft size={24} />
        </button>
      </div>
      <h1 className="title" style={{ marginBottom: 8 }}>
        설정
      </h1>

      <section className="setting">
        <span className="label">화면</span>
        <Seg
          value={settings.theme}
          options={[
            ['system', '시스템'],
            ['light', '라이트'],
            ['dark', '다크'],
          ]}
          onChange={(v) => set({ theme: v })}
          label="화면 모드"
        />
      </section>

      <section className="setting">
        <span className="label">일기 말투</span>
        <Seg
          value={settings.tone}
          options={[
            ['haeta', '~했다'],
            ['haeyo', '~했어요'],
          ]}
          onChange={(v) => set({ tone: v })}
          label="일기 말투"
        />
      </section>

      <section className="setting">
        <span className="label">기본 서체</span>
        <Seg
          value={settings.font}
          options={(['serif', 'hand', 'gothic'] as FontKey[]).map((f) => [f, FONT_LABEL[f]] as [FontKey, string])}
          onChange={(v) => set({ font: v })}
          label="기본 서체"
        />
      </section>

      <section className="setting">
        <div className="switch-row">
          <span className="label">목업 모드로 쓰기</span>
          <button
            className="switch"
            role="switch"
            aria-checked={settings.forceMock || hasKey === false}
            aria-label="목업 모드로 쓰기"
            disabled={hasKey === false}
            onClick={() => set({ forceMock: !settings.forceMock })}
          />
        </div>
        <p className="caption" style={{ fontSize: 13, marginTop: 4 }}>
          {modeText}
        </p>
      </section>

      <section className="setting">
        <span className="label">저장 위치</span>
        <p className="caption" style={{ fontSize: 13, marginTop: 4 }}>
          일기와 사진은 이 기기 안에만 저장돼요. 로그인이 없어서 브라우저 데이터를 지우면 함께 지워져요.
        </p>
      </section>

      <section className="setting">
        <span className="label">오픈소스 라이선스</span>
        <p className="license" style={{ marginTop: 4 }}>
          Pretendard (SIL OFL 1.1) · 고운바탕 Gowun Batang (SIL OFL 1.1) · 나눔손글씨 펜 Nanum Pen Script (SIL OFL 1.1) · Phosphor Icons (MIT) ·
          React (MIT) · idb (ISC) · exifr (MIT) · Workbox (MIT)
        </p>
      </section>
    </main>
  );
}

function Seg<T extends string>({ value, options, onChange, label }: { value: T; options: [T, string][]; onChange: (v: T) => void; label: string }) {
  return (
    <div className="seg" role="group" aria-label={label} style={{ marginTop: 8 }}>
      {options.map(([k, l]) => (
        <button key={k} aria-pressed={value === k} onClick={() => onChange(k)}>
          {l}
        </button>
      ))}
    </div>
  );
}
