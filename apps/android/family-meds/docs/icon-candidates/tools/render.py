#!/usr/bin/env python3
"""concepts.json → 미리보기 HTML. Chrome headless로 PNG를 찍는다."""
import json, sys
OUT = sys.argv[1]
m = json.load(open(f"{OUT}/concepts.json"))
BG = m.pop("_bg")
# (v0.9.2) 비교용 지금 아이콘: icons.py가 넣어 준 것, 없으면 v0.9 알약
OLDM = m.pop("_old", None)
OLD = ('<g transform="rotate(-40 54 54)"><path d="M54,33 L54,75 L43,75 A11,11 0 0,1 32,64 L32,44 A11,11 0 0,1 43,33 Z" fill="#F6F4EE"/>'
       '<path d="M54,33 L65,33 A11,11 0 0,1 76,44 L76,64 A11,11 0 0,1 65,75 L54,75 Z" fill="#F2C66D"/></g>')

def icon(fg, size, shape="rsq", bg=BG, fgcolor=None, cls=""):
    # 런처는 108 격자의 가운데 72만 보여 준다
    rx = {"circle": 36, "rsq": 72 * 0.26, "square": 0, "full": 0}[shape]
    inner = fg if not fgcolor else f'<g style="fill:{fgcolor};stroke:{fgcolor}" class="mono">{fg}</g>'
    vb = "0 0 108 108" if shape == "full" else "18 18 72 72"
    clip = f'<clipPath id="c{id(fg)}{size}{shape}{bg}"><rect x="18" y="18" width="72" height="72" rx="{rx}"/></clipPath>' if shape != "full" else ""
    cref = f'clip-path="url(#c{id(fg)}{size}{shape}{bg})"' if shape != "full" else ""
    return (f'<svg class="{cls}" width="{size}" height="{size}" viewBox="{vb}" xmlns="http://www.w3.org/2000/svg">'
            f'<defs>{clip}</defs><g {cref}><rect width="108" height="108" fill="{bg}"/>{inner}</g></svg>')

CSS = """
*{box-sizing:border-box;margin:0;padding:0}
body{font-family:-apple-system,'Apple SD Gothic Neo',sans-serif;background:#fff;color:#1e1e23}
.mono path{fill:inherit;stroke:inherit}
.mono path[fill=none]{fill:none}
.mono path:not([stroke]){stroke:none}
"""

# 1) 512 미리보기 (둥근 사각 마스크, 투명 배경)
for k in m:
    open(f"{OUT}/{k}_512.html","w").write(
        f"<!doctype html><meta charset=utf-8><style>{CSS}body{{background:transparent}}</style>{icon(m[k]['fg'],512)}")
    open(f"{OUT}/{k}_layers_512.html","w").write(
        f"<!doctype html><meta charset=utf-8><style>{CSS}body{{background:transparent}}</style>"
        f"<svg width=512 height=512 viewBox='0 0 108 108'><rect width=108 height=108 fill='{BG}'/>"
        f"<circle cx=54 cy=54 r=33 fill=none stroke='#fff' stroke-opacity=.35 stroke-dasharray='2 2' stroke-width=.5/>{m[k]['fg']}</svg>")

# 2) 비교 한 장
def home(fg, dark, themed, dpr=2.625):
    px = round(48 * dpr)
    wall = "linear-gradient(160deg,#3d4a6b,#7a5c7f 60%,#d08f6a)" if dark else "linear-gradient(160deg,#cfe3f5,#f3e7d3 60%,#f6d3c4)"
    lab = "#fff" if dark else "#1e1e23"
    def cell(svg, name):
        return f"<div class=cell>{svg}<div style='color:{lab};text-shadow:{'0 1px 2px #0008' if dark else 'none'}'>{name}</div></div>"
    if themed:
        bgc, fgc = ("#2b3b30", "#b5ebc9") if dark else ("#dcefe2", "#17643f")
        me = icon(fg, px, "circle", bg=bgc, fgcolor=fgc)
        other = lambda: f"<svg width={px} height={px} viewBox='0 0 72 72'><circle cx=36 cy=36 r=36 fill='{bgc}'/><rect x=24 y=24 width=24 height=24 rx=6 fill='{fgc}'/></svg>"
    else:
        me = icon(fg, px, "circle")
        cols = ["#4285f4", "#ea4335", "#fbbc05", "#34a853"]
        other = lambda c=iter(cols): f"<svg width={px} height={px} viewBox='0 0 72 72'><circle cx=36 cy=36 r=36 fill='{next(c)}'/></svg>"
    cells = [cell(other(), "카메라"), cell(me, "냠냠꿀꺽"), cell(other(), "메시지")]
    return f"<div class=home style='background:{wall}'>{''.join(cells)}</div>"

rows = []
allk = list(m.items()) + [("OLD", OLDM or {"title": "지금 아이콘(v0.9)", "fg": OLD, "mono": OLD})]
for k, v in allk:
    fg, mono = v["fg"], v["mono"]
    rows.append(f"""
<section>
 <h2>{'시안 ' + k if k!='OLD' else '참고'} — {v['title']}</h2>
 <div class=row>
  <figure>{icon(fg,180,'circle')}<figcaption>원형</figcaption></figure>
  <figure>{icon(fg,180,'rsq')}<figcaption>둥근 사각</figcaption></figure>
  <figure>{icon(mono,180,'circle',bg='#dcefe2',fgcolor='#17643f')}<figcaption>테마 아이콘(라이트)</figcaption></figure>
  <figure>{icon(mono,180,'circle',bg='#2b3b30',fgcolor='#b5ebc9')}<figcaption>테마 아이콘(다크)</figcaption></figure>
  <figure class=tiny><div>{icon(fg,48,'circle')} {icon(fg,48,'rsq')} {icon(fg,36,'circle')} {icon(fg,24,'circle')}</div><figcaption>48·36·24px (실제 픽셀)</figcaption></figure>
 </div>
 <div class=row>{home(fg,False,False)}{home(fg,True,False)}{home(mono,False,True)}{home(mono,True,True)}</div>
</section>""")
open(f"{OUT}/compare.html","w").write(f"""<!doctype html><meta charset=utf-8><style>{CSS}
body{{padding:28px;width:1960px}}
h1{{font-size:28px;margin-bottom:6px}} p.sub{{color:#666;margin-bottom:18px}}
section{{border-top:1px solid #e5e5e5;padding:18px 0}}
h2{{font-size:20px;margin-bottom:12px}}
.row{{display:flex;gap:22px;align-items:flex-end;margin-bottom:14px}}
figure{{text-align:center}} figcaption{{font-size:13px;color:#666;margin-top:6px}}
.tiny div{{display:flex;gap:10px;align-items:center;height:180px}}
.home{{display:flex;gap:16px;padding:16px 18px;border-radius:18px}}
.cell{{display:flex;flex-direction:column;align-items:center;font-size:13px;gap:6px;width:126px}}
</style>
<h1>냠냠꿀꺽 런처 아이콘 시안</h1><p class=sub>홈 화면 줄: 48dp를 xxhdpi(2.625x, 126px)로 — 왼쪽부터 라이트 / 다크 / 테마 아이콘 라이트 / 테마 아이콘 다크</p>
{''.join(rows)}""")

# 3) 레거시 mipmap 원본(512): 둥근 사각 / 원형. 둘레 1/48 여백.
for k in m:
    for shape in ("rsq", "circle"):
        pad = 512 / 48
        open(f"{OUT}/{k}_legacy_{shape}.html", "w").write(
            f"<!doctype html><meta charset=utf-8><style>{CSS}body{{background:transparent;padding:{pad}px}}</style>"
            f"{icon(m[k]['fg'], 512 - 2 * pad, shape)}")
# 4) 알림 아이콘 미리보기(24px 흰색 실루엣)
for k in m:
    open(f"{OUT}/{k}_stat.html", "w").write(
        f"<!doctype html><meta charset=utf-8><style>{CSS}body{{background:#333;padding:8px;display:flex;gap:12px}}</style>"
        + "".join(f"<svg width={s} height={s} viewBox='18 18 72 72'><g class=mono style='fill:#fff;stroke:#fff'>{m[k]['mono']}</g></svg>" for s in (24, 36, 72)))
