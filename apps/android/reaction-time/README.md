# 반응속도 테스트

원스토어 등록 연습용으로 만든 간단한 안드로이드 앱입니다.

- 빨간 화면(기다리세요) → 1.5~5초 랜덤 후 초록 화면(지금 탭!) → 탭까지 걸린 시간(ms) 표시
- 초록 전에 탭하면 주황 화면 「너무 빨라요!」 → 탭하면 그 회차만 다시
- 5회 측정 후 평균, 회차별 기록, 기록에 따른 한 줄 평가
- 최고 평균 / 최고 단일 기록 저장(SharedPreferences, 앱을 껐다 켜도 유지), 기록 초기화
- 시작 시각은 초록 화면이 실제로 그려진 프레임 기준, 탭 시각은 터치 이벤트 시각 기준으로 계산

| 항목 | 값 |
|---|---|
| 패키지명 | `com.festivalgpt.reactiontime` |
| 기술 | Kotlin, Jetpack Compose(Material 3), 단일 Activity + ViewModel |
| SDK | minSdk 24 / targetSdk 36 / compileSdk 37.2 |
| 권한 | 없음 (인터넷 포함). AndroidX가 넣는 내부 권한도 매니페스트에서 제거 |
| 빌드 도구 | Gradle 9.9.3(래퍼), AGP 9.5.3, Kotlin 2.5.0, Compose BOM 2026.12.00 |

## 빌드

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk (디버그 서명, 약 13MB)
```

폰에 설치: `adb install -r app/build/outputs/apk/debug/app-debug.apk`

## 검증 결과 (에뮬레이터 Medium Phone, API 37)

- `aapt2 dump badging`: 패키지 `com.festivalgpt.reactiontime`, minSdk 24, targetSdk 36, **uses-permission 없음**, native-code에 arm64-v8a/x86_64 포함
- 시작 → 빨강 → 초록 → 결과 → 5회 → 평균/평가 화면까지 끝까지 진행 (초록 화면을 픽셀로 감지해 자동으로 탭하는 스크립트 사용)
- 초록 전에 탭하면 「너무 빨라요」로 가고, 다시 탭하면 같은 회차 재시작
- 강제 종료 후 다시 실행해도 최고 기록 유지, 기록 초기화 대화상자 동작
- 가로 화면: 홈/결과는 2단 레이아웃, 게임 도중 회전해도 진행 상태 유지
- 다크 모드, 뒤로 가기(게임 중 → 홈) 확인
- logcat에 FATAL EXCEPTION / ANR 없음

스크린샷: `screenshots/` (홈, 초록 화면, 너무 빨라요, 결과-다크 모드, 가로 결과)

> 에뮬레이터 스크린샷의 기록(70~180ms)은 자동 탭 스크립트가 측정한 값이라 사람보다 빠릅니다.
