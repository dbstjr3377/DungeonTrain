#!/usr/bin/env python3
"""낀 장신구를 플레이어 몸에 보이게 하는 그림과 모델을 만든다. engine/Worn이 쓴다.

    python3 plugin/tools/gen_worn.py

plugin/models/*.txt의 모양과 색, 그리고 장신구 모델만 보고 만든다. 장신구를 더하면 다시 돌리면 되고 따로 그릴 것은 없다.
전부 바닐라 갑옷으로 그려서 팔다리와 몸을 그대로 따라 움직인다. 머리에 쓰는 것은 3D 모델을 머리 칸에 씌운다.
갑옷 한 칸에는 그림을 하나만 넣을 수 있어서, 모든 그림을 한 장(worn_atlas)에 모아 두고 아이템의 염색 색에 담긴 번호를 보고
core/entity.fsh가 겹쳐 그린다. 번호를 담는 법은 engine/Worn과 셰이더에 똑같이 적혀 있다.
"""
import json
import random
from pathlib import Path

from PIL import Image

from gen_hud_icons import accessory, shoot
from gen_models import view

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
DT = ROOT / "resourcepack/assets/dungeontrain"
OUT = ROOT / "plugin/src/main/resources/worn.properties"

ZONES = {"armor": "BODY", "vest": "BODY", "gloves": "HANDS", "bracelet": "HANDS", "ring": "HANDS", "boots": "FEET", "belt": "WAIST",
         "helmet": "HEAD", "mask": "HEAD", "earring": "HEAD", "cape": "BACK", "shield": "BACK", "fork": "BACK",
         "amulet": "NECK", "necklace": "NECK", "heart": "NECK", "fang": "NECK", "eye": "NECK", "crystal": "NECK",
         "feather": "SHOULDER", "skull": "SHOULDER", "bell": "SHOULDER",
         "orb": "HIP", "potion": "HIP", "lantern": "HIP", "cube": "HIP", "dice": "HIP", "coin": "HIP", "book": "HIP"}
# 재질. 여기 없으면 갑옷은 판금, 조끼는 천
STYLE = {"chain_vest": "chain", "warden_mail": "chain", "scale_mail": "scale", "dragonscale_armor": "scale", "bone_armor": "bone",
         "wooden_pauldrons": "wood", "spiked_armor": "spike", "guardian_tabard": "tabard", "runic_armor": "rune", "patched_armor": "patch",
         "furlined_armor": "fur", "leather_armor": "leather", "iron_greaves": "plate"}
CELL, COLS, ROWS = (128, 64), 16, 16  # 갑옷 그림 한 장(64x32)을 두 배로 키운 칸
# 부위별 첫 칸. 0번은 없음이라 첫 칸은 비어 있다. 셰이더의 값과 같다
BASE = {"BODY": 0, "HANDS": 32, "NECK": 64, "BACK": 96, "SHOULDER": 112, "LEGS": 128, "WAIST": 160, "HIP": 168, "FEET": 200}
LIMIT = {"BODY": 32, "HANDS": 32, "NECK": 32, "BACK": 16, "SHOULDER": 16, "WAIST": 8, "HIP": 32, "FEET": 16}


def rgb(c):
    c = c.lstrip("#")
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))


def shade(c, k):
    return tuple(max(0, min(255, round(v * k if k <= 1 else v + (255 - v) * (k - 1)))) for v in c)


class Skin:
    """갑옷 그림. 부위마다 네 옆면을 한 줄로 이은 좌표(u, 위에서 v)로 칠한다."""
    # 부위: (옆면 시작 x, 한 바퀴 폭, 윗면 x, 아랫면 x, 윗면 폭)
    PARTS = {"body": (16, 24, 20, 28, 8), "arm": (40, 16, 44, 48, 4), "leg": (0, 16, 4, 8, 4)}

    def __init__(self):
        self.im = Image.new("RGBA", (64, 32))
        self.px = self.im.load()

    def side(self, part, rows, paint):
        x0, w, *_ = self.PARTS[part]
        for v in rows:
            for u in range(w):
                c = paint(u, v)
                if c:
                    self.px[x0 + u, 20 + v] = tuple(c) + (255,)

    def cap(self, part, color, bottom=False):
        _, _, top, bot, w = self.PARTS[part]
        for x in range(w):
            for y in range(4):
                self.px[(bot if bottom else top) + x, 16 + y] = tuple(color) + (255,)


def texture(style, c1, c2, c3, seed):
    """재질 무늬. 앞면 가운데는 u가 4~11인 몸통 앞이다."""
    r = random.Random(seed)
    noise = {(u, v): r.random() for u in range(24) for v in range(12)}

    def f(u, v):
        n = noise[u % 24, v % 12]
        if style == "chain":  # 사슬 고리
            return c3 if (u + v) % 2 == 0 and v % 2 == 0 else c1 if (u + v) % 2 == 0 else shade(c2, 0.75)
        if style == "scale":  # 비늘
            k = (u + (v // 2) % 2 * 2) % 4
            return shade(c1, 1.25) if v % 2 == 0 and k in (1, 2) else c2 if k in (0, 3) and v % 2 else c1
        if style == "bone":  # 갈비뼈
            return c1 if v % 3 != 2 and not (4 <= u <= 11 and u in (7, 8) and v % 3 == 1) else shade(c3, 0.7)
        if style == "wood":
            return shade(c1, 0.85 + 0.3 * n) if u % 4 else c2
        if style == "fur":
            return shade(c1, 0.8 + 0.45 * n)
        if style in ("leather", "cloth", "patch", "tabard"):
            if style == "patch" and (u // 4 + v // 4) % 3 == 0:
                return shade(c3, 0.8 + 0.2 * n)
            return shade(c1, 0.9 + 0.12 * n)
        if v % 4 == 3:  # 판금 이음매
            return tuple(round(a * 0.65 + b * 0.35) for a, b in zip(c1, c2))
        return shade(c1, 1.3) if v % 4 == 0 else c1 if n > 0.12 else shade(c1, 0.92)
    return f


def body(item, shape, style, c1, c2, c3):
    """(상체 그림, 다리 그림이나 None). 상체 아래 두 줄은 벨트가 보이게 비워 둔다."""
    top, legs = Skin(), None
    pat = texture(style, c1, c2, c3, item)
    vest = shape == "vest"

    def torso(u, v):
        front = 4 <= u <= 11
        if v == 0 and 6 <= u <= 9:  # 목 트임
            return None
        if style == "wood" and v > 3:  # 견갑은 어깨와 멜빵뿐
            return c2 if u in (5, 10, 17, 22) else None
        if vest and front and u in (7, 8):  # 앞이 트이고 단추가 있다
            return c3 if v % 3 == 1 and u == 8 else shade(c2, 0.8)
        if v in (1, 9) and not front or v == 9:
            return c2
        if not vest and front and style in ("plate", "rune", "spike", "tabard") and abs(u - 7.5) + abs(v - 4.5) < 2.6:  # 가슴 문양
            return c3
        if style == "tabard" and u in (5, 6, 9, 10):
            return shade(c1, 1.15)
        if style == "rune" and (u * 7 + v * 3) % 11 == 0:
            return shade(c3, 1.3)
        if style == "spike" and u % 4 == 1 and v % 4 == 1:
            return shade(c3, 1.3)
        return pat(u, v)
    top.side("body", range(0, 10), torso)
    top.cap("body", c2)

    if vest:
        top.side("arm", range(0, 2), lambda u, v: c2 if v == 1 else pat(u, v))
        top.cap("arm", c1)
        if style == "fur":
            top.side("arm", range(0, 3), lambda u, v: shade(c2, 0.9 + 0.3 * ((u * 5 + v) % 3) / 2))
        return top.im, None
    long = 10 if style == "chain" else 5  # 사슬은 소매까지, 나머지는 어깨받이
    top.side("arm", range(0, long), lambda u, v: c2 if v == long - 1 else shade(c3, 1.2) if style == "spike" and u % 4 == 1 and v == 1 else pat(u, v))
    top.cap("arm", shade(c1, 1.15))
    if style != "wood":
        legs = Skin()
        low = 9 if style in ("plate", "scale", "rune", "spike") else 6
        legs.side("body", range(8, 12), lambda u, v: pat(u, v))
        legs.side("leg", range(0, low), lambda u, v: c2 if v == low - 1 else pat(u, v + 1))
        legs = legs.im
    return top.im, legs


def boots(item, style, c1, c2, c3):
    s = Skin()
    high = 4 if style == "plate" else 7
    s.side("leg", range(high, 12), lambda u, v: c2 if v == high or v == 11 else c3 if v == high + 2 and 4 <= u <= 7 else shade(c1, 1.12 if u % 4 == 1 else 1))
    s.cap("leg", c2, bottom=True)
    return s.im


def hands(kind, c1, c2, c3):
    s = Skin()
    if kind == "gloves":
        s.side("arm", range(7, 12), lambda u, v: c2 if v == 7 else shade(c1, 1.15) if v == 8 else c3 if v == 9 and u in (1, 2) else shade(c1, 0.82) if u % 4 == 3 else c1)
        s.cap("arm", shade(c1, 0.85), bottom=True)
    elif kind == "bracelet":
        s.side("arm", range(8, 11), lambda u, v: c2 if v == 10 else c3 if u % 4 in (1, 2) and v == 9 else shade(c1, 1.15) if v == 8 else c1)
    else:
        s.side("arm", range(10, 11), lambda u, v: c3 if u % 4 == 1 else c1)
    return s.im


def belt(c1, c2, c3):
    s = Skin()
    s.side("body", range(10, 12), lambda u, v: c3 if u in (7, 8) else c2 if u in (6, 9) else c1 if v == 10 else shade(c1, 0.75))
    return s.im


def cape(c1, c2, c3, seed):
    """겉날개 그림. 날개 하나가 (22, 0)부터 10x20x2 상자이고 양쪽이 같은 그림을 뒤집어 쓴다."""
    im = Image.new("RGBA", (64, 32))
    px, r = im.load(), random.Random(seed)
    for x in range(22, 46):
        for y in range(0, 22):
            if y < 2 and not 24 <= x < 44:
                continue
            c = c2 if y in (0, 1, 2, 20, 21) else shade(c1, (0.86 if (x - 24) % 5 == 4 else 1) * r.uniform(0.94, 1.04))
            px[x, y] = tuple(c if not (y in (4, 5) and x in (32, 33, 36, 37)) else c3) + (255,)
    return im


def stick(item, part, u, v, size, turn=None):
    """장신구 모델을 찍어 부위 위에 붙인다. u, v는 두 배로 키운 그림에서 왼쪽 위 자리."""
    im = Image.new("RGBA", CELL)
    shot = shoot(item, lambda c: view(turn or [0, 0, 0], c), size)
    x0 = Skin.PARTS[part][0] * 2
    im.alpha_composite(shot, (x0 + u - 1, 40 + v - 1))
    return im


def worn_head(item, shape):
    """머리에 씌운 각도. 모델 한 칸은 머리 도트의 0.625배로 그려진다(머리는 8도트)."""
    if shape == "helmet":
        d = {"rotation": [0, 180, 0], "translation": [0, 2.4, 0], "scale": [1.42] * 3}
    elif shape == "mask":
        d = {"rotation": [0, 180, 0], "translation": [0, 0.4, -7.2], "scale": [1.02, 1.0, 0.8]}
    else:  # 귀걸이. 두 짝을 줄여서 양쪽 귀 옆으로 옮긴다
        m = json.loads((DT / f"models/item/{item}.json").read_text("utf-8"))

        def move(q, side):
            return [round(8 + side * 7.6 + (q[0] - 8 - side * 4) * 0.35, 3), round(8 + (q[1] - 14) * 0.55, 3), round(8 + (q[2] - 8) * 0.55, 3)]

        for e in m["elements"]:
            side = 1 if e["from"][0] + e["to"][0] > 16 else -1
            e["from"], e["to"] = move(e["from"], side), move(e["to"], side)
            if "rotation" in e:
                e["rotation"]["origin"] = move(e["rotation"]["origin"], side)
        return {**m, "display": {"head": {}}}
    return {"parent": f"dungeontrain:item/{item}", "display": {"head": d}}


def main():
    eq, tex = DT / "equipment", DT / "textures/entity/equipment"
    for old in list(eq.glob("worn*.json")) + list(tex.glob("*/worn*.png")) + list(DT.glob("items/*_worn.json")) + list(DT.glob("models/item/*_worn.json")):
        old.unlink()
    items = {}
    for f in sorted((ROOT / "plugin/models").glob("*.txt")):
        if f.stem in ("weapons", "offhand"):
            continue
        for line in f.read_text("utf-8").splitlines():
            if line.strip() and not line.startswith("#"):
                p = line.split("|")
                items[p[0]] = (p[1], *map(rgb, p[2:5]))
    missing = {s for s, *_ in items.values()} - set(ZONES)
    assert not missing, f"부위를 정하지 않은 모양: {missing}"

    atlas, wings = Image.new("RGBA", (CELL[0] * COLS, CELL[1] * ROWS)), Image.new("RGBA", (CELL[0] * COLS, CELL[1]))

    def put(cell, im):
        if im.size != CELL:
            im = im.resize(CELL, Image.NEAREST)
        atlas.paste(im, (cell % COLS * CELL[0], cell // COLS * CELL[1]))

    used, lines = {}, []
    for item, (shape, c1, c2, c3) in items.items():
        zone, style = ZONES[shape], STYLE.get(item, "plate" if shape == "armor" else "cloth")
        n = 0
        if zone == "HEAD":
            (DT / f"models/item/{item}_worn.json").write_text(json.dumps(worn_head(item, shape)) + "\n")
            (DT / f"items/{item}_worn.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": f"dungeontrain:item/{item}_worn"}}) + "\n")
            lines.append(f"{item}={zone},0")
            continue
        else:
            n = used[zone] = used.get(zone, 0) + 1
            assert n < LIMIT[zone], f"{zone} 부위가 너무 많다. 번호 비트를 늘려야 한다"
            cell = BASE[zone] + n
        if zone == "BODY":
            top, legs = body(item, shape, style, c1, c2, c3)
            put(cell, top)
            if legs:
                put(BASE["LEGS"] + n, legs)
        elif zone == "FEET":
            put(cell, boots(item, style if item in STYLE else "cloth", c1, c2, c3))
        elif zone == "HANDS":
            put(cell, hands(shape, c1, c2, c3))
        elif zone == "WAIST":
            put(cell, belt(c1, c2, c3))
        elif zone == "NECK":
            im = stick(item, "body", 11, 3, 10)  # 앞가슴 가운데
            if shape != "necklace":  # 줄
                for k in range(4):
                    for x in (10 + k, 21 - k):
                        im.putpixel((32 + x, 40 + k), tuple(shade(c2, 0.9)) + (255,))
            put(cell, im)
        elif zone == "SHOULDER":
            put(cell, stick(item, "arm", 0, 0, 8, [0, 0, 0]))  # 팔 바깥쪽 위
        elif zone == "HIP":
            put(cell, stick(item, "leg", 0, 1, 8, [10, -20, 0]))  # 다리 바깥쪽 위
        elif shape == "cape":
            wings.paste(cape(c1, c2, c3, item).resize(CELL, Image.NEAREST), (n * CELL[0], 0))
        else:
            put(cell, stick(item, "body", 33, 3, 14))  # 등 가운데
        lines.append(f"{item}={zone},{n}")
    for d in ("humanoid", "humanoid_leggings"):
        (tex / d).mkdir(parents=True, exist_ok=True)
        atlas.save(tex / d / "worn_atlas.png", optimize=True)
    (tex / "wings").mkdir(parents=True, exist_ok=True)
    wings.save(tex / "wings/worn_atlas.png", optimize=True)
    layer = [{"texture": "dungeontrain:worn_atlas", "dyeable": {"color_when_undyed": -1}}]
    (eq / "worn.json").write_text(json.dumps({"layers": {"humanoid": layer, "humanoid_leggings": layer, "wings": layer}}) + "\n")
    OUT.write_text("# gen_worn.py가 만든다. id=부위,부위 안의 번호\n" + "\n".join(lines) + "\n", "utf-8")
    print(f"장신구 {len(items)}개: " + ", ".join(f"{z} {n}" for z, n in used.items()))
    return atlas


if __name__ == "__main__":
    main()
