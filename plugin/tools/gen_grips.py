#!/usr/bin/env python3
"""무기를 드는 자세를 통일한다. 모델의 display에서 1인칭과 3인칭 손 모습만 고치고 모양은 건드리지 않는다.

    python3 plugin/tools/gen_grips.py

손잡이가 주먹 안에 오고 날이 앞으로 나가게 한다(바닐라 검과 같은 방향). 날이 팔과 겹치지 않는다.
손잡이 자리는 models/grips.csv에 적는다. 3인칭 크기는 모델에 적힌 것을 그대로 쓰고,
1인칭은 화면에서 비슷한 크기로 보이게 맞춘다.
"""
import json
import math
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
MODELS = ROOT / "resourcepack/assets/dungeontrain/models/item"
ITEMS = ROOT / "plugin/src/main/java/io/github/dbstjr3377/dungeontrain/items"
HAND = (0, -0.5, 1)  # 주먹 가운데. 1/16블록
TILT = 10            # 날 끝을 팔과 직각인 방향보다 조금 들어 올린다
SHEATH, EYE_SHEATH = -155, -140  # 칼집째 들 때의 각도(3인칭, 1인칭)
DEFAULT_SCALE = 0.8
EYE_HAND, EYE_TURN = (1.75, 1.1, -3), (25, 14)  # 1인칭에서 주먹 자리와 각도
EYE_LENGTH, EYE_WIDTH = 20, 12  # 1인칭에서 보이는 길이와 폭의 기준


def turn(rot, v):
    """display 회전. z, y, x 순으로 돌린다."""
    for axis, deg in ((2, rot[2]), (1, rot[1]), (0, rot[0])):
        c, s, (i, j) = math.cos(math.radians(deg)), math.sin(math.radians(deg)), ((1, 2), (2, 0), (0, 1))[axis]
        v = list(v)
        v[i], v[j] = v[i] * c - v[j] * s, v[i] * s + v[j] * c
    return v


def curve(elements):
    """칼끝이 손잡이보다 얼마나 위(z+)로 휘었는지. 큐브 회전은 무시한 어림값."""
    mid = [((e["from"][1] + e["to"][1]) / 2, (e["from"][2] + e["to"][2]) / 2) for e in elements]
    low, high = min(y for y, _ in mid), max(y for y, _ in mid)
    part = lambda a, b: [z for y, z in mid if low + (high - low) * a <= y <= low + (high - low) * b]
    top, bottom = part(0.85, 1), part(0, 0.25)
    return sum(top) / len(top) - sum(bottom) / len(bottom)


def main():
    ids = re.findall(r'WeaponDef\("([a-z_]+)"', (ITEMS / "Weapons.java").read_text("utf-8"))
    ids += re.findall(r'^        add\("([a-z_]+)"', (ITEMS / "WeaponsArt.java").read_text("utf-8"), re.M)
    grips = dict(line.split(",", 1) for line in (ROOT / "plugin/models/grips.csv").read_text("utf-8").split() if re.match(r"[a-z_]+,", line))
    guessed = []
    for item in ids:
        path = MODELS / f"{item}.json"
        text = path.read_text("utf-8")
        model = json.loads(text)
        display = model.setdefault("display", {})
        g = grips.get(item, "").split(",")
        flip = g[-1] == "flip"
        if flip:
            g.pop()
        if g[0] == "bow":  # 활대는 팔과 나란히, 화살은 앞으로
            aim, x, y = map(float, g[1:])
            rot, grip, eye = [0, 90, 90 - aim], (x, y, 0), [0, 90, -aim]
        elif g[0] == "sheath":  # 칼집에 든 칼. 칼집 입구 쪽을 쥐어 칼자루가 앞으로, 칼집 끝이 뒤 아래로 간다
            rot, grip, eye = [SHEATH, 0, 0], (0, float(g[1]), 0), [EYE_SHEATH, EYE_TURN[1], 0]
        else:
            if not g[0]:
                ys = [e[k][1] for e in model["elements"] for k in ("from", "to")]
                g = [str(min(ys) + (max(ys) - min(ys)) * 0.17 - 8)]
                guessed.append(item)
                flip = curve(model["elements"]) < -1.5  # 끝이 날 쪽으로 휘면 역날로 쥔 것이다
            y, z, more = (float(v) for v in (g + ["0", "0"])[:3])
            rot, grip, eye = [TILT + more, 0, 0], (0, y, z), [EYE_TURN[0] + more, EYE_TURN[1], 0]
        scale = display.get("thirdperson_righthand", {}).get("scale", [DEFAULT_SCALE] * 3)
        if flip:
            rot, eye = [rot[0], rot[1] + 180, rot[2]], [eye[0], eye[1] + 180, eye[2]]
        span = [max(e[k][a] for e in model["elements"] for k in ("from", "to")) - min(e[k][a] for e in model["elements"] for k in ("from", "to")) for a in range(3)]
        near = [round(max(0.42, min(0.58, EYE_LENGTH / span[1], EYE_WIDTH / max(span[0], span[2]) if g[0] != "bow" else 0.55)), 3)] * 3

        def hold(hand, rot, scale):
            held = turn(rot, [a * s for a, s in zip(grip, scale)])
            return {"rotation": rot, "translation": [round(h - v, 3) for h, v in zip(hand, held)], "scale": scale}

        new = {**display}
        new["thirdperson_righthand"] = new["thirdperson_lefthand"] = hold(HAND, rot, scale)
        new["firstperson_righthand"] = new["firstperson_lefthand"] = hold(EYE_HAND if g[0] != "bow" else (1.13, 3.2, -2), eye, near)
        if new == display:
            continue
        model["display"] = new
        indent = re.match(r"\{\n(\s+)", text)
        path.write_text(json.dumps(model, ensure_ascii=False, indent=(indent[1] if "\t" in indent[1] else len(indent[1])) if indent else None) + ("\n" if text.endswith("\n") else ""), "utf-8")
    print(f"무기 {len(ids)}개의 드는 자세" + (f", 손잡이를 어림잡은 것: {', '.join(guessed)}" if guessed else ""))


if __name__ == "__main__":
    main()
