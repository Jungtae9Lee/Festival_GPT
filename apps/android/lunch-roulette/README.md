# 오늘 뭐 먹지 (룰렛)

점심 메뉴를 룰렛으로 정해 주는 간단한 안드로이드 앱입니다. 원스토어 등록 연습용입니다.

- 패키지명: `com.festivalgpt.lunchroulette` / 앱 이름: 오늘 뭐 먹지
- 메뉴 추가·삭제(최대 20개, 이름 12자, 중복 불가). 기본 메뉴 8개(김치찌개, 짜장면, 돈까스, 비빔밥, 초밥, 떡볶이, 제육볶음, 쌀국수)가 미리 들어 있고, `기본 메뉴로` 버튼으로 되돌릴 수 있습니다.
- 메뉴 목록은 DataStore(Preferences)에 저장되어 앱을 껐다 켜도 유지됩니다. 모두 지운 상태도 그대로 유지됩니다.
- 원판은 메뉴 개수만큼 색으로 나뉘고, `돌리기!`를 누르면 약 3.4초 동안 회전한 뒤 결과를 크게 보여 줍니다. `다시 돌리기` 가능. 메뉴가 2개 미만이면 돌릴 수 없습니다.

## 룰렛 연출 (v0.2)

- 결과를 먼저 뽑고, 바늘(12시)이 그 칸 안쪽(18~82% 지점)에 오도록 회전 각도를 역산하므로 멈춘 칸과 결과가 항상 같습니다.
- 짧게 가속(앞 12%)한 뒤 긴 감속 곡선으로 서서히 멈춥니다(`SpinEasing`, 위치·속도가 이어지는 구간별 곡선). 5~6바퀴.
- 칸이 바늘을 지날 때마다 바늘이 튕기고(스프링), 바늘 아래 칸이 밝아지며, 가벼운 틱 진동(`CLOCK_TICK`, 40ms 미만 간격은 생략)이 납니다. 결과 카드에는 지금 바늘이 가리키는 메뉴가 실시간으로 바뀌어 보입니다.
- 멈추는 순간: 확인 진동(API 30+ `CONFIRM`, 그 아래는 `LONG_PRESS`), 원판이 살짝 커졌다 돌아오고, 당첨 칸은 흰 테두리·나머지는 어둡게, 결과 카드는 노란색으로 바뀌며 글자가 통통 튀며 나타납니다.
- 회전 중에는 돌리기 버튼과 메뉴 편집이 비활성입니다. 회전 중 화면을 돌려도 애니메이션이 이어지고, 액티비티가 다시 만들어지는 경우에도 이미 정해진 결과로 바로 정착합니다(`rememberSaveable`).
- 진동은 `View.performHapticFeedback`을 쓰므로 VIBRATE 권한이 필요 없고 시스템 진동 설정을 따릅니다.
- 속도·느낌은 `SpinConfig.kt` 상수(시간, 바퀴 수, 가속 비율, 감속 세기, 틱 간격, 바늘 튕김 각도, 결과 펄스)로 조절합니다.
- 가로 화면에서는 원판과 조작부가 좌우로 배치되며, 회전·다크 모드 전환 중에도 룰렛이 끊기지 않습니다.
- 권한 없음(인터넷 포함), 외부 서버·API 없음.

## 기술 스택

Kotlin + Jetpack Compose(Material 3), 단일 Activity.
AGP 9.5.3(내장 Kotlin) · Kotlin 2.5.0(Compose 컴파일러 플러그인) · Gradle 9.9.3 · Compose BOM 2026.12.00 · DataStore 1.3.0.
minSdk 24 / targetSdk 36 / compileSdk 37.1.

## 빌드

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew assembleDebug
# 결과: app/build/outputs/apk/debug/app-debug.apk (디버그 서명)
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

필요한 SDK 플랫폼(android-37.1)은 AGP가 자동으로 내려받습니다.

## 검증 결과 (에뮬레이터 Medium_Phone_API_37.0, emulator-5554)

`aapt2 dump badging`:
- package `com.festivalgpt.lunchroulette`, versionCode 2(versionName 0.2), targetSdkVersion 36, label `오늘 뭐 먹지`
- uses-permission: `com.festivalgpt.lunchroulette.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`만 있음. androidx.core가 자동으로 넣는 앱 내부 전용 signature 권한이며, 사용자에게 요청하는 권한은 없습니다.
- native-code: arm64-v8a, armeabi-v7a, x86, x86_64 (androidx 라이브러리의 작은 .so, 64비트 포함)

직접 조작해 확인한 항목:
- 첫 실행 시 기본 메뉴 8개 표시, 돌리기 → 감속 회전 후 정지, 바늘이 가리킨 조각과 결과가 일치(세로·가로 여러 번)
- 메뉴 삭제, 추가(`Pizza`), 중복 추가 시 "이미 있는 메뉴예요" 오류
- 앱 강제 종료 후 재실행 시 목록 유지(빈 목록 포함), `기본 메뉴로` 복원
- 메뉴 0개일 때 빈 원판과 안내 문구, 돌리기 버튼 비활성
- 가로 화면 배치, 다크 모드, 회전 중 화면을 돌려도 애니메이션과 결과 유지
- logcat에 FATAL EXCEPTION / ANR 없음
- v0.2: 회전 중 바늘 튕김·칸 밝힘·실시간 메뉴 표시, 결과 강조(`screenshots/06~08`), 회전 도중 가로로 돌려도 결과 일치, 회전 도중 뒤로가기 후 재실행 시 정상 초기 화면. 진동 자체는 에뮬레이터라 체감 확인 못 함

스크린샷: [`screenshots/`](screenshots/)

## 알려진 한계

- 원판 왼쪽 절반의 글자는 바깥 방향으로 쓰여 있어 뒤집혀 보입니다(일반적인 룰렛 표기 방식).
- 키보드가 열려 있으면 입력칸 아래 오류 문구가 키보드에 가려질 수 있습니다.
- 한글 입력은 adb로 자동화할 수 없어 에뮬레이터에서는 영문으로만 추가를 시험했습니다.
