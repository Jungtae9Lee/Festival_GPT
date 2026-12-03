import { useCallback, useEffect, useRef, useState } from 'react';
import { HomeScreen } from './screens/Home';
import { RecordScreen } from './screens/Record';
import { PhotosScreen } from './screens/Photos';
import { DevelopingScreen, type StepState } from './screens/Developing';
import { EntryScreen } from './screens/EntryView';
import { AlbumScreen } from './screens/Album';
import { SettingsScreen } from './screens/Settings';
import { listEntries, loadSettings, saveEntry, storeSettings, uid } from './lib/db';
import { pickPhoto, setForceMock, transcribe, writeDiary, type Generated, type Transcribed } from './lib/ai';
import { chooseLayout } from './lib/layout';
import { dayKey, monthKey } from './lib/date';
import type { TrayItem } from './lib/photoSort';
import { DEFAULT_SETTINGS, type Entry, type Photo, type Settings } from './lib/types';

export type Route =
  | { name: 'home' }
  | { name: 'record'; keyboard?: boolean }
  | { name: 'photos' }
  | { name: 'developing' }
  | { name: 'entry'; id: string; fresh?: boolean }
  | { name: 'album'; month: string }
  | { name: 'settings' };

/** 녹음이 끝난 뒤 사진을 고르는 동안 뒤에서 받아쓰기·일기 생성이 돌아간다. */
export interface Draft {
  transcript: Promise<Transcribed>;
  diary: Promise<Generated>;
  tray: TrayItem<Photo & { order: number }>[];
}

const wait = (ms: number) => new Promise((r) => setTimeout(r, ms));

export function App() {
  const [route, setRoute] = useState<Route>({ name: 'home' });
  const [entries, setEntries] = useState<Entry[]>([]);
  const [settings, setSettings] = useState<Settings>(DEFAULT_SETTINGS);
  const [toast, setToast] = useState<string | null>(null);
  const [steps, setSteps] = useState<StepState>({ transcribe: 'now', write: 'next', pick: 'next' });
  const draft = useRef<Draft | null>(null);
  const [today, setToday] = useState(() => dayKey(new Date()));

  // ---- 라우팅 (브라우저 뒤로 가기 지원) ----
  const go = useCallback((r: Route, replace = false) => {
    if (replace) history.replaceState({ route: r }, '');
    else history.pushState({ route: r }, '');
    setRoute(r);
    window.scrollTo(0, 0);
  }, []);
  useEffect(() => {
    history.replaceState({ route: { name: 'home' } }, '');
    const onPop = (e: PopStateEvent) => setRoute((e.state?.route as Route) ?? { name: 'home' });
    window.addEventListener('popstate', onPop);
    return () => window.removeEventListener('popstate', onPop);
  }, []);
  const back = useCallback(() => history.back(), []);
  const home = useCallback(() => go({ name: 'home' }, true), [go]);

  // ---- 데이터 ----
  const refresh = useCallback(async () => setEntries(await listEntries()), []);
  useEffect(() => {
    refresh();
    loadSettings().then((s) => {
      setSettings(s);
      setForceMock(s.forceMock);
    });
    const onVis = () => setToday(dayKey(new Date()));
    document.addEventListener('visibilitychange', onVis);
    return () => document.removeEventListener('visibilitychange', onVis);
  }, [refresh]);

  const updateSettings = useCallback((s: Settings) => {
    setSettings(s);
    setForceMock(s.forceMock);
    storeSettings(s);
  }, []);

  // ---- 테마 ----
  useEffect(() => {
    const root = document.documentElement;
    if (settings.theme === 'system') root.removeAttribute('data-theme');
    else root.setAttribute('data-theme', settings.theme);
    const dark = settings.theme === 'dark' || (settings.theme === 'system' && matchMedia('(prefers-color-scheme: dark)').matches);
    document.querySelector('meta[name="theme-color"]')?.setAttribute('content', dark ? '#161513' : '#F6F3EC');
  }, [settings.theme]);

  const showToast = useCallback((msg: string) => {
    setToast(msg);
    window.setTimeout(() => setToast((t) => (t === msg ? null : t)), 2600);
  }, []);

  // ---- 흐름 ----
  const onSpoken = useCallback(
    (audio: Blob | null, liveText: string) => {
      const t = transcribe(audio, liveText);
      draft.current = {
        transcript: t,
        diary: t.then((r) => writeDiary(r.text, settings.tone, 'normal')),
        tray: [],
      };
      go({ name: 'photos' }, true);
    },
    [go, settings.tone],
  );

  const finish = useCallback(
    async (withPhotos: boolean) => {
      const d = draft.current;
      if (!d) return home();
      go({ name: 'developing' }, true);
      const started = performance.now();
      setSteps({ transcribe: 'now', write: 'next', pick: 'next' });
      try {
        const tr = await d.transcript;
        setSteps({ transcribe: 'done', write: 'now', pick: 'next' });
        const diary = await d.diary;
        setSteps({ transcribe: 'done', write: 'done', pick: withPhotos ? 'now' : 'done' });

        const included = withPhotos ? d.tray.filter((i) => i.included).map((i) => i.photo) : [];
        const todayIds = new Set(
          d.tray.filter((i) => i.included && !i.label && i.photo.takenAt).map((i) => i.photo.id),
        );
        const picked = await pickPhoto(diary.body, included, todayIds);
        const bg = picked.index >= 0 ? included[picked.index] : undefined;
        if (bg && picked.focus) bg.aiFocus = picked.focus;
        picked.captions?.forEach((c, i) => included[i] && (included[i].caption = c));
        setSteps({ transcribe: 'done', write: 'done', pick: 'done' });

        const now = Date.now();
        const entry: Entry = {
          id: uid(),
          date: dayKey(new Date()),
          transcript: tr.text,
          diary: { title: diary.title, body: diary.body, overlay: diary.overlay },
          tone: settings.tone,
          length: 'normal',
          edited: false,
          people: diary.people,
          mood: diary.mood,
          photoIds: included.map((p) => p.id),
          bgPhotoId: bg?.id,
          pickReason: picked.reason,
          font: settings.font,
          layout: chooseLayout({ hasPhoto: Boolean(bg), stats: bg?.stats, focus: bg?.aiFocus, overlayText: diary.overlay }),
          source: tr.source === 'ai' && diary.source === 'ai' ? 'ai' : 'mock',
          createdAt: now,
          updatedAt: now,
        };
        await saveEntry(entry, included);
        draft.current = null;
        await refresh();
        // 너무 빨리 끝나도 현상되는 느낌은 보이게
        const spent = performance.now() - started;
        if (spent < 1800) await wait(1800 - spent);
        go({ name: 'entry', id: entry.id, fresh: true }, true);
      } catch (e) {
        console.error(e);
        showToast('만들다가 문제가 생겼어요. 다시 해 주세요.');
        home();
      }
    },
    [go, home, refresh, settings.font, settings.tone, showToast],
  );

  let screen;
  switch (route.name) {
    case 'home':
      screen = (
        <HomeScreen
          today={today}
          entries={entries}
          onRecord={() => go({ name: 'record' })}
          onType={() => go({ name: 'record', keyboard: true })}
          onOpen={(id) => go({ name: 'entry', id })}
          onAlbum={() => go({ name: 'album', month: monthKey(today) })}
          onSettings={() => go({ name: 'settings' })}
        />
      );
      break;
    case 'record':
      screen = (
        <RecordScreen
          keyboard={route.keyboard}
          onDone={onSpoken}
          onCancel={back}
          onKeyboard={() => go({ name: 'record', keyboard: true }, true)}
        />
      );
      break;
    case 'photos':
      screen = draft.current ? (
        <PhotosScreen
          today={today}
          tray={draft.current.tray}
          onTray={(t) => draft.current && (draft.current.tray = t)}
          onPick={() => finish(true)}
          onNoPhoto={() => finish(false)}
          onBack={home}
          toast={showToast}
        />
      ) : (
        <Redirect to={home} />
      );
      break;
    case 'developing':
      screen = <DevelopingScreen steps={steps} />;
      break;
    case 'entry':
      screen = (
        <EntryScreen
          key={route.id}
          id={route.id}
          fresh={route.fresh}
          onClose={route.fresh ? home : back}
          onChanged={refresh}
          onDeleted={() => {
            refresh();
            showToast('일기를 지웠어요');
            route.fresh ? home() : back();
          }}
          onSaved={() => {
            showToast('오늘의 한 장을 남겼어요');
            home();
          }}
          toast={showToast}
        />
      );
      break;
    case 'album':
      screen = (
        <AlbumScreen
          month={route.month}
          today={today}
          entries={entries}
          onMonth={(m) => go({ name: 'album', month: m }, true)}
          onOpen={(id) => go({ name: 'entry', id })}
          onBack={back}
        />
      );
      break;
    case 'settings':
      screen = <SettingsScreen settings={settings} onChange={updateSettings} onBack={back} />;
      break;
  }

  return (
    <>
      {screen}
      <div aria-live="polite" className={toast ? 'toast' : 'sr-only'}>
        {toast}
      </div>
    </>
  );
}

function Redirect({ to }: { to: () => void }) {
  useEffect(() => to(), [to]);
  return null;
}
