export type Tone = 'haeta' | 'haeyo';
export type Length = 'short' | 'normal' | 'long';
export type FontKey = 'serif' | 'hand' | 'gothic';
export type LayoutKind = 'overlay' | 'margin' | 'blank';

export interface Point {
  x: number;
  y: number;
}

/** 기기 안에서 계산한 사진 특징 (0~1). 레이아웃 규칙과 목업 사진 고르기에 쓴다. */
export interface PhotoStats {
  topLuma: number;
  topComplexity: number;
  bottomLuma: number;
  bottomComplexity: number;
  focus: Point;
  /** 또렷함·색 생동감. 목업 모드 사진 고르기 점수 */
  vivid: number;
}

export interface Photo {
  id: string;
  name: string;
  blob: Blob; // 긴 변 1440px JPEG
  thumb: Blob; // 긴 변 480px JPEG
  width: number;
  height: number;
  takenAt?: string; // EXIF 촬영 시각 (ISO)
  stats: PhotoStats;
  aiFocus?: Point;
  caption?: string;
}

export interface Diary {
  title: string;
  body: string;
  overlay: string;
}

export interface CardLayout {
  kind: LayoutKind;
  textPos: 'top' | 'bottom';
  scrim: number; // 0.58 기본, 밝은 사진이면 0.70
}

export interface Entry {
  id: string;
  date: string; // YYYY-MM-DD
  transcript: string;
  diary: Diary;
  tone: Tone;
  length: Length;
  edited: boolean;
  people: string[];
  mood: string;
  photoIds: string[];
  bgPhotoId?: string;
  pickReason?: string;
  font: FontKey;
  layout: CardLayout;
  source: 'ai' | 'mock';
  createdAt: number;
  updatedAt: number;
}

export interface Settings {
  theme: 'system' | 'light' | 'dark';
  forceMock: boolean;
  tone: Tone;
  font: FontKey;
}

export const DEFAULT_SETTINGS: Settings = { theme: 'system', forceMock: false, tone: 'haeta', font: 'serif' };
