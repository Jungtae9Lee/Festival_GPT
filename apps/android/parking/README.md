# 어디 댔지 — 표지 촬영 기록 (v0.4)

주차한 자리의 층·자리 표지를 찍어 두는 안드로이드 앱입니다. 앱을 열면 바로 카메라, 셔터 한 번이면 끝.
서버·로그인 없이 폰 안에서만 동작합니다(인터넷 권한 없음).

- 앱 이름: **어디 댔지** / 패키지: `com.festivalgpt.parking` / versionCode 4, versionName 0.4 (카메라·기록 화면 위에 `v0.4` 표시)

## v0.4: 촬영 기록

- **첫 화면 = 카메라 미리보기**(CameraX). 처음 한 번 카메라 권한을 묻고, 허용하면 바로 미리보기. 거부하면 설명 + `카메라 허용`/`설정에서 허용`.
  미리보기 프레임은 읽지도 저장하지도 않습니다. **셔터를 눌러야** 한 장 찍습니다.
- **셔터**: 누른 시각(날짜·시간, 초까지)을 기록하고 사진 한 장을 앱 전용 폴더(`files/shots/`, 긴 변 1600px JPEG, 갤러리 저장 안 함)에 저장한 뒤,
  **그 사진만** 기기 안 ML Kit 한국어 인식기(번들 모델)로 읽습니다.
  - 읽은 글자는 **고치거나 층·번호로 바꾸지 않고** 사진 속 배치대로(위→아래 줄, 같은 높이는 왼→오른) 그대로 저장합니다(`SignReader.layout`).
  - 글자가 없으면 "● 글자를 못 읽었어요", 인식 실패면 "● 글자 인식 실패"를 빨간 점과 함께 따로 표시합니다. 숫자를 짐작해 채우지 않습니다.
  - 카메라 화면 아래에 결과 카드(사진 썸네일·시각·읽은 글자)가 올라옵니다. 누르면 사진.
- **기록 표**(`기록` 버튼): 날짜 | 시간 | 읽은 글자, **최신이 위**. 줄을 누르면 사진 전체 + 읽은 글자 그대로 + `이 기록 지우기`.
- **아우어티 열기** 버튼 하나(카메라·기록 화면 오른쪽 위): 설치돼 있으면 `com.ourt.ourt_app`을 열기만 하고, 없으면 "설치돼 있지 않아요". 그 외 아우어티 관련 동작은 없습니다.
- 움직임(셔터 번쩍임 260ms, 결과 카드 올라옴 320ms, 읽는 중 막대)은 모두 `withFrameNanos` 프레임 시간 기반(`Motion.kt`)이라 기기 애니메이션 배율과 무관합니다.

### v0.3에서 뺀 것

- 남은 자리 흐름 전체: 화면 공유(MediaProjection) 서비스, `자리 확인`/`지금 읽기`/`다시 읽기`, 층 기준, H1-B 지켜보기 설정, 남은 자리 알림, 아우어티 화면 해석.
- 예전 "어디 댔지" 위치 기억: 층·구역 입력, 현재 주차 카드, 출차·기록, 위치·지도, 경과 알림, 위젯, 자주 쓰는 주차장.
- 권한: 위치, 알림, 포그라운드 서비스. 새로 `CAMERA`만.
- v0.3 이하에서 저장한 예전 기록(`files/datastore`, `files/photos`)은 v0.4가 읽지도 지우지도 않습니다(앱 삭제 시 함께 지워짐).

## 권한

| 권한 | 언제 |
|---|---|
| `CAMERA` | 앱을 처음 열 때(미리보기·셔터용). 거부해도 기록 표·아우어티 열기는 동작 |

인터넷(ML Kit가 넣는 것 포함 제거)·위치·알림·저장소 권한 없음. `<queries>`에 `com.ourt.ourt_app` 하나(설치 확인·열기용).

## 구조

```
app/src/main/java/com/festivalgpt/parking/
  MainActivity.kt   진입
  App.kt            화면 전환, 기록 표, 기록 상세, 읽은 글자 표시(ShotText)
  CameraScreen.kt   카메라 미리보기·셔터·결과 카드·권한 안내, 아우어티 열기 버튼, 버전 표시
  ShotViewModel.kt  셔터 → 사진 저장 → 글자 읽기 → 기록, 아우어티 열기(OurtLauncher)
  Shots.kt          기록(Shot)·JSON 코덱·저장소(shots.json), 사진 축소·회전 보정
  SignReader.kt     ML Kit 한국어 인식기(번들)로 사진 한 장 읽기, 배치대로 이어 붙이기
  Theme.kt Motion.kt Components.kt Glyphs.kt   팔레트·글꼴·프레임 시간 애니메이션·공용 부품·아이콘
```

## 글자 인식

Google ML Kit Text Recognition v2 한국어 **번들 모델**(`com.google.mlkit:text-recognition-korean:16.0.1`, APK 안).
Play 서비스·인터넷 없이 지하주차장에서도 동작하고, 한국어 인식기는 영문·숫자도 읽습니다.
APK 크기를 줄이려고 `abiFilters arm64-v8a, armeabi-v7a` + `.so` 압축. R8용 ML Kit keep 규칙은 `app/proguard-rules.pro`.

## 디자인

주차장 표지판 팔레트: 콘크리트 회색 바탕 + 먹색 글자 + 강조색 안전 노랑 하나(셔터·결과). 카메라 화면은 어두운 그라데이션 위 밝은 글자.
글꼴 Pretendard(SIL OFL 1.1, `PRETENDARD_LICENSE.txt`), 숫자 tabular-nums. 주요 터치 영역 44~84dp.

## 검증 (v0.4)

- 단위 시험 `ShotLogicTest`: JSON 왕복·최신순, 읽는 중 꺼진 기록은 "실패"로(글자 지어내지 않음), 깨진 파일, 배치 이어 붙이기(글자 그대로, O→0 같은 고침 없음).
- 계측 시험 `SignReaderOcrTest`(실제 ML Kit, 셔터 뒤와 같은 `SignReader.read`): 기둥 표지 → `B2`·`17` 포함, 벽 표지 → `지하2층 / C구역 17 / 엘리베이터 ←`, 글자 없는 사진 → `""`, 없는 파일 → 실패.
- 에뮬레이터(Parking_Phone, v0.3 위에 덮어 설치): 실행 → 카메라 권한 → 바로 미리보기, 셔터 전 `files/shots` 비어 있음 →
  셔터 → 사진 1장 + `shots.json` 기록 1건(글자 없는 장면이라 "글자를 못 읽었어요") → 기록 표 최신순 → 상세 사진 정방향.
  실제 폰 카메라로 주차장 표지를 찍어 보는 확인은 아직 하지 않았습니다.

## 빌드

```
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```
