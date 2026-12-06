# 런처 아이콘 시안 (v0.9.1)

주인 피드백("알약 하나가 너무 크고 투박하다, 냠냠(밥)과 꿀꺽(약)이 같이 느껴지게")으로 만든 시안 3개.
세 시안 모두 같은 108 격자(안전 영역 지름 66)·같은 배경 초록 `#13894F`·같은 알약(코랄+흰색 캡슐)을 쓴다.

| 시안 | 내용 | 상태 |
| --- | --- | --- |
| **A 밥그릇·숟가락 + 작은 알약** | 노란 밥그릇에 고봉밥, 꽂힌 숟가락, 그릇 옆 작은 캡슐 | **앱에 적용** (`app/src/main/res/drawable/ic_launcher_*.xml`) — 미리보기 `A_bowl_512_chosen.png` |
| B 냠냠 웃는 입 + 작은 알약 | 크림색 얼굴, 감은 눈, 크게 벌린 입(혀), 볼의 밥알, 오른쪽 위 캡슐 | 보관 — `B_face_foreground.xml`, `B_face_monochrome.xml`, `B_face_512.png` |
| C 숟가락 위 밥 한 술 + 알약 | 비스듬한 숟가락에 밥 한 술, 그 위 캡슐 | 보관 — `C_spoon_foreground.xml`, `C_spoon_monochrome.xml`, `C_spoon_512.png` |

`compare.png`: 시안마다 원형·둥근 사각 마스크, 테마 아이콘(라이트/다크), 실제 픽셀 48·36·24px, 홈 화면(48dp@xxhdpi) 라이트·다크·테마 아이콘.

## A를 고른 이유
- '밥 먹기'와 '약 먹기'가 그림 하나에 둘 다 글자 없이 읽힌다(밥그릇 = 냠냠, 옆의 캡슐 = 꿀꺽). B는 '먹는다'는 느낌은 가장 귀엽지만 밥(음식)이 볼의 밥알뿐이라 작게 보면 '웃는 얼굴 앱'으로 읽힌다. C는 숟가락 위 밥이 작게 보면 크림·아이스크림처럼 보이고 사선 구도라 마스크에 따라 손잡이가 잘려 보인다.
- 실루엣(그릇+고봉밥)이 크고 단순해 24px에서도 알아보고, 원형·둥근 사각 어느 마스크에서도 잘리는 데가 없다.
- 노란 그릇·흰 밥·코랄 알약이 초록 배경 위에서 대비가 커 홈 화면에서 눈에 띄고, 단색(테마 아이콘)에서도 그릇·밥·숟가락·알약이 틈으로 나뉘어 보인다.

## B나 C로 바꾸는 법
1. `B_face_foreground.xml` → `app/src/main/res/drawable/ic_launcher_foreground.xml`로 덮어쓰기
2. `B_face_monochrome.xml` → `app/src/main/res/drawable/ic_launcher_monochrome.xml`로 덮어쓰기
3. 레거시 PNG(`mipmap-*dpi/ic_launcher*.png`): `tools/`로 다시 렌더(아래)한 `B_face_legacy_rsq.png`·`_circle.png`를
   `sips -s format png -z 48 48 …`(mdpi 48 · hdpi 72 · xhdpi 96 · xxhdpi 144 · xxxhdpi 192)로 줄여 넣기
4. 알림 작은 아이콘 `drawable/ic_stat_meal.xml`은 단색 레이어 경로를 그대로 옮긴 것 — 같은 경로로 바꾸기
앱 안(처음 화면, 앱 정보, 공유 카드)은 `ic_launcher_foreground`를 그리는 `AppMark.kt`를 쓰므로 따로 바꿀 것 없음.

## 다시 만들기
```sh
python3 ../tools/icons_v091.py /tmp/family-meds-icon     # SVG + VectorDrawable XML (도형 정의는 이 파일 하나)
python3 ../tools/render.py /tmp/family-meds-icon    # 미리보기 HTML
tools/shot.sh /tmp/family-meds-icon/compare.html /tmp/family-meds-icon/compare.png 2020 2160   # Chrome headless로 PNG
```
