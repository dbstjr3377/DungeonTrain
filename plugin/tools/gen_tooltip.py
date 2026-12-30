#!/usr/bin/env python3
"""아이템 툴팁용 폰트(dungeontrain:tip_*), 그림, 배경을 만든다. gen_hud.py 다음에 돌린다.

사용: python3 plugin/tools/gen_tooltip.py <Gyeolui-TTF.ttf>   (Pillow, fonttools 필요)

글꼴 도트 한 칸(0.075em)이 1배에서 화면 1칸이 되게 크기를 잡는다. 툴팁 줄 높이는 10으로 고정이라
글자를 원하는 높이에 놓으려고 아래로 민 폰트를 여러 벌 둔다. 글자 폭은 tip_widths.properties로 알려준다.
"""
import json
import shutil
import sys
from pathlib import Path

from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
DT = ROOT / "resourcepack/assets/dungeontrain"
TEX = DT / "textures/font/tip"
PANEL_HEIGHTS = (36, 46, 56)
PPEM = 40  # 도트 한 칸 = 3텍셀


def font(name, providers):
    (DT / f"font/{name}.json").write_text(json.dumps({"providers": providers}) + "\n", encoding="utf-8")


def text_font(name, size, shift):
    font(name, [{"type": "ttf", "file": "dungeontrain:gyeolui.ttf", "size": size, "oversample": PPEM / size, "shift": [0, shift]},
                {"type": "reference", "id": "minecraft:default"}])


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    if Path(sys.argv[1]).resolve() != DT / "font/gyeolui.ttf":
        shutil.copy(sys.argv[1], DT / "font/gyeolui.ttf")
    one = 40 / 3
    for old in (DT / "font").glob("tip_*.json"):
        old.unlink()
    text_font("tip_title", one, 5)
    for shift in (1, 5):
        text_font(f"tip_mid_{shift}", one * 0.7, shift)
    for shift in (0, 2, 4, 6, 8):
        text_font(f"tip_half_{shift}", one / 2, shift)

    ttf = TTFont(sys.argv[1])
    widths = {}
    for code, glyph in ttf.getBestCmap().items():
        w = round(ttf["hmtx"][glyph][0] / ttf["head"].unitsPerEm / 0.075)
        if w != 14 and code < 0x10000:
            widths.setdefault(w, []).append(code)
    lines = [f"{w}={','.join(f'{c:x}' for c in sorted(cs))}\n" for w, cs in sorted(widths.items())]
    (ROOT / "plugin/src/main/resources/tip_widths.properties").write_text(
        "# gen_tooltip.py가 만든다. 도트 폭=글자들. 없으면 14\n" + "".join(lines), encoding="utf-8")

    TEX.mkdir(parents=True, exist_ok=True)
    images, glyphs, code = [], {}, 0xE400

    def add(name, file, height, ascent, width):
        nonlocal code
        images.append({"type": "bitmap", "file": file, "height": height, "ascent": ascent, "chars": [chr(code)]})
        glyphs[name] = (code, width)
        code += 1

    for h in PANEL_HEIGHTS:
        for i in range(8):
            w = 1 << i
            Image.new("RGBA", (w, h), (62, 68, 98, 170)).save(TEX / f"panel_{w}_{h}.png")
            add(f"panel_{w}_{h}", f"dungeontrain:font/tip/panel_{w}_{h}.png", h, -3, w)
    cd = Image.new("RGBA", (14, 14), (34, 35, 40, 255))
    d = ImageDraw.Draw(cd)
    d.ellipse((2, 2, 11, 11), outline=(255, 255, 255, 255))
    d.pieslice((2, 2, 11, 11), -90, 150, fill=(255, 255, 255, 255))
    cd.save(TEX / "cooldown.png")
    add("cooldown", "dungeontrain:font/tip/cooldown.png", 7, -11, 7)
    for p in sorted((DT / "textures/font/hud").glob("*.png")):
        if p.stem.startswith(("skill_", "key_")) and p.stem not in ("skill_frame", "skill_shade"):
            im = Image.open(p)
            add(p.stem, f"dungeontrain:font/hud/{p.name}", im.height, 4, im.width)
    font("tip_image", images)
    (ROOT / "plugin/src/main/resources/tip_glyphs.properties").write_text(
        "# gen_tooltip.py가 만든다. 이름=글자 번호,폭\n" + "".join(f"{k}={c:x},{w}\n" for k, (c, w) in glyphs.items()), encoding="utf-8")

    out = DT / "textures/gui/sprites/tooltip"
    out.mkdir(parents=True, exist_ok=True)
    back = Image.new("RGBA", (100, 100))
    ImageDraw.Draw(back).rectangle((6, 6, 93, 93), fill=(24, 26, 40, 242))
    back.save(out / "item_background.png")
    Image.new("RGBA", (100, 100)).save(out / "item_frame.png")
    meta = json.dumps({"gui": {"scaling": {"type": "nine_slice", "width": 100, "height": 100, "border": 9}}}) + "\n"
    for n in ("background", "frame"):
        (out / f"item_{n}.png.mcmeta").write_text(meta)
    print(f"그림 {len(glyphs)}개, 폭 {len(widths)}종")


if __name__ == "__main__":
    main()
