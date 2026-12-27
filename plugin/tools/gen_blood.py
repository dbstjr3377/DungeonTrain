#!/usr/bin/env python3
"""출혈이 터질 때의 피 튀김 도트 애니메이션을 만든다. engine/BloodBurst가 TextDisplay로 한 틱에 한 장씩 보여준다.

    python3 plugin/tools/gen_blood.py [미리보기.png]

한 도트가 1/16블록이라 블록과 도트 크기가 같다. 그림은 전부 계산으로 만든다.
"""
import json
import math
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw

DT = Path(__file__).resolve().parents[2] / "resourcepack/assets/dungeontrain"
SIZE, FRAMES, VARIANTS, SS = 64, 9, 2, 4
DARK, DEEP, BLOOD, BRIGHT, HOT = (54, 4, 12), (104, 8, 20), (166, 16, 30), (222, 34, 46), (255, 132, 120)


def ease(t):
    return 1 - (1 - t) ** 3


def variant(seed, side):
    """가운데서 side(1 오른쪽, -1 왼쪽) 위로 세게 뿜고, 나머지로는 짧게 튄다. 줄기가 끊어져 방울이 되고 피안개가 남는다."""
    rnd = random.Random(seed)
    main = math.radians(-90 + side * 38)
    c, jets, drops, mist = SIZE / 2, [], [], []
    for i in range(30):
        a = rnd.gauss(main, 0.55) if i < 17 else rnd.uniform(0, math.tau)
        strong = max(0, math.cos(a - main)) ** 1.5
        jets.append(dict(a=a, r=rnd.uniform(4, 10) + rnd.uniform(8, 21) * strong, w=rnd.uniform(0.7, 1.3) + 1.2 * strong * rnd.random(),
                         bend=rnd.uniform(-0.5, 0.5), late=rnd.uniform(0, 0.16), cut=rnd.uniform(0.22, 0.5)))
    for _ in range(80):
        a = rnd.gauss(main, 0.75) if rnd.random() < 0.7 else rnd.uniform(0, math.tau)
        drops.append(dict(a=a, v=rnd.uniform(9, 33) * (0.65 + 0.35 * max(0, math.cos(a - main))), g=rnd.uniform(9, 26), s=rnd.choice((1, 1, 1, 2, 2)), life=rnd.uniform(0.45, 1.1)))
    for _ in range(420):
        r = abs(rnd.gauss(0, 8))
        a = rnd.uniform(0, math.tau)
        mist.append((math.cos(a) * r + math.cos(main) * r * 0.5, math.sin(a) * r + math.sin(main) * r * 0.5, rnd.uniform(0.25, 0.95)))
    out = []
    for f in range(FRAMES):
        t = (f + 0.7) / FRAMES
        im = Image.new("RGBA", (SIZE, SIZE))
        px = im.load()

        def put(x, y, color, size=1):
            for ox in range(size):
                for oy in range(size):
                    if 0 <= int(x) + ox < SIZE and 0 <= int(y) + oy < SIZE:
                        px[int(x) + ox, int(y) + oy] = color + (255,)

        for x, y, life in mist:  # 가운데 남는 피안개. 점점 흩어지며 성겨진다
            if 0.1 < t < life:
                put(c + x * (0.6 + 1.1 * ease(t)), c + y * (0.6 + 1.1 * ease(t)) + 5 * t * t, DARK if t > life - 0.25 else DEEP)
        for color, grow in ((DARK, 1.0), (DEEP, 0.8), (BLOOD, 0.58), (BRIGHT, 0.3)):
            big = Image.new("L", (SIZE * SS, SIZE * SS))
            d = ImageDraw.Draw(big)
            pad = 0.9 if color == DARK else 0
            for j in jets:
                u = min(1, max(0, t - j["late"]) / 0.36)
                head = j["r"] * ease(u)
                back = max(0, (t - j["cut"]) / (1 - j["cut"]))
                tail = head * min(1, back * 1.5)
                thin = 1 - back ** 1.2
                if head < 1 or thin <= 0.12 or tail > head * 0.93:
                    continue
                for k in range(30):  # 뿌리는 굵고 끝으로 갈수록 뾰족한 줄기
                    q = k / 29
                    r = tail + (head - tail) * q
                    a = j["a"] + j["bend"] * (r / 30) ** 2
                    x, y = c + math.cos(a) * r, c + math.sin(a) * r + 12 * t * t * (r / 25)
                    w = j["w"] * thin * grow * (1.15 - 0.85 * q) + pad * thin
                    d.ellipse([(x - w) * SS, (y - w) * SS, (x + w) * SS, (y + w) * SS], fill=255)
            core = max(0, 1 - (t / 0.42) ** 2) * 5.5 * grow
            if core > 0.8:
                d.ellipse([(c - core * 1.2) * SS, (c - core) * SS, (c + core * 1.2) * SS, (c + core) * SS], fill=255)
            im.paste(color + (255,), mask=big.resize((SIZE, SIZE), Image.BOX).point(lambda v: 255 if v >= 118 else 0))
        for p in drops:
            if 0.1 < t < p["life"]:
                x, y = c + math.cos(p["a"]) * p["v"] * ease(t), c + math.sin(p["a"]) * p["v"] * ease(t) + p["g"] * t * t
                put(x, y, BRIGHT if t < 0.35 else BLOOD if t < 0.65 else DEEP, p["s"] if t < 0.7 else 1)
        if f < 2:  # 터지는 순간의 번쩍임
            r = 5 - 2 * f
            ImageDraw.Draw(im).ellipse([c - r, c - r, c + r, c + r], fill=HOT + (255,))
        out.append(im)
    return out


def main():
    rows = [variant(11, 1), variant(12, -1)]
    sheet = Image.new("RGBA", (SIZE * FRAMES, SIZE * VARIANTS))
    for y, row in enumerate(rows):
        for x, im in enumerate(row):
            # 폰트는 글자마다 오른쪽 빈칸을 잘라 폭을 정한다. 보이지 않는 점으로 폭을 고정한다
            im.putpixel((SIZE - 1, SIZE - 1), (0, 0, 0, 1))
            sheet.paste(im, (x * SIZE, y * SIZE))
    path = DT / "textures/font/blood_burst.png"
    sheet.save(path, optimize=True)
    chars = ["".join(chr(0xE000 + y * FRAMES + x) for x in range(FRAMES)) for y in range(VARIANTS)]
    (DT / "font/blood_burst.json").write_text(json.dumps({"providers": [
        {"type": "bitmap", "file": "dungeontrain:font/blood_burst.png", "height": SIZE, "ascent": SIZE, "chars": chars}]}, indent=1) + "\n")
    if len(sys.argv) > 1:
        bg = Image.new("RGB", sheet.size, (92, 96, 88))
        bg.paste(sheet, mask=sheet.getchannel("A").point(lambda v: 255 if v > 9 else 0))
        bg.resize((sheet.width * 2, sheet.height * 2), Image.NEAREST).save(sys.argv[1])


if __name__ == "__main__":
    main()
