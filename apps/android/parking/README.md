# 어디 댔지 — 주차 위치 기억 (v0.1)

지하주차장에서 "몇 층 어디였지?"를 없애는 안드로이드 앱입니다. 큰 버튼 한 번, 층 한 번, 구역 몇 번 누르면 끝.
서버·API·로그인 없이 폰 안에서만 동작합니다(인터넷 권한 없음).

- 앱 이름: **어디 댔지** / 패키지: `com.festivalgpt.parking` / versionCode 1, versionName 0.1 (설정 › 앱 정보에 `v0.1` 표시)

## 기능

- **여기 주차**: 홈의 큰 노란 버튼 → 입력 화면.
  - 층: B4~B1 / 1F~4F 버튼, ∨∧ 로 B9~20F, `야외`. 기록이 쌓이면 **자주 쓰는 층**이 맨 위에 나옵니다.
  - 구역: A~Z 문자 줄 + 숫자 패드(최대 4자리) → `C-17`, `C`, `17` 형태.
  - 사진(선택): 기본 카메라 앱으로 찍기 또는 앨범에서 1장. 앱 전용 폴더에 1600px JPEG로 줄여 저장(EXIF 회전 보정).
  - 메모(선택, 60자), 위치(선택, 야외 주차용).
- **저장 확인 연출**: 노란 원이 튀어나오고 체크가 그려진 뒤 "B2 · C-17"이 올라오는 1.5초 연출. 이어서 홈 카드의 층 표지가 크게 들어와 자리 잡고 테두리 파동이 두 번 퍼집니다.
- **현재 주차 카드**: 층(노란 표지, 84sp)과 구역을 가장 크게, "지하 2층" 풀이, 메모, 사진(누르면 전체 화면), 주차 시각(주차비 계산용 시작 시각), 실시간 경과 시간(1초 갱신), 예상 주차비(설정한 경우).
- **길 안내**: 위치를 저장했으면 `구글 지도`(도보 내비 `google.navigation:`) / `카카오맵`(`kakaomap://route`) 버튼. 앱이 없으면 `geo:` 인텐트로 다른 지도 앱에서 엽니다.
- **출차 완료**: 확인 후 기록 종료 → 최근 기록(최대 50건, 넘치면 오래된 사진부터 삭제). 기록을 누르면 상세(주차·출차 시각, 시간, 요금, 사진, 지도) / 삭제.
- **홈 화면 위젯**(3×1, 크기 조절 가능): 층 표지 + 구역 + 경과 시간(Chronometer라 위젯이 스스로 초를 셉니다) + 주차 시각. 누르면 앱 열기.
- **주차 N시간 경과 알림**(선택): 끔/1/2/3/4/6시간. `AlarmManager.setWindow`(10분 창) 사용 — 정확한 알람 권한 불필요, 최대 10분 늦을 수 있음. 출차하면 취소.
- **주차비 계산**: 기본 시간·요금, 추가 단위·요금, 하루 최대. 0이면 표시 안 함.
- 라이트/다크 모드(시스템 따라감), 세로/가로, 한국어 UI.

## 디자인

주차장 표지판에서 가져온 팔레트: 콘크리트 회색 바탕(`#F2F1EE` / 다크 `#111213`) + 먹색 글자 + 강조색은 **안전 노랑**(`#FFC31F`) 하나.
노랑은 면(층 표지, 주 버튼)에만 쓰고 글자에는 쓰지 않습니다. 글꼴은 Pretendard(Regular/SemiBold/ExtraBold, SIL OFL 1.1, `PRETENDARD_LICENSE.txt`), 숫자는 tabular-nums.
아이콘은 외부 라이브러리 없이 Canvas로 같은 선 굵기로 직접 그렸습니다(`Glyphs.kt`). 주요 터치 영역은 48~64dp.

## 애니메이션 원칙

저장 확인·층 강조는 `withFrameNanos`로 실제 경과 시간을 재는 `runFrames()`(`Motion.kt`)로 재생합니다.
Compose tween/spring은 기기의 애니메이터 배율(개발자 옵션·절전 모드)을 곱해서 0이면 즉시 끝나 버리기 때문입니다.
`adb shell settings put global animator_duration_scale` 0 / 0.5 / 1에서 모두 같은 길이로 재생되는 것을 확인했습니다(아래 검증).

## 권한 (최소)

| 권한 | 언제 | 화면 안내 |
|---|---|---|
| `ACCESS_FINE/COARSE_LOCATION` | 입력 화면 "현재 위치도 저장"을 켤 때만 | 요청 전 설명 대화상자 + 스위치 아래 문구 |
| `POST_NOTIFICATIONS` (13+) | 설정에서 경과 알림을 켤 때만 | 요청 전 설명 대화상자 |
| 카메라 | **요청하지 않음** — `ACTION_IMAGE_CAPTURE`로 기본 카메라 앱 사용 | 설정 › 권한과 데이터 |
| 사진 | **요청하지 않음** — Photo Picker로 고른 1장만 | 설정 › 권한과 데이터 |

백그라운드 위치, 인터넷, 정확한 알람 권한 없음. 위치는 Google Play 서비스 없이 `LocationManager`(fused/gps/network)만 사용.

## 구조

```
app/src/main/java/com/festivalgpt/parking/
  ParkingModel.kt      데이터 클래스, 계산(층 이동·구역·경과·요금), JSON 코덱
  ParkingRepository.kt DataStore(Preferences)에 현재 주차·기록·설정 저장
  ParkingViewModel.kt  화면 상태, 입력 초안(회전에도 유지), 저장/출차
  Platform.kt          사진 저장, 위치, 지도 인텐트, 경과 알림
  ParkingWidget.kt     홈 화면 위젯(RemoteViews)
  App.kt               화면 전환 + 저장 확인 연출
  HomeScreen.kt / EntryScreen.kt / SettingsScreen.kt
  Theme.kt Components.kt Glyphs.kt Motion.kt
app/src/test/.../ParkingLogicTest.kt   단위 테스트 10개
```

## 빌드

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew assembleDebug testDebugUnitTest
# 결과: app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

AGP 9.5.3 · Kotlin 2.5.0 · Gradle 9.9.3 · Compose BOM 2026.12.00 · DataStore 1.3.0 · minSdk 24 / targetSdk 36 / compileSdk 37.1.

## 검증 결과

에뮬레이터 `Parking_Phone`(Android 17 / API 37, 1080×2400, Google Play 이미지)에서 직접 눌러 확인했습니다.

`aapt2 dump badging`: package `com.festivalgpt.parking`, versionCode 1 / versionName 0.1, targetSdk 36, label `어디 댔지`.
권한은 위치 2개·알림 1개뿐이고, 나머지 하나(`DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`)는 androidx.core가 넣는 앱 내부 전용 signature 권한입니다. 인터넷 권한 없음.

확인한 것:
- 단위 테스트 10개 통과(`ParkingLogicTest`: 층 이동, 구역 형식, 숫자 패드, 경과 표시, 요금 계산·하루 최대, 자주 쓰는 층, JSON 왕복)
- 여기 주차 → B2 / C-17 입력 → 기본 카메라로 사진 촬영(1200×1600 JPEG로 저장) → 메모 → 위치 스위치: 설명 대화상자 → 시스템 권한 → `geo fix`로 위치 획득(오차 5m) → 저장 연출 → 홈 카드 층 강조
- 애니메이터 배율 0 / 0.5 / 1에서 저장 연출이 1초 넘게 그대로 재생됨(탭 1초 뒤 캡처에 체크·문구가 보임). 배율은 1로 되돌림
- 입력 중 가로로 회전해도 고른 층(3F)·구역 유지, 뒤로가기로 수정 취소 시 원래 값(B2) 유지
- 앱 강제 종료 후 재실행 시 현재 주차·기록·설정 유지
- 설정: 경과 알림 2시간 → 알림 권한 설명 → 허용 → `dumpsys alarm`에 2시간 뒤 알람(10분 창) 예약 확인, 출차 시 취소 확인
- 주차비 규칙(30분 2,000원 + 10분당 500원, 하루 최대 20,000원) → 카드에 예상 주차비 표시
- 구글 지도 버튼 → Google Maps 실행, 카카오맵 버튼(미설치) → `geo:`로 Google Maps 대체 실행, 기록 상세의 "지도에서 위치 보기"
- 출차 완료 → 최근 기록, 기록 상세(주차·출차 시각, 시간, 요금, 사진), 다음 입력에 "자주" 층(B2) 표시
- 홈 화면 위젯 추가 → 층·구역·"경과 01:50"·주차 시각 표시, 새 주차/수정 시 즉시 갱신, 위젯을 누르면 앱 열림
- 다크 모드(입력·카드·기록), 가로 화면
- 수정 후 logcat에 FATAL EXCEPTION / ANR 없음(설정 화면 TextField 라벨의 em/sp 혼용 크래시는 발견 후 수정)

못 한 것:
- 경과 알림이 실제로 뜨는 순간(2시간 대기 필요, 에뮬레이터 시계를 바꿀 루트 권한 없음) — 예약·취소까지만 확인
- 카카오맵 설치 상태의 길 안내, 실기기 지하주차장 GPS, 진짜 사진 화질(에뮬레이터 가상 장면은 원래 블록 모양)
- 한글 메모 입력(adb로 한글 입력 불가, 영문으로 시험)

스크린샷: [`screenshots/`](screenshots/)

## 원스토어 출시 체크리스트 (초안)

- [ ] 릴리스 키스토어 생성·보관(분실 시 업데이트 불가), `signingConfigs` 설정 후 `./gradlew assembleRelease` (또는 bundle) — R8 축소 켠 빌드에서 위젯·알림·사진·DataStore 동작 재확인
- [ ] 원스토어 개발자 센터 앱 등록: 앱 이름 "어디 댔지", 카테고리 생활/교통, 패키지명 `com.festivalgpt.parking`
- [ ] 아이콘 512×512 PNG, 스크린샷(세로 최소 4장: 홈 빈 화면, 입력, 주차 카드, 위젯/다크), 대표 이미지
- [ ] 앱 설명·짧은 소개: "지하주차장 몇 층 어디였는지 두 번 눌러 기억"
- [ ] 개인정보 처리방침 URL: 위치·사진을 기기 밖으로 보내지 않음, 수집·전송 없음 명시 (위치 권한이 있어 필요)
- [ ] 권한 사용 목적 기재: 위치(야외 주차 길 안내, 사용자가 켤 때만), 알림(경과 알림)
- [ ] 이용등급: 전체 이용가 / 광고 없음 / 인앱 결제 없음
- [ ] 원스토어 대상 기기(삼성·LG·저사양) 실기기 확인, Android 7.0(API 24) 기기 1대
- [ ] 원스토어 SDK 불필요(무료·인앱 없음) 확인
- [ ] 버전 올릴 때 versionCode 증가

## 알려진 한계 / 다음 버전

- 재부팅하면 예약된 경과 알림이 사라집니다(BOOT_COMPLETED 재예약 예정).
- 주차 시각을 나중에 고칠 수 없습니다(“10분 전에 댔어요” 조정 예정).
- 위젯은 단색 시스템 글꼴, 사진 미리보기 없음.
- 기록 검색·즐겨찾는 주차장(장소별 요금표 저장) 없음.
- 가로 화면 입력 화면은 미리보기·저장 버튼이 높아 스크롤 영역이 좁습니다.
- 디버그 APK 약 17MB(Pretendard 3종 약 4.7MB 포함). 릴리스에서는 R8로 줄어들고, 글꼴 서브셋도 검토.
