# 어디 댔지 — 주차 위치 기억 (v0.2)

지하주차장에서 "몇 층 어디였지?"를 없애는 안드로이드 앱입니다. 큰 버튼 한 번, 층 한 번, 구역 몇 번 누르면 끝.
서버·API·로그인 없이 폰 안에서만 동작합니다(인터넷 권한 없음).

- 앱 이름: **어디 댔지** / 패키지: `com.festivalgpt.parking` / versionCode 2, versionName 0.2 (설정 › 앱 정보에 `v0.2` 표시)

## v0.2에서 바뀐 점

- **사진으로 층·구역 자동 입력**: 입력 화면 맨 위 `표지 찍기` / `앨범에서` → 기둥·벽 표지 글자를 기기 안에서 읽어 층·구역을 채웁니다.
  흐름: 사진 → 읽는 중 연출(어두워진 사진 위로 노란 스캔 선 왕복 + 모서리 표시, 최소 1.4초) → 찾은 후보를 **칩**으로 보여 주고 첫 후보를 자동 선택(미리보기 층 표지가 톡 튐) → 다른 칩을 누르거나 아래 버튼으로 고치고 `이대로 확인`.
  못 읽으면 "표지 글자를 찾지 못했어요" + `다시 읽기`, 아래 수동 입력은 그대로.
  - 읽는 형태(`SignParser.kt`): 층 `B2`, `B2F`, `B2층`, `지하2층`, `지하 2`, `2층`, `지상 3층`, `3F` / 구역 `C-17`, `C17`, `C 17`, `C구역 17(번)`, 한 줄에 `C`만 + 한 줄에 `17`만, `17번`.
    `B-12`·`B12`는 구역으로 봅니다(층은 B 뒤 한 자리). 구역 번호 안의 O/I/L은 0/1로 고침, 전각 문자 처리, `3번출구`·`EXIT` 등은 무시. 글자가 큰 줄(표지)이 먼저 후보가 됩니다.
- **주차비 계산 제거**: 카드·기록 상세·설정의 요금 표시/설정을 모두 뺐습니다(예전 요금 설정 값은 자주 쓰는 주차장을 저장할 때 지움). 경과 시간은 그대로.
- **자주 쓰는 주차장** 한 곳: 설정(또는 입력 화면 링크)에서 이름(예: 회사)과 쓰는 층을 고르면, 입력 화면 맨 위에 그 층만 64dp 큰 버튼으로 나옵니다. 다른 층은 `다른 층 고르기`로 펼침. 설정 전에는 v0.1처럼 전체 층 + "자주" 줄.

### 글자 인식 방식: Google ML Kit Text Recognition v2 한국어 — 번들 모델

| | 번들 `com.google.mlkit:text-recognition-korean:16.0.1` (채택) | Play 서비스 `play-services-mlkit-text-recognition-korean:16.0.2` |
|---|---|---|
| release APK (v0.1 4.67MB 기준) | 전체 ABI 48.1MB → **ARM 2종 + .so 압축 15.09MB (+10.4MB)** | 5.13MB (+0.46MB) |
| Play 서비스 없는 기기 | 동작 | 동작 안 함 |
| 첫 사용 | 바로 | Play 서비스가 모델을 내려받아야 함(오프라인·첫 실행 실패 가능) |

원스토어 배포 대상에는 Play 서비스가 없거나 오래된 기기도 있고, 지하주차장은 오프라인인 경우가 많아 번들을 골랐습니다.
크기는 `abiFilters arm64-v8a, armeabi-v7a`(x86은 에뮬레이터 전용, -23MB)와 `useLegacyPackaging = true`(.so 압축, -10MB)로 줄였습니다. 설치 후 차지 공간은 .so가 풀려 더 큽니다(약 +20MB).
한국어 인식기는 영문·숫자도 함께 읽습니다. Tesseract 등 다른 무료 온디바이스 OCR은 한국어 모델만 수십 MB이고 표지 같은 큰 글자·기울어진 사진 인식이 약해 제외했습니다.

ML Kit가 사용 통계 전송용으로 넣는 `INTERNET` 권한은 매니페스트에서 `tools:node="remove"`로 뺐습니다(인식은 앱 안 모델만 사용). 통계 업로드 작업은 조용히 재시도만 하고 앱은 정상(강제 실행으로 확인). `ACCESS_NETWORK_STATE`는 라이브러리 작업 스케줄러용으로 남음(정보 읽기 없는 일반 권한).
R8 full mode에서 ML Kit 내부 필드가 지워져 인식 시 NPE가 나서 `app/proguard-rules.pro`에 ML Kit keep 규칙을 넣었습니다.

## 기능

- **여기 주차**: 홈의 큰 노란 버튼 → 입력 화면.
  - 층: B4~B1 / 1F~4F 버튼, ∨∧ 로 B9~20F, `야외`. 기록이 쌓이면 **자주 쓰는 층**이 맨 위에 나옵니다.
  - 구역: A~Z 문자 줄 + 숫자 패드(최대 4자리) → `C-17`, `C`, `17` 형태.
  - 사진(선택, 찍으면 층·구역 자동 입력): 기본 카메라 앱으로 찍기 또는 앨범에서 1장. 앱 전용 폴더에 1600px JPEG로 줄여 저장(EXIF 회전 보정).
  - 메모(선택, 60자), 위치(선택, 야외 주차용).
- **저장 확인 연출**: 노란 원이 튀어나오고 체크가 그려진 뒤 "B2 · C-17"이 올라오는 1.5초 연출. 이어서 홈 카드의 층 표지가 크게 들어와 자리 잡고 테두리 파동이 두 번 퍼집니다.
- **현재 주차 카드**: 층(노란 표지, 84sp)과 구역을 가장 크게, "지하 2층" 풀이, 메모, 사진(누르면 전체 화면), 주차 시각, 실시간 경과 시간(1초 갱신).
- **길 안내**: 위치를 저장했으면 `구글 지도`(도보 내비 `google.navigation:`) / `카카오맵`(`kakaomap://route`) 버튼. 앱이 없으면 `geo:` 인텐트로 다른 지도 앱에서 엽니다.
- **출차 완료**: 확인 후 기록 종료 → 최근 기록(최대 50건, 넘치면 오래된 사진부터 삭제). 기록을 누르면 상세(주차·출차 시각, 시간, 사진, 지도) / 삭제.
- **홈 화면 위젯**(3×1, 크기 조절 가능): 층 표지 + 구역 + 경과 시간(Chronometer라 위젯이 스스로 초를 셉니다) + 주차 시각. 누르면 앱 열기.
- **주차 N시간 경과 알림**(선택): 끔/1/2/3/4/6시간. `AlarmManager.setWindow`(10분 창) 사용 — 정확한 알람 권한 불필요, 최대 10분 늦을 수 있음. 출차하면 취소.
- **자주 쓰는 주차장**: 이름 + 층 목록(B9~10F 중 여러 개).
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

백그라운드 위치, 인터넷, 정확한 알람 권한 없음(ML Kit가 넣는 INTERNET은 제거). 위치는 Google Play 서비스 없이 `LocationManager`(fused/gps/network)만 사용.

## 구조

```
app/src/main/java/com/festivalgpt/parking/
  ParkingModel.kt      데이터 클래스, 계산(층 이동·구역·경과·층 정렬), JSON 코덱
  SignParser.kt        읽은 글자 → 층·구역 후보(정규식)
  SignScanner.kt       ML Kit 한국어 인식기(번들)로 사진 글자 읽기
  ScanCard.kt          읽는 중 연출 + 후보 칩
  LotEditor.kt         자주 쓰는 주차장 편집(설정·입력 화면 대화상자)
  ParkingRepository.kt DataStore(Preferences)에 현재 주차·기록·설정 저장
  ParkingViewModel.kt  화면 상태, 입력 초안(회전에도 유지), 저장/출차
  Platform.kt          사진 저장, 위치, 지도 인텐트, 경과 알림
  ParkingWidget.kt     홈 화면 위젯(RemoteViews)
  App.kt               화면 전환 + 저장 확인 연출
  HomeScreen.kt / EntryScreen.kt / SettingsScreen.kt
  Theme.kt Components.kt Glyphs.kt Motion.kt
app/src/test/.../ParkingLogicTest.kt   단위 테스트 9개
app/src/test/.../SignParserTest.kt     글자 파싱 단위 테스트 12개
app/proguard-rules.pro                 ML Kit keep 규칙
```

## 빌드

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew assembleDebug testDebugUnitTest
# 결과: app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

AGP 9.5.3 · Kotlin 2.5.0 · ML Kit text-recognition-korean 16.0.1 · Gradle 9.9.3 · Compose BOM 2026.12.00 · DataStore 1.3.0 · minSdk 24 / targetSdk 36 / compileSdk 37.1.

## v0.2 검증 결과

에뮬레이터 `Parking_Phone`(Android 17 / API 37, arm64)에서, 직접 만든 테스트 사진(`screenshots/ocr_test_images/`, 만든 스크립트 포함)을 앨범 선택기로 골라 확인했습니다.

- 단위 테스트 21개 통과(`SignParserTest` 12 + `ParkingLogicTest` 9)
- 기둥 사진(노란 띠 `B2`, 흰 판 `C-17`, 구석 `EXIT →`, 3° 기울임·흐림) → 읽은 글자 `B2 · C-17 · EXIT →` → 층 B2 / 구역 C-17 자동 채움, 칩 B2·C-17
- 벽 안내판 `지하2층` / `C구역 17` / `엘리베이터 ←` → B2 / C-17
- 글자 없는 사진 → "표지 글자를 찾지 못했어요" + 다시 읽기, 수동 입력 유지
- 칩 C-17을 누르면 구역 해제, 다시 누르면 복원 → 이대로 확인 → 저장 → 홈 카드(주차비 없음, 경과 시간 표시)
- 애니메이터 배율 0 / 0.5 / 1에서 다시 읽기 0.7초 뒤 스캔 선이 같은 위치(스크린샷 픽셀 비교), 배율은 1로 복구
- 자주 쓰는 주차장(Office, B3·B2·B1·1F) 설정 → 입력 화면 맨 위에 4개 큰 버튼, 다른 층 고르기/층 목록 바꾸기
- v0.1 데이터가 있는 상태에서 덮어 설치 → 현재 주차·기록 유지
- release(R8) 빌드를 디버그 키로 서명해 설치 → 인식 정상(keep 규칙 넣기 전에는 NPE로 종료되는 것을 발견해 수정)
- 가로 회전 후 자동 채운 층·구역 유지, logcat FATAL 없음

못 한 것: 실제 카메라로 진짜 주차장 표지 촬영(에뮬레이터 카메라는 가상 장면), 실기기·저사양 기기 인식 속도, 한글 이름 입력(adb 한계로 "Office"로 시험).
v0.2 스크린샷: `screenshots/v02_*.png` (01~14는 v0.1).

## v0.1 검증 결과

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
- 기록 검색 없음. 자주 쓰는 주차장은 한 곳만.
- 가로 화면 입력 화면은 미리보기·저장 버튼이 높아 스크롤 영역이 좁습니다.
- APK: release 15.09MB(v0.1 4.67MB, 글자 인식 모델·라이브러리 +10.4MB), debug 29.8MB(v0.1 17.6MB). 원스토어가 AAB를 받으면 ABI별 분할로 더 줄일 수 있음. 글꼴 서브셋도 검토.
- 글자 인식은 표지가 크게 찍혀야 잘 됩니다. 아주 어두운 사진·반사는 실기기에서 더 확인 필요.
