#!/usr/bin/env python3
"""HUD 폰트(dungeontrain:hud_*)와 투명한 바닐라 하트 등을 만든다.

사용: python3 plugin/tools/gen_hud.py <Gyeolui-TTF.ttf> [26.3 클라이언트 jar]
jar는 자체 쿨타임이 있는 증강이 새로 생겼을 때만 필요하다.
아이콘 PNG는 gen_hud_icons.py가 plugin/tools/hud/ 에 만든 것을 읽는다.
글자 번호와 폭은 plugin/src/main/resources/hud_glyphs.properties 로 플러그인에 알려준다.
같은 묶음은 폰트 하나에 넣는다. 폰트 텍스처가 갈리면 겹치는 순서가 보장되지 않기 때문이다.
"""
import json
import os
import re
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

import gen_font

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
DT = ROOT / "resourcepack/assets/dungeontrain"
HUD_SPRITES = ROOT / "resourcepack/assets/minecraft/textures/gui/sprites/hud"

BAR_W, BAR_H = 194, 12
DUEL_W, DUEL_H = 220, 8  # 셰이더(core/text.fsh)는 높이 8로 이 막대를 알아본다
DANGER_SIZE = 4096  # GUI 배율 1인 4K 화면도 덮는 크기
SKULL = """H..............H
HH............HH
HhH..........HhH
.HhH.KKKKKK.HhH.
.HhhKRRRRRRKhhH.
..HKRRRRRRRRKH..
...KRRRRRRRRK...
...KRDDRRDDRK...
...KRDYRRYDRK...
...KRRDRRDRRK...
....KRRDDRRK....
....KKRRRRKK....
....KWKWKWKK....
....KWKWKWWK....
.....KKKKKK.....
................"""
GOLD, GOLD_DARK, INK, WHITE = (200, 170, 110, 255), (92, 72, 36, 255), (9, 12, 18, 255), (255, 255, 255, 255)

SHADE = (150, 24, 40, 255)  # 체력바 빨강의 아래쪽 명암. 어두울수록 자줏빛으로 돈다
BUFF, DEBUFF = (64, 150, 255, 255), (255, 62, 62, 255)  # 버프는 파랑, 디버프는 빨강

glyphs = {}   # 이름 -> (글자, 폭)
fonts = {}
next_code = 0xE100


def add(font, name, im, top):
    """im을 화면 아래에서 top만큼 위에 윗변이 오게 등록한다. (액션바 글자 윗변 = 화면 높이 - 72, 기준선 7)"""
    global next_code
    path = DT / f"textures/font/hud/{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    im = im.convert("RGBA")
    if im.getchannel("A").crop((im.width - 1, 0, im.width, im.height)).getextrema()[1] == 0:
        im.putpixel((im.width - 1, im.height - 1), (0, 0, 0, 1))  # 폭을 그림 크기로 고정
    im.save(path, optimize=True)
    ch = chr(next_code)
    next_code += 1
    fonts.setdefault(font, []).append({"type": "bitmap", "file": f"dungeontrain:font/hud/{path.stem}.png",
                                       "height": im.height, "ascent": top - 65, "chars": [ch]})
    glyphs[name] = (ord(ch), im.width)


# 아이템 그림 이름이 재료 이름과 다르거나 블록인 것
VANILLA_ICONS = {"clock": "item/clock_00", "anvil": "block/anvil_top", "piston": "block/piston_side", "cactus": "block/cactus_side",
                 "wither_skeleton_skull": None}
VANILLA_WIDTHS = HERE / "hud/vanilla_widths.json"


def vanilla_icons():
    """자체 쿨타임이 있는 증강 id -> 바닐라 그림. AugmentDef에 적은 재료를 그대로 쓴다."""
    java = "".join(p.read_text("utf-8") for p in sorted((ROOT / "plugin/src/main/java").rglob("augments/*.java")))
    out = {}
    for name, material in re.findall(r'new AugmentDef\("([a-z_]+)", "[^"]+", Tier\.[A-Z]+, Material\.([A-Z_]+)', java):
        m = material.lower()
        if not re.search(rf'ready\("(aug_)?{name}"', java):
            continue
        icon = VANILLA_ICONS.get(m, f"block/{m}" if m in ("lightning_rod", "heavy_core", "note_block", "blue_ice", "iron_block", "wither_rose") else f"item/{m}")
        if icon:
            out[name] = icon
    return out


def vanilla(font, name, icon, top):
    """게임에 들어 있는 16x16 그림을 복사하지 않고 그대로 글자로 쓴다. 폭은 바닐라 규칙(가장 오른쪽 점까지)이라 따로 재 둔다."""
    global next_code
    widths = json.loads(VANILLA_WIDTHS.read_text()) if VANILLA_WIDTHS.exists() else {}
    if icon not in widths:
        assert len(sys.argv) > 2, f"{icon}의 폭을 모른다. 두 번째 인자로 26.3 클라이언트 jar를 준다"
        with zipfile.ZipFile(sys.argv[2]) as z, z.open(f"assets/minecraft/textures/{icon}.png") as png:
            im = Image.open(png).convert("RGBA")
        assert im.size == (16, 16), f"{icon} 크기가 {im.size}"
        widths[icon] = im.getchannel("A").getbbox()[2]
        VANILLA_WIDTHS.write_text(json.dumps(dict(sorted(widths.items())), indent=1) + "\n")
    ch = chr(next_code)
    next_code += 1
    fonts.setdefault(font, []).append({"type": "bitmap", "file": f"minecraft:{icon}.png", "height": 16, "ascent": top - 65, "chars": [ch]})
    glyphs[name] = (ord(ch), widths[icon])


def lifted(font, name, up):
    """이미 넣은 그림을 up만큼 위에 그리는 글자를 하나 더 만든다. 이름은 <name>_up."""
    global next_code
    code, width = glyphs[name]
    base = next(p for p in fonts[font] if p["chars"] == [chr(code)])
    fonts[font].append({**base, "ascent": base["ascent"] + up, "chars": [chr(next_code)]})
    glyphs[name + "_up"] = (next_code, width)
    next_code += 1


def canvas(w, h, size):
    """셰이더가 칠할 칸. 텍셀에 좌표를 담는다."""
    im = Image.new("RGBA", (w, h))
    im.putdata([(x, y, size, 255) for y in range(h) for x in range(w)])
    return im


def border(w, h, fill, *rings):
    im = Image.new("RGBA", (w, h), fill)
    d = ImageDraw.Draw(im)
    for i, c in enumerate(rings):
        d.rectangle((i, i, w - 1 - i, h - 1 - i), outline=c)
    return im


def cut(im, n=1):
    """네 귀퉁이를 n칸 깎는다."""
    for x in range(n):
        for y in range(n - x):
            for px in (x, im.width - 1 - x):
                for py in (y, im.height - 1 - y):
                    im.putpixel((px, py), (0, 0, 0, 0))
    return im


def plain(grid):
    """도트 격자(0/1)를 외곽선 없이. 칸 크기는 outlined와 같다."""
    im = Image.new("RGBA", (len(grid[0]) + 2, len(grid) + 2))
    for y, row in enumerate(grid):
        for x, v in enumerate(row):
            if v:
                im.putpixel((x + 1, y + 1), WHITE)
    return im


def duel_frame():
    """결투 상대 체력바의 테두리. 왼쪽은 머리 자리(16x16)를 비운 검은 외곽선, 20%마다 가시, 오른쪽 끝은 뾰족한 마개."""
    black, trough = (14, 13, 16, 255), (40, 37, 40, 255)
    im = Image.new("RGBA", (20 + DUEL_W + 9, 22))
    d = ImageDraw.Draw(im)
    d.rectangle((19, 5, 20 + DUEL_W + 1, 16), fill=black)
    d.rectangle((20, 7, 19 + DUEL_W, 14), fill=trough)
    for i in range(1, 5):
        x = 20 + DUEL_W * i // 5
        for k in range(4):  # 위아래 가시
            d.line((x - 3 + k, 4 - k, x + 3 - k, 4 - k), fill=black)
            d.line((x - 3 + k, 17 + k, x + 3 - k, 17 + k), fill=black)
    end = 20 + DUEL_W
    for x, half in enumerate((8, 9, 10, 9, 8, 8, 7, 5)):  # 마개
        d.line((end + x, 11 - half, end + x, 10 + half), fill=black)
    d.rectangle((0, 1, 19, 20), fill=black)
    # 어두운 하늘에서도 모양이 보이게 맨 바깥 한 줄만 회색으로 한다
    solid = im.getchannel("A").load()
    edge = [(x, y) for x in range(im.width) for y in range(im.height) if solid[x, y] and any(
        not (0 <= x + i < im.width and 0 <= y + j < im.height and solid[x + i, y + j]) for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)))]
    for at in edge:
        im.putpixel(at, (84, 80, 88, 255))
    d.rectangle((2, 3, 17, 18), fill=(0, 0, 0, 0))
    return im


def outlined(grid):
    """도트 격자(0/1)에 검은 외곽선 1칸."""
    h, w = len(grid), len(grid[0])
    im = Image.new("RGBA", (w + 2, h + 2))
    on = {(x, y) for y in range(h) for x in range(w) if grid[y][x]}
    for x, y in on:
        for dx in (0, 1, 2):
            for dy in (0, 1, 2):
                im.putpixel((x + dx, y + dy), (0, 0, 0, 255))
    for x, y in on:
        im.putpixel((x + 1, y + 1), WHITE)
    return im


SMALL_ROWS = {"0": "75557", "1": "26227", "2": "71747", "3": "71717", "4": "55711", "5": "74717", "6": "74757", "7": "71122",
              "8": "75757", "9": "75717"}


def small(c):
    return [[(int(r) >> (2 - x)) & 1 for x in range(3)] for r in SMALL_ROWS[c]]


def dots(font, c):
    """본 글꼴의 도트. 기준선이 맞도록 위를 빈 줄로 채운다."""
    tall = len(gen_font.glyph(font, "0"))
    rows = [[1 if v else 0 for v in r] for r in gen_font.glyph(font, c)][-tall:]
    return [[0] * len(rows[0])] * (tall - len(rows)) + rows


def versus():
    """컷씬 가운데의 VS. 두 글자를 비스듬히 어긋나게 놓고 위는 밝은 금색, 아래로 갈수록 세 단계로 어두워진다."""
    v = ["##.....##", "##.....##", "##.....##", "###...###", ".##...##.", ".##...##.", ".###.###.", "..##.##..", "..##.##..", "..#####..", "...###...", "...###...", "....#...."]
    s = [".#######.", "#########", "###...###", "###......", "####.....", "#######..", ".#######.", "...######", ".....####", "......###", "###...###", "#########", ".#######."]
    im = Image.new("RGBA", (24, 20))
    body = {}
    for grid, ox, oy in ((v, 2, 2), (s, 12, 5)):
        for y, row in enumerate(grid):
            for x, c in enumerate(row):
                if c == "#":
                    body[ox + x, oy + y] = (255, 236, 170, 255) if y < 3 else (244, 188, 72, 255) if y < 8 else (206, 116, 48, 255) if y < 11 else (150, 62, 52, 255)
    for x, y in body:
        for i in (-1, 0, 1):
            for j in (-1, 0, 1, 2):
                im.putpixel((x + i, min(19, y + j)), (20, 10, 20, 255))
    for at, c in body.items():
        im.putpixel(at, c)
    return im


def main():
    if len(sys.argv) not in (2, 3):
        sys.exit(__doc__)
    ttf = ImageFont.truetype(sys.argv[1], 16 / gen_font.EM_PX)
    icons = Path(os.environ.get("HUD_ICONS", HERE / "hud"))
    for old in (DT / "textures/font/hud").glob("*_*.png"):  # 없어진 아이템의 그림이 남지 않게
        if old.name.startswith(("weapon_", "skill_", "item_")):
            old.unlink()

    # ---- 체력바와 버프 ----
    f = "hud_bar"
    frame = cut(border(BAR_W + 6, BAR_H + 6, (0, 0, 0, 0), INK, GOLD_DARK, GOLD), 2)
    ImageDraw.Draw(frame).rectangle((3, 3, BAR_W + 2, BAR_H + 2), fill=(12, 16, 20, 235))
    add(f, "bar_frame", frame, 43)
    add(f, "bar", canvas(BAR_W, BAR_H, BAR_H), 40)
    for c in "0123456789/+":
        add(f, "num_" + ("slash" if c == "/" else "plus" if c == "+" else c), plain(dots(ttf, c)), 40)
    add(f, "block_stat", border(18, 18, (0, 0, 0, 0), BUFF), 63)
    add(f, "block_status", border(18, 18, (0, 0, 0, 0), DEBUFF), 63)
    add(f, "sweep16", canvas(16, 16, 16), 62)
    lifted(f, "sweep16", 19)  # 버프 둘째 줄
    for kind in ("stat", "status", "item"):
        for p in sorted((icons / kind).glob("*.png")):
            add(f, f"{kind}_{p.stem}", Image.open(p), 62)
    add(f, "block_back", Image.new("RGBA", (16, 16), (34, 35, 42, 255)), 62)
    for name, icon in vanilla_icons().items():
        vanilla(f, f"item_{name}", icon, 62)
    for c in "0123456789":
        add(f, f"stack_{c}", outlined(small(c)), 52)

    # ---- 무기 ----
    f = "hud_weapon"
    card = cut(border(44, 40, (74, 76, 92, 235), INK, WHITE, WHITE, (38, 40, 52, 255)), 2)
    add(f, "card", card, 46)
    add(f, "card_shade", cut(Image.new("RGBA", (44, 40), (6, 7, 14, 150)), 2), 46)
    for p in sorted((icons / "weapon").glob("*.png")):
        add(f, f"weapon_{p.stem}", Image.open(p), 42)

    # ---- 결투 상대 체력바. 보스바 제목으로 그린다. 제목 윗변은 화면 위에서 3, add의 top은 75 - 화면 위에서의 거리 ----
    f = "hud_duel"
    add(f, "duel_frame", duel_frame(), 75 - 13)
    add(f, "duel_fill", canvas(DUEL_W, DUEL_H, DUEL_H), 75 - 20)
    for c in "0123456789":
        add(f, f"dealt_{c}", outlined(dots(ttf, c)), 75 - 4)

    colors = {"H": (226, 214, 188, 255), "h": (150, 134, 108, 255), "K": (10, 8, 10, 255), "R": (196, 44, 36, 255),
              "D": (22, 8, 10, 255), "Y": (255, 196, 60, 255), "W": (240, 232, 214, 255), ".": (44, 20, 24, 255)}
    skull = Image.new("RGBA", (16, 16))
    skull.putdata([colors[c] for c in "".join(SKULL.split())])
    add(f, "boss_skull", skull, 75 - 16)

    # ---- 체력이 낮을 때 화면 가장자리. 화면 전체를 덮도록 크게 늘린 글자이고 색은 셰이더가 정한다 ----
    f = "hud_danger"
    add(f, "danger", Image.new("RGBA", (8, 8), WHITE), 65)
    fonts[f][-1].update(height=DANGER_SIZE, ascent=DANGER_SIZE // 2)
    glyphs["danger"] = (glyphs["danger"][0], DANGER_SIZE)

    # ---- 이름표 위 체력바. 겹치지 않는 세로 조각을 왼쪽부터 이어 붙인다 ----
    f = "head_bar"
    dark, red, line = (24, 22, 26, 255), (206, 42, 36, 255), (0, 0, 0, 255)
    add(f, "head_cap", Image.new("RGBA", (1, 6), line), 71)
    for name, color in (("full", red), ("empty", dark)):
        for w in (1, 2, 4, 8, 16, 32):
            im = Image.new("RGBA", (w, 6), line)
            ImageDraw.Draw(im).rectangle((0, 1, w - 1, 4), fill=color)
            if name == "full":
                ImageDraw.Draw(im).rectangle((0, 4, w - 1, 4), fill=SHADE)
            add(f, f"head_{name}_{w}", im, 71)
        tick = Image.new("RGBA", (1, 6), line)
        ImageDraw.Draw(tick).rectangle((0, 3, 0, 4), fill=color)
        if name == "full":
            tick.putpixel((0, 4), SHADE)
        add(f, f"head_{name}_tick", tick, 71)

    # ---- 몬스터 머리 위 체력바. 테두리까지 36x6(1:6)인 직사각형. 빨강은 체력, 주황은 방금 잃은 체력, 검정은 빈 칸 ----
    f = "mob_bar"
    add(f, "mob_cap", Image.new("RGBA", (1, 6), line), 71)
    for name, color, low in (("hp", red, SHADE), ("lost", (240, 138, 40, 255), (186, 84, 36, 255)), ("empty", (20, 17, 22, 255), (20, 17, 22, 255))):
        for w in (1, 2, 4, 8, 16, 32):
            im = Image.new("RGBA", (w, 6), line)
            d = ImageDraw.Draw(im)
            d.rectangle((0, 1, w - 1, 4), fill=color)
            d.rectangle((0, 4, w - 1, 4), fill=low)
            add(f, f"mob_{name}_{w}", im, 71)

    # ---- 결투 전 컷씬(engine/Versus). 자리와 움직임은 셰이더가 정한다 ----
    f = "hud_cut"
    add(f, "cut_back", Image.new("RGBA", (8, 8), WHITE), 65)
    fonts[f][-1].update(height=DANGER_SIZE, ascent=DANGER_SIZE // 2)
    glyphs["cut_back"] = (glyphs["cut_back"][0], DANGER_SIZE)
    add(f, "cut_vs", versus(), 65)

    # ---- 스킬 ----
    f = "hud_skill"
    for p in sorted((icons / "skill").glob("*.png")):
        add(f, f"skill_{p.stem}", Image.open(p), 32)
    add(f, "sweep24", canvas(24, 24, 24), 32)
    lifted(f, "sweep24", 14)  # 뒤에 있는 주무기의 스킬
    add(f, "skill_frame", cut(border(28, 28, (0, 0, 0, 0), INK, WHITE)), 34)
    add(f, "skill_shade", Image.new("RGBA", (24, 24), (6, 7, 14, 120)), 32)
    add(f, "flash", canvas(40, 40, 40), 40)
    for p in sorted((icons / "key").glob("*.png")):
        add(f, f"key_{p.stem}", Image.open(p), 16)
    for c in "0123456789.":
        add(f, "sec_" + ("dot" if c == "." else c), outlined(dots(ttf, c)), 25)

    (DT / "font").mkdir(parents=True, exist_ok=True)
    for name, providers in fonts.items():
        (DT / f"font/{name}.json").write_text(json.dumps({"providers": providers}, separators=(",", ":")) + "\n", encoding="utf-8")
    advances = {"\uf820": 0.5, "\uf821": -0.5}
    for i in range(14):
        advances[chr(0xF800 + i)] = 1 << i
        advances[chr(0xF810 + i)] = -(1 << i)
    (DT / "font/hud_space.json").write_text(json.dumps({"providers": [{"type": "space", "advances": advances}]}) + "\n", encoding="utf-8")
    out = ROOT / "plugin/src/main/resources/hud_glyphs.properties"
    out.write_text("# gen_hud.py가 만든다. 이름=글자 번호,폭\n" + "".join(f"{k}={c:x},{w}\n" for k, (c, w) in glyphs.items()), encoding="utf-8")

    # ---- 바닐라 하트, 허기, 경험치 등을 투명하게 ----
    for line in (HERE / "hud/vanilla_hidden.txt").read_text().split():
        name, size = line.split(":")
        w, h = map(int, size.split("x"))
        p = HUD_SPRITES / name
        p.parent.mkdir(parents=True, exist_ok=True)
        Image.new("RGBA", (w, h)).save(p, optimize=True)
    print(f"글자 {len(glyphs)}개")


if __name__ == "__main__":
    main()
