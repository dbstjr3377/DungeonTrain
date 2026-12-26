#!/usr/bin/env python3
"""plugin/tools/gen_models.py의 모양을 도감 아이콘용 다각형으로 바꿔 shapes.json에 적는다.

    python3 plugin/catalog/gen_shapes.py

모양을 새로 만들거나 고쳤을 때만 돌린다. 도감 빌드는 shapes.json만 읽는다.
면 하나 = [색번호 1~3, 밝기 변화 %, 빛 %, "x y x y x y x y"] (좌표 0~160)
"""
import json
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, sys.argv[1] if len(sys.argv) > 1 else str(HERE.parent / "tools"))
import gen_models as g  # noqa: E402

PX = 96
FACES = ((0, 2, 1), (4, 5, 6), (0, 1, 4), (2, 6, 3), (0, 4, 2), (1, 3, 5))


def tilt(v):
    """무기는 옆에서 보면 납작해서 조금 돌려 두께가 보이게 한다."""
    return g.rotate("x", 24, g.rotate("y", -30, g.view(g.WEAPON_GUI, v)))


def faces(shape):
    """보이는 면을 뒤에서 앞 순서로 돌려준다."""
    elements = g.build({"shape": shape, "colors": [(0, 0, 0)] * 3})
    look = tilt if shape in g.WEAPONS else lambda v: g.view(g.ACCESSORY_GUI, v)
    pts = [look(c) for e in elements for c in g.corners(e)]
    lo, hi = ([f(p[k] for p in pts) for k in (0, 1)] for f in (min, max))
    s = 15.4 / max(hi[0] - lo[0], hi[1] - lo[1])
    t = [-s * (a + b) / 2 for a, b in zip(lo, hi)] + [0]
    out, layers = [], {}
    for e in elements:
        p = [tuple(s * a + b for a, b in zip(look(c), t)) for c in g.corners(e)]
        for a, b, c in FACES:
            o, u, v = p[a], [p[b][i] - p[a][i] for i in range(3)], [p[c][i] - p[a][i] for i in range(3)]
            n = [u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0]]
            size = sum(q * q for q in n) ** 0.5
            if size < 1e-9 or n[2] / size < 0.02:
                continue
            light = 0.62 + 0.38 * max(0, (n[2] * 0.75 + n[1] * 0.55 - n[0] * 0.3) / size)
            quad = [(o[0] + i * u[0] + j * v[0], o[1] + i * u[1] + j * v[1]) for i, j in ((0, 0), (1, 0), (1, 1), (0, 1))]
            k = len(out)
            out.append((e["color"], light, quad))
            for y in range(PX):
                for x in range(PX):
                    dx, dy = (x + 0.5) * 16 / PX - 8 - o[0], 8 - (y + 0.5) * 16 / PX - o[1]
                    i, j = (dx * v[1] - dy * v[0]) / n[2], (dy * u[0] - dx * u[1]) / n[2]
                    if 0 <= i <= 1 and 0 <= j <= 1:
                        layers.setdefault((x, y), []).append((o[2] + i * u[2] + j * v[2], k))
    # 같은 칸에 겹친 면끼리 어느 쪽이 앞인지 다수결로 정하고 순서대로 놓는다.
    votes, seen = {}, set()
    for hits in layers.values():
        hits.sort()
        seen.add(hits[-1][1])
        for i, (_, a) in enumerate(hits):
            for _, b in hits[i + 1:]:
                votes[a, b] = votes.get((a, b), 0) + 1
    left, order = set(seen), []
    while left:
        def behind(k):
            return sum(max(0, votes.get((o, k), 0) - votes.get((k, o), 0)) for o in left if o != k)
        k = min(sorted(left), key=behind)
        left.remove(k)
        order.append(k)
    result = []
    for k in order:
        code, light, quad = out[k]
        mode = {"d": -32, "l": 35}.get(code[1:], 0)
        points = " ".join(str(round(v)) for x, y in quad for v in ((x + 8) * 10, (8 - y) * 10))
        result.append([int(code[0]), mode, round(light * 100), points])
    return result


def main():
    rows = [f"{json.dumps(s)}:{json.dumps(faces(s), separators=(',', ':'))}" for s in g.SHAPES]
    (HERE / "shapes.json").write_text("{\n" + ",\n".join(rows) + "\n}\n", "utf-8", newline="\n")
    print(f"모양 {len(rows)}개")


if __name__ == "__main__":
    main()
