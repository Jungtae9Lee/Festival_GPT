# Festival_GPT

GPT 페스티벌(GPT로 실생활에 쓸만한 앱 만들기)에 낼 아이템을 고르는 저장소입니다.
Orca에서 워크트리를 나눠 여러 AI 에이전트가 따로 분석하고, 코디네이터가 결과를 합치는 흐름을 시험했습니다.

## 결과 보기

**👉 [`index.html`](index.html)** 을 브라우저로 열면 종합 / Codex / Cursor 분석을 탭으로 볼 수 있습니다.

| 파일 | 내용 | 작성 |
|---|---|---|
| [`index.html`](index.html) | 세 문서를 합친 읽기용 페이지 | Claude |
| [`SUMMARY.md`](SUMMARY.md) | 종합 분석과 최종 추천 | Claude |
| [`ideas-codex.md`](ideas-codex.md) | 아이디어 5개 분석 | Codex |
| [`ideas-cursor.md`](ideas-cursor.md) | 아이디어 5개 분석 | Cursor |
| [`docs/app-ideas-round1.html`](docs/app-ideas-round1.html) | 1라운드: 매일 여는 GPT 앱 아이디어 10개와 리텐션 원칙 | Claude |
| [`docs/store-launch-analysis.html`](docs/store-launch-analysis.html) | 스토어 출시 경로 분석 (PWA → 원스토어 → 앱인토스) | Claude |
| [`docs/design-assets-analysis.html`](docs/design-assets-analysis.html) | 무료 디자인 리소스 라이선스와 AI 티 없애기 | Claude |
| [`docs/diary-app-round2.html`](docs/diary-app-round2.html) | 2라운드: 음성 사진 일기 앱 심층 기획 (PWA + 앱인토스) | Claude |
| [`docs/DESIGN.md`](docs/DESIGN.md) | 음성 사진 일기 앱 DESIGN.md: 인화 사진 은유, 토큰·컴포넌트·금지 규칙, 앱인토스 충돌 정리 | Claude |
| [`docs/diary-design-mockups.html`](docs/diary-design-mockups.html) | 일기 앱 핵심 화면 시안 7개 (라이트/다크, 앱인토스 빌드) | Claude |

Markdown 파일은 각 에이전트가 쓴 원본이라 그대로 두었습니다.

## 앱 실행 (음성 사진 일기 「말한장」 PWA)

[`app/`](app/)에 실제 앱(Vite + React + TypeScript PWA)이 있습니다. 자세한 내용은 [`app/README.md`](app/README.md).

```sh
cd app && npm install
npm run dev         # 노트북 브라우저
npm run dev:https   # 휴대폰(같은 와이파이)에서 마이크까지 쓰기
```

윈도우 PC에서 실행하는 단계별 안내와 설치 없이 링크(GitHub Pages)로 보는 방법은 [`app/README.md`의 "윈도우에서 실행하기"](app/README.md#윈도우에서-실행하기)에 있습니다.

API 키 없이도 목업 모드로 전체 흐름을 시연할 수 있고, `app/.env.local`에 `OPENAI_API_KEY`를 넣으면 OpenAI(받아쓰기·일기·사진 고르기)를 씁니다. 화면 스크린샷: [`docs/screenshots/`](docs/screenshots/).

## 최종 추천

1. **생활 안내문을 할 일로** (Codex): 학교·아파트 공지를 붙여 넣으면 나에게 해당하는 마감과 준비물이 근거 문장과 함께 할 일 카드로 나옵니다.
2. **병원·약국 방문 전 질문 준비 비서** (Cursor): 증상·복용약을 말하면 의사에게 물어볼 질문 목록과 요약을 만들어 줍니다.

두 아이디어는 "문서 → 나에게 해당하는 할 일 + 근거"라는 같은 구조라서, 안내문 앱으로 MVP를 만들고 진료 준비를 확장 시나리오로 보여주는 안을 제안합니다.

## 작업 흐름

```
main (Claude, 코디네이터)
├── codex-ideas  워크트리 (Codex)  → ideas-codex.md
└── cursor-ideas 워크트리 (Cursor) → ideas-cursor.md
        ↓ 두 워커가 끝나면 Orca가 코디네이터에게 알림
main ← 두 브랜치 머지 → SUMMARY.md, index.html
```

- Orca 오케스트레이션(`orca orchestration worker-start --worktree new-child`)으로 워커마다 자식 워크트리와 브랜치를 만들었습니다.
- 두 에이전트는 서로의 결과를 보지 않고 같은 과제를 독립적으로 수행했습니다.
- 각 워커가 자기 브랜치에 커밋하고 결과를 보고하면, 코디네이터가 main에 머지하고 종합했습니다.
