# 가족 공유(Firebase) 설정 안내 — 우리집 약챙김 v0.2

가족이 각자 휴대폰에서 서로의 오늘 복용 현황을 실시간으로 보려면, 주인이 **Firebase 프로젝트를 한 번 만들고**
`google-services.json` 파일을 앱 폴더에 넣은 뒤 다시 빌드하면 됩니다. 자체 서버는 없고 무료 요금제(Spark)로 충분합니다.

> 이 파일이 없으면 앱은 v0.1처럼 **이 휴대폰 안에서만** 동작합니다(가족 화면에 "가족 공유 설정이 들어 있지 않아요" 안내).
> `google-services.json`은 `.gitignore`에 들어 있어 저장소에 올라가지 않습니다. 저장소가 공개라서 **데이터는 보안 규칙(`firestore.rules`)이 지킵니다.**

## 1. Firebase 프로젝트 만들기

1. https://console.firebase.google.com 에 Google 계정으로 들어갑니다.
2. **프로젝트 추가** → 이름 예: `family-meds` → Google 애널리틱스는 **사용 안 함**으로 두고 만들기.
3. 요금제는 기본 **Spark(무료)** 그대로 둡니다. 결제 수단을 등록할 필요가 없습니다.

## 2. Android 앱 등록

1. 프로젝트 개요 화면에서 **Android 아이콘(앱 추가)** 을 누릅니다.
2. **Android 패키지 이름**: `com.festivalgpt.familymeds` (정확히 이대로)
3. 앱 닉네임: `우리집 약챙김` (아무거나)
4. **디버그 서명 인증서 SHA-1**: 비워 둬도 됩니다. 이 앱은 익명 로그인과 Firestore만 써서 SHA-1이 필요 없습니다.
   나중에 Google 로그인 등을 붙일 때를 위해 확인하는 명령만 적어 둡니다.
   ```bash
   # 디버그 키 SHA-1
   keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android | grep SHA1
   # 또는 앱 폴더에서
   cd apps/android/family-meds && ./gradlew signingReport
   ```
5. **앱 등록** → **google-services.json 다운로드**.
6. 나머지 단계(SDK 추가 안내)는 이미 코드에 들어 있으니 **다음 → 콘솔로 이동**으로 넘깁니다.

## 3. google-services.json 넣기

내려받은 파일을 아래 위치에 그대로 둡니다.

```
apps/android/family-meds/app/google-services.json
```

그다음 다시 빌드합니다.

```bash
cd apps/android/family-meds
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew assembleDebug        # 또는 assembleRelease
```

빌드 스크립트(`app/build.gradle.kts`)가 파일이 있을 때만 `com.google.gms.google-services` 플러그인을 켭니다.
`git status`에 `google-services.json`이 보이지 않아야 정상입니다(무시 목록).

## 4. 익명 로그인 켜기

1. 왼쪽 메뉴 **빌드 → Authentication → 시작하기**.
2. **로그인 방법** 탭 → **익명** → **사용 설정** → 저장.

가족은 이름·전화번호·이메일을 넣지 않습니다. 앱이 처음 가족 공유를 켤 때 휴대폰마다 익명 계정이 하나 생기고, 앱을 지우기 전까지 유지됩니다.

## 5. Firestore 만들기

1. 왼쪽 메뉴 **빌드 → Firestore Database → 데이터베이스 만들기**.
2. 위치: **`asia-northeast3 (서울)`** 권장 (한 번 정하면 바꿀 수 없음).
3. 시작 모드: **프로덕션 모드**(모두 거부)로 만듭니다. 다음 단계에서 규칙을 바로 붙입니다.

## 6. 보안 규칙 배포 (가장 중요)

### 방법 A — 콘솔에 붙여넣기 (가장 쉬움)
1. **Firestore Database → 규칙** 탭.
2. 저장소의 [`firestore.rules`](firestore.rules) 내용을 **전부** 복사해 편집기 내용을 바꿔치기.
3. **게시**. (반영까지 1분 정도 걸릴 수 있습니다)

### 방법 B — Firebase CLI
```bash
npm install -g firebase-tools
firebase login
cd apps/android/family-meds
firebase deploy --only firestore:rules --project <내-프로젝트-ID>
```
(`firebase.json`이 `firestore.rules`를 가리킵니다.)

규칙을 고칠 일이 생기면 먼저 에뮬레이터 테스트를 돌리세요.
```bash
cd apps/android/family-meds/rules-test
npm install
npm test        # Firebase 에뮬레이터에서 규칙 테스트 19개 (Java 21 이상 필요)
```

### 규칙이 지키는 것 (요약)
- 가족 데이터(`families/{가족}` 아래 전부)는 그 가족에 참여한 휴대폰만 읽고 쓸 수 있습니다. 가족 목록 조회는 막혀 있습니다.
- 참여는 **가족을 처음 만든 사람**이거나 **살아 있는 초대 코드**를 가진 사람만 할 수 있습니다.
- 초대 코드: 6자리(헷갈리는 0·O·1·I·L 제외, 약 8.9억 가지), **최대 2시간**(앱은 1시간)으로 만료, 코드당 **최대 10대**, 코드 목록 조회 불가.
  코드를 한 번 확인할 때마다 휴대폰별 시도 횟수가 올라가고 **한 시간에 10번**을 넘으면 더 넣어 볼 수 없습니다.
- 복용 기록은 만들기·지우기만 되고 덮어쓰기는 안 됩니다 → 두 사람이 동시에 체크하면 **먼저 도착한 체크가 남습니다.**
- 문서 형식(필드 이름·길이·숫자 범위)을 검사해 이상한 데이터가 들어가지 않게 합니다.

### 더 단단히 하고 싶다면 (선택)
- **App Check(Play Integrity)** 를 켜면 우리 앱이 아닌 프로그램의 접근을 더 막을 수 있습니다(무료). 익명 계정을 계속 새로 만들어 코드를 맞혀 보는 시도까지 줄여 줍니다.
- Authentication → 설정 → **사용자 작업**에서 익명 계정 생성 속도 제한을 확인할 수 있습니다.

## 7. 앱에서 쓰기

1. 주인 휴대폰: **가족 → 가족 공유 시작** → 가족 이름, "이 휴대폰은 누구"를 고르고 시작.
   기존 v0.1 기록(가족·약·복용 기록 전부)이 Firestore로 옮겨지고 **초대 코드**가 나옵니다. (인터넷 필요)
2. **코드 보내기**로 카카오톡 등에 코드를 보냅니다(1시간 안에 입력).
3. 가족 휴대폰: 앱 설치 → **가족 → 코드로 참여** → 코드 입력 → "이 휴대폰은 누구" 고르기.
   이 휴대폰에 원래 있던 기록은 앱 안에 백업 파일로 남기고, 가족 기록으로 바뀝니다.
4. 이후에는 누가 체크하든 모두의 휴대폰에 바로 보이고, "엄마가 체크 · 오전 8:12"처럼 누가 체크했는지 나옵니다.
   인터넷이 끊겨도 체크할 수 있고, 연결되면 자동으로 맞춰집니다.
5. 설정 → **내 것만 알림**: 가족 공유 중이면 각 휴대폰은 자기 것만 알리게 할 수 있습니다(참여한 휴대폰은 기본 켜짐).

## 8. 무료 한도와 가족 규모 사용량 추정

Spark(무료) 요금제 Firestore 하루 한도: **읽기 50,000 · 쓰기 20,000 · 삭제 20,000**, 저장 1 GiB, 나가는 데이터 월 10 GiB.

가족 4명이 각자 휴대폰, 하루 복용 10번, 약 8개 기준:

| 항목 | 계산 | 하루 |
| --- | --- | --- |
| 체크(쓰기) | 10회 + 해제·수정 약간 | 약 20 쓰기 |
| 실시간 반영(읽기) | 체크 1회당 다른 휴대폰 3대가 1문서씩 | 약 30~60 읽기 |
| 앱을 새로 열 때(읽기) | 구성원 4 + 약 8 + 최근 45일 기록 약 450 ≈ 460문서. 30분 안에 다시 열면 바뀐 것만 | 4대 × 5회 = 최대 약 9,200 읽기 |
| 알림 직전 확인(읽기) | 그날 기록 ≈ 10문서 × 알림 수 | 4대 × 3회 × 10 = 120 읽기 |
| 처음 가족 만들기 | v0.1 기록 1건 = 쓰기 1건 (6개월치 약 1,800) | 한 번만 |

→ 하루 **읽기 약 1만, 쓰기 수십 건**으로 무료 한도의 20% 안쪽입니다. 저장 공간은 1년에 기록 약 3,650건 ≈ 수 MB.
앱을 하루 수십 번 껐다 켜는 가족이 많아지면 읽기가 늘어나니, 콘솔 **Firestore → 사용량**에서 가끔 확인하세요.
한도를 넘으면 그날은 쓰기/읽기가 막히고(요금은 나가지 않음) 다음 날 풀립니다. 그동안 앱은 기기 안 데이터로 계속 동작합니다.

## 9. 문제 해결

| 증상 | 확인할 것 |
| --- | --- |
| 가족 화면에 "가족 공유 설정이 들어 있지 않아요" | `app/google-services.json` 위치, 다시 빌드했는지 |
| "가족 공유 시작"이 오래 걸리다 실패 | 인터넷 연결, Authentication에서 **익명** 켰는지 |
| "연결 문제" / 권한 없음 | Firestore **규칙**을 게시했는지, 프로젝트가 맞는지 |
| "그런 초대 코드가 없어요" | 코드 오타(0·O·1·I·L은 쓰지 않음), 1시간 지났는지 → 새 코드 |
| 다른 휴대폰에 늦게 보임 | 그 휴대폰이 오프라인이면 연결된 뒤 맞춰집니다(오늘 화면 위 상태 표시) |

## 개발자용: 실제 키 없이 에뮬레이터로 시험하기

```bash
cd apps/android/family-meds
# 1) Firebase Local Emulator Suite (auth 9099, firestore 8080)
rules-test/node_modules/.bin/firebase emulators:start --only auth,firestore --project demo-familymeds
# 2) 에뮬레이터에 붙는 디버그 APK (Android 에뮬레이터에서 호스트는 10.0.2.2)
./gradlew assembleDebug -PfirebaseEmulatorHost=10.0.2.2
```
이 빌드는 `demo-familymeds` 가짜 프로젝트로 초기화되고 http 접속은 디버그 빌드에만 허용됩니다(`src/debug`).
**출시용 APK는 이 옵션 없이** 빌드하세요.
