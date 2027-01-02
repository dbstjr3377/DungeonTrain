#!/usr/bin/env python3
"""내려찍기 전에 적에게 맞는 자리를 알려주는 붉은 반투명 상자와 느낌표의 모델을 만든다. engine/Danger가 아이템 디스플레이로 보여준다.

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
WARM, RED, DEEP, PLUM = (255, 138, 92), (232, 58, 52), (178, 36, 50), (104, 28, 52)
R, LENGTH, WIDTH, HEIGHT = 16, 22, 10, 4  # 원의 반지름 4블록, 상자 5.5 x 2.5블록, 높이 1블록. WeaponsArt의 범위와 맞춘다
EDGE, BAND, FILL = (RED, .92), (RED, .62), (DEEP, .36)
SIDE = ((DEEP, .22), (DEEP, .34), (RED, .5), (RED, .8))  # 옆면은 위로 갈수록 옅다
SWATCH = {"side": (WARM, RED, RED, DEEP), "top": (WARM,) * 4, "dark": (RED, DEEP, DEEP, PLUM), "bottom": (PLUM,) * 4}


def put(im, x, y, c):
    im[y, x] = (*c[0], round(255 * c[1]))


def sheet():
    im = np.zeros((S, S, 4), np.uint8)
    for y in range(2 * R):  # 원
        for x in range(2 * R):
            d = R - math.hypot(x + .5 - R, y + .5 - R)
            if d > 0:
                put(im, x, y, EDGE if d < 1.1 else BAND if d < 2.1 else FILL)
    for y in range(LENGTH):  # 상자 바닥
        for x in range(WIDTH):
            d = min(x, y, WIDTH - 1 - x, LENGTH - 1 - y)
            put(im, 2 * R + x, y, EDGE if d == 0 else BAND if d == 1 else FILL)
    for x in range(LENGTH + 1):  # 옆면
        for y in range(HEIGHT):
            put(im, x, 2 * R + y, EDGE if x in (0, LENGTH) else SIDE[y])
    for i, ramp in enumerate(SWATCH.values()):  # 느낌표
        for y, c in enumerate(ramp):
            for x in range(4):
                put(im, i * 4 + x, 48 + y, (c, 1))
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


def box():
    x0, x1, z0, z1 = 8 - WIDTH / 2, 8 + WIDTH / 2, 8 - LENGTH / 2, 8 + LENGTH / 2
    long, short = face(0, 2 * R, LENGTH, HEIGHT), face(0, 2 * R, WIDTH, HEIGHT)
    return [flat((x0, z0), (x1, z1), .1, face(2 * R, 0, WIDTH, LENGTH)),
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


def mark():
    """느낌표. 아래로 갈수록 가늘어지는 기둥과 모서리로 선 점."""
    sw = {k: face(i * 4, 48, 4, 4) for i, k in enumerate(SWATCH)}

    def cube(w, y0, y1, angle=0, d=None):
        d = d or w * .8
        e = {"from": [8 - w / 2, y0, 8 - d / 2], "to": [8 + w / 2, y1, 8 + d / 2],
             "faces": {"north": sw["side"], "south": sw["side"], "east": sw["dark"], "west": sw["dark"], "up": sw["top"], "down": sw["bottom"]}}
        if angle:
            e["rotation"] = {"origin": [8, (y0 + y1) / 2, 8], "axis": "z", "angle": angle}
        return e
    return [cube(5.2, 12.5, 15.5), cube(4.4, 9.2, 12.6, d=3.6), cube(3.4, 6, 9.3, d=2.8), cube(2.4, 4.6, 6.1, d=2.2), cube(3.2, .5, 3.7, 45, d=2.8)]


def main():
    base = sheet()
    for k in range(LEVELS):
        im = base.astype(float)
        im[..., 3] *= (k + 1) / LEVELS
        Image.fromarray(im.round().astype(np.uint8)).save(DT / f"textures/item/danger_{k}.png", optimize=True)
    for name, el in (("danger_box", box()), ("danger_disc", disc()), ("danger_mark", mark())):
        (DT / f"models/item/danger/{name}.json").parent.mkdir(exist_ok=True)
        for k in range(LEVELS):
            m = {"textures": {"0": f"dungeontrain:item/danger_{k}", "particle": f"dungeontrain:item/danger_{k}"}}
            m.update({"elements": el} if k == 0 else {"parent": f"dungeontrain:item/danger/{name}_0"})
            (DT / f"models/item/danger/{name}_{k}.json").write_text(json.dumps(m) + "\n")
        model = lambda k: {"type": "minecraft:model", "model": f"dungeontrain:item/danger/{name}_{k}"}
        (DT / f"items/{name}.json").write_text(json.dumps({"model": {"type": "minecraft:range_dispatch", "property": "minecraft:custom_model_data",
            "entries": [{"threshold": k, "model": model(k)} for k in range(LEVELS)], "fallback": model(0)}}) + "\n")
    if len(sys.argv) > 1:
        im = Image.fromarray(base)
        bg = Image.new("RGB", im.size, (96, 92, 92))
        bg.paste(im, (0, 0), im)
        bg.resize((S * 10, S * 10), 0).save(sys.argv[1])


if __name__ == "__main__":
    main()
