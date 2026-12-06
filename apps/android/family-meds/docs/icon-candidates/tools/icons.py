#!/usr/bin/env python3
"""냠냠꿀꺽 런처 아이콘 시안 (v0.9.2): 음료 컵 + 약.

주인 피드백: 밥그릇 대신 커피·물 같은 음료 컵과 약을 함께, 약은 더 강조.
아이는 알약보다 짜 먹는 스틱 포(파우치)를 많이 먹는다 → 스틱 포 시안 포함.

108x108 adaptive-icon 격자(안전 영역: 가운데 지름 66 원)에 도형을 정의하고
같은 정의에서 SVG(미리보기용)와 Android VectorDrawable XML을 함께 만든다.
출력·도형 도우미는 v0.9.1 생성기(icons_v091.py)를 그대로 쓴다. 비교용으로 v0.9.1 아이콘(A 밥그릇)도 함께 낸다.
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from icons_v091 import (  # noqa: E402
    BG, WHITE, CREAM, CORAL, capsule, ellipse, circle, p, svg_items, svg_fg, vd, svg_color, concept_bowl,
)

OUT = sys.argv[1] if len(sys.argv) > 1 else "/tmp/family-meds-icon-v092"

# ---- 색 -------------------------------------------------------------------
COFFEE = "#FF6B4226"      # 뚜껑·커피
KRAFT = "#FFC98E5B"       # 컵 홀더(크라프트지)
CUP = "#FFFFF8EE"         # 컵 몸통(따뜻한 흰색)
POUCH = CORAL             # 스틱 포 몸통 (v0.9.1 알약과 같은 코랄)
SEAL = "#FFFFB9A6"        # 스틱 포 양 끝 접합부
POUCH_D = "#FFE85F43"     # 스틱 포 그늘
WATER = "#FF9ED8F0"       # 음료(물·아이스)
STRAW = "#FFFFD36B"
STEAM = "#CCFFFFFF"


def rrect(x, y, w, h, r):
    return (f"M{x + r:.2f},{y:.2f} L{x + w - r:.2f},{y:.2f} A{r:.2f},{r:.2f} 0 0,1 {x + w:.2f},{y + r:.2f} "
            f"L{x + w:.2f},{y + h - r:.2f} A{r:.2f},{r:.2f} 0 0,1 {x + w - r:.2f},{y + h:.2f} "
            f"L{x + r:.2f},{y + h:.2f} A{r:.2f},{r:.2f} 0 0,1 {x:.2f},{y + h - r:.2f} "
            f"L{x:.2f},{y + r:.2f} A{r:.2f},{r:.2f} 0 0,1 {x + r:.2f},{y:.2f} Z")


def zig_rect(x0, y0, x1, y1, teeth=5, t=2.0, top=True, bottom=True):
    """양 끝이 톱니(스틱 포 접합부)인 직사각형"""
    w = x1 - x0
    d = f"M{x0:.2f},{y0 + (t if top else 0):.2f} "
    if top:
        for i in range(teeth):
            d += f"L{x0 + (i + 0.5) * w / teeth:.2f},{y0:.2f} L{x0 + (i + 1) * w / teeth:.2f},{y0 + t:.2f} "
    else:
        d += f"L{x1:.2f},{y0:.2f} "
    d += f"L{x1:.2f},{y1 - (t if bottom else 0):.2f} "
    if bottom:
        for i in range(teeth):
            d += f"L{x1 - (i + 0.5) * w / teeth:.2f},{y1:.2f} L{x1 - (i + 1) * w / teeth:.2f},{y1 - t:.2f} "
    else:
        d += f"L{x0:.2f},{y1:.2f} "
    return d + "Z"


def drop(cx, cy, s):
    """물방울(위가 뾰족)"""
    return (f"M{cx:.2f},{cy - 1.35 * s:.2f} C{cx + 0.35 * s:.2f},{cy - 0.85 * s:.2f} {cx + s:.2f},{cy - 0.2 * s:.2f} "
            f"{cx + s:.2f},{cy + 0.3 * s:.2f} A{s:.2f},{s:.2f} 0 0,1 {cx - s:.2f},{cy + 0.3 * s:.2f} "
            f"C{cx - s:.2f},{cy - 0.2 * s:.2f} {cx - 0.35 * s:.2f},{cy - 0.85 * s:.2f} {cx:.2f},{cy - 1.35 * s:.2f} Z")


def pouch(cx, cy, w, h, angle, mono=False, teeth=5):
    """짜 먹는 스틱 포: 코랄 몸통, 양 끝 톱니 접합부, 가운데 흰 띠 + 물방울"""
    x0, x1, y0, y1 = cx - w / 2, cx + w / 2, cy - h / 2, cy + h / 2
    seal = h * 0.14
    band_y, band_h = cy - h * 0.13, h * 0.30
    g = {"rot": angle, "px": cx, "py": cy}
    if mono:
        # 몸통을 채우고 접합선 두 줄·띠 테두리·물방울을 구멍(evenOdd)으로
        holes = (rrect(x0 + 2.2, y0 + seal, w - 4.4, 1.5, 0.7) + " "
                 + rrect(x0 + 2.2, y1 - seal - 1.5, w - 4.4, 1.5, 0.7) + " "
                 + drop(cx, band_y + band_h / 2 + 0.6, w * 0.17))
        return {"group": g, "items": [{"d": zig_rect(x0, y0, x1, y1, teeth) + " " + holes, "fill": WHITE, "evenodd": True}]}
    return {"group": g, "items": [
        p(zig_rect(x0, y0, x1, y1, teeth), fill=POUCH),
        # 오른쪽 그늘(입체감)
        p(f"M{x1 - w * 0.22:.2f},{y0 + seal:.2f} L{x1:.2f},{y0 + seal:.2f} L{x1:.2f},{y1 - seal:.2f} L{x1 - w * 0.22:.2f},{y1 - seal:.2f} Z", fill=POUCH_D),
        p(zig_rect(x0, y0, x1, y0 + seal, teeth, bottom=False), fill=SEAL),
        p(zig_rect(x0, y1 - seal, x1, y1, teeth, top=False), fill=SEAL),
        p(rrect(x0 + 2.4, band_y, w - 4.8, band_h, 2.2), fill=WHITE),
        p(drop(cx, band_y + band_h / 2 + 0.6, w * 0.17), fill=POUCH),
    ]}


def mug(x, y, w, h, mono=False):
    """머그잔: 몸통(아래 둥근 사각) + 왼쪽 손잡이 + 위 커피 + 김"""
    body = (f"M{x:.2f},{y:.2f} L{x + w:.2f},{y:.2f} L{x + w:.2f},{y + h - 5:.2f} "
            f"A5,5 0 0,1 {x + w - 5:.2f},{y + h:.2f} L{x + 5:.2f},{y + h:.2f} A5,5 0 0,1 {x:.2f},{y + h - 5:.2f} Z")
    handle = f"M{x:.2f},{y + 4:.2f} C{x - 7.5:.2f},{y + 4:.2f} {x - 7.5:.2f},{y + h - 6:.2f} {x:.2f},{y + h - 6:.2f}"
    steam = (f"M{x + w * 0.33:.2f},{y - 4:.2f} c-2.2,-2.5 2.2,-4.5 0,-7.5 "
             f"M{x + w * 0.68:.2f},{y - 4:.2f} c-2.2,-2.5 2.2,-4.5 0,-7.5")
    if mono:
        return [p(handle, stroke=WHITE, sw=3.4), p(body, fill=WHITE), p(steam, stroke=WHITE, sw=2.6)]
    return [
        p(handle, stroke=CUP, sw=3.4),
        p(body, fill=CUP),
        p(f"M{x:.2f},{y:.2f} L{x + w:.2f},{y:.2f} L{x + w:.2f},{y + 3.2:.2f} L{x:.2f},{y + 3.2:.2f} Z", fill=COFFEE),
        p(f"M{x + 3:.2f},{y + h * 0.48:.2f} L{x + w - 3:.2f},{y + h * 0.48:.2f}", stroke=KRAFT, sw=2.4),
        p(steam, stroke=STEAM, sw=2.6),
    ]


def cup(cx, top, bottom, tw, bw, lid=True, straw=False, drink=False, mono=False, sleeve=True):
    """테이크아웃 컵: 뚜껑(살짝 넓음), 아래로 좁아지는 몸통, 홀더 띠, (빨대)"""
    def xat(y, half):
        # 몸통 옆선: top에서 tw/2, bottom에서 bw/2
        f = (y - top) / (bottom - top)
        return cx + half * (tw / 2 + (bw / 2 - tw / 2) * f)

    body = (f"M{xat(top, -1):.2f},{top:.2f} L{xat(top, 1):.2f},{top:.2f} L{xat(bottom, 1):.2f},{bottom - 1.5:.2f} "
            f"Q{xat(bottom, 1):.2f},{bottom:.2f} {xat(bottom, 1) - 1.5:.2f},{bottom:.2f} "
            f"L{xat(bottom, -1) + 1.5:.2f},{bottom:.2f} Q{xat(bottom, -1):.2f},{bottom:.2f} {xat(bottom, -1):.2f},{bottom - 1.5:.2f} Z")
    s0, s1 = top + (bottom - top) * 0.32, top + (bottom - top) * 0.66
    sleeve_d = (f"M{xat(s0, -1) - 0.4:.2f},{s0:.2f} L{xat(s0, 1) + 0.4:.2f},{s0:.2f} "
                f"L{xat(s1, 1) + 0.4:.2f},{s1:.2f} L{xat(s1, -1) - 0.4:.2f},{s1:.2f} Z")
    lw = tw + 4
    lid_d = rrect(cx - lw / 2, top - 5, lw, 5.4, 2.2)
    dome = f"M{cx - tw / 2 + 2:.2f},{top - 4.6:.2f} C{cx - tw / 2 + 4:.2f},{top - 10:.2f} {cx + tw / 2 - 4:.2f},{top - 10:.2f} {cx + tw / 2 - 2:.2f},{top - 4.6:.2f} Z"
    straw_d = f"M{cx + 2:.2f},{top - 7:.2f} L{cx + 7:.2f},{top - 17:.2f} L{cx + 12:.2f},{top - 17:.2f}"
    out = []
    if mono:
        if straw:
            out.append(p(straw_d, stroke=WHITE, sw=3.2))
        if sleeve:
            # 홀더 띠 위아래를 틈으로 나눈다
            out.append({"d": body + " " + f"M{xat(s0, -1) - 1:.2f},{s0 - 0.8:.2f} L{xat(s0, 1) + 1:.2f},{s0 - 0.8:.2f} L{xat(s0, 1) + 1:.2f},{s0 + 0.8:.2f} L{xat(s0, -1) - 1:.2f},{s0 + 0.8:.2f} Z "
                        f"M{xat(s1, -1) - 1:.2f},{s1 - 0.8:.2f} L{xat(s1, 1) + 1:.2f},{s1 - 0.8:.2f} L{xat(s1, 1) + 1:.2f},{s1 + 0.8:.2f} L{xat(s1, -1) - 1:.2f},{s1 + 0.8:.2f} Z",
                        "fill": WHITE, "evenodd": True})
        else:
            out.append(p(body, fill=WHITE))
        if lid:
            out.append(p(rrect(cx - lw / 2, top - 6.6, lw, 5.0, 2.2), fill=WHITE))
            if not straw:
                out.append(p(f"M{cx - tw / 2 + 2:.2f},{top - 7.4:.2f} C{cx - tw / 2 + 4:.2f},{top - 12:.2f} {cx + tw / 2 - 4:.2f},{top - 12:.2f} {cx + tw / 2 - 2:.2f},{top - 7.4:.2f} Z", fill=WHITE))
        return out
    if straw:
        out.append(p(straw_d, stroke=STRAW, sw=3.2))
    out.append(p(body, fill=CUP))
    if drink:
        # 투명 컵 안 음료(위 1/4은 비움)
        y = top + (bottom - top) * 0.2
        out.append(p(f"M{xat(y, -1) + 1.6:.2f},{y:.2f} L{xat(y, 1) - 1.6:.2f},{y:.2f} L{xat(bottom, 1) - 1.8:.2f},{bottom - 2:.2f} L{xat(bottom, -1) + 1.8:.2f},{bottom - 2:.2f} Z", fill=WATER))
    if sleeve:
        out.append(p(sleeve_d, fill=KRAFT))
    if lid:
        if not straw:
            out.append(p(dome, fill=COFFEE))
        out.append(p(lid_d, fill=COFFEE))
    return out


# ---- 시안 D: 커피 머그 + 크게 강조한 스틱 포 ------------------------------------
def concept_mug_stick(mono=False):
    items = mug(30.5, 50, 21, 22, mono)
    items.append(pouch(67, 54, 17, 46, 16, mono))
    return items


# ---- 시안 E: 음료 컵(빨대) + 큰 알약 --------------------------------------------
def concept_cup_pill(mono=False):
    items = cup(40, 44, 75, 21, 16, straw=True, drink=True, mono=mono, sleeve=not mono)
    W = WHITE
    items.append(capsule(67, 60, 33, 15, -42, W if mono else CORAL, W, gap=1.8 if mono else 0.0))
    return items


# ---- 시안 F: 커피 컵 + 스틱 포 + 작은 알약 ---------------------------------------
def concept_cup_stick_pill(mono=False):
    items = cup(38, 45, 75, 20, 15, mono=mono)
    items.append(pouch(64, 50, 16, 43, 14, mono, teeth=4))
    W = WHITE
    items.append(capsule(68, 79, 16, 8, -18, W if mono else CORAL, W, gap=1.4 if mono else 0.0))
    return items


CONCEPTS = {
    "D_mug_stick": ("커피 머그 + 크게 강조한 스틱 포", concept_mug_stick),
    "E_cup_pill": ("음료 컵(빨대) + 큰 알약", concept_cup_pill),
    "F_cup_stick_pill": ("커피 컵 + 스틱 포 + 작은 알약", concept_cup_stick_pill),
}


def main():
    os.makedirs(OUT, exist_ok=True)
    meta = {}
    for key, (title, fn) in CONCEPTS.items():
        fg, mono = fn(False), fn(True)
        open(f"{OUT}/{key}_fg.svg", "w").write(svg_fg(fg))
        open(f"{OUT}/{key}_mono.svg", "w").write(svg_fg(mono))
        open(f"{OUT}/{key}_foreground.xml", "w").write(vd(fg, f"v0.9.2 시안 {key}: {title} — 전경"))
        open(f"{OUT}/{key}_monochrome.xml", "w").write(vd(mono, f"v0.9.2 시안 {key}: {title} — 테마 아이콘(단색)"))
        meta[key] = {"title": title, "fg": svg_items(fg), "mono": svg_items(mono)}
    old = concept_bowl(False), concept_bowl(True)
    meta["_old"] = {"title": "v0.9.1 지금 아이콘(밥그릇·숟가락 + 작은 알약)", "fg": svg_items(old[0]), "mono": svg_items(old[1])}
    meta["_bg"] = svg_color(BG)[0]
    open(f"{OUT}/concepts.json", "w").write(json.dumps(meta, ensure_ascii=False))


if __name__ == "__main__":
    main()
