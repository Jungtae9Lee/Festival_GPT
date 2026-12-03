# 말한장 앱 (PWA MVP)

말 한마디와 사진 몇 장으로 "오늘의 한 장"을 남기는 일기 앱. 디자인 규칙은 [`../docs/DESIGN.md`](../docs/DESIGN.md), 기획은 [`../docs/diary-app-round2.html`](../docs/diary-app-round2.html).

## 실행

```sh
cd app
npm install
npm run dev          # http://localhost:5173 (같은 와이파이 주소도 함께 출력)
npm run dev:https    # 휴대폰에서 마이크까지 쓰려면 이쪽 (자체 서명 인증서, 윈도우도 동일)
npm test             # 핵심 로직 테스트 (EXIF 정렬, 레이아웃 규칙, 목업 모드)
npm run typecheck
npm run build && npm run preview   # 서비스워커 포함 실제 PWA 확인
```

휴대폰에서 열기: 노트북과 같은 와이파이에서 `npm run dev:https`를 켜고, 터미널에 나온 `Network: https://192.168.x.x:5173` 주소를 휴대폰 브라우저로 엽니다. 인증서 경고가 나오면 "고급 → 계속"을 누릅니다. 마이크와 서비스워커는 HTTPS(또는 localhost)에서만 동작해서, http 주소로 열면 녹음 대신 글 입력 화면으로 바뀝니다. 홈 화면 추가: iOS Safari는 공유 → "홈 화면에 추가", Android Chrome은 메뉴 → "앱 설치".

## 윈도우에서 실행하기

맥과 똑같이 동작합니다. 스크립트에 셸 전용 문법이 없어서 cmd, PowerShell, Git Bash 어디서든 같은 명령을 씁니다.

1. **Node.js 22 LTS** 설치 (최소 20.19). [nodejs.org](https://nodejs.org)에서 LTS 설치 파일을 받거나 PowerShell에서 `winget install OpenJS.NodeJS.LTS`. 새 터미널을 열고 `node -v`로 확인.
2. **Git for Windows** 설치 (`winget install Git.Git`). 저장소가 비공개라서 처음 clone 할 때 GitHub 로그인 창이 뜹니다.
3. 받기와 설치:
   ```bat
   git clone https://github.com/Jungtae9Lee/Festival_GPT.git
   cd Festival_GPT\app
   npm install
   ```
4. 실행: `npm run dev` → 브라우저에서 http://localhost:5173. 키 없이 **목업 모드**로 전체 흐름이 돌아갑니다. 노트북 마이크도 localhost라 바로 됩니다.
5. **실제 키 모드** (선택): `.env.example`을 `.env.local`로 복사하고 `OPENAI_API_KEY=` 뒤에 키를 넣은 다음 개발 서버를 다시 켭니다.
   ```bat
   copy .env.example .env.local
   notepad .env.local
   ```
   (`copy`는 cmd와 PowerShell 둘 다에서 됩니다.)
   메모장에서 저장할 때 파일 이름이 `.env.local.txt`가 되지 않게 "파일 형식: 모든 파일"을 고릅니다. 켜졌는지는 http://localhost:5173/api/health 가 `{"ai":true}`인지로 확인합니다.
6. **휴대폰으로 열기** (같은 와이파이):
   - `npm run dev:https` 를 켭니다. 인증서는 `@vitejs/plugin-basic-ssl`이 Node 안에서 만들어서 OpenSSL·mkcert 설치가 필요 없습니다.
   - 처음 켤 때 "Windows 보안 경고 — Node.js" 창이 뜨면 **개인 네트워크**에 체크하고 "액세스 허용"을 누릅니다.
   - 터미널의 `Network: https://192.168.x.x:5173` 주소(또는 `ipconfig`의 IPv4 주소)를 휴대폰 브라우저에 입력하고, 인증서 경고에서 "고급 → 계속"(iOS는 "세부사항 보기 → 이 웹사이트 방문")을 누릅니다.
7. 검사: `npm test`, `npm run typecheck`, `npm run build && npm run preview`.

### 자주 나는 문제

| 증상 | 해결 |
|---|---|
| PowerShell에서 `npm.ps1 ... 이 시스템에서 스크립트를 실행할 수 없으므로` | cmd를 쓰거나, PowerShell에서 한 번 `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned` |
| 휴대폰에서 주소가 안 열림(시간 초과) | ① 방화벽 창에서 허용을 놓쳤다면: Windows 보안 → 방화벽 및 네트워크 보호 → "방화벽에서 앱 허용" → Node.js의 "개인" 체크. 또는 관리자 PowerShell에서 `New-NetFirewallRule -DisplayName "malhanjang 5173" -Direction Inbound -Protocol TCP -LocalPort 5173 -Action Allow -Profile Private` ② 설정 → 네트워크 및 인터넷 → Wi-Fi → 연결된 네트워크 속성 → 네트워크 프로필을 **개인**으로 ③ 공유기의 "AP 격리/게스트 네트워크"가 꺼져 있는지 ④ 휴대폰이 같은 와이파이인지(모바일 데이터 끄기) |
| 휴대폰에서 녹음 버튼 대신 글 입력 화면만 나옴 | `http://`로 열었기 때문. `npm run dev:https`로 켜고 `https://` 주소로 엽니다 |
| `Port 5173 is in use` | 이미 켜진 터미널을 닫거나 `npm run dev -- --port 5174` |
| `npm install` 중 `EPERM`, `EBUSY` | 백신·편집기가 파일을 잡고 있는 경우. 터미널·VS Code를 닫고 `rmdir /s /q node_modules` 후 다시 `npm install` |
| `.env.local`에 키를 넣었는데 목업 모드 | 개발 서버를 껐다 켭니다. 파일 이름이 `.env.local.txt`가 아닌지 `dir /a`로 확인. 설정 화면의 "목업 모드로 쓰기"가 켜져 있지 않은지 확인 |
| 예전 화면이 계속 보임 | `npm run preview`로 서비스워커를 켠 적이 있으면 브라우저 개발자 도구 → Application → Service workers → Unregister |

## 설치 없이 링크로 보기 (GitHub Pages, 목업 모드)

`.github/workflows/pages.yml`이 main에 `app/`이 바뀔 때마다 목업 모드 정적 빌드(`npm run build:pages`, 서버 함수 없음)를 GitHub Pages에 올립니다. 주소는 `https://jungtae9lee.github.io/Festival_GPT/` 입니다. HTTPS라서 휴대폰에서 마이크·홈 화면 추가도 됩니다. 일기는 각 기기의 브라우저(IndexedDB)에만 저장됩니다.

처음 한 번 저장소 관리자가 켜야 합니다:

1. GitHub 저장소 → **Settings → Pages → Build and deployment → Source**를 **GitHub Actions**로 바꿉니다.
2. **Actions** 탭 → "Deploy app to GitHub Pages" → **Run workflow** (또는 `app/`을 고쳐 main에 푸시).
3. 끝나면 Settings → Pages 위쪽에 주소가 나옵니다.

주의: 지금 저장소는 **비공개**입니다. 비공개 저장소의 Pages는 GitHub Pro/Team/Enterprise에서만 켜집니다. 무료 계정이면 저장소를 공개로 바꾸거나, 아래 Vercel 배포를 씁니다(Vercel은 서버 함수까지 있어 실제 키 모드도 됩니다).

로컬에서 Pages 빌드 확인: `npm run build:pages && npm run preview:pages` → http://localhost:4173/Festival_GPT/

## 목업 모드와 실제 API 모드

- 기본은 **목업 모드**입니다. 키가 없으면 받아쓰기(브라우저 실시간 자막이 있으면 그 글, 없으면 예시 문장), 일기 글(규칙 기반 말투 변환), 사진 고르기(오늘 찍은 사진 중 가장 또렷한 것)가 모두 기기 안에서 만들어집니다.
- **실제 API 모드**: `cp .env.example .env.local` 후 `OPENAI_API_KEY`를 넣고 개발 서버를 다시 켭니다. 받아쓰기 `gpt-4o-transcribe`, 일기 글과 사진 고르기 `gpt-4o-mini`(모델은 `.env.local`에서 바꿀 수 있음).
- 키는 서버 함수(`server/handlers.ts`)에서만 읽습니다. 개발 중에는 Vite 미들웨어가, 배포하면 Vercel 함수(`api/*.ts`)가 같은 코드를 실행합니다. OpenAI 호출이 실패하면 앱은 조용히 목업으로 대체합니다.
- 키가 있어도 설정 → "목업 모드로 쓰기"로 강제할 수 있습니다.

## 배포 (Vercel)

프로젝트 루트를 `app/`으로 지정하고 환경 변수 `OPENAI_API_KEY`를 넣으면 `dist/`(정적 PWA) + `api/`(서버 함수)로 배포됩니다.

## 구조

```
src/lib/photoSort.ts   EXIF 촬영일로 오늘 사진 우선 정렬, 다른 날 사진은 흐리게 빼 둠
src/lib/layout.ts      카드 레이아웃 규칙 (overlay 아래/위, margin, blank) — GPT가 아니라 규칙이 고름
src/lib/mock.ts        목업 받아쓰기·일기·사진 고르기
src/lib/image.ts       리사이즈, 밝기·복잡도·피사체 위치 분석 (기기 안)
src/lib/exportCard.ts  카드 → 1080×1350 JPEG, Web Share API (안 되면 다운로드)
src/lib/useRecorder.ts 탭 시작/탭 정지 녹음, 음량 링, 실시간 자막
src/lib/db.ts          IndexedDB (일기, 사진 Blob, 설정)
src/screens/*          홈, 녹음/글쓰기, 사진 고르기, 현상 중, 일기 카드, 앨범, 설정
server/handlers.ts     OpenAI 프록시 (받아쓰기, 일기, 사진 고르기)
```

앱인토스로 옮길 때 바꿀 곳: 사진 고르기(`Photos.tsx`의 file input → `fetchAlbumPhotos`, EXIF 없음), 녹음(`useRecorder` → 대체 입력 화면), 테마 라이트 고정, `/api` 주소를 배포 서버로.
