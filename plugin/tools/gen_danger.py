#!/usr/bin/env python3
"""내려찍기 전에 적에게 맞는 자리를 알려주는 붉은 반투명 상자의 모델을 만든다. engine/Danger가 아이템 디스플레이로 보여준다.

    python3 plugin/tools/gen_danger.py [미리보기.png]

한 칸은 0.25블록이고 모델은 스킬 범위와 같은 크기다(디스플레이에서 4배). 투명도는 LEVELS단계의 그림을 custom_model_data로 바꿔 낀다.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

DT = Path(__file__).resolve().parents[2] / "resourcepack/assets/dungeontrain"
LEVELS = 12
S = 64
RED, DEEP = (232, 58, 52), (178, 36, 50)
R, LENGTH, WIDTH, HEIGHT = 16, 22, 10, 4  # 원의 반지름 4블록, 상자 5.5 x 2.5블록, 높이 1블록. WeaponsArt의 범위와 맞춘다
CUT_LENGTH, CUT_WIDTH = 21, 7  # 타도 종베기. 5.2 x 1.8블록에 가장 가까운 칸 수이고 나머지는 engine/Danger가 늘인다
EDGE, BAND, FILL = (RED, .92), (RED, .62), (DEEP, .36)
SIDE = ((DEEP, .22), (DEEP, .34), (RED, .5), (RED, .8))  # 옆면은 위로 갈수록 옅다
INK = {"l": (255, 112, 92), "r": (240, 48, 46), "d": (184, 30, 46)}
# 느낌표. 왼쪽 위에 밝은 띠, 오른쪽 아래에 어두운 띠만 둔다
MARK = ("llll",) + ("lrrd",) * 7 + ("dddd",) + ("    ",) * 2 + ("llll", "lrrd", "lrrd", "dddd")


def put(im, x, y, c):
    im[y, x] = (*c[0], round(255 * c[1]))


def sheet():
    im = np.zeros((S, S, 4), np.uint8)
    for y in range(2 * R):  # 원
        for x in range(2 * R):
            d = R - math.hypot(x + .5 - R, y + .5 - R)
            if d > 0:
                put(im, x, y, EDGE if d < 1.1 else BAND if d < 2.1 else FILL)
    for at, length, width in ((2 * R, LENGTH, WIDTH), (2 * R + WIDTH + 1, CUT_LENGTH, CUT_WIDTH)):  # 상자 바닥
        for y in range(length):
            for x in range(width):
                d = min(x, y, width - 1 - x, length - 1 - y)
                put(im, at + x, y, EDGE if d == 0 else BAND if d == 1 else FILL)
    for x in range(LENGTH + 1):  # 옆면
        for y in range(HEIGHT):
            put(im, x, 2 * R + y, EDGE if x in (0, LENGTH) else SIDE[y])
    return im


def face(x, y, w, h):
    return {"uv": [round(v * 16 / S, 4) for v in (x, y, x + w, y + h)], "texture": "#0"}


def flat(a, b, y, f):
    """위아래에서 다 보이는 수평면. 안에 선 사람에게도 보여야 한다."""
    return {"from": [a[0], y, a[1]], "to": [b[0], y, b[1]], "faces": {"up": f, "down": f}}


def wall(a, b, axis, f, angle=0):
    sides = ("north", "south") if axis == "z" else ("west", "east")
    e = {"from": [round(v, 3) for v in a], "to": [round(v, 3) for v in b], "faces": {s: f for s in sides}}
    if angle:
        e["rotation"] = {"origin": [8, 8, 8], "axis": "y", "angle": angle}
    return e


def box(at, length, width):
    x0, x1, z0, z1 = 8 - width / 2, 8 + width / 2, 8 - length / 2, 8 + length / 2
    long, short = face(0, 2 * R, length, HEIGHT), face(0, 2 * R, width, HEIGHT)
    return [flat((x0, z0), (x1, z1), .1, face(at, 0, width, length)),
            wall((x0, 0, z0), (x1, HEIGHT, z0), "z", short), wall((x0, 0, z1), (x1, HEIGHT, z1), "z", short),
            wall((x0, 0, z0), (x0, HEIGHT, z1), "x", long), wall((x1, 0, z0), (x1, HEIGHT, z1), "x", long)]


def disc():
    el = [flat((8 - R, 8 - R), (8 + R, 8 + R), .1, face(0, 0, 2 * R, 2 * R))]
    half, r = R * math.tan(math.pi / 16), R * .99
    f = face(3, 2 * R, 6, HEIGHT)
    for angle in (-45, -22.5, 0, 22.5):  # 16각 기둥의 옆면
        for s in (-1, 1):
            el.append(wall((8 - half, 0, 8 + s * r), (8 + half, HEIGHT, 8 + s * r), "z", f, angle))
            el.append(wall((8 + s * r, 0, 8 - half), (8 + s * r, HEIGHT, 8 + half), "x", f, angle))
    return el


def main():
    base = sheet()
    for k in range(LEVELS):
        im = base.astype(float)
        im[..., 3] *= (k + 1) / LEVELS
        Image.fromarray(im.round().astype(np.uint8)).save(DT / f"textures/item/danger_{k}.png", optimize=True)
    for name, el in (("danger_box", box(2 * R, LENGTH, WIDTH)), ("danger_cut", box(2 * R + WIDTH + 1, CUT_LENGTH, CUT_WIDTH)), ("danger_disc", disc())):
        (DT / f"models/item/danger/{name}.json").parent.mkdir(exist_ok=True)
        for k in range(LEVELS):
            m = {"textures": {"0": f"dungeontrain:item/danger_{k}", "particle": f"dungeontrain:item/danger_{k}"}}
            m.update({"elements": el} if k == 0 else {"parent": f"dungeontrain:item/danger/{name}_0"})
            (DT / f"models/item/danger/{name}_{k}.json").write_text(json.dumps(m) + "\n")
        model = lambda k: {"type": "minecraft:model", "model": f"dungeontrain:item/danger/{name}_{k}"}
        (DT / f"items/{name}.json").write_text(json.dumps({"model": {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data",
            "entries": [{"threshold": k, "model": model(k)} for k in range(LEVELS)], "fallback": model(0)}}) + "\n")
    im = np.zeros((len(MARK), len(MARK[0]), 4), np.uint8)
    for y, row in enumerate(MARK):
        for x, c in enumerate(row):
            if c in INK:
                im[y, x] = (*INK[c], 255)
    Image.fromarray(im).save(DT / "textures/font/danger.png", optimize=True)
    (DT / "font/danger.json").write_text(json.dumps({"providers": [
        {"type": "bitmap", "file": "dungeontrain:font/danger.png", "height": len(MARK), "ascent": len(MARK), "chars": ["!"]}]}) + "\n")
    if len(sys.argv) > 1:
        im = Image.fromarray(base)
        bg = Image.new("RGB", im.size, (96, 92, 92))
        bg.paste(im, (0, 0), im)
        bg.resize((S * 10, S * 10), 0).save(sys.argv[1])


if __name__ == "__main__":
    main()
