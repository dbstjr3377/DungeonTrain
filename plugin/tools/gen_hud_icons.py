#!/usr/bin/env python3
"""HUD에 쓰는 도트 아이콘 PNG를 만든다. 결과는 plugin/tools/hud/<분류>/<이름>.png (1픽셀 = 1도트).

    python3 plugin/tools/gen_hud_icons.py                    전부 생성
    python3 plugin/tools/gen_hud_icons.py --preview out.png  생성하고 6배 확대 미리보기도 저장

weapon 32x32  무기 모델을 핫바에 보이는 각도로 찍은 그림
skill  24x24  무기 스킬 아이콘, 두 번째 스킬은 <무기id>_2 (테두리는 HUD가 그린다)
stat   16x16  버프, status 16x16 디버프, item 16x16 자체 쿨타임이 있는 장신구의 모델을 인벤토리에서 보이는 각도로 찍은 그림, key 높이 14 키 아이콘
알파는 0 또는 255만 쓴다.
"""
import argparse
import json
import math
import re
from collections import Counter
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

from gen_models import ASSETS, PLUGIN, corners, view

OUT = PLUGIN / "tools" / "hud"
WEAPONS_JAVA = PLUGIN / "src/main/java/io/github/dbstjr3377/dungeontrain/items/Weapons.java"
OUTLINE = (0x15, 0x13, 0x1A)


def rgb(code):
    return tuple(bytes.fromhex(code.lstrip("#")))


def mix(a, b, t):
    return tuple(round(p + (q - p) * t) for p, q in zip(a, b))


def shifted(m, dx, dy):
    out = np.zeros_like(m)
    h, w = m.shape
    out[max(0, dy):h + min(0, dy), max(0, dx):w + min(0, dx)] = m[max(0, -dy):h + min(0, -dy), max(0, -dx):w + min(0, -dx)]
    return out


def around(m):
    """m에 상하좌우로 붙은 바깥 칸."""
    return (shifted(m, 1, 0) | shifted(m, -1, 0) | shifted(m, 0, 1) | shifted(m, 0, -1)) & ~m


# ---------------------------------------------------------------- 무기

# corners()의 점 번호로 적은 면: (왼쪽 위, 오른쪽 위, 왼쪽 아래)
FACES = {"north": (3, 2, 1), "south": (6, 7, 4), "west": (2, 6, 0), "east": (7, 3, 5), "up": (2, 3, 6), "down": (4, 5, 0)}


def texture(model, ref, cache={}):
    while ref.startswith("#"):
        ref = model["textures"][ref[1:]]
    if ref not in cache:
        cache[ref] = np.array(Image.open(ASSETS / "textures" / f"{ref.split(':')[1]}.png").convert("RGBA"))
    return cache[ref]


def weapon_skill(item_id):
    """새 스킬 아이콘은 따로 그리지 않는다. 무기 모델을 찍어 어두운 바탕에 얹는다."""
    im = Icon(24, "#4A3A48", "#1A121C").image()
    art = item(item_id, 22)
    im.alpha_composite(art)
    return im


def item(item_id, inner=14):
    """핫바에 보이는 각도 그대로."""
    model = json.loads((ASSETS / "models" / "item" / f"{item_id}.json").read_text("utf-8"))
    turn = model.get("display", {}).get("gui", {}).get("rotation", [30, 225, 0])
    return shoot(item_id, lambda c: view(turn, c), inner)


def shoot(item_id, project, inner, ss=6):
    """아이템 모델을 project로 본 모습을 도트 그림으로 찍는다. 그림 크기는 외곽선까지 inner + 2."""
    model = json.loads((ASSETS / "models" / "item" / f"{item_id}.json").read_text("utf-8"))
    solids = [[project(c) for c in corners(e)] for e in model["elements"]]
    pts = [p for s in solids for p in s]
    lo, hi = [min(p[k] for p in pts) for k in (0, 1)], [max(p[k] for p in pts) for k in (0, 1)]
    n = inner * ss
    k = n / max(hi[0] - lo[0], hi[1] - lo[1])
    ox, oy = (n - k * (lo[0] + hi[0])) / 2, (n + k * (lo[1] + hi[1])) / 2
    color, depth = np.zeros((n, n, 3), int), np.full((n, n), -1e9)
    gy, gx = np.mgrid[0:n, 0:n] + 0.5
    for e, s in zip(model["elements"], solids):
        s = [np.array([ox + k * x, oy - k * y, z]) for x, y, z in s]
        for name, face in e["faces"].items():
            a, b, c = (s[i] for i in FACES[name])
            u, v = b - a, c - a
            det = u[0] * v[1] - u[1] * v[0]
            if det < 1e-3:  # 뒷면이거나 옆으로 누운 면
                continue
            i = ((gx - a[0]) * v[1] - (gy - a[1]) * v[0]) / det
            j = ((gy - a[1]) * u[0] - (gx - a[0]) * u[1]) / det
            z = a[2] + i * u[2] + j * v[2]
            for _ in range(face.get("rotation", 0) // 90):
                i, j = j, 1 - i
            tex = texture(model, face["texture"])
            x0, y0, x1, y1 = face["uv"]
            tx = np.clip((x0 + (x1 - x0) * i) / 16 * tex.shape[1], 0, tex.shape[1] - 1).astype(int)
            ty = np.clip((y0 + (y1 - y0) * j) / 16 * tex.shape[0], 0, tex.shape[0] - 1).astype(int)
            hit = (i >= 0) & (i <= 1) & (j >= 0) & (j <= 1) & (z > depth) & (tex[ty, tx, 3] > 127)
            depth[hit], color[hit] = z[hit], tex[ty, tx, :3][hit]
    # 칸마다 가장 많은 색 하나만 남긴다. 색이 섞이지 않아 도트가 또렷하다.
    img, solid = np.zeros((inner + 2, inner + 2, 3), int), np.zeros((inner + 2, inner + 2), bool)
    for y in range(inner):
        for x in range(inner):
            cell = np.s_[y * ss:(y + 1) * ss, x * ss:(x + 1) * ss]
            seen = depth[cell] > -1e8
            if seen.mean() >= 0.42:
                solid[y + 1, x + 1] = True
                img[y + 1, x + 1] = Counter(map(tuple, color[cell][seen].tolist())).most_common(1)[0][0]
    # 왼쪽 위 가장자리는 밝게, 오른쪽 아래는 어둡게
    lit = solid & ~(shifted(solid, 1, 0) & shifted(solid, 0, 1))
    dim = solid & ~(shifted(solid, -1, 0) & shifted(solid, 0, -1)) & ~lit
    img[lit] = img[lit] + (255 - img[lit]) * 0.28
    img[dim] = img[dim] * 0.72
    img[solid] = img[solid] + (255 - img[solid]) * 0.08
    img[around(solid)] = OUTLINE
    alpha = (solid | around(solid)) * 255
    return Image.fromarray(np.dstack([img, alpha]).astype(np.uint8), "RGBA")


# ---------------------------------------------------------------- 도형으로 그리는 아이콘

class Icon:
    """도형을 크게 그린 뒤 칸마다 절반 이상 덮였는지만 보고 칠한다. 좌표 단위는 도트."""
    S = 8

    def __init__(self, n, center, edge, bands=5):
        self.n = n
        self.px = np.zeros((n, n, 3), int)
        c, e, r = rgb(center), rgb(edge), n / 2
        for y in range(n):
            for x in range(n):
                d = math.hypot(x + 0.5 - r, y + 0.5 - r) / (r * 1.35)
                self.px[y, x] = mix(c, e, min(bands - 1, int(d * bands)) / (bands - 1))

    def mask(self, draw):
        big = Image.new("L", (self.n * self.S,) * 2)
        draw(ImageDraw.Draw(big), self.S)
        a = np.array(big).reshape(self.n, self.S, self.n, self.S) > 0
        return a.mean((1, 3)) >= 0.5

    def paint(self, m, color, light=None, dark=None, outline=None):
        if outline:
            self.px[around(m)] = rgb(outline)
        self.px[m] = rgb(color)
        if dark:
            self.px[m & ~(shifted(m, -1, 0) & shifted(m, 0, -1))] = rgb(dark)
        if light:
            self.px[m & ~(shifted(m, 1, 0) & shifted(m, 0, 1))] = rgb(light)
        return self

    def poly(self, pts, *a, **k):
        return self.paint(self.mask(lambda d, s: d.polygon([(x * s, y * s) for x, y in pts], fill=255)), *a, **k)

    def disc(self, x, y, r, *a, ry=None, hole=None, **k):
        """hole = (x, y, r): 그 원만큼 파낸다."""
        ry = ry or r

        def draw(d, s):
            d.ellipse([(x - r) * s, (y - ry) * s, (x + r) * s - 1, (y + ry) * s - 1], fill=255)
            if hole:
                hx, hy, hr = hole
                d.ellipse([(hx - hr) * s, (hy - hr) * s, (hx + hr) * s - 1, (hy + hr) * s - 1], fill=0)
        return self.paint(self.mask(draw), *a, **k)

    def streak(self, x0, y0, x1, y1, w0, w1, *a, **k):
        """굵기가 w0에서 w1로 변하는 선."""
        length = math.hypot(x1 - x0, y1 - y0)
        nx, ny = -(y1 - y0) / length / 2, (x1 - x0) / length / 2
        return self.poly([(x0 + nx * w0, y0 + ny * w0), (x1 + nx * w1, y1 + ny * w1),
                          (x1 - nx * w1, y1 - ny * w1), (x0 - nx * w0, y0 - ny * w0)], *a, **k)

    def lens(self, x0, y0, x1, y1, w, *a, **k):
        """양 끝이 뾰족한 베기 자국."""
        mx, my, length = (x0 + x1) / 2, (y0 + y1) / 2, math.hypot(x1 - x0, y1 - y0)
        nx, ny = -(y1 - y0) / length * w / 2, (x1 - x0) / length * w / 2
        return self.poly([(x0, y0), (mx + nx, my + ny), (x1, y1), (mx - nx, my - ny)], *a, **k)

    def swoosh(self, x, y, r, a0, a1, w, *a, peak=0.5, flat=1.0, **k):
        """a0도에서 a1도로 휘두른 궤적. 가운데(peak)가 가장 굵고 끝은 뾰족하다."""
        outer, inner = [], []
        for i in range(41):
            t = i / 40
            fat = w * math.sin(math.pi * t ** (math.log(0.5) / math.log(peak)))
            c, s = math.cos(math.radians(a0 + (a1 - a0) * t)), math.sin(math.radians(a0 + (a1 - a0) * t))
            outer.append((x + r * c, y + r * s * flat))
            inner.append((x + (r - fat) * c, y + (r - fat) * s * flat))
        return self.poly(outer + inner[::-1], *a, **k)

    def star(self, x, y, r, r2, points, *a, turn=-90, **k):
        return self.poly([(x + (r2 if i % 2 else r) * math.cos(math.radians(turn + 180 / points * i)),
                           y + (r2 if i % 2 else r) * math.sin(math.radians(turn + 180 / points * i)))
                          for i in range(points * 2)], *a, **k)

    def dots(self, color, *cells):
        for x, y in cells:
            self.px[y, x] = rgb(color)
        return self

    def art(self, text, colors, outline=None, x=None, y=None):
        """글자 그림. 글자마다 colors의 색, '.'은 빈칸."""
        rows = text.split()
        x = (self.n - len(rows[0])) // 2 if x is None else x
        y = (self.n - len(rows)) // 2 if y is None else y
        m = np.zeros((self.n, self.n), bool)
        for j, row in enumerate(rows):
            assert len(row) == len(rows[0]), f"폭이 다름: {row}"
            for i, ch in enumerate(row):
                if ch != ".":
                    m[y + j, x + i] = True
                    self.px[y + j, x + i] = rgb(colors[ch])
        if outline:
            self.px[around(m)] = rgb(outline)
        return self

    def image(self):
        return Image.fromarray(np.dstack([self.px, np.full((self.n, self.n), 255)]).astype(np.uint8), "RGBA")


# ---------------------------------------------------------------- 스킬

def bolt(i, x, y, s, *a, **k):
    """꼭대기가 (x, y)이고 높이가 10*s인 번개."""
    return i.poly([(x + px * s, y + py * s) for px, py in
                   ((0.5, 0), (4, 0), (2.4, 3.6), (4.6, 3.6), (-0.6, 10), (0.7, 5.4), (-1.6, 5.4))], *a, **k)


def flake(i, x, y, r, color):
    for deg in (-90, -30, 30):
        c, s = math.cos(math.radians(deg)) * r, math.sin(math.radians(deg)) * r
        i.streak(x - c, y - s, x + c, y + s, 1.3, 1.3, color)
    return i


def old_sword():  # 강하게 베기: 크고 단순한 부채꼴 베기
    i = Icon(24, "#4A5468", "#1C2130")
    i.swoosh(4, 20, 18.5, -100, 10, 9, "#C9D3E2", dark="#7F8DA6", outline="#141824")
    return i.swoosh(4, 20, 18, -88, -2, 3.2, "#FFFFFF")


def practice_katana():  # 발도: 가로로 곧게 그은 한 줄과 번쩍임
    i = Icon(24, "#6B4A32", "#24170F")
    for y, x0, x1 in ((6, 2, 11), (18, 4, 15), (21, 1, 8)):
        i.streak(x0, y, x1, y, 1.2, 1.2, "#A8794F")
    i.lens(-6, 13.5, 24, 11, 5.5, "#E8DCC6", dark="#B49A74", outline="#1A100A")
    i.lens(-2, 12.6, 23, 11, 2.4, "#FFFFFF")
    return i.star(17.5, 11.5, 6.5, 1.5, 4, "#FFFFFF", outline="#C98F55")


def rusty_dagger():  # 찌르고 빠지기: 단검과 뒤로 빠지는 화살표
    i = Icon(24, "#4E3A24", "#1B130C")
    i.poly([(22, 2), (21, 8), (13, 15.5), (8.5, 11), (16, 3)], "#B9764A", "#E8B083", "#7C4526", outline="#140D08")
    i.streak(8, 9, 15, 16, 2.4, 2.4, "#6E8F3C", "#A5CC55", outline="#140D08")
    i.streak(10.5, 13.5, 7.5, 16.5, 3, 3, "#5A3A22")
    return i.poly([(1.5, 22.5), (1.5, 14.5), (4, 17), (8, 13), (11, 16), (7, 20), (9.5, 22.5)],
                  "#A5E04A", "#DFFF9A", "#6E9F2A", outline="#140D08")


def wooden_maul():  # 내려찍기: 망치 머리와 바닥에서 튀는 충격선
    i = Icon(24, "#6A4B2A", "#20150B")
    i.streak(12, 0, 12, 8, 3, 3, "#8A5A2E", "#B98249", outline="#160E07")
    i.poly([(4, 5), (20, 5), (20, 14), (4, 14)], "#B57A42", "#E3AC6C", "#7A4B22", outline="#160E07")
    i.streak(7.5, 5, 7.5, 14, 1.2, 1.2, "#5C3A1C").streak(16.5, 5, 16.5, 14, 1.2, 1.2, "#5C3A1C")
    for x0, y0, x1, y1 in ((4, 17, 0, 14), (20, 17, 24, 14), (8, 18, 4, 23), (16, 18, 20, 23)):
        i.streak(x0, y0, x1, y1, 2.6, 1, "#FFE9A8")
    i.streak(12, 17, 12, 23, 3, 1.4, "#FFE9A8")
    return i.streak(5, 16.5, 19, 16.5, 2, 2, "#FFFFFF")


def iron_pike():  # 창 내지르기: 오른쪽으로 곧게 뻗은 창
    i = Icon(24, "#3E5470", "#141C2A")
    for y, x0, x1 in ((5, 3, 13), (19, 3, 13), (8, 0, 8), (16, 0, 8)):
        i.streak(x0, y, x1, y, 1.2, 1.2, "#6F8FB5")
    i.streak(0, 12, 13, 12, 3, 3, "#9A7650", "#C9A273", outline="#0E131D")
    return i.poly([(11, 8), (14, 7), (23.5, 12), (14, 17), (11, 16)], "#D6E2F0", "#FFFFFF", "#8295AE", outline="#0E131D")


def whip():  # 휘감아 당기기: 감긴 채찍과 안쪽으로 당기는 화살표
    i = Icon(24, "#5C3B3A", "#1E1214")
    i.disc(14, 10, 9, "#D29A5C", "#F6CF94", "#94602F", hole=(14, 10, 6.4), outline="#160C0C")
    i.poly([(14, 10), (3, 12), (3, 6), (9, 3)], "#4A2E2E")
    i.streak(5, 8, 5.5, 12, 1.6, 2.6, "#D29A5C").streak(2, 22, 7.5, 15.5, 4, 2.6, "#8A4A2A", "#C27A48", outline="#160C0C")
    i.streak(7, 16, 10, 17, 2.4, 2.4, "#D29A5C")
    return i.poly([(9, 10), (14, 5.5), (14, 8.5), (21.5, 8.5), (21.5, 11.5), (14, 11.5), (14, 14.5)],
                  "#FFF3D6", dark="#D9B98A", outline="#160C0C")


def ashen_spear():  # 잿불 창격: 위로 솟는 창끝과 불길
    i = Icon(24, "#5A4A48", "#1C1718")
    flame = [(2, 24), (1.5, 15), (4, 18), (5, 10), (8.5, 15), (12, 9), (15.5, 15), (19, 10), (20, 18), (22.5, 15), (22, 24)]
    i.poly(flame, "#E2561E", "#FF8A32", outline="#2A0F0A")
    i.poly([(5, 24), (6, 18.5), (8.5, 20), (12, 15), (15.5, 20), (18, 18.5), (19, 24)], "#FFC24A")
    i.streak(12, 12, 12, 24, 2.6, 2.6, "#4A4448", "#7C757A", outline="#1A0D0B")
    i.poly([(12, 0.5), (16.5, 9), (14, 14), (10, 14), (7.5, 9)], "#B9B2B4", "#F2EDEC", "#776E72", outline="#171112")
    return i.dots("#FFB04A", (3, 7), (20, 6), (18, 3), (5, 3))


def frost_katana():  # 서리 발도: 비스듬한 얼음 베기와 눈꽃
    i = Icon(24, "#2F6C96", "#0F2238")
    flake(i, 6, 6.5, 4.6, "#BFEFFF")
    flake(i, 18.5, 18.5, 3.6, "#8FD6F5")
    i.lens(0, 24, 24, 0, 6.5, "#8FE3FF", dark="#3FA6D8", outline="#0A1828")
    return i.lens(3, 21, 22, 2, 2.6, "#FFFFFF")


def viper_dagger():  # 독안개: 바닥에 깔린 초록 구름과 거품
    i = Icon(24, "#2F4A2A", "#0F1A10")
    dark, mid, light = "#2F7A35", "#5DBB3F", "#B4F26A"
    for x, y, r in ((5, 11, 4), (18, 10.5, 4.4), (11.5, 8.5, 5)):
        i.disc(x, y, r, dark, "#46A03C", outline="#0B150B")
    for x, y, r in ((4, 18, 4.6), (20, 18, 4.6), (12, 16.5, 6)):
        i.disc(x, y, r, mid, light, dark, outline="#0B150B")
    i.poly([(0, 18), (24, 18), (24, 24), (0, 24)], mid)
    i.streak(1, 21.5, 11, 21.5, 1.2, 1.2, dark).streak(14, 20, 23, 20, 1.2, 1.2, dark)
    i.disc(6, 3.5, 1.6, light).disc(16.5, 2.6, 1.4, mid).disc(20.5, 4.5, 1, light)
    return i.art("""
.ssssss.
ssssssss
sxxssxxs
sxxssxxs
ssssssss
.ssxxss.
.sxssxs.
""", dict(s="#F0FFD0", x="#14401E"), outline="#14401E", y=12)


def storm_maul():  # 낙뢰: 구름에서 떨어지는 번개 세 줄기
    i = Icon(24, "#45408A", "#14122E")
    bolt(i, 2.2, 6, 1.2, "#8E9BFF", "#C9D2FF", outline="#0E0C22")
    bolt(i, 18, 6, 1.2, "#8E9BFF", "#C9D2FF", outline="#0E0C22")
    bolt(i, 9.5, 5, 1.8, "#FFF2A0", "#FFFFFF", "#E8C44A", outline="#0E0C22")
    for x, y, r in ((4, 3, 4), (20, 3, 4), (12, 2.5, 5)):
        i.disc(x, y, r, "#6B6FA8", dark="#4B4E82")
    return i.streak(0, 1.5, 24, 1.5, 3, 3, "#8F95CC")


def gilded_rapier():  # 금빛 연격: 나란히 뻗은 찌르기 다섯 줄
    i = Icon(24, "#6A5220", "#211807")
    for y, x0, x1 in ((3, 4, 17), (7.5, 1, 20), (16.5, 1, 20), (21, 4, 17)):
        i.lens(x0 - 8, y, x1, y, 2.8, "#E0A52C", outline="#1A1205")
        i.dots("#FFF0B0", (x1 - 2, int(y)), (x1 - 3, int(y)))
    i.lens(-14, 12, 24, 12, 5, "#FFD65A", "#FFF3B8", "#D9962A", outline="#1A1205")
    return i.star(19, 12, 4.6, 1.2, 4, "#FFFFFF")


def crimson_scythe():  # 핏빛 수확: 세 번 도는 낫 궤적
    i = Icon(24, "#5A1420", "#1A060B")
    for deg in (-90, 30, 150):
        i.swoosh(12, 12, 11.5, deg, deg + 125, 6.5, "#E02A3C", "#FF7A7A", "#96142A", peak=0.68, outline="#12040A")
    return i.disc(12, 12, 2, "#FFD0C8")


def eye_whip():  # 응시: 부릅뜬 눈에서 나가는 시선
    i = Icon(24, "#4C2C5E", "#170C20")
    for deg in (-150, -120, -90, -60, -30):
        c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
        i.streak(12 + 8 * c, 13 + 8 * s, 12 + 12.5 * c, 13 + 12.5 * s, 1.6, 1.6, "#B667D8")
    i.poly([(0.5, 13), (6, 7.5), (12, 5.5), (18, 7.5), (23.5, 13), (18, 18.5), (12, 20.5), (6, 18.5)],
           "#F4E9E2", dark="#C3A6B8", outline="#0F0716")
    i.disc(12, 13, 5.6, "#C22B4E", "#FF6A7A", "#7E1638")
    i.disc(12, 13, 1.5, "#12060F", ry=4.6)
    return i.dots("#FFFFFF", (9, 10), (10, 10), (9, 11))


def thunder_katana():  # 뇌절: 가로 베기 위로 내리꽂는 번개 하나
    i = Icon(24, "#1F5C7C", "#0A1A2A")
    i.lens(-3, 19, 27, 12.5, 6.5, "#58D4FF", dark="#2483BD", outline="#07121E")
    i.lens(0, 18.4, 25, 13, 2.2, "#E4FBFF")
    return bolt(i, 9, 0.5, 2.25, "#FFE24A", "#FFFBD0", "#E09A1E", outline="#07121E")


def bounty_greatsword():  # 참수: 해골의 목을 긋는 금빛 베기
    i = Icon(24, "#5A4A2C", "#1B150C")
    i.poly([(8, 10), (17, 10), (17, 17), (8, 17)], "#E9DFC4", dark="#A89876", outline="#120D07")
    i.disc(12.5, 7.8, 7.4, "#E9DFC4", "#FFFBEA", "#A89876", outline="#120D07")
    i.poly([(8, 10), (17, 10), (17, 15), (8, 15)], "#E9DFC4")
    i.disc(9.5, 9, 2.1, "#2A1C12").disc(15.5, 9, 2.1, "#2A1C12").poly([(12.5, 11), (13.6, 13.4), (11.4, 13.4)], "#2A1C12")
    i.streak(11, 14.5, 11, 17, 1, 1, "#4A3825").streak(14, 14.5, 14, 17, 1, 1, "#4A3825")
    i.swoosh(11, 6, 16.5, 178, 12, 6.5, "#FFB62E", dark="#D9811E", outline="#120D07", peak=0.6)
    i.swoosh(11, 6, 16, 160, 25, 2.4, "#FFF3B8", peak=0.6)
    return i.dots("#C2283A", (4, 21), (1, 20), (20, 21), (22, 19), (2, 22))


def glacier_hammer():  # 빙하 강타: 퍼지는 파동과 솟은 얼음 기둥
    i = Icon(24, "#2B5C8E", "#0C1B33")
    for r, color in ((12.5, "#3E86BE"), (9, "#6CC0EA")):
        i.disc(12, 18, r, color, ry=r * 0.46)
        i.disc(12, 18, r - 1.7, "#1D4672", ry=(r - 1.7) * 0.42)
    ice = ("#8FDDF8", "#E9FCFF", "#4A9FD0")
    i.poly([(3, 7), (9, 19), (4.5, 19)], *ice, outline="#0A1628")
    i.poly([(21, 7), (19.5, 19), (15, 19)], *ice, outline="#0A1628")
    return i.poly([(12, 0.5), (16.5, 13), (15, 20), (9, 20), (7.5, 13)], *ice, outline="#0A1628").streak(
        12.5, 4, 12.5, 19, 1.2, 1.2, "#C4F1FF")


def nothung():  # 용살검: 내리꽂는 거대한 빛의 검
    i = Icon(24, "#3D6A78", "#0D1A24")
    for deg in range(0, 360, 45):
        c, s = math.cos(math.radians(deg + 22.5)), math.sin(math.radians(deg + 22.5))
        i.streak(12 + 4 * c, 11 + 4 * s, 12 + 17 * c, 11 + 17 * s, 0.6, 3, "#4F8C98")
    i.poly([(9, 0), (15, 0), (15, 17), (12, 23.5), (9, 17)], "#E6FFFA", "#FFFFFF", "#7FD9D2", outline="#08141C")
    i.streak(12, 6, 12, 19, 1.8, 1.8, "#8FE8E0")
    i.poly([(4, 2.5), (20, 2.5), (18, 6), (6, 6)], "#E8B84A", "#FFE9A0", "#A8742A", outline="#08141C")
    return i.disc(12, 4.2, 1.5, "#D8344A")


def devil_blood_sword():  # 피의 향연: 뿔 달린 핏방울
    i = Icon(24, "#4A0E1C", "#15040A")
    for x0, y0, x1, y1 in ((3, 14, 0, 11), (4, 20, 0, 23), (21, 14, 24, 11), (20, 20, 24, 23)):
        i.streak(x0, y0, x1, y1, 2.6, 1.2, "#A3142C")
    i.poly([(8, 12), (3, 9), (2, 1.5), (5.5, 5), (10, 7)], "#3A2230", "#8A5A6A", outline="#0E0206")
    i.poly([(16, 12), (21, 9), (22, 1.5), (18.5, 5), (14, 7)], "#3A2230", "#8A5A6A", outline="#0E0206")
    drop = lambda d, s: (d.polygon([(12 * s, 2.5 * s), (18 * s, 13 * s), (6 * s, 13 * s)], fill=255),
                         d.ellipse([5 * s, 9 * s, 19 * s, 23 * s], fill=255))
    i.paint(i.mask(drop), "#E3182F", "#FF6A6A", "#8E0B22", outline="#0E0206")
    i.poly([(7.5, 13.5), (11, 15.5), (8, 17)], "#FFE08A").poly([(16.5, 13.5), (13, 15.5), (16, 17)], "#FFE08A")
    return i.streak(9.5, 19.5, 14.5, 19.5, 1.4, 1.4, "#5A0616")


def eclipse_katana():  # 월영난무: 월식과 엇갈린 베기
    i = Icon(24, "#4A3A86", "#0E0A20")
    i.disc(12, 12, 10.4, "#E9DDFF", "#FFFFFF", "#B79CF5", outline="#0C0818")
    i.disc(14, 11, 8.2, "#130C28")
    for x0, y0, x1, y1 in ((3, 1, 23, 21), (23, 2, 5, 22)):
        i.lens(x0, y0, x1, y1, 4.2, "#A06BFF", outline="#0C0818")
    i.lens(5, 3, 21, 19, 2.2, "#FFFFFF")
    return i.lens(21.5, 3.5, 7, 20, 2.2, "#FFFFFF")


def sun_greatsword():  # 낙일: 꼬리를 끌며 떨어지는 태양
    i = Icon(24, "#7A2A18", "#220A0C")
    i.poly([(24, 0), (24, 8), (15.5, 20), (4, 9), (16, 0)], "#B8391A")
    i.poly([(24, 0), (24, 4), (15, 17), (7, 9), (20, 0)], "#EE7A22")
    i.star(9.5, 14.5, 9.5, 6, 10, "#FF9A2A", outline="#2A0C08")
    i.disc(9.5, 14.5, 5.8, "#FFD84A", "#FFF6C0", "#FFB52E")
    return i.disc(8.5, 13.5, 2.4, "#FFFFFF")


# 두 번째 스킬: 이름 뒤에 _2

def crimson_scythe_2():  # 사신 강림: 두건을 쓴 사신과 머리 위로 휘두른 낫
    i = Icon(24, "#7A1A2A", "#1A060B")
    i.poly([(3, 24), (5.5, 17), (6, 12), (11, 6.5), (16, 12), (16.5, 17), (19, 24)], "#4A2E3C", "#8A5A6A", "#2A1620", outline="#0E0308")
    i.disc(11, 14.5, 3.6, "#0C0408", ry=4.6)
    i.poly([(8, 13.5), (10.6, 15), (8, 16)], "#FF5A4A").poly([(14, 13.5), (11.4, 15), (14, 16)], "#FF5A4A")
    i.streak(21, 4, 21, 24, 2, 2, "#8A5A4A", "#C08A70", outline="#0E0308")
    return i.swoosh(12, 13, 12.4, -30, -195, 5, "#F0303F", "#FF9A92", "#A8182E", peak=0.4, outline="#0E0308")


def eye_whip_2():  # 눈길 도약: 흐린 눈에서 또렷한 눈으로 건너뛴다
    i = Icon(24, "#4C2C5E", "#170C20")
    i.poly([(0.5, 18.5), (5.5, 14.5), (10.5, 18.5), (5.5, 22.5)], "#7E4F9C", "#A878C4", outline="#0F0716").disc(5.5, 18.5, 1.6, "#2E163E")
    i.poly([(5, 7), (9.5, 3), (14, 1.5), (18.5, 3), (23, 7), (18.5, 11), (14, 12.5), (9.5, 11)],
           "#F4E9E2", dark="#C3A6B8", outline="#0F0716")
    i.disc(14, 7, 4.2, "#C22B4E", "#FF6A7A", "#7E1638").disc(14, 7, 1.1, "#12060F", ry=3.4)
    i.dots("#FFFFFF", (11, 5), (12, 5))
    i.streak(12.5, 20.5, 15, 20, 2, 2, "#E2A0FF").streak(16.5, 19.5, 19, 17.5, 2, 2, "#E2A0FF")
    return i.poly([(20.5, 13), (23.5, 18), (16, 17)], "#F6DCFF", outline="#0F0716")


def thunder_katana_2():  # 일섬: 앞으로 곧게 뻗는 번개
    i = Icon(24, "#1F5C7C", "#0A1A2A")
    for y, x0, x1 in ((3.5, 6, 20), (20.5, 3, 17)):
        i.streak(x0, y, x1, y, 1.2, 1.2, "#3FA6DC")
    i.poly([(0, 11), (8, 6), (8.5, 10), (15.5, 5.5), (16, 9.5), (24, 11.5), (15, 18.5), (14.5, 14), (7.5, 18.5), (7, 14), (0, 15.5)],
           "#FFE24A", "#FFFBD0", "#E09A1E", outline="#07121E")
    return i.lens(-6, 12.7, 24, 11.8, 2.6, "#FFFFFF")


def bounty_greatsword_2():  # 목 치기: 비스듬히 내려치는 대검과 튀는 금화
    i = Icon(24, "#5A4A2C", "#1B150C")
    i.swoosh(20, 4, 20, 175, 95, 4, "#C98A2A", peak=0.6)
    i.streak(17, 7, 22.5, 1.5, 2.8, 2.8, "#7A4A2A", "#B07A4A", outline="#120D07")
    i.poly([(13.5, 5), (19, 10.5), (9, 20.5), (2.5, 21.5), (3.5, 15)], "#A9ABB4", "#F2F4FA", "#6A6C78", outline="#120D07")
    i.streak(6.5, 17.5, 14.5, 9.5, 1.6, 1.6, "#6A6C78")
    i.streak(11.5, 3.5, 20.5, 12.5, 2.8, 2.8, "#FFC43A", "#FFF0A0", "#C8801E", outline="#120D07")
    for x, y, r in ((18, 18.5, 3.4), (12, 22, 1.9), (3.5, 5, 2.4)):
        i.disc(x, y, r, "#FFC43A", "#FFF0A0", "#C8801E", outline="#120D07")
    return i.streak(18, 17, 18, 20, 1.2, 1.2, "#C8801E")


def heavy_blade_2():  # 회전베기: 한 바퀴를 도는 강철 칼자국
    i = Icon(24, "#5A3434", "#1C0E10")
    for start in (-60, 120):
        i.swoosh(12, 12, 8.5, start, start + 150, 5, "#C9CED8", "#FFFFFF", "#7A8090", peak=0.7, outline="#120809")
    return i.disc(12, 12, 2.2, "#E0483C", "#FF9A86", outline="#120809")


def thorn_sword():  # 벼려낸 칼날: 잿빛 보라 바탕을 비뚤게 가르는 붉은 참격
    i = Icon(24, "#75626F", "#4E404E")
    i.poly([(12, 0), (14.5, 0), (10.5, 12), (5, 24), (0.5, 24), (7.5, 11)], "#C23226")
    i.poly([(0, 2), (4, 3.5), (13, 7), (20, 10.5), (24, 11.5), (24, 14), (18, 13.5), (11, 10.5), (4, 7), (0, 5)], "#EA4620")
    i.poly([(0, 14), (5, 14.5), (13, 17), (24, 18.5), (24, 21), (13, 20.5), (5, 18.5), (0, 17)], "#EA4620")
    i.streak(17, 3, 20, 11, 0.8, 1.8, "#C23226")
    i.streak(1, 4.2, 12, 8.6, 0.6, 1, "#FF7038")
    return i.streak(1, 15.6, 13, 18.6, 0.6, 1, "#FF7038")


def glacier_hammer_2():  # 빙산 낙하: 떨어지는 얼음 덩어리
    i = Icon(24, "#2B5C8E", "#0C1B33")
    for x, y0, y1 in ((3, 1, 9), (21, 1, 9), (7.5, 0, 4), (16.5, 0, 4)):
        i.streak(x, y0, x, y1, 1.4, 1.4, "#6CC0EA")
    i.poly([(5, 7), (11, 2.5), (18, 4.5), (20.5, 10), (17, 15), (12, 20), (6.5, 15.5), (3.5, 11)],
           "#7FD2F2", "#FFFFFF", "#3A86BE", outline="#0A1628")
    i.poly([(11, 3.5), (17.5, 5.5), (13, 9.5), (6, 8)], "#E4FBFF")
    i.poly([(13, 9.5), (19.5, 10), (16.5, 14.5), (12, 19)], "#4FA6D8")
    i.poly([(0, 24), (1, 19), (4.5, 22), (7, 24)], "#C4F1FF").poly([(24, 24), (23, 19), (19.5, 22), (17, 24)], "#C4F1FF")
    return i.streak(4, 22.8, 20, 22.8, 1.8, 1.8, "#C4F1FF")


def nothung_2():  # 검기 해방: 왼쪽 아래에서 부채꼴로 퍼지는 하얀 검기
    i = Icon(24, "#3D6A78", "#0D1A24")
    i.swoosh(0, 24, 11.5, -88, -2, 3.8, "#5FB4B4", outline="#08141C")
    for deg in (-82, -8, -45):
        c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
        far = 12.5 if deg == -45 else 10.5
        i.swoosh(1 + far * c, 23 + far * s, 9, deg - 48, deg + 48, 4.6, "#F4FFFD", dark="#8FE8E0", outline="#08141C")
    return i.star(2.5, 21.5, 4, 1.4, 4, "#FFE9A0", outline="#08141C")


def devil_blood_sword_2():  # 피의 갑주: 핏방울이 새겨진 핏빛 방패
    i = Icon(24, "#5A1020", "#15040A")
    i.poly([(12, 1), (22, 4), (21.5, 13), (17.5, 19), (12, 23.5), (6.5, 19), (2.5, 13), (2, 4)],
           "#C81A32", "#FF7A7A", "#7A0C20", outline="#0E0206")
    i.poly([(12, 4), (19, 6), (18.6, 12.5), (15.8, 17), (12, 20.3), (8.2, 17), (5.4, 12.5), (5, 6)], "#5E0A1A")
    drop = lambda d, s: (d.polygon([(12 * s, 5 * s), (15 * s, 11 * s), (9 * s, 11 * s)], fill=255),
                         d.ellipse([8 * s, 9 * s, 16 * s, 17 * s], fill=255))
    return i.paint(i.mask(drop), "#FF4A55", "#FFD0C8", "#C81A32")


def eclipse_katana_2():  # 월광 낙하: 빛을 끌며 비스듬히 떨어지는 초승달
    i = Icon(24, "#4A3A86", "#0E0A20")
    for x0, y0, x1, y1, w, color in ((24, 5, 15, 14, 3, "#7A5FD0"), (19, 0, 10, 9, 3, "#7A5FD0"), (24, 0, 11, 13, 3.4, "#B78CFF")):
        i.streak(x0, y0, x1, y1, w, 0.8, color)
    i.disc(9.5, 14.5, 9, "#EDE4FF", "#FFFFFF", "#A98CF0", hole=(12.8, 11.2, 7.4), outline="#0C0818")
    return i.dots("#FFFFFF", (3, 3), (21, 17), (8, 1), (19, 21)).dots("#B78CFF", (5, 5), (22, 13), (1, 7))


def sun_greatsword_2():  # 흑점 폭발: 검은 태양이 터진다
    i = Icon(24, "#8A3218", "#260B0C")
    i.star(12, 12, 15, 7.5, 12, "#D8401A", turn=-75)
    i.star(12, 12, 12, 7, 12, "#FF9A2A")
    i.disc(12, 12, 7.6, "#FFE46A").disc(12, 12, 6.2, "#1A0A10", outline="#FFFFFF")
    return i.disc(10.5, 10.5, 1.6, "#5A1C1C").disc(14.5, 13.5, 1.2, "#5A1C1C")


SKILLS = [old_sword, practice_katana, rusty_dagger, wooden_maul, iron_pike, whip, ashen_spear, frost_katana, viper_dagger,
          storm_maul, gilded_rapier, crimson_scythe, eye_whip, thunder_katana, bounty_greatsword, glacier_hammer, nothung,
          devil_blood_sword, eclipse_katana, sun_greatsword, thorn_sword,
          crimson_scythe_2, eye_whip_2, thunder_katana_2, bounty_greatsword_2, heavy_blade_2, glacier_hammer_2, nothung_2,
          devil_blood_sword_2, eclipse_katana_2, sun_greatsword_2]


# ---------------------------------------------------------------- 16x16 글자 그림
# o 주색, l 밝게, d 어둡게, w 흰색, x 검정, 나머지는 줄마다 적은 색

SWORD = """
..........lll
.........lool
........lood.
.......lood..
......lood...
.....lood....
aa..lood.....
.aalood......
..aaod.......
..baaa.......
.bb.aaa......
bb....a......
b............
"""
DROP = """
.....l.....
.....l.....
....lo.....
....loo....
...looo....
..looooo...
..looooood.
.lwooooood.
.lwoooooood
.lwoooooood
.loooooood.
..ooooood..
...ddddd...
"""
SHIELD = """
lllllwooooo
loooowooood
loooowooood
loooowooood
wwwwwwwwwww
loooowooood
loooowooood
.looowoood.
.looowoood.
..loowood..
...lowod...
.....d.....
"""
STATS = {
    "power": (SWORD, dict(o="#FF7A4A", l="#FFD0A8", d="#C8402A", a="#FFC94A", b="#A8683A")),
    "crit": ("""
......l......
......l......
.l...loo...l.
..lo.loo.oo..
..looooooo...
...oowwwoo...
lloowwwwwoodd
...oowwwoo...
...ooooood...
..oo.ood.dd..
.o...ood...d.
......d......
......d......
""", dict(o="#FFB52E", l="#FFE98A", d="#E0702A", w="#FFFFFF")),
    "attack_speed": ("""
.ssss....lll
........lool
.......lood.
sssss.lood..
.....lood...
....lood....
a..lood..sss
aalood......
.aaod.......
..aaa..sssss
.b.aa.......
b....sss....
""", dict(o="#E8EEF6", l="#FFFFFF", d="#9FB2CC", a="#FFC94A", b="#A8683A", s="#5FD0FF")),
    "haste": ("""
....llllll...
...lwwwwwwd..
..lwwwxwwwwd.
.lwwwwxwwwwwd
.lwwwwxwwwwwd
.lwwwwxwwwwwd
.lwwwwxxxxwwd
.lwwwwwwwwwwd
.lwwwwwwwwwwd
..lwwwwwwwwd.
...lwwwwwwd..
....dddddd...
""", dict(l="#7FE0FF", d="#2F92D8", w="#EAF8FF", x="#1B2A4A")),
    "defense": (SHIELD, dict(o="#5F9BE8", l="#A9D0FF", d="#3566B0", w="#EAF2FF")),
    "max_hp": ("""
..ooo...ooo..
.olloo.ooood.
olwlooooooood
olloooooooood
olooooooooood
ooooooooooood
.ooooooooood.
..ooooooood..
...ooooood...
....ooood....
.....ood.....
......d......
""", dict(o="#F2384A", l="#FF8A8A", d="#A81C38", w="#FFFFFF")),
    "regen": ("""
....llll....
....lood....
....lood....
....lood....
lllllooollll
looooooooood
looooooooood
ddddoooodddd
....lood....
....lood....
....lood....
....dddd....
""", dict(o="#5FE06A", l="#C4FFB8", d="#2A9A4A")),
    "lifesteal": ("""
.rrrrrrrrrrr.
rRRRRRRRRRRRr
rRwwwRRRwwwRr
r.wwwwRwwww.r
..www...www..
..www...www..
...ww...ww...
...w.....w...
.........o...
...o....ooo..
..ooo...ooo..
..ooo....o...
...o.........
""", dict(r="#C8283E", R="#7A1428", w="#FFFFFF", o="#FF4A55")),
    "move_speed": ("""
......ooooo.
......loood.
sss...loood.
......loood.
.ssss.loood.
......loood.
sss...looood
.....loooooo
.ssloooooood
...loooooood
...wwwwwwwww
""", dict(o="#D08A4A", l="#F5C088", d="#9A5A2A", s="#8FE8FF", w="#F4EBDD")),
    "reach": ("""
w............w
w............w
w..o......o..w
w.oo......oo.w
w.ooooooooooow
wooooooooooooo
w.ddddddddddow
w.oo......oo.w
w..o......o..w
w............w
w............w
""", dict(o="#FFD65A", d="#E0A02E", w="#EAF2FF")),
    "dodge": ("""
...dd..oo..www
...dd..oo..www
...dd..oo..www
..dd..oo..ww..
.dd..oo..wwww.
.dd..oo.wwwwww
dd..oo..w.ww.w
dd..oo..www...
dd..oo.wwwww..
.dd..oo.w..ww.
dd..oo.ww...ww
dd..oo.w.....w
""", dict(d="#3A5F9A", o="#6FA8E8", w="#FFFFFF")),
    "fixed_damage": ("""
.....w.....
....www....
....wwd....
....wwd....
....wwd....
....wwd....
....wwd....
....wwd....
.w..wwd..w.
.wwwwwwwww.
...ddddd...
.....w.....
.....w.....
....www....
""", dict(w="#FFFFFF", d="#B8C6DC")),
    "skill_power": ("""
......l......
......l....s.
.....loo..sss
.....loo...s.
....loooo....
..llooowooo..
llooowwwooodd
..ooooowood..
....ooood....
.s...ood.....
sss..ood.....
.s....d......
......d......
""", dict(o="#B57AFF", l="#E6CCFF", d="#7A45D0", w="#FFFFFF", s="#7FE0FF")),
    "status_power": ("""
...ooooooo...
..llooooood..
.lloooooooood
.looooooooood
.lxxxoooxxxod
.lxxxoooxxxod
.lxxxoxoxxxod
.loooxxxoooo.
..oooooooood.
...ooooood...
...oxoxoxo...
...oxoxoxd...
""", dict(o="#9BE05A", l="#E0FFA8", d="#4F9A3A", x="#14233A")),
    "damage_reduction": ("""
lllllllllll
loooooooood
looowwwoood
looowwwoood
looowwwoood
lwwwwwwwwwd
lowwwwwwwod
.lowwwwwod.
.loowwwood.
..loowood..
...loood...
.....d.....
""", dict(o="#3FA88A", l="#9FF0D0", d="#237A64", w="#FFFFFF")),
    "gold": ("""
....llll....
..lloooood..
.looooooood.
.loollllood.
looolwwdoood
looolwwdoood
looolwwdoood
looolwwdoood
.loodddddod.
.looooooodd.
..dooooodd..
....dddd....
""", dict(o="#FFC43A", l="#FFF0A0", d="#C8801E", w="#FFE070")),
    "luck": ("""
..loo..loo...
.looooloood..
.loooooooood.
.ooooooooood.
..ooooooood..
...ooddood...
..loodddoood.
.loooodooood.
.ooooooooood.
.oood.o.oood.
..od..b..od..
......bb.....
.......bb....
""", dict(o="#4FCB52", l="#B8FF9A", d="#268A3A", b="#8FD04A")),
    "empower": ("""
......l......
.....lol.....
....loool....
...loooool...
..looooooool.
.looodddoood.
.dd...l...dd.
.....lol.....
....loool....
...loooool...
..loooooool..
.looodddoood.
.dd.......dd.
""", dict(o="#FF9A3A", l="#FFE08A", d="#C8501E")),
    "generic": ("""
.....l.....
....lol....
...loool...
..loooool..
.looooooood
ddddoooodd.
...looood..
...looood..
...looood..
...looood..
...dddddd..
""", dict(o="#C9D8F0", l="#FFFFFF", d="#7F95BC")),
}
STATUSES = {
    "burn": ("""
.....o......
.....oo.....
....ooo..o..
...oooo.oo..
.o.ooooooo..
.oooolooooo.
oooollloooo.
ooollyllooo.
oollyyyyloo.
oollywwyloo.
.olywwwylo..
..oyywyyo...
...ooooo....
""", dict(o="#FF6A1E", l="#FFA82E", y="#FFE05A", w="#FFFFFF")),
    "poison": ("""
...ll....oo.
...lo...oloo
...loo..oooo
..looo...oo.
..loooo.....
.looooood...
.lwoooood.o.
lwwooooood..
lwoooooood..
looooxoood.o
.ooooooood..
..oooooodd..
...ddddd....
""", dict(o="#5FD03A", l="#C0FF8A", d="#2A8A2A", w="#FFFFFF", x="#3FA82E")),
    "bleed": (DROP, dict(o="#F01E32", l="#FF7A7A", d="#A00A22", w="#FFFFFF")),
    "shock": ("""
.....llllo..
....looood..
....loood...
...loood....
..looooll...
..looooooo..
..ddloood...
...loood....
...lood.....
..lood......
..lod.......
.lod........
.ld.........
""", dict(o="#7A8CFF", l="#D8DEFF", d="#4A48D0")),
    "chill": ("""
......o......
...o..w..o...
....o.w.o....
.o...owo...o.
..oo..w..oo..
...wo.w.ow...
..oowwwwwoo..
...wo.w.ow...
..oo..w..oo..
.o...owo...o.
....o.w.o....
...o..w..o...
......o......
""", dict(o="#7FDCFF", w="#E8FBFF")),
    "stun": ("""
......l......
......l......
.....loo.....
.....loo.....
....loooo....
llllloooooood
.loooooooood.
..ooooooood..
...ooooood...
...ooooood...
..looodoood..
..lod...ddd..
.ld.......dd.
""", dict(o="#FFD23A", l="#FFF6B0", d="#D8921E")),
    "freeze": ("""
.oooooooooo.
owwwllllllld
owwllllwlldd
owlllwwllldd
olllwwllllld
olllwllllwld
ollllllwwlld
olllllwwllld
olwllllllldd
olllllllllld
olllllldddod
.dddddddddd.
""", dict(o="#BFEFFF", w="#FFFFFF", l="#7CCBF2", d="#3E86C4")),
    "vulnerable": ("""
lllll..oooo
looood.lood
loooo..lood
looood.oood
loood.loood
looood.oood
loooood.ood
.looood.od.
.loood.lod.
..lood.od..
...lod.d...
....d......
""", dict(o="#C86AE0", l="#F0B8FF", d="#8A36A8")),
    "weak": ("""
..........lll
.........lood
........loood
.........ood.
......l...d..
..l.lloo.....
..loooood....
a.looood.....
aaloood......
.aaood.......
..aaad.......
.bbaaaa......
bb...........
""", dict(o="#B9C0CC", l="#F2F6FF", d="#7A8494", a="#C89A4A", b="#8A5A3A")),
}
# 키캡 안쪽 9줄만 적는다. 테두리와 여백은 keycap이 두른다.
KEYS = {
    "rmb": """
.mmmmm.
mDDmRRm
mDDmRRm
mDDmRRm
mmmmmmm
mDDDDDm
mDDDDDm
mDDDDDm
.mmmmm.
""",
    # 땅에서 떠오른 화살표 + 우클릭: 점프 중 우클릭
    "air_rmb": """
..a....mmmmm.
.aaa..mDDmRRm
aaaaa.mDDmRRm
.aaa..mDDmRRm
.aaa..mmmmmmm
.aaa..mDDDDDm
......mDDDDDm
......mDDDDDm
aaaaa..mmmmm.
""",
    # 쉬프트 + 좌클릭
    "shift_lmb": """
...m.....mmmmm.
..mDm...mRRmDDm
.mDDDm..mRRmDDm
mDDDDDm.mRRmDDm
mmmDmmm.mmmmmmm
..mDm...mDDDDDm
..mDm...mDDDDDm
..mDm...mDDDDDm
..mmm....mmmmm.
""",
    # 쉬프트 + 우클릭
    "shift_rmb": """
...m.....mmmmm.
..mDm...mDDmRRm
.mDDDm..mDDmRRm
mDDDDDm.mDDmRRm
mmmDmmm.mmmmmmm
..mDm...mDDDDDm
..mDm...mDDDDDm
..mDm...mDDDDDm
..mmm....mmmmm.
""",
    "f": """
.mmmmmm
.mmmmmm
.mm....
.mm....
.mmmmm.
.mmmmm.
.mm....
.mm....
.mm....
""",
}
KEY_COLORS = dict(W="#FFFFFF", K="#1B1B26", m="#FFFFFF", D="#4A4A5E", R="#FFC83D", G="#8A8A9C", a="#7FE0FF")


def keycap(text):
    rows = text.split()
    n = len(rows[0]) + 4
    edge = "." + "W" * n + "."
    inside = ["K" * n] + ["KK" + row.replace(".", "K") + "KK" for row in rows] + ["K" * n, "G" * n]
    return glyph("\n".join([edge] + [f"W{row}W" for row in inside] + [edge]), KEY_COLORS)


def glyph(text, colors):
    rows = text.split()
    img = Image.new("RGBA", (len(rows[0]), len(rows)))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), rgb(colors[ch]) + (255,))
    return img


def build():
    ids = re.findall(r'WeaponDef\("([a-z_]+)"', WEAPONS_JAVA.read_text("utf-8"))
    ids += re.findall(r'^        add\("([a-z_]+)"', (WEAPONS_JAVA.parent / "WeaponsArt.java").read_text("utf-8"), re.M)
    skills = {f.__name__: f for f in SKILLS}
    known = {i.removesuffix("_2") for i in skills}  # 두 번째 스킬은 없는 무기도 있다
    assert known <= set(ids), f"없는 무기의 스킬 아이콘: {known - set(ids)}"
    java = "".join(f.read_text("utf-8") for f in WEAPONS_JAVA.parent.glob("*.java"))
    accessories = sorted(set(re.findall(r'ready\("([a-z_]+)"', java)))  # 자체 쿨타임이 있는 장신구
    return {
        "weapon": {i: item(i, 30) for i in ids},
        "skill": {i: draw().image() for i, draw in skills.items()} | {i: weapon_skill(i) for i in ids if i not in skills},
        "stat": {k: Icon(16, "#3A3C44", "#16171B").art(*v, outline="#0B0B0E").image() for k, v in STATS.items()},
        "status": {k: Icon(16, "#3A3C44", "#16171B").art(*v, outline="#0B0B0E").image() for k, v in STATUSES.items()},
        "item": {i: item(i) for i in accessories},
        "key": {k: keycap(v) for k, v in KEYS.items()},
    }


def preview(groups, path, zoom=6, width=1640):
    """이름과 함께 늘어놓는다. 칸 바탕은 HUD 카드 안쪽과 비슷한 회색."""
    cells, x, y, row = [], 6, 6, 0
    for icons in groups.values():
        for name, img in icons.items():
            w, h = max(img.width * zoom, len(name) * 6) + 6, img.height * zoom + 18
            if x + w > width:
                x, y, row = 6, y + row, 0
            cells.append((x, y, name, img))
            x, row = x + w, max(row, h)
        x, y, row = 6, y + row + 6, 0
    sheet = Image.new("RGB", (width, y), (0x2A, 0x2A, 0x34))
    draw = ImageDraw.Draw(sheet)
    for x, y, name, img in cells:
        big = img.resize((img.width * zoom, img.height * zoom), Image.NEAREST)
        draw.rectangle([x, y, x + big.width - 1, y + big.height - 1], fill=(0x5A, 0x5A, 0x6A))
        sheet.paste(big, (x, y), big)
        draw.text((x, y + big.height + 1), name, fill=(235, 235, 235))
    sheet.save(path)


def main():
    parser = argparse.ArgumentParser(description="HUD 도트 아이콘 생성")
    parser.add_argument("--preview", type=Path, help="6배 확대 미리보기 PNG를 저장할 경로")
    args = parser.parse_args()
    groups = build()
    offhands = re.findall(r'OffhandDef\("([a-z_]+)"', (WEAPONS_JAVA.parent / "Offhands.java").read_text("utf-8"))
    shots = PLUGIN / "catalog/icons"  # 도감에 쓰는 아이템 그림 전부
    shots.mkdir(exist_ok=True)
    models = {p.stem for p in (ASSETS / "models/item").glob("*.json") if not p.stem.endswith(("_worn", "_stance")) and "_blink" not in p.stem and not p.stem.startswith(("bite_", "gash_"))}  # 참격 그림은 아이템이 아니다
    for old in shots.glob("*.png"):
        if old.stem not in models:
            old.unlink()
    for name in sorted(models):
        item(name, 30).save(shots / f"{name}.png", optimize=True)
    for group, icons in groups.items():
        (OUT / group).mkdir(parents=True, exist_ok=True)
        for old in (OUT / group).glob("*.png"):
            if old.stem not in icons and old.stem not in offhands:  # 보조무기 스킬 그림은 따로 넣어 둔 것이다
                old.unlink()
        for name, img in icons.items():
            assert set(img.getchannel("A").tobytes()) <= {0, 255}
            img.save(OUT / group / f"{name}.png", optimize=True)
    if args.preview:
        preview(groups, args.preview)
    print(", ".join(f"{g} {len(i)}개" for g, i in groups.items()))


if __name__ == "__main__":
    main()
