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

## 애니메이션 (v0.2)
- **사다리 그리기**: 세로줄이 위→아래로 뻗은 뒤 가로줄이 위에서부터 하나씩 왼→오른쪽으로 나타남(약 1.5~2초). 그리는 동안 버튼 비활성화
- **말 이동**: 출발점에서 맥박 치는 말이 경로를 따라 실제로 내려가며 지나간 선을 참가자 색으로 칠함. 길이 기준 이동이라 가로줄에서 꺾이는 모습이 보이고,
  꺾일 때마다 가벼운 햅틱(SegmentTick). 천천히 출발→가속→도착 직전 길게 감속(CubicBezier 0.55,0,0.25,1), 2.3~3.8초
- **기대감**: 말이 지나는 세로줄의 결과칸 테두리가 깜빡이고, 80% 이후 상태 문구가 `두근두근… ○○ 님의 결과는?`
- **결과 강조**: 결과칸이 1.22배로 튀었다 출렁이며 돌아오고 색이 번쩍임, 상태 카드 결과 문구도 튐, 확인 햅틱(Confirm)
- **전체 결과 보기**: 남은 사람을 왼쪽부터 한 명씩 0.45배 시간으로 내려보낸 뒤 결과표. 진행 중 버튼이 `건너뛰기`로 바뀜
- 진행 중에는 이름·전체 결과·다시 섞기 비활성화(중복 실행 방지). `수정`/뒤로 가기는 언제나 가능하며 진행 중 연출을 취소
- 타임라인은 ViewModel(viewModelScope + 시작 시각)에 있어 **회전해도 연출이 끊기지 않고 이어서 진행**
- 속도 조절: `AnimConfig.kt` — `SPEED`(전체 배속) 하나만 바꾸거나 단계별 ms 상수를 조절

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

### v0.2 애니메이션 검증 (2026-12-04, 에뮬레이터 API 37)
사다리 그리기 → 한 명 타기(진행 중 다른 이름 탭 무시됨 확인) → 결과 강조 → 전체 결과 순차 진행 → 결과표,
진행 중 가로 회전(이어서 진행), 진행 중 뒤로 가기(입력 화면으로, 크래시 없음). logcat FATAL/ANR 없음. 햅틱은 에뮬레이터라 체감 확인 못 함.

| 파일 | 내용 |
|---|---|
| `screenshots/v0.2_animation.mp4` | 화면 녹화(그리기 → 한 명 → 전체 결과) |
| `screenshots/v0.2_01_building.png` | 가로줄이 하나씩 나타나는 중 |
| `screenshots/v0.2_02_running.png` | 말이 꺾이며 내려가는 중, 후보 결과칸 깜빡임 |
| `screenshots/v0.2_03_arrival.png` | 도착 직후 결과칸 강조 |
| `screenshots/v0.2_04_reveal_all.png` | 전체 결과 순차 진행 (3/4, 두근두근, 건너뛰기) |
| `screenshots/v0.2_05_rotated_mid_run.png` | 진행 중 가로 회전 |
