#!/usr/bin/env python3
"""낀 장신구의 3D 모델을 플레이어 몸에 붙이는 데이터를 만든다. engine/Worn과 core/entity 셰이더가 쓴다.

    python3 plugin/tools/gen_worn.py

아이템 모델(models/item/<id>.json)의 상자를 그대로 읽어 몸 부위 좌표로 옮기고 worn_models.png에 숫자로 적는다. 셰이더가 바닐라 갑옷이
그려질 자리에서 몸의 위치와 방향을 알아내, 이 상자들을 진짜 입체로 그린다. 그래서 팔다리를 그대로 따라 움직인다.
머리에 쓰는 것은 바닐라가 머리에 모델을 씌워 준다.
모션이 있는 무기로 움직이는 동안에는 몸이 아이템 디스플레이(engine/Puppet)라서, 같은 자리에 놓을 모델을 items/worn에 따로 만든다. 모델을 고치거나 장신구를 더하면 다시 돌리면 된다.

부위 좌표(도트): 몸통은 목 가운데가 원점이고 x 오른쪽, y 위, z 앞. 팔다리는 가운데가 원점이고 x가 바깥쪽이다.
"""
import json
import math
import shutil
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
DT = ROOT / "resourcepack/assets/dungeontrain"
OUT = ROOT / "plugin/src/main/resources/worn.properties"
WIDTH, LEAF = 512, 4  # LEAF: 한 묶음에 든 큐브 수
BASE = {z: i * 32 for i, z in enumerate(("BODY", "NECK", "HANDS", "BACK", "WAIST", "HIP", "SHOULDER", "FEET"))}

LIMIT = {"WAIST": 16, "SHOULDER": 16}
FLASH = ("ffffff", "ff9136", "63d64b", "c4202f", "8c86ff", "7cd9ff")  # 피격 깜빡임 색. engine/DamageTextStyle, 셰이더와 같다

# 아이템의 앞(z+)이 몸의 어느 쪽을 보는지. 아이템 x, y, z가 몸 좌표에서 갖는 방향
FRONT = ((-1, 0, 0), (0, 1, 0), (0, 0, 1))
BACK = ((1, 0, 0), (0, 1, 0), (0, 0, -1))
SIDE = ((0, 0, 1), (0, 1, 0), (1, 0, 0))
# 모양: (부위, 방향, 크기, 놓을 자리). 크기는 배율이고, [가로, 높이, 두께] 배율로도 쓴다. "wrap"이면 모델 높이를 몸통에 맞춘다
SHAPES = {
    "armor": ("BODY", FRONT, "wrap", (0, -6.0, 0)), "vest": ("BODY", FRONT, "wrap", (0, -6.0, 0)),
    "belt": ("WAIST", FRONT, 0.66, (0, -10.8, 0)),
    "amulet": ("NECK", FRONT, 0.5, (0, -4.0, 2.9)), "necklace": ("NECK", FRONT, 0.55, (0, -3.6, 2.8)),
    "heart": ("NECK", FRONT, 0.36, (0, -4.2, 2.9)), "fang": ("NECK", FRONT, 0.36, (0, -4.2, 2.9)),
    "eye": ("NECK", FRONT, 0.36, (0, -4.2, 2.6)), "crystal": ("NECK", FRONT, 0.36, (0, -4.2, 2.9)),
    "cape": ("BACK", FRONT, "coat", (0, 0.9, -0.3)), "shield": ("BACK", BACK, 0.75, (0, -6.0, -3.2)),
    "fork": ("BACK", BACK, 0.62, (0, -6.0, -3.0)),
    "feather": ("SHOULDER", FRONT, 0.45, (4.6, 2.6, -0.5)), "skull": ("SHOULDER", FRONT, 0.36, (5.2, 2.0, 0)),
    "bell": ("SHOULDER", FRONT, 0.32, (5.2, 2.5, 0)),
    **{s: ("HIP", SIDE, k, (2.9, 4.0, 0)) for s, k in {"orb": .32, "potion": .32, "lantern": .36, "cube": .3, "dice": .3, "coin": .3, "book": .36}.items()},
    "gloves": ("HANDS", SIDE, 0.0, (0, 0, 0)), "bracelet": ("HANDS", SIDE, 0.42, (0, -2.6, 0)), "ring": ("HANDS", SIDE, 0.24, (1.8, -4.8, 0)),
    "boots": ("FEET", FRONT, 0.0, (0, 0, 0)),
    "helmet": ("HEAD",), "mask": ("HEAD",), "earring": ("HEAD",),
}

# 자동 배치가 안 맞는 것만 따로. 형식은 SHAPES와 같다
ITEMS = {"chestplate": ("BODY", BACK, 0.8, (0, -5.75, 1.84)),  # 앞이 북쪽인 모델
         "giant_fork": ("BACK", ((0, 0, -1), (0, 1, 0), (-1, 0, 0)), 0.46, (0.6, -5.0, -3.0))}  # 무기처럼 옆으로 누운 모델
HEADS = {"gold_crown": [0, -5.5, 0], "winter_queen_crown": [0, 11, 0], "thunderhead_crown": [0, 7, 0]}  # 머리에 쓰는 것의 자리를 더 옮길 만큼


def matmul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def axis(name, deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return {"x": [[1, 0, 0], [0, c, -s], [0, s, c]], "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]], "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[name]


def quat(m):
    """회전 행렬 -> (x, y, z, w)."""
    t = m[0][0] + m[1][1] + m[2][2]
    if t > 0:
        s = math.sqrt(t + 1) * 2
        return (m[2][1] - m[1][2]) / s, (m[0][2] - m[2][0]) / s, (m[1][0] - m[0][1]) / s, s / 4
    i = max(range(3), key=lambda k: m[k][k])
    j, k = (i + 1) % 3, (i + 2) % 3
    s = math.sqrt(max(0, 1 + m[i][i] - m[j][j] - m[k][k])) * 2
    q = [0, 0, 0, (m[k][j] - m[j][k]) / s]
    q[i], q[j], q[k] = s / 4, (m[j][i] + m[i][j]) / s, (m[k][i] + m[i][k]) / s
    return tuple(q)


PNG = {}
FACES = ("east", "west", "up", "down", "south", "north")


def texture(model, face):
    ref = face["texture"]
    while ref.startswith("#"):
        ref = model["textures"][ref[1:]]
    ns, path = ref.split(":")
    if ref not in PNG:
        PNG[ref] = Image.open(ROOT / f"resourcepack/assets/{ns}/textures/{path}.png").convert("RGBA")
    return ref


def flat(ref, uv):
    """무늬가 한 색이면 그 색."""
    im = PNG[ref]
    (x0, x1), (y0, y1) = (sorted((uv[i] * n / 16, uv[i + 2] * n / 16)) for i, n in enumerate(im.size))
    seen = {im.getpixel((x, y)) for x in range(int(x0), max(int(x0) + 1, math.ceil(x1 - 1e-6))) for y in range(int(y0), max(int(y0) + 1, math.ceil(y1 - 1e-6)))}
    return seen.pop()[:3] if len(seen) == 1 and next(iter(seen))[3] == 255 else None


def load(item):
    """모델의 큐브들: (중심, 반 크기, 회전 행렬, 칠). 중심은 모델 가운데가 원점. 칠은 색 하나이거나 (텍스처, 면마다 uv와 회전)."""
    m, out = json.loads((DT / f"models/item/{item}.json").read_text("utf-8")), []
    for e in m["elements"]:
        c, h, r = [(a + b) / 2 for a, b in zip(e["from"], e["to"])], [abs(b - a) / 2 for a, b in zip(e["from"], e["to"])], axis("x", 0)
        if "rotation" in e:
            q = e["rotation"]
            r, o = axis(q["axis"], q["angle"]), q["origin"]
            c = [o[i] + sum(r[i][k] * (c[k] - o[k]) for k in range(3)) for i in range(3)]
        faces = {f: (texture(m, v), v.get("uv", [0, 0, 16, 16]), v.get("rotation", 0) // 90) for f, v in e["faces"].items()}
        colors = {flat(t, uv) for t, uv, _ in faces.values()}
        ref = next(iter(faces.values()))[0]
        paint = colors.pop() if len(colors) == 1 and None not in colors else (ref, [faces.get(f, (ref, [0, 0, 0, 0], 0))[1:] for f in FACES])
        out.append(([v - 8 for v in c], h, r, paint))
    return out


def place(item, shape):
    zone, basis, size, pos = ITEMS.get(item) or SHAPES[shape]
    boxes = load(item)
    if size == "wrap":
        lo, hi = bounds(boxes)
        k, mid = [12.4 / (hi[1] - lo[1])] * 3, [(a + b) / 2 for a, b in zip(lo, hi)]
    elif size == "coat":  # 어깨에서 늘어뜨려 몸을 감싼다
        lo, hi = bounds(boxes)
        k, mid = [13 / (hi[0] - lo[0]), 18 / (hi[1] - lo[1]), 7.8 / (hi[2] - lo[2])], [(lo[0] + hi[0]) / 2, hi[1], (lo[2] + hi[2]) / 2]
    elif size == 0:  # 장갑, 신발: fit()에서 따로
        boxes, *how = fit(boxes, shape)
        return zone, [put(b, *how) for b in boxes], how
    else:
        k, mid = size if isinstance(size, list) else [size] * 3, [0, 0, 0]
    return zone, [put(b, basis, k, mid, pos) for b in boxes], (basis, k, mid, pos)


def put(b, basis, k, mid, pos):
    c, h, r, col = b
    c = [(c[i] - mid[i]) * k[i] for i in range(3)]
    straight = r == axis("x", 0)
    g = (k[0] * k[1] * k[2]) ** (1 / 3)
    h = [h[i] * (k[i] if straight else g) for i in range(3)]
    p = [[basis[j][i] for j in range(3)] for i in range(3)]
    return [sum(p[i][j] * c[j] for j in range(3)) + pos[i] for i in range(3)], h, matmul(p, r), col


def fit(boxes, shape):
    """장갑은 전체를 손 굵기에 맞춘다. 신발은 한 짝만 골라 다리 굵기에 맞추고 뒤꿈치를 다리 뒤에 맞춘다."""
    if shape == "boots":
        pair = any(b[0][0] < -1.5 for b in boxes) and any(b[0][0] > 1.5 for b in boxes)
        one = [b for b in boxes if b[0][0] > 0.5] if pair else boxes
        lo, hi = bounds(one)
        k = [5.4 / (hi[0] - lo[0]), 7.0 / (hi[1] - lo[1]), min(7.4 / (hi[2] - lo[2]), 1.0)]
        return one, FRONT, k, [(lo[0] + hi[0]) / 2, lo[1], lo[2]], (0, -6.1, -2.8)
    lo = [min(b[0][i] - b[1][i] for b in boxes) for i in range(3)]
    hi = [max(b[0][i] + b[1][i] for b in boxes) for i in range(3)]
    mid = [(a + b) / 2 for a, b in zip(lo, hi)]
    want, pos, basis = (5.2, 6.2, 5.4), (0, -3.3, 0), SIDE
    return boxes, basis, [want[i] / (hi[i] - lo[i]) for i in range(3)], mid, pos


def bounds(boxes):
    lo, hi = [1e9] * 3, [-1e9] * 3
    for c, h, r, _ in boxes:
        for i in range(3):
            e = sum(abs(r[i][j]) * h[j] for j in range(3))
            lo[i], hi[i] = min(lo[i], c[i] - e), max(hi[i], c[i] + e)
    return lo, hi


def pair(vals, unit):
    """값 셋을 점 두 개(상위, 하위 바이트)로."""
    n = [max(0, min(65535, round((v + unit) / (2 * unit) * 65535))) for v in vals]
    return [tuple(v >> 8 for v in n), tuple(v & 255 for v in n)]


def cube(box, images):
    c, h, r, paint = box
    det = sum(r[0][i] * (r[1][(i + 1) % 3] * r[2][(i + 2) % 3] - r[1][(i + 2) % 3] * r[2][(i + 1) % 3]) for i in range(3))
    if det < 0:  # 거울처럼 뒤집힌 회전은 쿼터니언으로 못 적는다. 큐브의 x축을 뒤집고 무늬도 맞춘다
        r = [[-v[0], v[1], v[2]] for v in r]
        if len(paint) == 2:
            f = [([u[0], u[3], u[2], u[1]] if k % 2 else [u[2], u[1], u[0], u[3]], k) for u, k in paint[1]]
            paint = (paint[0], [f[1], f[0], *f[2:]])
    q = quat(r)
    w = max(0, min(65535, round((q[3] + 1) / 2 * 65535)))
    out = pair(c, 32) + pair(h, 32) + pair(q[:3], 1) + [(w >> 8, w & 255, 0)]
    if len(paint) == 3:
        return [(0, 0, 9), *out, paint]
    at, (tw, th) = images[paint[0]], PNG[paint[0]].size
    out += [(at >> 16, at >> 8 & 255, at & 255), (tw, th, 0)]
    for uv, k in paint[1]:
        b = [max(0, min(255, round(v / 16 * 255))) for v in uv]
        out += [(b[0], b[1], k), (b[2], b[3], 0)]
    return [(1, 0, len(out) + 1), *out]


def encode(boxes, images):
    """묶음 나무를 한 줄로 편다. 묶음은 (2, 전체 길이), 중심, 반 크기 뒤에 내용이 이어진다. 큐브 위치가 비슷한 것끼리 반씩 나눈다."""
    lo, hi = bounds(boxes)
    if len(boxes) <= LEAF:
        inside = [t for b in boxes for t in cube(b, images)]
    else:
        a = max(range(3), key=lambda i: max(b[0][i] for b in boxes) - min(b[0][i] for b in boxes))
        s, k = sorted(boxes, key=lambda b: b[0][a]), len(boxes) // 2
        inside = encode(s[:k], images) + encode(s[k:], images)
    n = len(inside) + 5
    return [(2, n >> 8, n & 255), *pair([(a + b) / 2 for a, b in zip(lo, hi)], 32), *pair([(b - a) / 2 + 0.002 for a, b in zip(lo, hi)], 32), *inside]


def pack(models):
    """전부를 한 장에 담는다. 0줄은 표시, 1줄과 2줄은 번호마다 시작과 끝, 그 뒤로 텍스처와 모델."""
    px, images = [(0, 0, 0, 255)] * (WIDTH * 3), {}
    px[0] = (215, 90, 17, 255)
    for ref in sorted({b[3][0] for m in models.values() for b in m if len(b[3]) == 2}):
        assert max(PNG[ref].size) < 256, f"{ref}: 텍스처는 가로세로 255까지"
        images[ref] = len(px)
        px += list(PNG[ref].getdata())
    for n, boxes in models.items():
        start = len(px)
        px += [(*map(int, t), 255) for t in encode(boxes, images)]
        for row, v in ((1, start), (2, len(px))):
            px[WIDTH * row + n] = (v >> 16, v >> 8 & 255, v & 255, 255)
    rows = -(-len(px) // WIDTH)
    im = Image.new("RGBA", (WIDTH, rows), (0, 0, 0, 255))
    im.putdata(px + [(0, 0, 0, 255)] * (rows * WIDTH - len(px)))
    return im


def worn_head(item, shape):
    """머리에 씌운 각도. 모델 한 칸은 머리 도트의 0.625배로 그려진다(머리는 8도트)."""
    if "head" in json.loads((DT / f"models/item/{item}.json").read_text("utf-8")).get("display", {}):
        return {"parent": f"dungeontrain:item/{item}", "display": {"head": {"translation": HEADS.get(item, [0, 0, 0])}}}  # 아트가 쓴 모습까지 잡아 둔 모델
    if shape == "helmet":
        d = {"rotation": [0, 180, 0], "translation": [a + b for a, b in zip([0, 2.4, 0], HEADS.get(item, [0, 0, 0]))], "scale": [1.42] * 3}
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


# 부위가 모션용 몸의 어느 뼈인지와, 부위 좌표의 원점이 그 뼈에서 떨어진 높이(도트)
BONES = {"BODY": ("chest", 12), "NECK": ("chest", 12), "BACK": ("chest", 12), "WAIST": ("chest", 12), "SHOULDER": ("chest", 12),
         "HIP": ("leg_r", -6), "HANDS": ("fore", 0), "FEET": ("shin", 0), "HEAD": ("head", 4)}


def puppet_model(item, name, elements, parent=None, mirror=False):
    """모션용 몸에 다는 모델. 깜빡일 때는 같은 모양을 받은 색 하나로 칠한다. mirror면 왼쪽 짝이 되게 뒤집는다."""
    m = json.loads((DT / f"models/item/{item}.json").read_text("utf-8"))
    out = []
    for e in json.loads(json.dumps(elements)):
        if mirror:
            e["from"][0], e["to"][0] = 16 - e["to"][0], 16 - e["from"][0]
            f = e["faces"]
            for v in f.values():
                u = v["uv"]
                v["uv"] = [u[0], u[3], u[2], u[1]] if v.get("rotation", 0) % 180 else [u[2], u[1], u[0], u[3]]
            e["faces"] = {{"east": "west", "west": "east"}.get(k, k): v for k, v in f.items()}
            if "rotation" in e:
                r = e["rotation"]
                r["origin"][0] = 16 - r["origin"][0]
                r["angle"] *= 1 if r["axis"] == "x" else -1
        out.append(e)
    white = [{**e, "faces": {k: {"uv": [0, 0, 16, 16], "texture": "#flash", "tintindex": 0} for k in e["faces"]}} for e in out]
    head = {"parent": parent} if parent else {}
    tex = "dungeontrain:item/body/white"
    for suffix, body in (("", {**head, "textures": m["textures"], "elements": out}), ("_flash", {**head, "textures": {"flash": tex, "particle": tex}, "elements": white})):
        (DT / f"models/item/worn/{name}{suffix}.json").write_text(json.dumps(body, separators=(",", ":")) + "\n")
    model = {"type": "minecraft:model", "model": f"dungeontrain:item/worn/{name}"}
    tint = {"type": "minecraft:custom_model_data", "index": 0, "default": 16777215}
    (DT / f"items/worn/{name}.json").write_text(json.dumps({"model": {
        "type": "minecraft:condition", "property": "minecraft:has_component", "component": "minecraft:custom_model_data",
        "on_true": {**model, "model": model["model"] + "_flash", "tints": [tint]}, "on_false": model}}) + "\n")


def puppet(item, zone, how):
    """모션용 몸에 달 것들을 적은 글: 뼈, 모델, 자리 3(블록), 방향 4, 크기 3."""
    bone, up = BONES[zone]
    if zone == "HEAD":
        m = json.loads((DT / f"models/item/{item}_worn.json").read_text("utf-8"))
        elements = m.get("elements") or json.loads((DT / f"models/item/{item}.json").read_text("utf-8"))["elements"]
        puppet_model(item, item, elements, f"dungeontrain:item/{item}_worn")
        return f"{bone},{item},0,{up / 16},0,0,0,0,1,0.625,0.625,0.625"
    basis, k, mid, pos = how
    elements = json.loads((DT / f"models/item/{item}.json").read_text("utf-8"))["elements"]
    if zone == "FEET" and len(fit(load(item), "boots")[0]) < len(elements):  # 한 짝만
        elements = [e for e, b in zip(elements, load(item)) if b[0][0] > 0.5]
    out = []
    for side in ("r", "l") if zone in ("HANDS", "FEET") else ("",):
        flip = -1 if side == "l" else 1
        to = (flip, 1, -1)  # 몸 좌표(앞이 +z, 팔다리는 x가 바깥쪽) -> 뼈 좌표(앞이 -z, 오른쪽이 +x)
        at = [(pos[i] - sum(basis[j][i] * k[j] * mid[j] for j in range(3)) + (up if i == 1 else 0)) * to[i] / 16 for i in range(3)]
        q = quat([[to[i] * basis[j][i] * (flip if j == 0 else 1) for j in range(3)] for i in range(3)])
        name = f"{item}_{side}" if side else item
        puppet_model(item, name, elements, mirror=side == "l")
        out.append(",".join([bone + (f"_{side}" if side else ""), name, *(f"{round(v, 5):g}" for v in (*at, *q, *k))]))
    return ";".join(out)


def main():
    models, used, lines = {}, {}, []
    for d in ("items/worn", "models/item/worn"):
        shutil.rmtree(DT / d, ignore_errors=True)
        (DT / d).mkdir(parents=True)
    for f in sorted((ROOT / "plugin/models").glob("*.txt")):
        if f.stem in ("weapons", "offhand"):
            continue
        for line in f.read_text("utf-8").splitlines():
            if not line.strip() or line.startswith("#"):
                continue
            item, shape = line.split("|")[:2]
            assert shape in SHAPES, f"{item}: 모양 {shape}을(를) 몸 어디에 붙일지 SHAPES에 적어야 한다"
            zone, n, how = SHAPES[shape][0], 0, None
            if zone == "HEAD":
                (DT / f"models/item/{item}_worn.json").write_text(json.dumps(worn_head(item, shape)) + "\n")
                (DT / f"items/{item}_worn.json").write_text(json.dumps({"model": {"type": "minecraft:model", "model": f"dungeontrain:item/{item}_worn"}}) + "\n")
            else:
                n = used[zone] = used.get(zone, 0) + 1
                assert n < LIMIT.get(zone, 32), f"{zone} 부위가 너무 많다. 번호 비트를 늘려야 한다"
                _, models[BASE[zone] + n], how = place(item, shape)
            lines.append(f"{item}={zone},{n};{puppet(item, zone, how)}")
    im = pack(models)
    for d in ("humanoid", "humanoid_leggings"):
        t = DT / "textures/entity/equipment" / d
        t.mkdir(parents=True, exist_ok=True)
        im.save(t / "worn_models.png", optimize=True)
        for c in FLASH[1:]:
            Image.new("RGBA", (64, 32), (*(int(c[i:i + 2], 16) for i in (0, 2, 4)), 251)).save(t / f"worn_suit_{c}.png")
    layer = {"texture": "dungeontrain:worn_models", "dyeable": {"color_when_undyed": -1}}
    # 깜빡이는 동안: 모델은 번호의 깜빡임 비트로 칠하고, 흰색이 아니면 몸도 그 색 옷으로 덮는다
    for name, layers in {"worn": [layer], **{f"worn_{c}": [{"texture": f"dungeontrain:worn_suit_{c}"}, layer] for c in FLASH[1:]}}.items():
        (DT / f"equipment/{name}.json").write_text(json.dumps({"layers": {"humanoid": layers, "humanoid_leggings": layers}}) + "\n")
    OUT.write_text("# gen_worn.py가 만든다. id=부위,부위 안의 번호;모션용 몸에 달 것들(뼈,모델,자리 3,방향 4,크기 3)\n" + "\n".join(lines) + "\n", "utf-8")
    print(f"큐브 {sum(map(len, models.values()))}개, 그림 {im.size}; 장신구 {len(lines)}개: " + ", ".join(f"{z} {n}" for z, n in used.items()))


if __name__ == "__main__":
    main()
