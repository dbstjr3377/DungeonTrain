#!/usr/bin/env python3
"""plugin/models/*.txt 를 읽어 단색 큐브로 된 임시 아이템 모델을 만든다.

줄 형식: id|모양|#색1|#색2|#색3   (색1 주색, 색2 보조색, 색3 포인트색)

    python3 plugin/tools/gen_models.py                    모델 생성
    python3 plugin/tools/gen_models.py --preview out.png  생성하고 미리보기 그림도 저장
    python3 plugin/tools/gen_models.py --dry-run --preview out.png   팩은 그대로 두고 그림만

만든 id는 plugin/models/generated.lst에 적는다. 여기에 없는 파일, 또는 아트가 나중에 바꿔 넣은
파일은 절대 덮어쓰거나 지우지 않는다. 같은 id로 아트 모델을 넣으면 그때부터 그 모델이 쓰인다.
"""
import argparse
import json
import math
import re
import sys
from pathlib import Path

from PIL import Image, ImageDraw

PLUGIN = Path(__file__).resolve().parent.parent
MODELS = PLUGIN / "models"
ASSETS = PLUGIN.parent / "resourcepack" / "assets" / "dungeontrain"
CREDIT = "gen_models.py"  # 이 표시가 없는 모델은 아트의 것이다
PALETTE = "item/gen_palette"
CELL, COLS = 8, 32  # 256x256 PNG, 8x8칸 1024색. 밉맵 3단계까지 색이 섞이지 않는다
SIZE = CELL * COLS

# ---------------------------------------------------------------- 큐브
# 색: 1/2/3 = 줄에 적힌 색, 뒤에 d = 어둡게, l = 밝게


def box(x0, y0, z0, x1, y1, z1, color, rot=None):
    """rot = (축, 각도[, 원점]). 원점이 없으면 큐브의 중심."""
    a, b = [x0, y0, z0], [x1, y1, z1]
    e = {"from": a, "to": b, "color": str(color)}
    if rot:
        origin = rot[2] if len(rot) > 2 else [(p + q) / 2 for p, q in zip(a, b)]
        e["rotation"] = {"angle": rot[1], "axis": rot[0], "origin": list(origin)}
    return e


def blade(y0, y1, z0, z1, color, t=0.8, rot=None):
    """무기용: x는 두께, y는 길이, z는 폭 (-z가 칼날이 향하는 앞쪽)."""
    return box(8 - t, y0, z0, 8 + t, y1, z1, color, rot)


def rod(y0, y1, r, color):
    return box(8 - r, y0, 8 - r, 8 + r, y1, 8 + r, color)


def slab(x0, y0, x1, y1, color, z0=7, z1=9, rot=None):
    """장신구용: 남쪽(+z)이 앞면인 판."""
    return box(x0, y0, z0, x1, y1, z1, color, rot)


def curve(x, y, parts):
    """장신구용: 앞에서 본 (x, y)에서 시작해 이어지는 토막. parts = (방향, 길이, 굵기, 색)."""
    out = []
    for deg, length, w, color in parts:
        lengthwise = abs((deg + 90) % 180 - 90) <= 45  # 가로 토막을 돌릴지 세로 토막을 돌릴지
        turn = (deg + 45) % 90 - 45
        back = 1 if deg in (-180, -157.5, -135, -112.5, -90, -67.5) else 0
        if lengthwise:
            a = [x - length, y - w / 2, x, y + w / 2] if back else [x, y - w / 2, x + length, y + w / 2]
        else:
            a = [x - w / 2, y - length, x + w / 2, y] if back else [x - w / 2, y, x + w / 2, y + length]
        out.append(slab(*a, color, 8 - w / 2, 8 + w / 2, ("z", turn, [x, y, 8]) if turn else None))
        x += (length - w * 0.18) * math.cos(math.radians(deg))
        y += (length - w * 0.18) * math.sin(math.radians(deg))
    return out


# ---------------------------------------------------------------- 무기

def sword():
    return [blade(4, 23, 5.6, 10.4, "1"), blade(21.3, 24.7, 6.3, 9.7, "1", 0.79, ("x", 45)),
            blade(4, 21, 7.4, 8.6, "1l", 1), blade(2, 4.4, 2.8, 13.2, "3", 1.5),
            rod(-4, 2, 1, "2"), rod(-6.2, -4, 1.6, "3")]


def greatsword():
    return [blade(2, 28, 3.8, 12.2, "1", 1), blade(25.05, 30.95, 5.05, 10.95, "1", 0.99, ("x", 45)),
            blade(2, 25, 6.8, 9.2, "1d", 1.3), blade(-1, 2, 1.2, 14.8, "3", 1.8),
            rod(-11, -1, 1.1, "2"), rod(-13.5, -11, 1.9, "3")]


def katana():
    return [blade(2.6, 13, 6.4, 9.2, "1", 0.6), blade(13, 21, 6.9, 9.6, "1", 0.6), blade(21, 26, 7.4, 9.9, "1", 0.6),
            blade(25.4, 28.8, 7.5, 9.5, "1l", 0.59, ("x", 22.5, [8, 25.4, 8.5])),
            blade(1.6, 2.7, 5, 11, "3", 2.4), rod(-10, 1.6, 1, "2"), rod(-11, -10, 1.3, "3")]


def dagger():
    return [blade(3, 13, 5.8, 10.2, "1"), blade(11.45, 14.55, 6.45, 9.55, "1", 0.79, ("x", 45)),
            blade(3, 12, 7.5, 8.5, "1l", 1), blade(1.4, 3.2, 3.8, 12.2, "3", 1.4),
            rod(-3.5, 1.4, 1, "2"), rod(-5.2, -3.5, 1.5, "3")]


def spear():
    return [rod(-15, 18, 0.9, "2"), rod(16.5, 19, 1.5, "3"), blade(19, 26, 6, 10, "1"),
            blade(24.6, 27.4, 6.6, 9.4, "1", 0.79, ("x", 45)),
            blade(18.6, 22.6, 4.6, 11.4, "1d", 0.7), rod(-16, -14, 1.3, "3")]


def hammer():
    return [rod(-8, 14, 1, "2"), blade(12, 20.5, 1.5, 14.5, "1", 3.8), blade(11.4, 21.1, 0, 2.6, "3", 4.3),
            blade(11.4, 21.1, 13.4, 16, "3", 4.3), rod(20.5, 22, 1.5, "3"), rod(-9.5, -7.5, 1.5, "3")]


def axe():
    return [rod(-8, 21, 1, "2"), blade(11.5, 19.5, 2.5, 8.4, "1", 1), blade(9.5, 21.5, -0.5, 3, "1l", 0.7),
            blade(13.5, 17.5, 7, 11.5, "1d", 1.6), rod(20.5, 22.5, 1.5, "3"), rod(-9.5, -7.5, 1.5, "3")]


def scythe():
    return [rod(-10, 27, 0.9, "2"), blade(22.8, 27.4, 0, 8, "1", 0.7),
            blade(23.4, 27.2, -6.6, 0.6, "1", 0.69, ("x", -22.5, [8, 27.2, 0.6])),
            blade(21.6, 24.2, -11.6, -5.4, "1l", 0.68, ("x", -45, [8, 24.2, -5.4])),
            blade(22, 28.2, 6.4, 9.6, "3", 1.6), rod(-11.5, -9.5, 1.4, "3")]


def whip():
    return [rod(-4, 5, 1.2, "2"), rod(5, 6.4, 1.7, "3"), rod(6.4, 14, 0.8, "1"),
            blade(13, 22, 7.2, 8.8, "1", 0.79, ("x", 22.5, [8, 14, 8])),
            blade(20.6, 22.2, 10.4, 17.6, "1", 0.78), blade(12.5, 21.8, 16.4, 18, "1", 0.77),
            blade(10.6, 14, 15.6, 18.8, "3", 1.1)]


def staff():
    return [rod(-13, 19, 0.9, "2"), rod(18, 20, 1.6, "3"), blade(19.6, 28, 3.8, 5.4, "2", 0.8),
            blade(19.6, 28, 10.6, 12.2, "2", 0.8), blade(18.8, 20.4, 3.8, 12.2, "2", 0.81),
            box(6, 22, 6, 10, 26, 10, "1", ("x", 45)), rod(-14, -12, 1.4, "3")]


def rapier():
    return [blade(3, 27, 7.4, 8.6, "1", 0.5), blade(26.5, 29.5, 7.65, 8.35, "1l", 0.35), rod(1.6, 3.4, 3, "3"),
            blade(-0.4, 1.7, 3.6, 12.4, "3", 0.7), blade(-5, 1, 3.6, 4.6, "3", 0.69), rod(-5, 2, 0.9, "2"),
            rod(-6.8, -5, 1.5, "3")]


def club():
    return [rod(-6, 6, 1.1, "2"), rod(5, 11, 2.2, "1d"), rod(10, 21, 3.2, "1"), rod(21, 22.2, 2.3, "1d"),
            blade(17, 18.8, 3.2, 12.8, "3", 0.9), box(3.2, 13, 7.1, 12.8, 14.8, 8.9, "3"), blade(13, 14.8, 3.2, 12.8, "3", 0.9),
            box(3.2, 17, 7.1, 12.8, 18.8, 8.9, "3"), rod(-7.5, -5.8, 1.7, "3")]


# ---------------------------------------------------------------- 장신구 (남쪽 +z가 앞면)

def ring():
    d = 2.6
    return [slab(4.6, 0.5, 11.4, 2.7, "1", 8 - d / 2, 8 + d / 2), slab(2.2, 2.7, 4.6, 8.6, "1", 8 - d / 2, 8 + d / 2),
            slab(11.4, 2.7, 13.8, 8.6, "1", 8 - d / 2, 8 + d / 2), slab(4.4, 8.4, 11.6, 10.6, "1", 8 - d / 2, 8 + d / 2),
            slab(5, 10.4, 11, 11.8, "2", 6, 10), slab(5.6, 11, 10.4, 15.8, "3", 6.2, 9.8, ("z", 45))]


def necklace():
    return [slab(3, 6.5, 4.2, 15.5, "1", 7.4, 8.6, ("z", 22.5, [4, 11, 8])),
            slab(11.8, 6.5, 13, 15.5, "1", 7.4, 8.6, ("z", -22.5, [12, 11, 8])),
            slab(1.6, 14.4, 14.4, 15.6, "1d", 7.4, 8.6), slab(5.2, 5.6, 10.8, 7.8, "2", 7, 9),
            slab(5.4, 0.8, 10.6, 6, "3", 6.6, 9.4, ("z", 45))]


def amulet():
    return [slab(3, 0.8, 13, 10.8, "1"), slab(3, 0.8, 13, 10.8, "1", 7.05, 8.95, ("z", 45)),
            slab(4.6, 2.4, 11.4, 9.2, "2", 6.6, 9.4), slab(6.1, 3.9, 9.9, 7.7, "3", 6, 10.2, ("z", 45)),
            slab(6.4, 12.2, 9.6, 15.6, "1d", 7.3, 8.7)]


def earring():
    out = []
    for x in (4, 12):
        out += [slab(x - 1.3, 12.6, x + 1.3, 15.2, "2", 6.7, 9.3), slab(x - 0.4, 8.6, x + 0.4, 12.6, "1", 7.6, 8.4),
                slab(x - 2.1, 5, x + 2.1, 9.2, "3", 6.2, 9.8, ("z", 45)), slab(x - 1.2, 2, x + 1.2, 4.4, "1", 7, 9)]
    return out


def boots():
    out = []
    for x in (4.4, 11.6):
        out += [box(x - 2.6, 3, 3, x + 2.6, 13, 8.6, "1"), box(x - 2.8, 12, 2.7, x + 2.8, 14.6, 8.9, "3"),
                box(x - 2.7, 1.8, 2.9, x + 2.7, 6, 13.2, "1"), box(x - 2.9, 0.2, 2.6, x + 2.9, 2, 13.6, "2")]
    return out


def gloves():
    return [slab(3.6, 4, 11.6, 10.4, "1", 6, 10), slab(3.6, 10.4, 5.2, 14.4, "1", 6.4, 9.6),
            slab(5.7, 10.4, 7.3, 15.6, "1", 6.4, 9.6), slab(7.8, 10.4, 9.4, 15.4, "1", 6.4, 9.6),
            slab(9.9, 10.4, 11.5, 14.2, "1", 6.4, 9.6), slab(11, 5.4, 13.4, 10, "1d", 6.5, 9.5, ("z", -22.5)),
            slab(3, 0.4, 12.2, 4.2, "2", 5.4, 10.6), slab(5.6, 5.4, 9.6, 8.6, "3", 9.6, 10.8)]


def helmet():
    return [box(2.8, 4, 2.8, 13.2, 12.4, 13.2, "1"), box(4.2, 12.4, 4.2, 11.8, 14.4, 11.8, "1l"),
            box(2, 3, 2, 14, 5, 14, "2"), box(4, 6.6, 12.8, 12, 8.4, 13.8, "2d"), box(7.2, 4.6, 12.9, 8.8, 13, 14.2, "2"),
            box(7, 13.6, 2.4, 9, 17.2, 12.6, "3")]


def cape():
    return [box(3.6, 11, 6.6, 12.4, 14.6, 9.4, "1"), box(2.6, 5.6, 6, 13.4, 11.4, 8.6, "1"),
            box(1.6, 0.4, 5.2, 14.4, 6, 8, "1"), box(1.6, 0, 5, 14.4, 1.6, 8.2, "2"),
            box(3, 13.6, 6, 13, 15.6, 10, "2"), box(6.4, 12.2, 9, 9.6, 15.4, 10.8, "3", ("z", 45))]


def belt():
    return [box(0.6, 5.6, 11.2, 15.4, 10, 12.8, "1"), box(0.6, 5.6, 4.4, 2.2, 10, 11.4, "1"),
            box(13.8, 5.6, 4.4, 15.4, 10, 11.4, "1"), box(0.6, 5.6, 3.2, 15.4, 10, 4.6, "1d"),
            box(4.8, 4.4, 12.4, 11.2, 11.2, 13.8, "3"), box(6.4, 6, 13.4, 9.6, 9.6, 14.2, "2")]


def armor():
    """몸통 갑옷. 어깨받이가 있고 가운데에 문양이 있다."""
    return [box(3.6, 1.4, 5, 12.4, 12.6, 11, "1"), box(3.2, 6.6, 10.6, 12.8, 12.2, 12, "1l"),
            box(4.4, 1.8, 10.6, 11.6, 6, 11.6, "1d"), box(3.2, 0.4, 4.6, 12.8, 2.4, 11.4, "2"),
            box(0.4, 9, 4.6, 4.2, 14, 11.4, "2", ("z", 22.5)), box(11.8, 9, 4.6, 15.6, 14, 11.4, "2", ("z", -22.5)),
            box(4.2, 12.4, 5, 6.2, 15, 11, "1d"), box(9.8, 12.4, 5, 11.8, 15, 11, "1d"),
            box(6.6, 7.8, 11.8, 9.4, 10.6, 12.8, "3", ("z", 45))]


def vest():
    """앞이 트인 천이나 가죽 조끼."""
    return [box(3.4, 0.8, 5.2, 7.2, 13, 10.8, "1"), box(8.8, 0.8, 5.2, 12.6, 13, 10.8, "1"),
            box(3.8, 1, 5, 12.2, 12.8, 7.4, "1d"), box(3, 12.4, 4.8, 6.6, 14.8, 11.2, "2"),
            box(9.4, 12.4, 4.8, 13, 14.8, 11.2, "2"), box(2.8, 0.2, 4.8, 7.4, 1.8, 11.2, "2"),
            box(8.6, 0.2, 4.8, 13.2, 1.8, 11.2, "2"), box(6, 4, 10.4, 10, 5, 11.6, "3"), box(6, 8, 10.4, 10, 9, 11.6, "3")]


def orb():
    return [box(3, 5, 5, 13, 13, 11, "1"), box(5, 3.2, 4.9, 11, 14.8, 11.1, "1"), box(4.6, 4.6, 3.4, 11.4, 13.4, 12.6, "1"),
            box(5.4, 10, 12.2, 8, 12.4, 13, "3"), box(5, 1.6, 5, 11, 3.6, 11, "2"), box(3.6, 0, 3.6, 12.4, 1.8, 12.4, "2")]


def book():
    return [slab(3, 1, 13, 15, "1", 9.8, 11), slab(3, 1, 13, 15, "1", 5, 6.2), slab(2.2, 1, 3.6, 15, "1d", 5, 11),
            slab(3.5, 1.7, 12.4, 14.3, "2", 6.2, 9.8), slab(6, 6, 10, 10, "3", 10.6, 11.8, ("z", 45)),
            slab(4.2, 1.9, 5, 14.1, "3", 10.8, 11.3)]


def shield():
    return [slab(2, 6, 14, 15, "2", 6.8, 8.6), slab(3.4, 3.2, 12.6, 6.2, "2", 6.8, 8.6), slab(5.6, 0.6, 10.4, 3.4, "2", 6.8, 8.6),
            slab(3.2, 6.6, 12.8, 13.8, "1", 7.4, 9.2), slab(4.6, 3.8, 11.4, 6.8, "1", 7.4, 9.2), slab(6.6, 1.8, 9.4, 4, "1", 7.4, 9.2),
            slab(6, 7.4, 10, 11.4, "3", 8.6, 10.6, ("z", 45))]


def quiver():
    out = [box(4.6, 0.6, 5.4, 11.4, 11, 10.6, "1"), box(4.2, 9.4, 5, 11.8, 11.4, 11, "2"), box(4.3, 1.8, 5.1, 11.7, 3.2, 10.9, "2")]
    for x, y in ((5.8, 16.4), (8, 17.6), (10.2, 16)):
        out += [box(x - 0.35, 11, 7.7, x + 0.35, y - 2, 8.4, "2l"), box(x - 0.8, y - 3.4, 7.4, x + 0.8, y, 8.6, "3")]
    return out


def feather():
    r = ("z", -22.5, [8, 8, 8])
    return [slab(7.6, -1.5, 8.4, 15, "2", 7.5, 8.6, r), slab(5.6, 3, 10.4, 6.5, "1", 7.7, 8.4, r),
            slab(4.8, 6, 11.2, 11.5, "1", 7.65, 8.45, r), slab(5.6, 11.2, 10.4, 14.4, "1", 7.7, 8.4, r),
            slab(6.6, 14, 9.4, 16.6, "3", 7.65, 8.45, r)]


def heart():
    return [slab(1.4, 8.4, 7.6, 13.4, "1", 6, 10), slab(8.4, 8.4, 14.6, 13.4, "1", 6, 10), slab(1.4, 6.6, 14.6, 11.4, "1", 6, 10),
            slab(3.4, 4.4, 12.6, 6.8, "1", 6, 10), slab(5.4, 2.4, 10.6, 4.6, "1d", 6, 10), slab(7, 0.8, 9, 2.6, "2", 6, 10),
            slab(3, 9.6, 5.6, 12, "3", 9.6, 10.4)]


def skull():
    return [box(2.8, 5.6, 3.4, 13.2, 14.6, 12, "1"), box(4.6, 1.4, 5, 11.4, 5.8, 11.6, "1d"),
            box(4, 7.4, 11.6, 7, 10.4, 12.5, "3"), box(9, 7.4, 11.6, 12, 10.4, 12.5, "3"),
            box(7.2, 5.4, 11.6, 8.8, 7, 12.4, "2"), box(6.2, 1.4, 11.2, 6.8, 4, 12, "2"), box(9.2, 1.4, 11.2, 9.8, 4, 12, "2")]


def eye():
    return [box(2.4, 4.6, 4, 13.6, 11.4, 11, "1"), box(4.4, 2.4, 4.2, 11.6, 13.6, 11.2, "1"),
            box(3.4, 3.4, 3.4, 12.6, 12.6, 11.6, "1"), box(4.4, 4.4, 11.4, 11.6, 11.6, 12.6, "2"),
            box(6.2, 6.2, 12.4, 9.8, 9.8, 13.3, "3"), box(5.2, 9.4, 12.5, 6.6, 10.8, 13.2, "1l")]


def crystal():
    return [box(5.8, 1, 5.8, 10.2, 13, 10.2, "1", ("y", 45)), box(6.7, 12.6, 6.7, 9.3, 16, 9.3, "1l", ("y", 45)),
            box(2.4, 1, 6.6, 5.4, 9.6, 9.6, "1d", ("z", 22.5, [4, 1, 8])), box(10.8, 1, 6.8, 13.6, 8, 9.6, "3", ("z", -22.5, [12, 1, 8])),
            box(3, 0, 4.4, 13, 2.2, 11.6, "2")]


def coin():
    return [slab(3.6, 1, 12.4, 15, "2", 6.9, 9.1), slab(1, 3.6, 15, 12.4, "2", 6.9, 9.1),
            slab(4.2, 2.4, 11.8, 13.6, "1", 6.6, 9.5), slab(2.4, 4.2, 13.6, 11.8, "1", 6.6, 9.5),
            slab(5.6, 5.6, 10.4, 10.4, "3", 6.2, 10, ("z", 45))]


def potion():
    return [box(3, 1.4, 4.6, 13, 7.6, 11.4, "1"), box(4.6, 0.4, 4.4, 11.4, 9.4, 11.6, "1"),
            box(4.8, 1.8, 3.4, 11.2, 7.4, 12.6, "1"), box(6.4, 9, 6.4, 9.6, 12.6, 9.6, "2"),
            box(5.8, 11.6, 5.8, 10.2, 13, 10.2, "2"), box(6.7, 13, 6.7, 9.3, 15.6, 9.3, "3"), box(4.6, 5.2, 12, 6.4, 7.8, 13, "1l")]


def bracelet():
    y0, y1 = 5.6, 10.4
    return [box(4, y0, 12.6, 12, y1, 14.6, "1"), box(4, y0, 1.4, 12, y1, 3.4, "1d"), box(1.4, y0, 4, 3.4, y1, 12, "1"),
            box(12.6, y0, 4, 14.6, y1, 12, "1"), box(2.6, y0, 11, 5, y1, 13.4, "2"), box(11, y0, 11, 13.4, y1, 13.4, "2"),
            box(2.6, y0, 2.6, 5, y1, 5, "2"), box(11, y0, 2.6, 13.4, y1, 5, "2"),
            box(6, 6, 13.8, 10, 10, 15.6, "3", ("z", 45))]


def mask():
    return [slab(2.4, 6, 13.6, 14.4, "1", 7.6, 9.6), slab(3.8, 2.6, 12.2, 6.2, "1", 7.5, 9.5), slab(6, 0.6, 10, 2.8, "1d", 7.4, 9.4),
            slab(3.8, 8.6, 7, 11, "3", 9.2, 10), slab(9, 8.6, 12.2, 11, "3", 9.2, 10), slab(6, 3.6, 10, 4.8, "2", 9.1, 10),
            slab(2, 12.8, 14, 15.4, "2", 7.3, 10)]


def horn():
    return curve(1.6, 3.4, [(0, 6, 5.6, "1"), (22.5, 5.4, 4.8, "1"), (67.5, 5, 3.8, "1l"), (90, 4, 2.8, "3"), (112.5, 3, 1.8, "3")]) + [
        slab(0.4, 0.2, 2.6, 6.6, "2", 4.8, 11.2)]


def bell():
    return [box(2.4, 2.4, 2.4, 13.6, 4.6, 13.6, "2"), box(3.6, 4.6, 3.6, 12.4, 9.6, 12.4, "1"), box(4.8, 9.6, 4.8, 11.2, 12.4, 11.2, "1"),
            box(6.4, 0.2, 6.4, 9.6, 2.6, 9.6, "3"), box(6, 12.4, 7.2, 7, 15.4, 8.8, "2"), box(9, 12.4, 7.2, 10, 15.4, 8.8, "2"),
            box(6, 14.8, 7.2, 10, 15.8, 8.8, "2")]


def lantern():
    out = [box(3.4, 0.4, 3.4, 12.6, 2.4, 12.6, "2"), box(5, 2.4, 5, 11, 9.6, 11, "3"), box(3.4, 9.6, 3.4, 12.6, 11.4, 12.6, "1"),
           box(5.2, 11.4, 5.2, 10.8, 13, 10.8, "2"), box(6.4, 13, 7.4, 9.6, 15.8, 8.6, "1")]
    for x in (3.8, 11):
        for z in (3.8, 11):
            out.append(box(x, 2.4, z, x + 1.2, 9.6, z + 1.2, "1"))
    return out


def dice():
    a, b, r = 2.6, 13.4, 1.1
    out = [box(a, a, a, b, b, b, "1"), box(8 - 1.5, 8 - 1.5, b - 0.1, 8 + 1.5, 8 + 1.5, b + 0.3, "3")]
    for x, z in ((5.3, 5.3), (10.7, 10.7)):
        out.append(box(x - r, b - 0.1, z - r, x + r, b + 0.3, z + r, "2"))
    for y, z in ((5.3, 5.3), (8, 8), (10.7, 10.7)):
        out.append(box(b - 0.1, y - r, z - r, b + 0.3, y + r, z + r, "2"))
        out.append(box(a - 0.3, y - r, z - r, a + 0.1, y + r, z + r, "2"))
    return out


def fang():
    return curve(6, 13.6, [(-90, 5.4, 6, "1"), (-67.5, 4.8, 4.8, "1"), (-45, 4.2, 3.2, "1"), (-22.5, 3, 1.8, "3")]) + [
        slab(2.2, 13, 9.8, 15.6, "2", 4.4, 11.6)]


def cube():
    return [box(3, 3, 3, 13, 13, 13, "1"), box(2.4, 6.6, 2.4, 13.6, 9.4, 13.6, "2"), box(6.6, 2.4, 2.4, 9.4, 13.6, 13.6, "2"),
            box(5.8, 5.8, 2, 10.2, 10.2, 14, "3"), box(2, 5.8, 5.8, 14, 10.2, 10.2, "3"), box(5.8, 2, 5.8, 10.2, 14, 10.2, "3")]


def fork():
    r = ("z", -45, [8, 4, 8])
    out = [slab(6.7, -12, 9.3, 0, "2", 7, 9, r), slab(7.1, 0, 8.9, 9, "1", 7.2, 8.8, r), slab(6.3, -1, 9.7, 0.6, "3", 6.7, 9.3, r),
           slab(3, 9, 13, 12, "1", 7.1, 8.9, r)]
    for x in (3, 6.6, 10.2):
        out.append(slab(x, 12, x + 2.8 * 0.7, 20, "1", 7.2, 8.8, r))
    return out


# ---------------------------------------------------------------- 손과 화면에서의 자세
# 무기의 좌표와 자세는 아트의 beginner_sword(세워 들기), ashen_spear와 claymore(앞으로 겨누기)를 따른다.


def upright(hold, scale=0.8, fp=0.6):
    """손에 쥐는 y좌표가 hold인 무기를 세워 든다."""
    third = {"rotation": [90, 0, 0], "translation": [0, -0.75, scale * (8 - hold)], "scale": [scale] * 3}
    return third, first_person(hold, fp)


def forward(hold, scale=0.8, fp=0.5):
    third = {"rotation": [0, 0, 0], "translation": [0, scale * (8 - hold), 0.75], "scale": [scale] * 3}
    return third, first_person(hold, fp)


def first_person(hold, scale):
    return {"rotation": [25, 14, 0], "translation": [1.75, scale * (8 - hold) - 3.6, 0], "scale": [scale] * 3}


WEAPONS = {
    "sword": (sword, upright(-1.4)),
    "greatsword": (greatsword, forward(-6)),
    "katana": (katana, forward(-4)),
    "dagger": (dagger, upright(-1, 0.85, 0.7)),
    "spear": (spear, forward(2.4, 0.9, 0.6)),
    "hammer": (hammer, upright(-3.5)),
    "axe": (axe, upright(-3.5)),
    "scythe": (scythe, forward(3)),
    "whip": (whip, forward(0.5, 0.9, 0.6)),
    "staff": (staff, upright(3, 0.8, 0.55)),
    "rapier": (rapier, upright(-1.6)),
    "club": (club, upright(-2)),
}
# 길어서 1인칭에서 손잡이 끝을 잡는 것이 나은 무기 (ashen_spear와 같은 방식)
WEAPONS["spear"][1][1]["translation"][1] = 5.25
WEAPONS["staff"][1][1]["translation"][1] = 2.5
WEAPONS["scythe"][1][1]["translation"][1] = 2.5

ACCESSORIES = {f.__name__: f for f in (
    ring, necklace, amulet, earring, boots, gloves, helmet, cape, armor, vest, belt, orb, book, shield, quiver, feather, heart,
    skull, eye, crystal, coin, potion, bracelet, mask, horn, bell, lantern, dice, fang, cube, fork)}
SHAPES = list(WEAPONS) + list(ACCESSORIES)

WEAPON_GUI = [90, 45, -90]
ACCESSORY_GUI = [18, -28, 0]


def display(shape, elements):
    if shape in WEAPONS:
        third, first = WEAPONS[shape][1]
        out = {
            "thirdperson_righthand": third, "thirdperson_lefthand": third,
            "firstperson_righthand": first, "firstperson_lefthand": first,
            "ground": {"rotation": [45, 0, 0], "translation": [0, 2, 0], "scale": [0.7] * 3},
            "gui": fit(elements, WEAPON_GUI, 15.5),
            "fixed": {"rotation": [0, 90, 0], "scale": [0.8] * 3},
        }
    else:
        out = {
            "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 2.5, 1], "scale": [0.5] * 3},
            "firstperson_righthand": {"rotation": [0, 0, 0], "translation": [1, 3, 0], "scale": [0.5] * 3},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.55] * 3},
            "gui": fit(elements, ACCESSORY_GUI, 15.5),
            "fixed": {"rotation": [0, 180, 0], "scale": [0.8] * 3},
        }
        out["thirdperson_lefthand"] = out["thirdperson_righthand"]
        out["firstperson_lefthand"] = out["firstperson_righthand"]
    return json.loads(json.dumps(out), parse_float=lambda s: round(float(s), 3))


# ---------------------------------------------------------------- 계산

def rotate(axis, deg, v):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    x, y, z = v
    if axis == "x":
        return x, y * c - z * s, y * s + z * c
    if axis == "y":
        return x * c + z * s, y, z * c - x * s
    return x * c - y * s, x * s + y * c, z


def view(rot, v):
    """display의 rotation: z, y, x 순서로 돈다."""
    return rotate("x", rot[0], rotate("y", rot[1], rotate("z", rot[2], v)))


def corners(e):
    out = []
    for i in range(8):
        v = [(e["to"] if i >> k & 1 else e["from"])[k] for k in range(3)]
        r = e.get("rotation")
        if r:
            o = r["origin"]
            v = [a + b for a, b in zip(rotate(r["axis"], r["angle"], [a - b for a, b in zip(v, o)]), o)]
        out.append(tuple(a - 8 for a in v))
    return out


def fit(elements, rot, size):
    """돌린 모양이 화면 칸(16x16) 가운데에 size 크기로 들어오게 맞춘다."""
    pts = [view(rot, c) for e in elements for c in corners(e)]
    lo = [min(p[k] for p in pts) for k in (0, 1)]
    hi = [max(p[k] for p in pts) for k in (0, 1)]
    s = min(size / max(hi[0] - lo[0], hi[1] - lo[1]), 4)
    return {"rotation": rot, "translation": [-s * (a + b) / 2 for a, b in zip(lo, hi)] + [0], "scale": [s] * 3}


def shade(rgb, mode):
    if mode == "d":
        return tuple(round(c * 0.68) for c in rgb)
    if mode == "l":
        return tuple(round(c + (255 - c) * 0.35) for c in rgb)
    return rgb


def color_of(item, code):
    return shade(item["colors"][int(code[0]) - 1], code[1:])


def build(item):
    shape = item["shape"]
    elements = WEAPONS[shape][0]() if shape in WEAPONS else ACCESSORIES[shape]()
    for n, e in enumerate(elements):
        for k in range(3):
            # 뒤에 적은 큐브를 아주 조금 키워, 같은 평면에서 겹친 두 색이 깜빡이지 않게 한다.
            e["from"][k] = max(-16, round(e["from"][k] - n * 0.02, 3))
            e["to"][k] = min(32, round(e["to"][k] + n * 0.02, 3))
            assert -16 <= e["from"][k] <= e["to"][k] <= 32, f"{shape}: 큐브 범위 오류 {e}"
        if "rotation" in e:
            assert e["rotation"]["angle"] in (-45, -22.5, 22.5, 45), f"{shape}: 회전 각도 오류 {e}"
            e["rotation"]["origin"] = [round(v, 3) for v in e["rotation"]["origin"]]
    return elements


def model_json(item, elements, palette):
    out = []
    for e in elements:
        n = palette[color_of(item, e["color"])]
        u, v, c = n % COLS * CELL, n // COLS * CELL, 16 / SIZE
        # 칸 가장자리는 쓰지 않는다. 옆 칸 색이 새어 나올 수 있다.
        uv = [(u + 2) * c, (v + 2) * c, (u + 6) * c, (v + 6) * c]
        q = {"from": e["from"], "to": e["to"]}
        if "rotation" in e:
            q["rotation"] = e["rotation"]
        q["faces"] = {f: {"uv": uv, "texture": "#0"} for f in ("north", "east", "south", "west", "up", "down")}
        out.append(q)
    ref = f"dungeontrain:{PALETTE}"
    return dump({"credit": CREDIT, "texture_size": [SIZE, SIZE], "textures": {"0": ref, "particle": ref},
                 "gui_light": "front", "display": display(item["shape"], elements), "elements": out})


def item_json(item_id):
    return dump({"model": {"type": "minecraft:model", "model": f"dungeontrain:item/{item_id}"}})


def dump(data):
    return json.dumps(data, separators=(",", ":"), ensure_ascii=False) + "\n"


# ---------------------------------------------------------------- 읽고 쓰기

def read_items(folder):
    items, errors = {}, []
    for path in sorted(folder.glob("*.txt")):
        for n, line in enumerate(path.read_text("utf-8").splitlines(), 1):
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            where, parts = f"{path.name}:{n}", [p.strip() for p in line.split("|")]
            if len(parts) != 5:
                errors.append(f"{where}: 'id|모양|#색1|#색2|#색3' 형식이 아닙니다: {line}")
                continue
            item_id, shape, *colors = parts
            if not re.fullmatch(r"[a-z0-9_]+", item_id):
                errors.append(f"{where}: 잘못된 id: {item_id}")
            if shape not in SHAPES:
                errors.append(f"{where}: 모르는 모양: {shape}")
            bad = [c for c in colors if not re.fullmatch(r"#[0-9a-fA-F]{6}", c)]
            if bad:
                errors.append(f"{where}: 잘못된 색: {' '.join(bad)}")
            if item_id in items:
                errors.append(f"{where}: 겹치는 id: {item_id} ({items[item_id]['where']})")
            elif not bad:
                items[item_id] = {"id": item_id, "shape": shape, "where": where,
                                  "colors": [tuple(bytes.fromhex(c[1:])) for c in colors]}
    if errors:
        sys.exit("\n".join(errors))
    return items


def paths(item_id):
    return ASSETS / "items" / f"{item_id}.json", ASSETS / "models" / "item" / f"{item_id}.json"


def ours(item_id):
    """두 파일이 모두 이 생성기가 만든 그대로이거나 없으면 True."""
    item, model = paths(item_id)
    if item.exists() and item.read_text("utf-8") != item_json(item_id):
        return False
    return not model.exists() or json.loads(model.read_text("utf-8")).get("credit") == CREDIT


def write_palette(palette):
    img = Image.new("RGB", (SIZE, SIZE), (128, 128, 128))
    draw = ImageDraw.Draw(img)
    for rgb, n in palette.items():
        x, y = n % COLS * CELL, n // COLS * CELL
        draw.rectangle([x, y, x + CELL - 1, y + CELL - 1], fill=rgb)
    path = ASSETS / "textures" / f"{PALETTE}.png"
    if path.exists():
        with Image.open(path) as old:
            if old.convert("RGB").tobytes() == img.tobytes():
                return
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path, optimize=True)


# ---------------------------------------------------------------- 미리보기

def render(item, elements, gui, px):
    """GUI에 보이는 모습을 z버퍼로 그린다."""
    img = Image.new("RGB", (px, px), (139, 139, 139))
    pix, depth, k = img.load(), {}, px / 16
    s, t = gui["scale"][0], gui["translation"]
    for e in elements:
        rgb = color_of(item, e["color"])
        p = [tuple(s * a + b for a, b in zip(view(gui["rotation"], c), t)) for c in corners(e)]
        for a, b, c in ((0, 2, 1), (4, 5, 6), (0, 1, 4), (2, 6, 3), (0, 4, 2), (1, 3, 5)):
            o, u, v = p[a], [p[b][i] - p[a][i] for i in range(3)], [p[c][i] - p[a][i] for i in range(3)]
            n = [u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]]
            size = math.sqrt(sum(q * q for q in n))
            det = n[2]
            if size < 1e-9 or det / size < 1e-3:
                continue
            light = 0.62 + 0.38 * max(0, (n[2] * 0.75 + n[1] * 0.55 - n[0] * 0.3) / size)
            fill = tuple(min(255, round(q * light)) for q in rgb)
            xs = [o[0] + i * u[0] + j * v[0] for i in (0, 1) for j in (0, 1)]
            ys = [o[1] + i * u[1] + j * v[1] for i in (0, 1) for j in (0, 1)]
            for y in range(max(0, int((8 - max(ys)) * k)), min(px, int((8 - min(ys)) * k) + 2)):
                for x in range(max(0, int((min(xs) + 8) * k)), min(px, int((max(xs) + 8) * k) + 2)):
                    dx, dy = (x + 0.5) / k - 8 - o[0], 8 - (y + 0.5) / k - o[1]
                    i, j = (dx * v[1] - dy * v[0]) / det, (dy * u[0] - dx * u[1]) / det
                    if 0 <= i <= 1 and 0 <= j <= 1:
                        z = o[2] + i * u[2] + j * v[2]
                        if z > depth.get((x, y), -1e9):
                            depth[x, y], pix[x, y] = z, fill
    return img


def preview(items, path):
    big, small, pad, label = 112, 32, 6, 14
    cols = 9
    w, h = big + small + 2, big + label
    rows = max(1, math.ceil(len(items) / cols))
    sheet = Image.new("RGB", (cols * (w + pad) + pad, rows * (h + pad) + pad), (60, 60, 64))
    draw = ImageDraw.Draw(sheet)
    for n, item in enumerate(items):
        x, y = pad + n % cols * (w + pad), pad + n // cols * (h + pad)
        elements = build(item)
        gui = display(item["shape"], elements)["gui"]
        sheet.paste(render(item, elements, gui, big), (x, y))
        # 오른쪽 위: 메뉴에서 보이는 실제 크기, 그 아래: 비스듬히 본 모습
        sheet.paste(render(item, elements, gui, small), (x + big + 2, y))
        sheet.paste(render(item, elements, fit(elements, [25, 215, 0], 15), small), (x + big + 2, y + small + 2))
        draw.text((x + 1, y + big + 1), f"{item['id'][:16]} {item['shape']}"[:25], fill=(235, 235, 235))
    sheet.save(path)


def main():
    parser = argparse.ArgumentParser(description="단색 큐브 아이템 모델 생성")
    parser.add_argument("--models", type=Path, default=MODELS, help="txt가 있는 폴더 (기본 plugin/models)")
    parser.add_argument("--preview", type=Path, help="미리보기 PNG를 저장할 경로")
    parser.add_argument("--dry-run", action="store_true", help="리소스팩에는 아무것도 쓰지 않는다")
    args = parser.parse_args()

    items = read_items(args.models)
    if args.preview:
        preview(list(items.values()), args.preview)
    if args.dry_run:
        return

    lst = MODELS / "generated.lst"
    before = set(lst.read_text("utf-8").split()) if lst.exists() else set()
    made = []
    for item in items.values():
        exists = any(p.exists() for p in paths(item["id"]))
        if exists and not (item["id"] in before and ours(item["id"])):
            print(f"경고: {item['id']}는 이미 다른 모델이 있어 건너뜁니다.", file=sys.stderr)
        else:
            made.append(item)

    built = [(item, build(item)) for item in made]
    colors = sorted({color_of(item, e["color"]) for item, elements in built for e in elements})
    if len(colors) > COLS * COLS:
        sys.exit(f"색이 너무 많습니다: {len(colors)} > {COLS * COLS}")
    palette = {rgb: n for n, rgb in enumerate(colors)}
    for item, elements in built:
        for path, text in zip(paths(item["id"]), (item_json(item["id"]), model_json(item, elements, palette))):
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, "utf-8", newline="\n")
    if palette:
        write_palette(palette)

    ids = {item["id"] for item in made}
    removed = [i for i in sorted(before - set(items)) if ours(i)]
    for item_id in removed:
        for path in paths(item_id):
            path.unlink(missing_ok=True)
    lst.write_text("".join(i + "\n" for i in sorted(ids)), "utf-8", newline="\n")
    print(f"모델 {len(ids)}개, 색 {len(palette)}개, 지운 옛 모델 {len(removed)}개")


if __name__ == "__main__":
    main()
