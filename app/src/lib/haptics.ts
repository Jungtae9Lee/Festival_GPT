// iOS PWA는 진동이 거의 안 되므로 시각 피드백이 기본이고, 이건 안드로이드용 보너스다.
const PATTERN = { light: 8, medium: 18, success: [12, 60, 12], warning: [30, 50, 30] } as const;
export function haptic(kind: keyof typeof PATTERN) {
  try {
    navigator.vibrate?.(PATTERN[kind] as number | number[]);
  } catch {
    /* 무시 */
  }
}
