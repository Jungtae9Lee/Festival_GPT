# 말한장 앱 (PWA MVP)

말 한마디와 사진 몇 장으로 "오늘의 한 장"을 남기는 일기 앱. 디자인 규칙은 [`../docs/DESIGN.md`](../docs/DESIGN.md), 기획은 [`../docs/diary-app-round2.html`](../docs/diary-app-round2.html).

## 실행

```sh
cd app
npm install
npm run dev          # http://localhost:5173 (같은 와이파이 주소도 함께 출력)
npm run dev:https    # 휴대폰에서 마이크까지 쓰려면 이쪽 (자체 서명 인증서)
npm test             # 핵심 로직 테스트 (EXIF 정렬, 레이아웃 규칙, 목업 모드)
npm run typecheck
npm run build && npm run preview   # 서비스워커 포함 실제 PWA 확인
```

휴대폰에서 열기: 노트북과 같은 와이파이에서 `npm run dev:https`를 켜고, 터미널에 나온 `Network: https://192.168.x.x:5173` 주소를 휴대폰 브라우저로 엽니다. 인증서 경고가 나오면 "고급 → 계속"을 누릅니다. 마이크와 서비스워커는 HTTPS(또는 localhost)에서만 동작해서, http 주소로 열면 녹음 대신 글 입력 화면으로 바뀝니다. 홈 화면 추가: iOS Safari는 공유 → "홈 화면에 추가", Android Chrome은 메뉴 → "앱 설치".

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
