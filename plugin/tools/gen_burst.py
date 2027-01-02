#!/usr/bin/env python3
"""결투에서 진 사람이 터질 때의 2D 도트 폭발 시안 4개를 만든다. engine/Shatter가 한 틱에 한 장씩 보여준다.

    python3 plugin/tools/gen_burst.py [미리보기.png]

사용자가 하나를 고르면 나머지는 지운다. 색은 흰색, 회색, 검정만 쓴다. 한 도트가 1/16블록이고 그림은 전부 계산으로 만든다.
"""
import json
import math
import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

DT = Path(__file__).resolve().parents[2] / "resourcepack/assets/dungeontrain"
SIZE, FRAMES, SS = 112, 14, 4
WHITE, LIGHT, MID, DARK, LINE = (255, 255, 255), (222, 222, 224), (168, 168, 172), (104, 104, 110), (18, 18, 20)
C = SIZE / 2
Y, X = np.mgrid[0:SIZE, 0:SIZE] + 0.5
X, Y = X - C, Y - C


def out(t, p=3):
    return 1 - (1 - min(1, max(0, t))) ** p


def polar(a, r):
    return math.cos(a) * r, math.sin(a) * r


def disc(r, x=0, y=0):
    return (X - x) ** 2 + (Y - y) ** 2 < r * r if r > 0 else np.zeros_like(X, bool)


def poly(*shapes):
    im = Image.new("L", (SIZE * SS, SIZE * SS))
    d = ImageDraw.Draw(im)
    for points in shapes:
        d.polygon([((x + C) * SS, (y + C) * SS) for x, y in points], fill=255)
    return np.asarray(im.resize((SIZE, SIZE), Image.BOX)) >= 120


def grow(m, n=1):
    for _ in range(n):
        p = np.pad(m, 1)
        m = p[1:-1, 1:-1] | p[:-2, 1:-1] | p[2:, 1:-1] | p[1:-1, :-2] | p[1:-1, 2:]
    return m


def paint(im, m, c):
    im[m] = c + (255,)


def streak(a, r0, r1, w):
    """r0에서 굵고 r1에서 뾰족한 줄. 뒤쪽도 조금 모인다."""
    u, n = polar(a, 1), polar(a + math.pi / 2, 1)
    m = r0 + (r1 - r0) * 0.3
    return [(u[0] * r0, u[1] * r0), (u[0] * m + n[0] * w, u[1] * m + n[1] * w), (u[0] * r1, u[1] * r1), (u[0] * m - n[0] * w, u[1] * m - n[1] * w)]


def ring(f):
    """1 충격파: 번쩍인 뒤 두꺼운 고리가 얇아지며 퍼지고, 줄이 고리를 앞질러 나간다."""
    im = np.zeros((SIZE, SIZE, 4), np.uint8)
    t = f / (FRAMES - 1)
    rnd = random.Random(4)
    lines = []
    for i in range(12):
        a, k = math.tau * (i + rnd.uniform(-.25, .25)) / 12, (1, .78)[i % 2] * rnd.uniform(.92, 1)
        head, tail = 14 + 42 * k * out(t * 2.6), 10 + 46 * k * out((t - .07) * 1.7)
        if f and head - tail > 2:
            lines.append(streak(a, tail, head, 4.6 * k * (1 - t)))
    m = poly(*lines) if lines else disc(0)
    paint(im, grow(m), LINE)
    paint(im, m, WHITE)
    r = (12, 24)[f] if f < 2 else 20 + 24 * out(t * 1.3)
    thick = max(0, 19 * (1 - t) ** 1.9)
    body = disc(r) & ~disc(r - thick if f > 1 else 0)
    if t > .6:  # 끝에서는 고리가 토막 난다
        body &= np.cos(np.arctan2(Y, X) * 5 + 1) > (t - .6) * 4.5 - 1
    if thick > .9:
        paint(im, grow(body), LINE)
        paint(im, body, WHITE)
        if f > 1:
            paint(im, body & disc(r - thick * .62), LIGHT)
            paint(im, body & disc(r - thick * .82), MID)
    return im


def smoke(f):
    """2 연기: 크고 작은 덩어리가 한 구름으로 부풀었다가 제각각 쪼그라든다."""
    im = np.zeros((SIZE, SIZE, 4), np.uint8)
    t = f / (FRAMES - 1)
    rnd = random.Random(21)
    high = np.zeros_like(X)
    nx, ny = np.zeros_like(X), np.zeros_like(X)
    puffs = [(0, 0, 17, .5)]
    for count, far, size, life in ((6, 15, 13, .62), (9, 29, 10, .82), (9, 40, 6.5, 1)):
        turn = rnd.uniform(0, math.tau)
        for k in range(count):
            puffs.append((turn + math.tau * (k + rnd.uniform(-.28, .28)) / count, far * rnd.uniform(.85, 1.12), size * rnd.uniform(.75, 1.2), life * rnd.uniform(.85, 1)))
    for a, far, size, life in puffs:
        x, y = polar(a, far * out(t * 1.7))
        y -= 7 * t * t
        r = size * out(t * 5 + .35, 2) * max(0, 1 - max(0, (t - life * .3) / (life * .7)) ** 1.6)
        if r < 1.2:
            continue
        d2 = (X - x) ** 2 + (Y - y) ** 2
        z = np.sqrt(np.maximum(0, r * r - d2)) * (d2 < r * r) + (d2 < r * r) * .01
        top = z > high
        high = np.where(top, z, high)
        nx, ny = np.where(top, (X - x) / r, nx), np.where(top, (Y - y) / r, ny)
    m = high > 0
    paint(im, grow(m), LINE)
    shade = np.hypot(nx + .22, ny + .4)  # 왼쪽 위에서 오는 빛. 덩어리마다 아래쪽에 초승달 모양 그늘
    paint(im, m, WHITE)
    if f > 1:
        paint(im, m & (shade > .74), LIGHT)
        paint(im, m & (shade > 1.06), MID)
        paint(im, m & (shade > 1.3), DARK)
    return im


def chunks(f):
    """3 조각: 네모난 조각이 꼬리를 끌며 사방으로 튀었다가 떨어지면서 작아진다."""
    im = np.zeros((SIZE, SIZE, 4), np.uint8)
    t = f / (FRAMES - 1)
    rnd = random.Random(9)
    bits = []
    for i in range(20):
        a = math.tau * (i + rnd.uniform(-.3, .3)) / 20
        bits.append((a, rnd.uniform(40, 54) if i % 2 else rnd.uniform(20, 36), (13, 7, 10, 5)[i % 4], rnd.uniform(.75, 1), rnd.uniform(8, 20)))
    for a, far, size, life, fall in sorted(bits, key=lambda b: b[2]):
        if t >= life or f == 0:
            continue

        def at(q):
            x, y = polar(a, far * out(q * 1.9))
            return x, y + fall * q * q
        s = size * (1 - (t / life) ** 2.2)
        for back, k, c in ((.2, .3, MID), (.15, .45, MID), (.1, .6, LIGHT), (.05, .8, LIGHT), (0, 1, WHITE)):
            if t - back <= 0 or round(s * k) < 1:
                continue
            x, y = at(t - back)
            n = round(s * k)
            x0, y0 = round(C + x - n / 2), round(C + y - n / 2)
            sl = lambda e: (slice(max(0, y0 - e), max(0, y0 + n + e)), slice(max(0, x0 - e), max(0, x0 + n + e)))
            if not back:
                im[sl(1)] = LINE + (255,)
            im[sl(0)] = c + (255,)
            if not back and n > 3:
                im[max(0, y0 + n - max(1, n // 4)):max(0, y0 + n), max(0, x0):max(0, x0 + n)] = MID + (255,)
    if f < 3:  # 가운데의 네모난 섬광
        s = (12, 23, 14)[f]
        m = poly([(-s * 1.25, 0), (0, -s * 1.25), (s * 1.25, 0), (0, s * 1.25)], [(-s * .8, -s * .8), (s * .8, -s * .8), (s * .8, s * .8), (-s * .8, s * .8)])
        paint(im, grow(m), LINE)
        paint(im, m, WHITE)
    return im


def star(f):
    """4 별 모양: 삐죽한 별이 번쩍 터지고, 속이 비면서 뾰족한 조각으로 갈라져 나간다."""
    im = np.zeros((SIZE, SIZE, 4), np.uint8)
    t = f / (FRAMES - 1)
    rnd = random.Random(15)
    n = 11
    tips = [(math.tau * (i + rnd.uniform(-.2, .2)) / n - math.pi / 2, rnd.uniform(.72, 1) if i % 2 else rnd.uniform(.9, 1.08)) for i in range(n)]

    def jag(r, deep):
        pts = []
        for i, (a, k) in enumerate(tips):
            b = tips[(i + 1) % n][0] + (math.tau if i == n - 1 else 0)
            pts += [polar(a, r * k), polar((a + b) / 2, r * deep)]
        return pts
    if f < 4:
        r, deep = ((22, .5), (47, .52), (51, .5), (53, .47))[f]
        m = poly(jag(r, deep))
        if f == 1:
            paint(im, grow(m, 2), LINE)
            paint(im, m, WHITE)
            return im
        hole = poly(jag((0, 0, 25, 40)[f], .6)) if f > 1 else disc(0)
        m &= ~hole
        paint(im, grow(m), LINE)
        paint(im, m, WHITE)
        if f > 1:
            paint(im, m & grow(hole, 2), LIGHT)
        return im
    u = (f - 4) / (FRAMES - 4)
    ends = [(a, (30 + 26 * out(u, 2)) * k, 55 * k) for a, k in tips]
    shards = [streak(a, r0, r1, 5.6 * (1 - u)) for a, r0, r1 in ends if r1 - r0 > 1.5]
    if shards:
        m = poly(*shards)
        paint(im, grow(m), LINE)
        paint(im, m, WHITE if u < .55 else LIGHT)
    return im


STYLES = (ring, smoke, chunks, star)


def main():
    cols = 7
    per = FRAMES // cols
    sheet = Image.new("RGBA", (SIZE * cols, SIZE * per * len(STYLES)))
    for s, style in enumerate(STYLES):
        for i in range(FRAMES):
            im = Image.fromarray(style(i))
            im.putpixel((SIZE - 1, SIZE - 1), (0, 0, 0, 1))  # 폰트가 오른쪽 빈칸을 잘라 폭이 달라지지 않게 한다
            sheet.paste(im, (i % cols * SIZE, (s * per + i // cols) * SIZE))
    sheet.save(DT / "textures/font/body_burst.png", optimize=True)
    chars = ["".join(chr(0xE000 + y * cols + x) for x in range(cols)) for y in range(per * len(STYLES))]
    (DT / "font/body_burst.json").write_text(json.dumps({"providers": [
        {"type": "bitmap", "file": "dungeontrain:font/body_burst.png", "height": SIZE, "ascent": SIZE, "chars": chars}]}, indent=1) + "\n")
    if len(sys.argv) > 1:
        bg = Image.new("RGB", sheet.size, (70, 72, 78))
        bg.paste(sheet, mask=sheet.getchannel("A").point(lambda v: 255 if v > 9 else 0))
        bg.resize((sheet.width * 2, sheet.height * 2), Image.NEAREST).save(sys.argv[1])


if __name__ == "__main__":
    main()
