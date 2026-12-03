import { openDB, type DBSchema, type IDBPDatabase } from 'idb';
import { DEFAULT_SETTINGS, type Entry, type Photo, type Settings } from './types';

interface DiaryDB extends DBSchema {
  entries: { key: string; value: Entry; indexes: { date: string } };
  photos: { key: string; value: Photo };
  kv: { key: string; value: unknown };
}

let dbp: Promise<IDBPDatabase<DiaryDB>> | null = null;

function db() {
  dbp ??= openDB<DiaryDB>('malhanjang', 1, {
    upgrade(d) {
      const e = d.createObjectStore('entries', { keyPath: 'id' });
      e.createIndex('date', 'date');
      d.createObjectStore('photos', { keyPath: 'id' });
      d.createObjectStore('kv');
    },
  });
  return dbp;
}

export async function saveEntry(entry: Entry, photos: Photo[] = []): Promise<void> {
  const d = await db();
  const tx = d.transaction(['entries', 'photos'], 'readwrite');
  for (const p of photos) await tx.objectStore('photos').put(p);
  await tx.objectStore('entries').put(entry);
  await tx.done;
}

export async function getEntry(id: string): Promise<Entry | undefined> {
  return (await db()).get('entries', id);
}

/** 최신순 */
export async function listEntries(): Promise<Entry[]> {
  const all = await (await db()).getAll('entries');
  return all.sort((a, b) => (a.date === b.date ? b.createdAt - a.createdAt : a.date < b.date ? 1 : -1));
}

export async function deleteEntry(entry: Entry): Promise<void> {
  const d = await db();
  const tx = d.transaction(['entries', 'photos'], 'readwrite');
  for (const id of entry.photoIds) await tx.objectStore('photos').delete(id);
  await tx.objectStore('entries').delete(entry.id);
  await tx.done;
}

export async function getPhoto(id: string): Promise<Photo | undefined> {
  return (await db()).get('photos', id);
}

export async function putPhoto(photo: Photo): Promise<void> {
  await (await db()).put('photos', photo);
}

export async function loadSettings(): Promise<Settings> {
  const s = (await (await db()).get('kv', 'settings')) as Partial<Settings> | undefined;
  return { ...DEFAULT_SETTINGS, ...s };
}

export async function storeSettings(s: Settings): Promise<void> {
  await (await db()).put('kv', s, 'settings');
}

export function uid(): string {
  return crypto.randomUUID?.() ?? `${Date.now().toString(36)}${Math.random().toString(36).slice(2)}`;
}
