#!/usr/bin/env python3
"""이빨검의 그림을 만든다: 평타의 상아색 톱니 참격, 벼려낸 칼날의 붉은 참격, 단색으로 깜빡이는 칼. engine/Gash가 아이템 디스플레이로 보여준다.

    python3 plugin/tools/gen_tooth.py [미리보기.png]

톱니 참격은 그림 한 변의 절반이 평타의 사거리다. 사용자가 준 참고 영상의 느낌대로 새로 그렸다.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

DT = Path(__file__).resolve().parents[2] / "resourcepack/assets/dungeontrain"
BONE = [(240, 236, 214), (206, 202, 176), (150, 148, 130)]
N, HALF = 128, 65  # 톱니 참격 그림의 한 변, 평타 부채꼴 각도의 절반(무기의 size 130)
W, H, SS = 192, 64, 4  # 붉은 참격 그림의 크기와, 가장자리를 부드럽게 하려고 몇 배로 그렸다 줄이는지
FRAMES = 5


def dump(path, data):
    path = DT / path
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":")) + "\n")


def item(name):
    dump(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"dungeontrain:item/{name}"}})


def bite(frame):
    """위가 앞이고 가운데가 휘두른 사람. 왼쪽에서 오른쪽으로 훑고, 안쪽으로 가시가 뒤처진다. 지나간 뒤에는 바깥 선만 남아 부서진다."""
    rnd = np.random.default_rng(11)
    n = N * SS
    y, x = np.mgrid[0:n, 0:n] + .5
    dx, dy = (x - n / 2) / SS, (n / 2 - y) / SS
    r, a = np.hypot(dx, dy), np.degrees(np.arctan2(dx, dy))
    depth = N / 2 - r
    head = (0, 48, HALF, HALF, HALF)[frame]  # 어디까지 그었는지
    taper = np.clip(np.cos(np.radians(np.clip(a * 90 / HALF, -90, 90))), 0, 1) ** .6
    inside = (depth > 0) & (a > -HALF) & (a < head)
    body = depth < 13 * taper ** 1.8 * (1, 1, .85, .25, 0)[frame]
    spikes = np.zeros_like(inside)
    for c in np.arange(-HALF + 8, HALF, 8.5):  # 가시: 안쪽으로 갈수록 왼쪽(지나온 쪽)으로 눕고 가늘어진다
        c += rnd.uniform(-1.5, 1.5)
        long = rnd.uniform(20, 31) * math.cos(math.radians(c * 90 / HALF)) ** .5 * (1, 1, .9, .6, .35)[frame]
        u = np.clip(depth / long, 0, 1)
        gone = (0, 0, 0, .35, .6)[frame]  # 사라질 때는 뿌리부터 끊긴다
        spikes |= (np.abs(a - (c - 13 * u ** 1.3)) < 3.4 * (1 - u) ** .7 * (1 if frame < 3 else .7)) & (depth < long) & (u >= gone)
    on = inside & (body | spikes)
    if frame == 4:
        on &= (np.sin(np.radians(a * 21)) > .1)
    col = np.where((depth < 2.2)[..., None], BONE[0], np.where((depth < 8 * taper ** 1.8)[..., None], BONE[1], BONE[0])).astype(float)
    alpha = np.where(on, 235, 0).astype(float)
    px = np.dstack([col * alpha[..., None], alpha]).reshape(N, SS, N, SS, 4).mean((1, 3))
    px[..., :3] /= np.maximum(px[..., 3:], 1)
    return Image.fromarray(np.clip(px, 0, 255).round().astype(np.uint8))


def noise(rnd, n, step):
    """step칸마다 값을 정하고 그 사이를 이은 -1~1의 곡선."""
    return np.interp(np.arange(n), np.arange(0, n + step, step), rnd.uniform(-1, 1, len(np.arange(0, n + step, step))))


def brush(splash, dark=False):
    """곧게 뻗은 붉은 붓 자국. 알파 251은 core/item 셰이더가 명암 없이 이 색 그대로 칠하라는 표시다. 가장자리만 살짝 거칠고, 결은 은은하다. splash면 오른쪽 끝을 가로지르는 붓 튐이 있다."""
    rnd = np.random.default_rng(4)
    w, h = W * SS, H * SS
    y, x = np.mgrid[0:h, 0:w] + .5
    t, v = x / w, (y - h / 2) / SS
    wide = 9 * np.sin(np.pi * t ** .8) ** .55  # 곧은 몸통이 길고, 끝에서만 가늘어진다
    up = wide + (noise(rnd, w, 9 * SS) * .9 + noise(rnd, w, 2 * SS) * .35) * np.minimum(1, wide / 4)
    down = wide + (noise(rnd, w, 11 * SS) * .9 + noise(rnd, w, 2 * SS) * .35) * np.minimum(1, wide / 4)
    body = (v > -up) & (v < down)
    u = v / np.maximum(wide, .5)  # 몸통 안에서의 높이 -1~1
    bands = np.interp(u, np.linspace(-1, 1, 15), rnd.uniform(-1, 1, 15))  # 길이를 따라 이어지는 결
    bands = bands * .7 + .3 * noise(rnd, w, 30 * SS)[None, :]
    base = np.array((54, 20, 22) if dark else (228, 44, 18), float)
    col = base + bands[..., None] * (np.array((10, 6, 6)) if dark else np.array((20, 16, 8)))
    a = np.where(body, 251, 0).astype(float)
    if splash:
        # 끝을 비스듬히 가로지르는 휜 붓 자국과 흩어진 점
        cx = (172 + 9 * (v / 26) + 5 * (v / 26) ** 2) * SS
        thick = 2.6 * np.clip(1 - (np.abs(v) / 27) ** 1.6, 0, 1) * (1 + .5 * noise(rnd, h, 3 * SS)[:, None]) * SS
        a[np.abs(x - cx) < thick] = 251
        for px, py, r in ((160, -17, 1.8), (164, -22, 1.2), (157, -12, 1.1), (186, 12, 1.6), (181, -9, 1.3), (183, 22, 1.1), (166, 16, 1.3)):
            a[np.hypot(x / SS - px, (v - py) * .7) < r] = 251
    px = np.dstack([col * a[..., None], a]).reshape(H, SS, W, SS, 4).mean((1, 3))
    px[..., :3] /= np.maximum(px[..., 3:], 1)
    return Image.fromarray(np.clip(px, 0, 255).round().astype(np.uint8))


def gash():
    """붉은 참격. 길이 축을 따라 십자로 엇갈린 판 두 장이라 어느 쪽에서 봐도 같은 모양이다."""
    shots = {"gash_dark": brush(False, True), "gash_splash": brush(True), "gash_red": brush(False)}
    both = {"south": {"uv": [0, 0, 16, 16], "texture": "#0"}, "north": {"uv": [16, 0, 0, 16], "texture": "#0"}}
    for name, im in shots.items():
        im.save(DT / f"textures/item/{name}.png", optimize=True)
        plate = {"from": [-16, 0, 8], "to": [32, 16, 8], "light_emission": 15, "shade": False, "faces": both}
        cross = {"from": [-16, 8, 0], "to": [32, 8, 16], "light_emission": 15, "shade": False,
                 "faces": {k: {"uv": [0, 0, 16, 16], "texture": "#0"} for k in ("up", "down")}}
        dump(f"models/item/{name}.json", {"textures": {"0": f"dungeontrain:item/{name}", "particle": f"dungeontrain:item/{name}"}, "elements": [plate, cross]})
        item(name)
    return shots


BLINK = 10  # 번쩍임의 길이(틱). engine/ItemRenderer.BLINK_TICKS와 같다


def hot():
    """벼려낸 칼날을 쓰는 순간 단색 빨강으로 번쩍였다가 서서히 원래 칼로 돌아온다. 알파 240~249는 몇 틱째인지이고, core/item 셰이더가 그만큼 빨강을 겹친다."""
    sword = np.array(Image.open(DT / "textures/item/thorn_sword.png").convert("RGBA"))
    plain = {"type": "minecraft:model", "model": "dungeontrain:item/thorn_sword"}
    frames = [{"threshold": 0, "model": plain}]
    for i in reversed(range(BLINK)):  # 쿨다운의 값은 남은 비율이라 1에서 0으로 준다
        name = f"dungeontrain:item/thorn_sword_blink{i}"
        im = sword.copy()
        im[..., 3] = np.where(im[..., 3] > 127, 240 + i, 0)
        Image.fromarray(im).save(DT / f"textures/item/thorn_sword_blink{i}.png", optimize=True)
        dump(f"models/item/thorn_sword_blink{i}.json", {"parent": "dungeontrain:item/thorn_sword", "textures": {"0": name, "particle": name}})
        frames.append({"threshold": round((BLINK - 1 - i) / BLINK + .001, 3), "model": {"type": "minecraft:model", "model": name}})
    dump("items/thorn_sword.json", {"model": {"type": "minecraft:range_dispatch", "property": "minecraft:cooldown", "fallback": plain, "entries": frames}})


def main():
    shots = []
    for f in range(FRAMES):
        im = bite(f)
        shots.append(im)
        im.save(DT / f"textures/item/bite_{f}.png", optimize=True)
        dump(f"models/item/bite_{f}.json", {"textures": {"0": f"dungeontrain:item/bite_{f}", "particle": f"dungeontrain:item/bite_{f}"}, "elements": [
            {"from": [0, 0, 8], "to": [16, 16, 8], "light_emission": 15, "shade": False, "faces": {
                "south": {"uv": [0, 0, 16, 16], "texture": "#0"}, "north": {"uv": [16, 0, 0, 16], "texture": "#0"}}}]})
        item(f"bite_{f}")
    line = gash()
    hot()
    if len(sys.argv) > 1:
        sheet = Image.new("RGB", (FRAMES * 300, 820), (70, 74, 86))
        for i, im in enumerate(shots):
            big = im.resize((288, 288))
            sheet.paste(big, (i * 300 + 6, 6), big)
        for i, im in enumerate(line.values()):
            sheet.paste(im.resize((W * 4, H * 4)), ((i % 2) * 740, 300 + i // 2 * 260), im.resize((W * 4, H * 4)))
        sheet.save(sys.argv[1])


if __name__ == "__main__":
    main()
