#!/usr/bin/env python3
"""냠냠꿀꺽 런처 아이콘 시안 3종 생성기.

108x108 adaptive-icon 격자(안전 영역: 가운데 지름 66 원)에 도형을 정의하고
같은 정의에서 SVG(미리보기용)와 Android VectorDrawable XML을 함께 만든다.
"""
import json
import math
import os
import sys

OUT = sys.argv[1] if len(sys.argv) > 1 else "/tmp/family-meds-icon"

# ---- 색 -------------------------------------------------------------------
BG = "#FF13894F"         # 브랜드 초록 (앱 accent #0B9552 / primary #17643F 사이)
BG_LIGHT = "#FF1E9A5E"   # 배경 위 아주 옅은 둥근 빛(선택)
CREAM = "#FFFFF4DF"
WHITE = "#FFFFFFFF"
RICE_SHADE = "#FFE4EFE6"
YELLOW = "#FFFFC94A"
YELLOW_D = "#FFF2A81C"
CORAL = "#FFFF7A5C"
INK = "#FF173D2B"
PINK = "#FFFF9C8F"
TONGUE = "#FFFF7A7A"


def capsule(cx, cy, length, width, angle, left, right, gap=0.0):
    """알약(캡슐) 두 쪽. angle은 시계 방향 도(VectorDrawable·SVG 같음)."""
    L, r = length / 2, width / 2
    g = gap / 2
    a = (f"M{cx - g:.2f},{cy - r:.2f} L{cx - L + r:.2f},{cy - r:.2f} "
         f"A{r:.2f},{r:.2f} 0 0,0 {cx - L + r:.2f},{cy + r:.2f} L{cx - g:.2f},{cy + r:.2f} Z")
    b = (f"M{cx + g:.2f},{cy - r:.2f} L{cx + L - r:.2f},{cy - r:.2f} "
         f"A{r:.2f},{r:.2f} 0 0,1 {cx + L - r:.2f},{cy + r:.2f} L{cx + g:.2f},{cy + r:.2f} Z")
    return {"group": {"rot": angle, "px": cx, "py": cy},
            "items": [{"d": a, "fill": left}, {"d": b, "fill": right}]}


def ellipse(cx, cy, rx, ry):
    return (f"M{cx - rx:.2f},{cy:.2f} A{rx:.2f},{ry:.2f} 0 1,0 {cx + rx:.2f},{cy:.2f} "
            f"A{rx:.2f},{ry:.2f} 0 1,0 {cx - rx:.2f},{cy:.2f} Z")


def circle(cx, cy, r):
    return ellipse(cx, cy, r, r)


def p(d, fill=None, stroke=None, sw=0.0, alpha=None):
    o = {"d": d}
    if fill: o["fill"] = fill
    if stroke: o["stroke"] = stroke; o["sw"] = sw
    if alpha is not None: o["alpha"] = alpha
    return o


# ---- 시안 A: 밥그릇 + 숟가락 + 작은 알약 ---------------------------------------
def concept_bowl(mono=False):
    W = WHITE
    rice = ("M32,57 C31,51 35,47 40,47 C41.5,41.5 46.5,38.5 51.5,40.5 C55.5,36.5 62.5,37 64.5,42.5 "
            "C69.5,42.5 72.5,47.5 70.5,52.5 C71,54 71,55.6 70,57 Z")
    bowl = "M29,57 L73,57 C73,69 63.5,77 51,77 C38.5,77 29,69 29,57 Z"
    foot = "M42,75 L60,75 L60,78.5 A2.2,2.2 0 0,1 57.8,80.7 L44.2,80.7 A2.2,2.2 0 0,1 42,78.5 Z"
    spoon_handle = "M60,45 L74.5,30.5"
    pill = (76, 68, 16, 8, -50)
    if mono:
        return [
            p(spoon_handle, stroke=W, sw=5),
            p(rice, fill=W),
            p("M29,59.4 L73,59.4 C73,70 63.5,77 51,77 C38.5,77 29,70 29,59.4 Z", fill=W),
            p(foot, fill=W),
            capsule(*pill, W, W, gap=1.6),
        ]
    return [
        p(spoon_handle, stroke=CREAM, sw=5),
        p(rice, fill=W),
        # 밥알 몇 개(작게 보면 사라져도 됨)
        p("M44,49.5 l2,-1.1 M54,44.5 l2,0.8 M62,49.5 l1.5,-1.6 M38,53 l1.8,0.6", stroke=RICE_SHADE, sw=1.5),
        p(foot, fill=YELLOW_D),
        p(bowl, fill=YELLOW),
        p("M30.1,62.6 C32,63.6 70,63.6 71.9,62.6 L71.2,65.1 C68,66.1 34,66.1 30.8,65.1 Z", fill=YELLOW_D),
        capsule(*pill, CORAL, W),
    ]


# ---- 시안 B: 냠냠 웃는 얼굴 + 작은 알약 ---------------------------------------
def concept_face(mono=False):
    W = WHITE
    cx, cy, r = 51, 58, 25
    face = circle(cx, cy, r)
    eyes = f"M{cx-14},{cy-5} Q{cx-10},{cy-10.5} {cx-6},{cy-5} M{cx+6},{cy-5} Q{cx+10},{cy-10.5} {cx+14},{cy-5}"
    mouth = (f"M{cx-11},{cy+2} L{cx+11},{cy+2} C{cx+11},{cy+10} {cx+6},{cy+14} {cx},{cy+14} "
             f"C{cx-6},{cy+14} {cx-11},{cy+10} {cx-11},{cy+2} Z")
    tongue = (f"M{cx-6.5},{cy+11.2} C{cx-4},{cy+7.6} {cx+4},{cy+7.6} {cx+6.5},{cy+11.2} "
              f"C{cx+4.6},{cy+13.3} {cx+2.4},{cy+14} {cx},{cy+14} C{cx-2.4},{cy+14} {cx-4.6},{cy+13.3} {cx-6.5},{cy+11.2} Z")
    if mono:
        # 얼굴을 채우고 눈·입은 구멍(evenOdd)으로 뚫는다
        holes = (f"M{cx-14.6},{cy-4.2} Q{cx-10},{cy-12.2} {cx-5.4},{cy-4.2} Q{cx-10},{cy-8.6} {cx-14.6},{cy-4.2} Z "
                 f"M{cx+5.4},{cy-4.2} Q{cx+10},{cy-12.2} {cx+14.6},{cy-4.2} Q{cx+10},{cy-8.6} {cx+5.4},{cy-4.2} Z ")
        return [
            {"d": face + " " + holes + mouth, "fill": W, "evenodd": True},
            capsule(76.5, 34, 17, 8, -40, W, W, gap=1.6),
        ]
    return [
        p(face, fill=CREAM),
        p(ellipse(cx - 15.5, cy + 5, 4, 2.8), fill=PINK, alpha=0.85),
        p(ellipse(cx + 15.5, cy + 5, 4, 2.8), fill=PINK, alpha=0.85),
        p(eyes, stroke=INK, sw=3.2),
        p(mouth, fill=INK),
        p(tongue, fill=TONGUE),
        # 볼에 붙은 밥알 하나 (냠냠)
        {"group": {"rot": -30, "px": cx + 19, "py": cy - 2},
         "items": [p(ellipse(cx + 19, cy - 2, 2.6, 1.6), fill=WHITE)]},
        capsule(76.5, 34, 17, 8, -40, CORAL, W),
    ]


# ---- 시안 C: 숟가락 위 밥 한 술 + 알약 -----------------------------------------
def concept_spoon(mono=False):
    W = WHITE
    handle = "M33,74 L50,62"
    bowl = ellipse(65, 57.5, 19.5, 11)
    rice = ("M47.5,56 C47,50.5 50.5,47.5 54.5,48 C56,43.5 61.5,41.5 65.5,43.5 "
            "C69.5,41.5 75.5,43.5 76.5,48.5 C80.5,49 83,52.5 82.5,56 C77,59 53,59 47.5,56 Z")
    if mono:
        return [
            {"group": {"rot": -14, "px": 54, "py": 60},
             "items": [p(handle, stroke=W, sw=6.5),
                       p("M45.5,57.5 C45.5,65 54,69.5 65,69.5 C76,69.5 84.5,65 84.5,57.5 C76,61.5 54,61.5 45.5,57.5 Z", fill=W),
                       p(rice, fill=W)]},
            capsule(64, 35.5, 16, 7.6, -30, W, W, gap=1.6),
        ]
    return [
        {"group": {"rot": -14, "px": 54, "py": 60},
         "items": [p(handle, stroke=CREAM, sw=6.5),
                   p(bowl, fill=CREAM),
                   p(ellipse(65, 56, 16.5, 7.6), fill="#FFE9D9BD"),
                   p(rice, fill=W),
                   p("M56,52 l2,-1 M66.5,47.5 l2,0.8 M73,52.5 l1.6,-1.6", stroke=RICE_SHADE, sw=1.5)]},
        capsule(64, 35.5, 16, 7.6, -30, CORAL, W),
    ]


CONCEPTS = {
    "A_bowl": ("밥그릇·숟가락 + 작은 알약", concept_bowl),
    "B_face": ("냠냠 웃는 입 + 작은 알약", concept_face),
    "C_spoon": ("숟가락 위 밥 한 술 + 알약", concept_spoon),
}


# ---- 출력: SVG ------------------------------------------------------------------
def svg_color(c):
    c = c.lstrip("#")
    if len(c) == 8:
        a = int(c[:2], 16) / 255
        return f"#{c[2:]}", a
    return f"#{c}", 1.0


def svg_items(items):
    out = []
    for it in items:
        if "group" in it:
            g = it["group"]
            out.append(f'<g transform="rotate({g["rot"]} {g["px"]} {g["py"]})">{svg_items(it["items"])}</g>')
            continue
        attrs = [f'd="{it["d"]}"']
        if "fill" in it:
            col, a = svg_color(it["fill"])
            attrs.append(f'fill="{col}"')
            if a < 1: attrs.append(f'fill-opacity="{a:.3f}"')
        else:
            attrs.append('fill="none"')
        if "stroke" in it:
            col, a = svg_color(it["stroke"])
            attrs.append(f'stroke="{col}" stroke-width="{it["sw"]}" stroke-linecap="round" stroke-linejoin="round"')
        if "alpha" in it:
            attrs.append(f'opacity="{it["alpha"]}"')
        if it.get("evenodd"):
            attrs.append('fill-rule="evenodd"')
        out.append(f'<path {" ".join(attrs)}/>')
    return "".join(out)


def svg_fg(items):
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">{svg_items(items)}</svg>'


# ---- 출력: VectorDrawable --------------------------------------------------------
def vd_items(items, ind="    "):
    out = []
    for it in items:
        if "group" in it:
            g = it["group"]
            out.append(f'{ind}<group android:rotation="{g["rot"]}" android:pivotX="{g["px"]}" android:pivotY="{g["py"]}">')
            out.append(vd_items(it["items"], ind + "    "))
            out.append(f"{ind}</group>")
            continue
        a = [f'android:pathData="{it["d"]}"']
        if "fill" in it:
            a.append(f'android:fillColor="{it["fill"]}"')
        if "stroke" in it:
            a.append(f'android:strokeColor="{it["stroke"]}" android:strokeWidth="{it["sw"]}" '
                     'android:strokeLineCap="round" android:strokeLineJoin="round"')
        if "alpha" in it:
            a.append(f'android:fillAlpha="{it["alpha"]}"')
        if it.get("evenodd"):
            a.append('android:fillType="evenOdd"')
        out.append(f"{ind}<path " + f"\n{ind}    ".join(a) + " />")
    return "\n".join(out)


def vd(items, comment):
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            f"<!-- {comment} (docs/icon-candidates/tools/icons.py 로 생성) -->\n"
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="108dp" android:height="108dp"\n'
            '    android:viewportWidth="108" android:viewportHeight="108">\n'
            f"{vd_items(items)}\n</vector>\n")


def main():
    os.makedirs(OUT, exist_ok=True)
    meta = {}
    for key, (title, fn) in CONCEPTS.items():
        fg, mono = fn(False), fn(True)
        open(f"{OUT}/{key}_fg.svg", "w").write(svg_fg(fg))
        open(f"{OUT}/{key}_mono.svg", "w").write(svg_fg(mono))
        open(f"{OUT}/{key}_foreground.xml", "w").write(vd(fg, f"시안 {key}: {title} — 전경"))
        open(f"{OUT}/{key}_monochrome.xml", "w").write(vd(mono, f"시안 {key}: {title} — 테마 아이콘(단색)"))
        meta[key] = {"title": title, "fg": svg_items(fg), "mono": svg_items(mono)}
    meta["_bg"] = svg_color(BG)[0]
    open(f"{OUT}/concepts.json", "w").write(json.dumps(meta, ensure_ascii=False))


if __name__ == "__main__":
    main()
