# 사다리 타기 (com.festivalgpt.ladder)

원스토어 등록 연습용 안드로이드 앱. 참가자 2~8명과 같은 수의 결과(당첨/꽝/커피 쏘기 등)를 입력하면
랜덤 사다리를 그려 주고, 참가자를 누르면 경로가 애니메이션으로 내려가며 결과를 보여 줍니다.

- 입력: 인원 −/+ (2~8명), 이름·결과 입력 (비우면 `참가자 N` / `당첨`·`커피 쏘기`·`꽝` 예시 사용)
- 사다리: Compose `Canvas`로 그림. 같은 높이에 붙은 가로줄이 생기지 않고, 이웃한 세로줄 쌍마다 가로줄이 최소 2개 있음.
  아무도 자리를 바꾸지 않는 사다리는 다시 뽑음
- 플레이: 이름을 누르면 참가자 색으로 경로 애니메이션 → 결과칸에 이름 표시, 상단에 `이름 → 결과`
- `전체 결과 보기`(모든 경로 + 결과표 대화상자), `다시 섞기`(새 사다리), `수정`(입력 화면으로, 뒤로 가기도 같음)
- 세로/가로 레이아웃, 라이트/다크 테마, 화면을 돌려도 상태 유지(ViewModel)
- **권한 없음**(인터넷 포함), 외부 서버·API 없음

## 기술
Kotlin + Jetpack Compose(Material 3), 단일 Activity.
AGP 9.5.3(내장 Kotlin) · Kotlin Compose 플러그인 2.5.0 · Gradle 9.9.3 · Compose BOM 2026.11.01.
compileSdk 37.1, targetSdk 36, minSdk 24.

## 빌드
```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew assembleDebug
# 결과물: app/build/outputs/apk/debug/app-debug.apk (디버그 서명)
```
Compose 1.13이 compileSdk 37.1을 요구해서, 처음 빌드할 때 AGP가 SDK Platform 37.1을 자동으로 받습니다.

## 검증 결과 (2026-12-04, 에뮬레이터 API 37, 1080×2400)
- `aapt2 dump badging`: package `com.festivalgpt.ladder`, minSdk 24, targetSdk 36, 라벨 `사다리 타기`,
  `uses-permission` 없음(androidx.core가 넣는 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`은 매니페스트에서 제거),
  native-code에 arm64-v8a/x86_64 포함(androidx.graphics.path)
- 입력(인원 변경, 영문 이름·결과 입력) → 사다리 생성 → 참가자 탭 애니메이션 → 결과 표시
  → 전체 결과 보기 → 다시 섞기 → 수정 흐름 확인
- 가로 회전(상태 유지), 다크 모드, 8명 배치 확인. logcat에서 FATAL EXCEPTION/ANR 없음

| 파일 | 내용 |
|---|---|
| `screenshots/01_setup.png` | 입력 화면 (6명, 키보드 표시) |
| `screenshots/02_animating.png` | 경로 애니메이션 진행 중 |
| `screenshots/03_all_results.png` | 전체 결과 대화상자 |
| `screenshots/04_landscape_dark.png` | 가로 + 다크 모드, 다시 섞은 뒤 애니메이션 |
| `screenshots/05_dark_8players.png` | 8명, 전체 공개 상태 |
