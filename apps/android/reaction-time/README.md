# 반응속도 테스트

원스토어 등록 연습용으로 만든 간단한 안드로이드 앱입니다.

- 빨간 화면(기다리세요) → 1.5~5초 랜덤 후 초록 화면(지금 탭!) → 탭까지 걸린 시간(ms) 표시
- 초록 전에 탭하면 주황 화면 「너무 빨라요!」 → 탭하면 그 회차만 다시
- 5회 측정 후 평균, 회차별 기록, 기록에 따른 한 줄 평가
- 최고 평균 / 최고 단일 기록 저장(SharedPreferences, 앱을 껐다 켜도 유지), 기록 초기화
- 시작 시각은 초록 화면이 실제로 그려진 프레임 기준, 탭 시각은 터치 이벤트 시각 기준으로 계산

## 연출 (v0.2)

측정 구간(빨강→초록 전환, 탭 시각 계산)에는 애니메이션을 넣지 않고 즉시 처리한다. 연출은 그 앞뒤에만 있다.

- **기다리는 중(빨강)**: "기다리세요…"가 일정한 박자로 숨쉬듯 커졌다 작아짐 (타이밍 힌트 없음)
- **신호(초록)**: 페이드 없이 첫 프레임부터 완전한 초록
- **너무 빨라요**: 주황으로 전환 + 글자 좌우 흔들림 + 원숭이 이모지 튀어나옴 + 거부 햅틱. 0.7초간 탭 잠금(연타로 바로 재시작 방지) 후 "탭해서 다시 하기" 등장
- **회차 결과**: 0 → ms 카운트업(감속 이징) → 톡 튀는 확대 + 햅틱. 최고 한 방 갱신이면 숫자가 금색으로 바뀌고 「🔥 최고 한 방 갱신!」. 연출이 끝날 때까지 탭 잠금, 진행 점도 톡 튀며 채워짐
- **5회 평균 공개**: 약 2.4초 「평균 계산 중…」 — 숫자가 가속→감속(ease-in-out)으로 굴러가며 흔들림 폭이 줄어 실제 평균에 안착, 진행바와 회차 기록이 하나씩 켜짐, 틱 햅틱
- **결과 화면**: 평균 숫자가 크게 '쿵' 하고 자리 잡음(스프링). 평가 문구·버튼은 약 0.9초 뒤 등장, 그 전엔 버튼 비활성화. 최고 평균 갱신이면 숫자가 주황-금색, 🏆 배지 튕겨 나옴, 꽃가루, 성공 햅틱
- 화면(홈/게임/결과) 사이는 짧은 페이드
- 햅틱은 `View.performHapticFeedback`만 사용 → 권한 추가 없음, 시스템 햅틱 설정을 따름
- 연출 상태(잠금·진행률 시작 시각)는 ViewModel에 있어 **회전해도 이어지고**, 뒤로 가기는 언제든 홈으로(진행 중인 타이머 취소)

**속도 조절**: `app/src/main/java/com/festivalgpt/reactiontime/Anim.kt`의 `object AnimConfig`의 `SPEED`(전체 배율, 1.0 기본) 또는 개별 상수(`CALC_MS`, `COUNT_UP_MS` 등)를 바꾸면 된다.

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

### v0.2 연출 확인 (에뮬레이터, 자동 탭 스크립트)

- 너무 빨라요 잠금 중 탭은 무시되고, 잠금 후 탭하면 재시작
- 카운트업 중간(86 ms) → 최종(127 ms, 금색 + 최고 한 방 배지) 캡처
- 계산 중 화면 → 결과 화면에서 공개 전 버튼 비활성화 → 평가·🏆·꽃가루·버튼 활성화 순서 확인
- 계산 중 가로로 회전해도 진행이 이어지고 정상 안착, 게임 중 뒤로 가기 → 홈, logcat에 크래시/ANR 없음
- 햅틱은 에뮬레이터라 체감 확인 못 함
- 스크린샷: `06_too_early_shake`, `07_round_best`, `08_calculating`, `09_new_best_confetti`, `10_calc_rotated`

> 에뮬레이터 스크린샷의 기록(70~180ms)은 자동 탭 스크립트가 측정한 값이라 사람보다 빠릅니다.
