#!/usr/bin/env python3
"""피해 숫자용 비트맵 폰트(dungeontrain:damage)를 만든다.

사용: python3 plugin/tools/gen_font.py <Gyeolui-TTF.ttf>   (Pillow 필요)

흰 글자에 검은 외곽선을 구워 둔다. 텍스트 색은 곱해지므로 흰 부분만 물든다.
바닐라 비트맵 글자 폭: int(0.5 + 오른쪽 끝 열 * height / 칸 높이) + 1.
글자 사이에 KERN(폭 -2)을 끼우면 외곽선이 겹치면서 원래 글꼴의 자간이 된다.
"""
import json
import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont, ImageOps

ASSETS = Path(__file__).resolve().parents[2] / "resourcepack/assets/dungeontrain"

EM_PX = 0.075  # 이 글꼴의 도트 한 칸 (em 단위)
TEXEL = 4      # 도트 한 칸을 몇 텍셀로 그리는지
OUTLINE = 3    # 외곽선 두께 (텍셀)

CRIT, EMPOWER, KERN = "\ue000", "\ue001", "\ue010"
KERN_ADVANCE = -2

# '#'은 흰색, '+'는 조금 어둡게
EMPOWER_ROWS = [
    "....#....",
    "...###...",
    "..#####..",
    ".###.###.",
    "###...###",
    "....+....",
    "...+++...",
    "..+++++..",
    ".+++.+++.",
]


def glyph(font, ch):
    """글자를 도트 격자로 읽는다. (아랫줄이 기준선인 [행][열] 밝기 목록)"""
    step = round(font.size * EM_PX)
    cols, rows = 9, 11
    im = Image.new("L", (cols * step, rows * step))
    ImageDraw.Draw(im).text((0, rows * step), ch, font=font, fill=255, anchor="ls")
    grid = [[255 if im.getpixel((x * step + step // 2, y * step + step // 2)) > 127 else 0
             for x in range(cols)] for y in range(rows)]
    return trim(grid)


def trim(grid):
    grid = grid[next(i for i, r in enumerate(grid) if any(r)):]  # 아래쪽은 기준선까지 그대로 둔다
    left = min(next(x for x, v in enumerate(r) if v) for r in grid if any(r))
    right = max(x for r in grid for x, v in enumerate(r) if v)
    return [r[left:right + 1] for r in grid]


def draw(grid):
    """격자를 텍셀 그림(L)으로."""
    im = Image.new("L", (len(grid[0]) * TEXEL, len(grid) * TEXEL))
    d = ImageDraw.Draw(im)
    for y, row in enumerate(grid):
        for x, v in enumerate(row):
            if v:
                d.rectangle((x * TEXEL, y * TEXEL, x * TEXEL + TEXEL - 1, y * TEXEL + TEXEL - 1), fill=v)
    return im


def star():
    """치명타: 긴 가시 4개와 짧은 가시 4개."""
    n, up = 9 * TEXEL, 8
    im = Image.new("L", (n * up, n * up))
    d = ImageDraw.Draw(im)
    c = n * up / 2
    pts = []
    for i in range(16):
        r = c * (0.52 if i % 2 else 1.08 if i % 4 == 0 else 0.86)
        pts.append((c + r * math.sin(i * math.pi / 8), c - r * math.cos(i * math.pi / 8)))
    d.polygon(pts, fill=255)
    d.polygon([(c, c * 0.6), (c * 1.4, c), (c, c * 1.4), (c * 0.6, c)], fill=190)
    return im.resize((n, n), Image.Resampling.NEAREST)


def bake(tone, cell_w, cell_h, scale):
    """흰 그림에 외곽선을 둘러 칸 왼쪽 아래에 맞춘다."""
    w, h = tone.width + OUTLINE * 2, tone.height + OUTLINE * 2
    assert w <= cell_w and h <= cell_h, (w, h, cell_w, cell_h)
    rgb = Image.new("L", (cell_w, cell_h))
    rgb.paste(tone, (OUTLINE, cell_h - h + OUTLINE))
    # 외곽선보다 한 텍셀 더 부풀렸다 줄이면 글자 안의 2텍셀 틈이 메워진다. 가장자리가 잘리지 않게 여백을 둔다.
    pad = OUTLINE * 2 + 2
    alpha = ImageOps.expand(rgb.point(lambda v: 255 if v else 0), pad)
    alpha = alpha.filter(ImageFilter.MaxFilter(OUTLINE * 2 + 3)).filter(ImageFilter.MinFilter(3))
    out = Image.merge("RGBA", (rgb, rgb, rgb, ImageOps.crop(alpha, pad)))
    # 폭이 반올림으로 모자라면 보이지 않는 점(알파 1)으로 오른쪽 끝을 민다. 셰이더는 알파 0.1 미만을 버린다.
    want = round((tone.width + TEXEL) * scale) - KERN_ADVANCE
    edge = w
    while int(0.5 + edge * scale) + 1 < want:
        edge += 1
    assert int(0.5 + edge * scale) + 1 == want and edge <= cell_w
    if edge > w:
        out.putpixel((edge - 1, cell_h - 1), (0, 0, 0, 1))
    return out


def atlas(name, rows, cell_w, cell_h, height, ascent, art):
    im = Image.new("RGBA", (cell_w * len(rows[0]), cell_h * len(rows)))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            im.paste(bake(art[ch], cell_w, cell_h, height / cell_h), (x * cell_w, y * cell_h))
    path = ASSETS / f"textures/font/{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path, optimize=True)
    return {"type": "bitmap", "file": f"dungeontrain:font/{name}.png",
            "height": height, "ascent": ascent, "chars": rows}


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    font = ImageFont.truetype(sys.argv[1], 16 / EM_PX)
    digits = ["0123", "4567", "89" + CRIT + EMPOWER]
    labels = ["CRI", "TME", "GA!"]
    art = {c: draw(glyph(font, c)) for c in "".join(digits + labels) if c not in (CRIT, EMPOWER)}
    art[CRIT] = star()
    art[EMPOWER] = draw([[{"#": 255, "+": 190, ".": 0}[c] for c in r] for r in EMPOWER_ROWS])
    providers = [
        {"type": "space", "advances": {" ": 4, KERN: KERN_ADVANCE}},
        # 도트 한 칸이 화면 글자 단위 1. 숫자의 가운데가 엔티티 원점에 오도록 ascent를 잡았다.
        atlas("damage", digits, 44, 44, 11, 4, art),
        # CRIT!, MEGACRIT!용 윗줄. 숫자의 3/4 크기.
        atlas("damage_label", labels, 40, 48, 9, 3, art),
    ]
    path = ASSETS / "font/damage.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps({"providers": providers}, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
