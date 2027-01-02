#!/usr/bin/env python3
"""토룡의 비늘검이 까는 용암 장판과 용암 기둥의 모델을 만든다. engine/Lava가 아이템 디스플레이로 보여준다.

    python3 plugin/tools/gen_lava.py [미리보기.png]

장판은 지름 48칸짜리 모델을 8블록으로 키워 쓴다. 색은 비늘검의 붉은색에서 밝은 쪽은 노랑, 어두운 쪽은 자주로 돌린 단계뿐이고, 면마다 단계로 칠한다.
"""
import json
import math
import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image

DT = Path(__file__).resolve().parents[2] / "resourcepack/assets/dungeontrain"
HOT, GOLD, ORANGE, RED, WINE, ROCK, DARK = (255, 232, 166), (250, 190, 92), (226, 126, 62), (176, 72, 58), (116, 48, 60), (74, 56, 68), (50, 40, 54)
N, FRAMES = 48, 8
RADIUS = 20  # 용암의 반지름(칸). 스킬 범위와 똑같은 원이다. engine/Lava의 POOL_RADIUS와 같은 값


def edge(a, r, seed):
    """재의 울퉁불퉁한 가장자리. 용암 원 안쪽으로는 들어오지 않는다."""
    return r + .9 * math.sin(5 * a + seed) + .7 * math.sin(9 * a + 2 * seed + 1)


def pool():
    """세로로 이어 붙인 FRAMES장. 굳은 판 사이로 밝은 용암이 흐르고, 판이 천천히 맴돈다."""
    rnd = random.Random(7)
    seeds = [(0, 0)]
    while len(seeds) < 17:  # 판이 고르게 놓이도록 서로 떨어진 자리만 고른다
        a, r = rnd.uniform(0, math.tau), 18 * math.sqrt(rnd.random())
        p = (math.cos(a) * r, math.sin(a) * r)
        if all(math.dist(p, q) > 7 for q in seeds):
            seeds.append(p)
    phase = [rnd.uniform(0, math.tau) for _ in seeds]
    y, x = np.mgrid[0:N, 0:N] + .5 - N / 2
    d = np.hypot(x, y)
    sheet = np.zeros((N * FRAMES, N, 4), np.uint8)
    for f in range(FRAMES):
        t = math.tau * f / FRAMES
        pts = [(px + 1.1 * math.cos(t + p), py + 1.1 * math.sin(t + p)) for (px, py), p in zip(seeds, phase)]
        ds = np.sort(np.stack([np.hypot(x - px, y - py) for px, py in pts]), 0)
        gap = ds[1] - ds[0]  # 판 가장자리까지의 거리
        im = np.zeros((N, N, 4), np.uint8)
        for limit, c in ((99, RED), (4.6, ORANGE), (2.7, GOLD), (1.0, HOT)):
            im[gap < limit] = c + (255,)
        out = RADIUS - d
        im[out < 2] = ORANGE + (255,)  # 범위를 알아볼 수 있게 둘레를 밝은 테로 두른다
        im[out < 1] = GOLD + (255,)
        im[out < 0] = 0
        sheet[f * N:(f + 1) * N] = im
    return Image.fromarray(sheet)


def scorch():
    """장판 밑의 그을린 바닥."""
    y, x = np.mgrid[0:N, 0:N] + .5 - N / 2
    d, ang = np.hypot(x, y), np.arctan2(y, x)
    im = np.zeros((N, N, 4), np.uint8)
    im[d < np.vectorize(lambda a: edge(a, 22.3, 1.4))(ang)] = DARK + (255,)
    im[d < np.vectorize(lambda a: edge(a, 21.4, 1.1))(ang)] = ROCK + (255,)
    return Image.fromarray(im)


# 팔레트 그림: 한 줄에 돌 한 면. 위쪽은 밝고 아래로 갈수록 달아오른다.
SWATCH = [  # 세로 4칸짜리 면 무늬들. (이름, 위에서 아래로)
    ("rock_side", (ROCK, DARK, WINE, ORANGE)), ("rock_top", (ROCK,) * 4), ("rock_dark", (DARK, DARK, WINE, RED)),
    ("hot", (HOT, GOLD, GOLD, ORANGE)), ("warm", (GOLD, ORANGE, ORANGE, RED)), ("cool", (ORANGE, RED, RED, WINE)),
    ("hot_top", (HOT,) * 4), ("warm_top", (GOLD,) * 4), ("cool_top", (RED,) * 4), ("tip", (RED, WINE, WINE, DARK)), ("tip_top", (WINE,) * 4), ("bubble", (HOT, HOT, GOLD, GOLD))]


def swatches():
    im = Image.new("RGBA", (16, 16))
    uv = {}
    for i, (name, ramp) in enumerate(SWATCH):
        x, y = i % 4 * 4, i // 4 * 4
        for k, c in enumerate(ramp):
            for w in range(4):
                im.putpixel((x + w, y + k), c + (255,))
        uv[name] = [x, y, x + 4, y + 4]
    return im, uv


def cube(a, b, side, top, uv, tex, dark=None, rot=None, name=None):
    f = {k: {"uv": uv[dark if dark and k in ("south", "east") else side], "texture": tex} for k in ("north", "south", "east", "west")}
    f["up"] = {"uv": uv[top], "texture": tex}
    f["down"] = {"uv": uv[top], "texture": tex}
    e = {"from": [round(v, 3) for v in a], "to": [round(v, 3) for v in b], "faces": f}
    if name:
        e["name"] = name
    if rot:
        e["rotation"] = {"axis": rot[0], "angle": rot[1], "origin": [round((p + q) / 2, 3) for p, q in zip(a, b)]}
    return e


def plane(y, tex):
    return {"from": [-16, y, -16], "to": [32, y, 32], "faces": {"up": {"uv": [0, 0, 16, 16], "texture": tex}}}


def pool_model(uv):
    rnd = random.Random(3)
    el = [plane(.1, "#1"), plane(.45, "#0")]
    n = 16  # 22.5도 간격이라 돌의 안쪽 면이 용암 원에 접한다
    for i in range(n):  # 가장자리에 밀려 올라온 굳은 돌
        a = math.tau * i / n
        big = i % 3 == 0
        w, h, l = (2.2, 1.8, 4.6) if big else (1.6, 1.1, 3.4)
        w, l = w + rnd.uniform(-.3, .2), l + rnd.uniform(-.8, .6)
        r = RADIUS + .3 + w / 2  # 용암 원 밖에만 놓는다
        cx, cz = 8 + math.cos(a) * r, 8 + math.sin(a) * r
        # 둘레를 따라 눕힌다. 모델의 회전은 45도까지라 90도를 넘으면 가로세로를 바꾼다
        deg = (-math.degrees(a)) % 180
        swap = deg > 90
        deg = (deg - 90 if swap else deg) - 0
        x, z = (w, l) if not swap else (l, w)
        if deg > 45:
            deg, x, z = deg - 90, z, x
        cx, cz = (min(max(v, -15.9 + w / 2), 31.9 - w / 2) for v, w in ((cx, x), (cz, z)))
        el.append(cube((cx - x / 2, 0, cz - z / 2), (cx + x / 2, h, cz + z / 2), "rock_side", "rock_top", uv, "#2", "rock_dark", ("y", round(deg / 22.5) * 22.5), f"rock_{i}"))
    for i, (bx, bz, s) in enumerate(((-9, 5, 2.2), (6, -11, 1.8), (9, 7, 2.4), (-3, 13, 1.6), (-12, -8, 1.8))):  # 끓어오르는 거품
        el.append(cube((8 + bx - s / 2, .2, 8 + bz - s / 2), (8 + bx + s / 2, .45 + s * .5, 8 + bz + s / 2), "bubble", "hot_top", uv, "#2", None, ("y", (0, 22.5, 45)[i % 3]), f"bubble_{i}"))
    return {"textures": {"0": "dungeontrain:item/lava_pool", "1": "dungeontrain:item/lava_scorch", "2": "dungeontrain:item/lava_parts", "particle": "dungeontrain:item/lava_parts"}, "elements": el}


def spout_model(uv):
    """솟구치는 용암. 가운데 큰 줄기와 바깥으로 벌어진 작은 줄기들이 저마다 끝으로 갈수록 가늘고 어두워진다."""
    el = []

    def jet(x, z, w, h, axis, angle, kinds):
        """(x, z)에서 시작해 axis로 angle만큼 기운 줄기. kinds마다 한 토막이고 토막은 겹쳐서 이어진다."""
        step = h / len(kinds)
        for i, kind in enumerate(kinds):
            r = w / 2 * (1 - i / len(kinds)) ** .8
            e = cube((x - r, max(0, i * step - .8), z - r), (x + r, (i + 1) * step, z + r), kind, kind + "_top", uv, "#2", {"hot": "warm", "warm": "cool", "cool": "tip"}[kind], (axis, angle), f"jet_{len(el)}")
            e["rotation"]["origin"] = [x, 0, z]
            el.append(e)
    jet(8, 8, 7, 28, "z", 0, ("hot", "hot", "warm", "cool"))
    jet(5.4, 7, 4.6, 19, "z", 22.5, ("hot", "warm", "cool"))
    jet(10.8, 9, 4.6, 17, "z", -22.5, ("hot", "warm", "cool"))
    jet(8.6, 5.2, 4, 15, "x", -22.5, ("hot", "warm", "cool"))
    jet(7.2, 11, 4, 14, "x", 22.5, ("hot", "warm", "cool"))
    jet(3.6, 8.6, 2.6, 10, "z", 45, ("warm", "cool"))
    jet(12.6, 6.8, 2.6, 10, "z", -45, ("warm", "cool"))
    return {"textures": {"2": "dungeontrain:item/lava_parts", "particle": "dungeontrain:item/lava_parts"}, "elements": el}


def main():
    parts, uv = swatches()
    tex = DT / "textures/item"
    pool_im = pool()
    pool_im.save(tex / "lava_pool.png", optimize=True)
    (tex / "lava_pool.png.mcmeta").write_text('{"animation": {"frametime": 4}}\n')
    scorch().save(tex / "lava_scorch.png", optimize=True)
    parts.save(tex / "lava_parts.png", optimize=True)
    for name, m in (("lava_pool", pool_model(uv)), ("lava_spout", spout_model(uv))):
        (DT / f"models/item/{name}.json").write_text(json.dumps(m) + "\n")
        (DT / f"items/{name}.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": f"dungeontrain:item/{name}"}}) + "\n")
    if len(sys.argv) > 1:
        bg = Image.new("RGB", (N * 3, N), (96, 92, 92))
        for i in range(3):
            s = scorch()
            bg.paste(s, (i * N, 0), s)
            f = pool_im.crop((0, i * 2 * N, N, (i * 2 + 1) * N))
            bg.paste(f, (i * N, 0), f)
        bg.resize((bg.width * 10, bg.height * 10), 0).save(sys.argv[1])


if __name__ == "__main__":
    main()
