#!/usr/bin/env python3
"""토룡의 비늘검 '용암 길로틴'의 몸 모션과 1인칭 손 모션을 키 자세에서 계산한다.

    python3 plugin/tools/gen_motion.py [미리보기.png]

만드는 것: plugin/src/main/resources/motions/dragonscale_blade.json (3인칭, 한 틱에 한 장면)
          resourcepack/.../items/hand/dragonscale_blade_{wide,slim}.json, models/item/hand/dragonscale_blade.json (1인칭)
좌표: 발이 원점, 앞이 -z, 오른손이 +x, 단위는 블록. 타도의 모션 파일과 같은 형식이다.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[2]
DT = ROOT / "resourcepack/assets/dungeontrain"
WEAPON = "dragonscale_blade"
PX = 0.9375 / 16
BLADE_SCALE = 0.85
BONES = ["head", "chest", "arm_r", "fore_r", "arm_l", "fore_l", "leg_r", "shin_r", "leg_l", "shin_l", "blade"]
# 칼 모델(1/16)에서 오른손과 왼손이 잡는 곳
GRIP_R, GRIP_L = np.array([8, -1.4, 9.0]), np.array([8, -3.8, 11.3])
V = lambda *a: np.array(a, float)


def norm(v):
    return v / max(1e-9, np.linalg.norm(v))


def rot(axis, deg):
    a, c, s = math.radians(deg), math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return {"x": V([1, 0, 0], [0, c, -s], [0, s, c]), "y": V([c, 0, s], [0, 1, 0], [-s, 0, c]), "z": V([c, -s, 0], [s, c, 0], [0, 0, 1])}[axis]


def quat(m):
    """회전 행렬 -> x, y, z, w"""
    k = np.array([[m[0, 0] - m[1, 1] - m[2, 2], 0, 0, 0], [m[0, 1] + m[1, 0], m[1, 1] - m[0, 0] - m[2, 2], 0, 0],
                  [m[0, 2] + m[2, 0], m[1, 2] + m[2, 1], m[2, 2] - m[0, 0] - m[1, 1], 0],
                  [m[2, 1] - m[1, 2], m[0, 2] - m[2, 0], m[1, 0] - m[0, 1], m[0, 0] + m[1, 1] + m[2, 2]]]) / 3
    w, v = np.linalg.eigh(k)
    q = v[:, -1]
    return q if q[3] >= 0 else -q


def frame(up, edge):
    """칼끝 방향과 날 방향 -> 칼의 회전. 모델은 +y가 칼끝, -z가 날."""
    y = norm(up)
    z = norm(-edge + y * np.dot(edge, y))
    return np.stack([np.cross(y, z), y, z], 1)


def limb(d, back):
    """-y로 뻗은 부위를 d로 돌린다. back은 부위의 뒷면(+z)이 볼 쪽."""
    y = -norm(d)
    z = norm(back - y * np.dot(back, y))
    return np.stack([np.cross(y, z), y, z], 1)


def bend(a, b, l1, l2, hint):
    """a에서 b까지 두 마디로 이을 때의 관절 자리와 실제로 닿은 끝."""
    d = b - a
    n = min(np.linalg.norm(d), (l1 + l2) * .999)
    u = norm(d)
    x = (l1 * l1 - l2 * l2 + n * n) / (2 * n)
    h = math.sqrt(max(0, l1 * l1 - x * x))
    return a + u * x + norm(hint - u * np.dot(hint, u)) * h, a + u * n


# ---- 3인칭 키 자세 ----
# t: 틱. hip: 골반 자리. body: 몸통의 (앞으로 숙임, 왼쪽으로 돌림, 오른쪽으로 기울임). look: 고개의 (숙임, 돌림).
# grip: 오른손 자리. tip: 칼끝 방향. edge: 날 방향. off: 왼손 자리(None이면 자루를 함께 잡는다). fr, fl: 오른발, 왼발 자리.
def key(t, hip, body, look, grip, tip, edge, off, fr, fl):
    return dict(t=t, hip=V(*hip), body=V(*body), look=V(*look), grip=V(*grip), tip=norm(V(*tip)), edge=V(*edge),
                off=None if off is None else V(*off), fr=V(*fr), fl=V(*fl))


STAND = dict(fr=(.15, 0, .1), fl=(-.15, 0, -.08))
LEAP = [
    key(0, (0, .70, 0), (4, 8, 0), (0, 0), (.42, .82, -.28), (.1, .75, -.65), (0, -.65, -.75), (-.42, .72, -.05), **STAND),
    # 잠깐 웅크리며 칼을 오른쪽 어깨 뒤로 넘긴다
    key(3, (0, .47, .06), (38, -28, 4), (-26, 20), (.50, .92, .08), (.25, .25, .93), (.1, .95, -.2), (-.34, .52, -.42), (.2, 0, .3), (-.17, 0, -.24)),
    key(4.5, (0, .43, .08), (44, -32, 5), (-32, 24), (.50, .92, .14), (.28, .05, .96), (.1, 1, 0), (-.34, .46, -.44), (.2, 0, .3), (-.17, 0, -.24)),
    # 뛰어오르며 칼을 머리 뒤로 크게 젖힌다
    key(7, (0, .76, -.02), (-4, -14, 2), (4, 10), (.30, 1.52, .02), (.12, .55, .83), (0, .83, -.55), (-.52, 1.28, -.2), (.15, .05, .36), (-.15, .38, -.16)),
    key(10, (0, .78, .02), (-18, -8, 0), (14, 6), (.16, 1.62, .10), (.05, .15, .98), (0, .98, -.15), None, (.16, .32, .46), (-.15, .40, .26)),
    key(13, (0, .78, .02), (-14, -4, 0), (18, 4), (.14, 1.64, .04), (.04, .35, .94), (0, .94, -.35), None, (.16, .36, .44), (-.15, .34, .22)),
    # 몸을 접으며 내리꽂는다
    key(15.5, (0, .74, .06), (30, 4, 0), (-10, 0), (.10, 1.30, -.50), (0, .25, -.97), (0, -.97, -.25), None, (.17, .22, .34), (-.16, .18, .06)),
    key(17, (0, .66, .08), (48, 8, 0), (-24, 0), (.08, .86, -.72), (0, -.45, -.89), (0, -.89, .45), None, (.19, .08, .30), (-.18, .06, -.10)),
    key(39, (0, .66, .08), (48, 8, 0), (-24, 0), (.08, .86, -.72), (0, -.45, -.89), (0, -.89, .45), None, (.19, .08, .30), (-.18, .06, -.10)),
]
LAND = [
    # 칼끝이 땅에 박힌 채 몸이 내려앉는다
    key(0, (0, .44, .08), (56, 8, 0), (-36, 0), (.08, .56, -.70), (0, -.42, -.91), (0, -.91, .42), None, (.24, 0, .34), (-.22, 0, -.20)),
    key(2, (0, .40, .08), (60, 10, 0), (-40, 0), (.08, .50, -.70), (0, -.36, -.93), (0, -.93, .36), None, (.24, 0, .34), (-.22, 0, -.20)),
    key(10, (0, .41, .08), (58, 9, 0), (-38, 0), (.08, .52, -.70), (0, -.38, -.92), (0, -.92, .38), None, (.24, 0, .34), (-.22, 0, -.20)),
    # 0.5초 뒤부터는 끊을 수 있다. 아무것도 안 하면 칼을 뽑고 일어선다
    key(19, (0, .70, 0), (4, 8, 0), (0, 0), (.42, .82, -.28), (.1, .75, -.65), (0, -.65, -.75), (-.42, .72, -.05), **STAND),
]
SMASH = [
    # 칼을 뽑아 오른쪽 어깨 위로 들어 올린다
    key(0, (0, .52, .06), (34, -12, 2), (-18, 10), (.30, .80, -.48), (.25, .45, -.85), (-.05, -.5, -.86), None, (.25, 0, .33), (-.21, 0, -.22)),
    key(4.5, (0, .58, .04), (18, -34, 6), (-6, 28), (.50, 1.06, -.22), (.40, .88, .10), (-.1, .1, -1), None, (.26, 0, .32), (-.20, 0, -.24)),
    key(7, (0, .66, .06), (-4, -48, 8), (4, 42), (.48, 1.40, .08), (.52, .58, .62), (-.35, .65, -.68), None, (.28, 0, .30), (-.18, 0, -.28)),
    # 오른쪽 위에서 왼쪽 아래로 후려친다. 9틱에 맞는다
    key(8.2, (0, .56, -.06), (22, -6, 0), (-8, 8), (.26, 1.16, -.52), (.72, .22, -.66), (-.66, -.4, -.64), None, (.28, 0, .30), (-.18, 0, -.44)),
    key(9, (0, .48, -.12), (38, 26, -4), (-20, -14), (-.02, .78, -.66), (-.10, -.30, -.95), (-.88, -.44, .2), None, (.28, 0, .30), (-.18, 0, -.50)),
    key(10.5, (0, .44, -.12), (40, 52, -6), (-22, -34), (-.42, .58, -.42), (-.86, -.28, .42), (-.35, -.3, .88), None, (.28, 0, .30), (-.18, 0, -.50)),
    key(14, (0, .44, -.11), (40, 56, -6), (-22, -38), (-.44, .56, -.36), (-.80, -.24, .54), (-.45, -.3, .84), None, (.28, 0, .30), (-.18, 0, -.50)),
    # 거둔다
    key(18, (0, .58, -.05), (18, 26, -2), (-8, -16), (.06, .74, -.50), (-.40, .40, -.82), (-.3, -.85, -.4), (-.36, .66, -.30), (.22, 0, .2), (-.17, 0, -.3)),
    key(21, (0, .70, 0), (4, 8, 0), (0, 0), (.42, .82, -.28), (.1, .75, -.65), (0, -.65, -.75), (-.42, .72, -.05), **STAND),
]
CLIPS = {"leap": (LEAP, 40), "land": (LAND, 20), "smash": (SMASH, 22)}


def sample(keys, t, fields):
    """키 사이는 단조로운 3차 곡선(Fritsch-Carlson)으로 잇는다. 지나친 흔들림이 없다."""
    ts = np.array([k["t"] for k in keys], float)
    t = min(max(t, ts[0]), ts[-1])
    i = min(int(np.searchsorted(ts, t, "right")) - 1, len(ts) - 2)
    h = np.diff(ts)
    u = (t - ts[i]) / h[i]
    out = {}
    for f in fields:
        p = np.array([k[f] for k in keys])
        d = np.diff(p, axis=0) / h[:, None]

        def slope(j):
            if j == 0 or j == len(ts) - 1:
                return np.zeros(p.shape[1])
            a, b = d[j - 1], d[j]
            w1, w2 = 2 * h[j] + h[j - 1], h[j] + 2 * h[j - 1]
            with np.errstate(divide="ignore", invalid="ignore"):
                return np.where(a * b > 0, (w1 + w2) / (w1 / a + w2 / b), 0)
        m0, m1 = slope(i) * h[i], slope(i + 1) * h[i]
        out[f] = (2 * u**3 - 3 * u**2 + 1) * p[i] + (u**3 - 2 * u**2 + u) * m0 + (3 * u**2 - 2 * u**3) * p[i + 1] + (u**3 - u**2) * m1
    return out


def filled(keys, scale):
    """자루를 함께 잡는 키의 왼손 자리를 채운다."""
    for k in keys:
        if k["off"] is None:
            k["off"] = k["grip"] + frame(k["tip"], k["edge"]) @ (GRIP_L - GRIP_R) * scale
            k["both"] = V(1)
        else:
            k["both"] = V(0)
    return keys


def body(k):
    """한 장면 -> 부위마다 (자리, 회전 행렬)."""
    lean, turn, tilt = k["body"]
    chest = rot("y", turn) @ rot("x", -lean) @ rot("z", -tilt)
    hip = k["hip"]
    neck = hip + chest @ V(0, 12 * PX, 0)
    head = rot("y", turn + k["look"][1]) @ rot("x", -(lean + k["look"][0]))
    blade = frame(k["tip"], k["edge"])
    bs = PX * BLADE_SCALE
    out = {"chest": (hip, chest), "head": (neck, head)}
    back = chest @ V(0, 0, 1)
    # 오른손은 반드시 자루를 잡는다. 팔이 짧으면 칼을 몸 쪽으로 당긴다.
    sr, sl = hip + chest @ V(6 * PX, 10 * PX, 0), hip + chest @ V(-6 * PX, 10 * PX, 0)
    grip = k["grip"]
    reach = 8.3 * PX
    for _ in range(6):
        hand_l = grip + blade @ (GRIP_L - GRIP_R) * bs
        for s, at, w in ((sl, hand_l, k["both"][0]), (sr, grip, 1)):
            far = np.linalg.norm(at - s) - reach
            if far > 0:
                grip = grip + norm(s - at) * far * w
    off = k["off"] * (1 - k["both"][0]) + (grip + blade @ (GRIP_L - GRIP_R) * bs) * k["both"][0]
    for side, s, at, x in (("r", sr, grip, 1), ("l", sl, off, -1)):
        elbow, at = bend(s, at, 4 * PX, 4.4 * PX, chest @ V(x * .8, -.7, .5))
        out["arm_" + side] = (s, limb(elbow - s, back))
        out["fore_" + side] = (elbow, limb(at - elbow, back))
    pelvis = rot("y", turn * .5)
    for side, x, foot in (("r", 1, k["fr"]), ("l", -1, k["fl"])):
        h = hip + pelvis @ V(x * 2 * PX, 0, 0)
        knee, at = bend(h, foot + V(0, .01, 0), 6 * PX, 6 * PX, pelvis @ V(x * .25, .2, -1))
        b = pelvis @ V(0, 0, 1)
        out["leg_" + side] = (h, limb(knee - h, b + V(0, .6, 0)))
        out["shin_" + side] = (knee, limb(at - knee, b + V(0, .2, 0)))
    out["blade"] = (grip - blade @ (GRIP_R - 8) * bs, blade)
    return out


FIELDS = ("hip", "body", "look", "grip", "tip", "edge", "off", "both", "fr", "fl")

# ---- 1인칭 ----
# 눈이 원점, 앞이 -z. grip: 오른손 자리, tip: 칼끝 방향, edge: 날 방향.
def eye(t, grip, tip, edge):
    return dict(t=t, grip=V(*grip), tip=norm(V(*tip)), edge=norm(V(*edge)))


EYES = {
    "leap": [
        eye(0, (.52, -.46, -.86), (-.1, .86, -.5), (-.15, -.5, -.85)),
        eye(3, (.62, -.34, -.66), (.45, .72, .5), (-.3, .5, -.8)),
        eye(4.5, (.64, -.40, -.62), (.5, .62, .6), (-.3, .6, -.74)),
        eye(7, (.58, -.22, -.66), (.3, .9, .3), (-.1, .3, -.95)),
        eye(10, (.56, -.14, -.66), (.12, .93, .34), (0, .34, -.94)),
        eye(13, (.54, -.10, -.66), (.08, .95, .3), (0, .3, -.95)),
        eye(15.5, (.32, -.30, -.80), (0, .5, -.86), (0, -.86, -.5)),
        eye(17, (.10, -.42, -.86), (0, -.18, -.98), (0, -.98, .18)),
        eye(39, (.10, -.42, -.86), (0, -.18, -.98), (0, -.98, .18)),
    ],
    "land": [
        eye(0, (.10, -.56, -.84), (0, -.24, -.97), (0, -.97, .24)),
        eye(2, (.10, -.60, -.82), (0, -.2, -.98), (0, -.98, .2)),
        eye(10, (.10, -.59, -.82), (0, -.2, -.98), (0, -.98, .2)),
        eye(19, (.52, -.46, -.86), (-.1, .86, -.5), (-.15, -.5, -.85)),
    ],
    "smash": [
        eye(0, (.28, -.48, -.80), (.2, .35, -.9), (-.1, -.8, -.5)),
        eye(4.5, (.46, -.30, -.74), (.42, .86, -.28), (-.3, -.2, -.93)),
        eye(7, (.58, .04, -.62), (.62, .74, .26), (-.6, .28, -.75)),
        eye(8.2, (.36, -.10, -.80), (.66, .3, -.69), (-.72, -.1, -.69)),
        eye(9, (.0, -.34, -.86), (-.15, -.08, -.98), (-.9, -.42, .15)),
        eye(10.5, (-.42, -.50, -.70), (-.92, -.2, -.33), (-.25, -.5, .83)),
        eye(14, (-.48, -.56, -.68), (-.93, -.24, -.26), (-.2, -.5, .84)),
        eye(18, (.24, -.56, -.84), (-.35, .6, -.72), (-.3, -.75, -.58)),
        eye(21, (.52, -.46, -.86), (-.1, .86, -.5), (-.15, -.5, -.85)),
    ],
}
HAND_AT = V(.06, -1.02, -1.22)  # 바닐라가 1인칭 아이템을 놓는 자리(모델의 0점 기준)
FP_BLADE, FP_ARM, STEPS = .519, .6028, 3


def hand_models(k, tints):
    blade = frame(k["tip"], k["edge"])
    place = lambda m, s, at, p: [round(float(x), 4) for x in at - HAND_AT - m @ (p / 16) * s]
    part = lambda model, m, s, at, p, extra: {"type": "minecraft:model", "model": model, "transformation": {
        "translation": place(m, s, at, p), "left_rotation": [round(float(x), 4) for x in quat(m)], "scale": [s] * 3, "right_rotation": [0, 0, 0, 1]}, **extra}
    grip_l = k["grip"] + blade @ (GRIP_L - GRIP_R) / 16 * FP_BLADE
    out = [part(f"dungeontrain:item/hand/{WEAPON}", blade, FP_BLADE, k["grip"], GRIP_R, {})]
    for i, (at, shoulder) in enumerate(((k["grip"], V(.62, -1.0, .1)), (grip_l, V(-.62, -1.05, .05)))):
        arm = limb(at - shoulder, V(0, -1, .4))
        out.append(part(f"dungeontrain:item/hand/arm_%s", arm, FP_ARM, at, V(8, 3.4, 8), {"tints": tints[i]}))
    return out


def write_hand():
    old = json.loads((DT / "items/hand/uchigatana_wide.json").read_text())
    first = next(c for c in old["model"]["cases"] if c["when"] == "firstperson_righthand")["model"]["cases"][0]["model"]["fallback"]["models"]
    tints = [m["tints"] for m in first if "arm_" in m["model"]]
    clips = []
    for name, (_, length) in CLIPS.items():
        entries = []
        for i in range(length * STEPS):  # 남은 쿨다운 비율로 고른다
            left = i / (length * STEPS)
            entries.append({"threshold": round(left, 5), "model": {"type": "minecraft:composite", "models": hand_models(sample(EYES[name], length * (1 - left), ("grip", "tip", "edge")), tints)}})
        clips.append({"when": name, "model": {"type": "minecraft:range_dispatch", "property": "minecraft:cooldown", "entries": entries, "fallback": entries[0]["model"]}})
    item = {"type": "minecraft:model", "model": f"dungeontrain:item/{WEAPON}"}
    doc = {"model": {"type": "minecraft:select", "property": "minecraft:display_context", "cases": [
        {"when": ["thirdperson_righthand", "thirdperson_lefthand"], "model": {"type": "minecraft:empty"}},
        {"when": "firstperson_righthand", "model": {"type": "minecraft:select", "property": "minecraft:custom_model_data", "cases": clips, "fallback": item}}],
        "fallback": item}, "hand_animation_on_swap": False, "swap_animation_scale": 0}
    for shape in ("wide", "slim"):
        (DT / f"items/hand/{WEAPON}_{shape}.json").write_text(json.dumps(doc, separators=(",", ":")).replace("arm_%s", "arm_" + shape) + "\n")
    (DT / f"models/item/hand/{WEAPON}.json").write_text(json.dumps({"parent": f"dungeontrain:item/{WEAPON}", "display": {"firstperson_righthand": {}}}) + "\n")


def boxes(path):
    for e in json.loads((DT / f"models/item/{path}.json").read_text())["elements"]:
        yield e


def preview(out, frames):
    """옆과 비스듬한 앞에서 본 모습을 상자 그림자로 그린다."""
    from PIL import Image, ImageDraw
    size, cols = 230, 8
    shapes = {"head": ((4, 8, 4), (12, 16, 12), (222, 184, 150)), "chest": ((4, 8, 6), (12, 20, 10), (86, 130, 190)),
              "arm": ((6, 4, 6), (10, 10, 10), (70, 108, 166)), "fore": ((6.1, 2, 6.1), (9.9, 8.2, 9.9), (222, 184, 150)),
              "leg": ((6, 1.7, 6), (10, 8, 10), (70, 66, 110)), "shin": ((6.1, 2, 6.1), (9.9, 8.7, 9.9), (54, 52, 88))}
    faces = [((0, 1, 3, 2), 0), ((4, 5, 7, 6), 0), ((0, 1, 5, 4), 1), ((2, 3, 7, 6), 1), ((0, 2, 6, 4), 2), ((1, 3, 7, 5), 2)]
    im = Image.new("RGB", (size * cols, size * 2 * math.ceil(len(frames) / cols)), (36, 38, 44))
    d = ImageDraw.Draw(im)
    for n, (label, f) in enumerate(frames):
        for row, view in enumerate((rot("x", 8) @ rot("y", -80), rot("x", 18) @ rot("y", 145))):
            ox, oy = (n % cols + .5) * size, (n // cols * 2 + row + .74) * size
            quads = []
            for bone, (at, m) in f.items():
                items = [(e["from"], e["to"], (150, 74, 60) if "scale" in (e.get("name") or "") else (110, 112, 126), e.get("rotation")) for e in boxes(WEAPON)] if bone == "blade" else [(*shapes[bone.split("_")[0]], None)]
                s = PX * (BLADE_SCALE if bone == "blade" else 1)
                for a, b, c, r in items:
                    p = [V(x, y, z) for x in (a[0], b[0]) for y in (a[1], b[1]) for z in (a[2], b[2])]
                    if r:
                        rm, o = rot(r["axis"], r["angle"]), np.array(r["origin"])
                        p = [rm @ (q - o) + o for q in p]
                    p = [view @ (m @ (q - 8) * s + at) for q in p]
                    for idx, ax in faces:
                        q = [p[i] for i in idx]
                        quads.append((sum(v[2] for v in q), [(ox + v[0] * 88, oy - v[1] * 88) for v in q], tuple(int(x * (.8, 1, .9)[ax]) for x in c)))
            d.line((ox - size / 2, oy, ox + size / 2, oy), fill=(80, 84, 92))
            for _, pts, c in sorted(quads, key=lambda q: q[0]):
                d.polygon(pts, fill=c)
        d.text(((n % cols) * size + 6, n // cols * 2 * size + 4), label, fill=(255, 255, 255))
    im.save(out)


def main():
    clips, shown = {}, []
    for name, (keys, length) in CLIPS.items():
        keys = filled(keys, PX * BLADE_SCALE)
        frames = []
        for t in range(length):
            f = body(sample(keys, t, FIELDS))
            frames.append([round(float(x), 4) for b in BONES for x in (*f[b][0], *quat(f[b][1]))])
            if t <= (17 if name == "leap" else 21):
                shown.append((f"{name} {t}", f))
        clips[name] = frames
    (ROOT / f"plugin/src/main/resources/motions/{WEAPON}.json").write_text(json.dumps({"bones": BONES, "blade_scale": BLADE_SCALE, "clips": clips}, separators=(",", ":")) + "\n")
    write_hand()
    if len(sys.argv) > 1:
        preview(sys.argv[1], [s for i, s in enumerate(shown) if i % 2 == 0 or s[0] in ("leap 17", "smash 9", "smash 7")])


if __name__ == "__main__":
    main()
