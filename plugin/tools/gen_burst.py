#!/usr/bin/env python3
"""결투에서 진 사람이 터질 때의 2D 도트 폭발 시안을 만든다. engine/Shatter가 한 틱에 한 장씩 보여준다.

    python3 plugin/tools/gen_burst.py [미리보기.png]

사용자가 하나를 고르면 나머지는 지운다.
무기 모델과 같은 방식으로 칠한다: 32x32에 큰 도트, 흰색에서 어두운 회색까지 5단계, 면마다 한 색, 검은 테두리와 흩뿌린 점 없음.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

DT = Path(__file__).resolve().parents[2] / "resourcepack/assets/dungeontrain"
SIZE, FRAMES, SS = 32, 10, 8
# 밝은 쪽은 따뜻하게, 어두운 쪽은 보랏빛 회색으로 기운다. 채도는 낮게.
RAMP = [(250, 248, 240), (214, 212, 210), (164, 162, 168), (112, 108, 120), (70, 65, 78)]
C = SIZE / 2
LIGHT = math.radians(-120)  # 빛은 왼쪽 위에서 온다


def polar(a, r):
    return math.cos(a) * r, math.sin(a) * r


class Canvas:
    def __init__(self):
        self.a = np.zeros((SIZE, SIZE, 4), np.uint8)

    def poly(self, points, shade):
        im = Image.new("L", (SIZE * SS, SIZE * SS))
        ImageDraw.Draw(im).polygon([((x + C) * SS, (y + C) * SS) for x, y in points], fill=255)
        self.mask(np.asarray(im.resize((SIZE, SIZE), Image.BOX)) >= 118, shade)

    def mask(self, m, shade):
        if shade is None:
            self.a[m] = 0
        else:
            self.a[m] = RAMP[min(shade, len(RAMP) - 1)] + (255,)


def spike(c, a, r0, r1, w, dark):
    """가운데 능선에서 두 면으로 나뉜 뾰족한 조각. 빛을 받는 면이 한 단계 밝다."""
    lit = math.sin(LIGHT - a) < 0
    m = r0 + (r1 - r0) * .34
    for side in (-1, 1):
        n = polar(a + side * math.pi / 2, w)
        k = polar(a, m)
        c.poly([polar(a, r0), (k[0] + n[0], k[1] + n[1]), polar(a, r1)], dark + (0 if (side < 0) == lit else 1))


# 방향(도), 길이. 길고 짧은 것이 번갈아 있어 별 모양이 된다.
TIPS = [(-90, 15.5), (-48, 11.5), (-8, 15), (32, 11), (70, 14), (112, 11), (150, 15), (188, 10.5), (226, 13.5)]


def star(f):
    """별: 면으로 나뉜 별이 터지고, 속이 비면서 뾰족한 조각으로 갈라져 날아간다."""
    c = Canvas()
    tips = [(math.radians(a), r) for a, r in TIPS]
    n = len(tips)
    if f < 5:
        grow = (.42, .95, 1, 1.02, 1.03)[f]
        hole = (0, 0, 0, .46, .74)[f]
        c.mask(np.hypot(*(np.mgrid[0:SIZE, 0:SIZE] + .5 - C)) < 4 * grow, 0)
        for i, (a, r) in enumerate(tips):
            prev, nxt = tips[i - 1][0] - (math.tau if i == 0 else 0), tips[(i + 1) % n][0] + (math.tau if i == n - 1 else 0)
            lit = math.sin(LIGHT - a) < 0
            for b, side in (((prev + a) / 2, -1), ((a + nxt) / 2, 1)):
                shade = (0 if (side < 0) == lit else 1) + (1 if f == 4 else 0) if f > 1 else 0
                c.poly([(0, 0), polar(b, 7.6 * grow), polar(a, r * grow)], shade)
        if f == 2:  # 속은 아직 하얗다
            c.poly([p for i, (a, r) in enumerate(tips) for p in (polar(a, r * .5), polar((a + (tips[(i + 1) % n][0] + (math.tau if i == n - 1 else 0))) / 2, 4.6))], 0)
        if hole:
            edge = [(a, r * hole, 7.6 * hole) for a, r in tips]
            for grow2, shade in ((1.16, 2 if f == 3 else 3), (1, None)):
                c.poly([p for i, (a, r, q) in enumerate(edge) for p in (polar(a, r * grow2), polar((a + (tips[(i + 1) % n][0] + (math.tau if i == n - 1 else 0))) / 2, q * grow2))], shade)
        return c.a
    u = (f - 5) / (FRAMES - 5)
    for a, r in tips:
        out = 1 - (1 - u) ** 2
        big = r > 12
        life = 1.25 if big else .75
        if u >= life:
            continue
        k = 1 - u / life
        r1 = r * .98 + .8 * out
        spike(c, a, r1 - (8.5 if big else 6) * k ** .8, r1, (2.9 if big else 2.3) * k ** .7, 0 if u < .3 else 1 if u < .7 else 2)
    return c.a


def ring(f):
    """충격파: 번쩍인 원이 안쪽부터 비면서 세 단계로 칠한 고리가 되고, 여섯 토막으로 끊어져 사라진다."""
    c = Canvas()
    y, x = np.mgrid[0:SIZE, 0:SIZE] + .5 - C
    d, a = np.hypot(x, y), np.arctan2(y, x)
    outer = (4.5, 9, 11, 12.3, 13.2, 13.9, 14.4, 14.8, 15.1, 15.4)[f]
    thick = (9, 9, 7.4, 6, 4.8, 4, 3.6, 3.3, 3, 2.7)[f]
    gap = (0, 0, 0, 0, 0, 0, .16, .34, .56, .78)[f]
    dark = (0, 0, 0, 0, 0, 0, 0, 1, 1, 2)[f]
    if 1 <= f < 7:  # 고리를 앞질러 나가는 조각 여섯 개
        for i in range(6):
            b = math.radians(-90 + 60 * i + 14)
            tip = (12, 15, 15.6, 15.8, 15.9, 15.9)[f - 1]
            spike(c, b, outer - 2, tip, (2.6, 2.6, 2.2, 1.7, 1.2, .8)[f - 1], (0, 0, 1, 1, 2, 2)[f - 1])
    seg = np.abs(((a + .42) / math.tau * 6) % 1 - .5) * 2  # 토막 가운데 0, 끝 1
    body = (d < outer) & (d >= outer - thick) & (seg <= 1 - gap if gap else True)
    if f < 1:
        c.mask(body, 0)
        return c.a
    c.mask(body, dark)
    if f > 1:
        low = np.cos(a - LIGHT) < -.15  # 빛 반대쪽은 한 단계 어둡다
        inner = d < outer - thick * .5
        c.mask(body & low, dark + 1)
        c.mask(body & inner, dark + 1)
        c.mask(body & inner & low, dark + 2)
        if thick > 3.9:
            c.mask(body & (d < outer - thick * .78), dark + 2)
            c.mask(body & (d < outer - thick * .78) & low, dark + 3)
    else:
        c.mask(body & (d > outer - 2) & (np.cos(a - LIGHT) < -.3), 1)
    return c.a


STYLES = (ring, star)


def main():
    sheet = Image.new("RGBA", (SIZE * FRAMES, SIZE * len(STYLES)))
    for s, style in enumerate(STYLES):
        for i in range(FRAMES):
            im = Image.fromarray(style(i))
            im.putpixel((SIZE - 1, SIZE - 1), (0, 0, 0, 1))  # 폰트가 오른쪽 빈칸을 잘라 폭이 달라지지 않게 한다
            sheet.paste(im, (i * SIZE, s * SIZE))
    sheet.save(DT / "textures/font/body_burst.png", optimize=True)
    chars = ["".join(chr(0xE000 + y * FRAMES + x) for x in range(FRAMES)) for y in range(len(STYLES))]
    (DT / "font/body_burst.json").write_text(json.dumps({"providers": [
        {"type": "bitmap", "file": "dungeontrain:font/body_burst.png", "height": SIZE, "ascent": SIZE, "chars": chars}]}, indent=1) + "\n")
    if len(sys.argv) > 1:
        half = FRAMES // 2
        bg = Image.new("RGB", (SIZE * half, SIZE * 2 * len(STYLES)), (52, 54, 60))
        for s in range(len(STYLES)):
            for i in range(FRAMES):
                im = sheet.crop((i * SIZE, s * SIZE, (i + 1) * SIZE, (s + 1) * SIZE))
                bg.paste(im, (i % half * SIZE, (s * 2 + i // half) * SIZE), im.getchannel("A").point(lambda v: 255 if v > 9 else 0))
        bg.resize((bg.width * 8, bg.height * 8), Image.NEAREST).save(sys.argv[1])


if __name__ == "__main__":
    main()
