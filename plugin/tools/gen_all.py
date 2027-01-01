#!/usr/bin/env python3
"""모델에서 나오는 그림을 전부 다시 만든다. 빌드가 부르므로 직접 돌릴 일은 없다.

    python3 plugin/tools/gen_all.py     (Pillow, numpy, fonttools 필요)
"""
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
FONT = str(HERE.parents[1] / "resourcepack/assets/dungeontrain/font/gyeolui.ttf")

for script, *args in (["gen_models"], ["gen_grips"], ["gen_hud_icons"], ["gen_hud", FONT], ["gen_tooltip", FONT], ["gen_worn"]):
    subprocess.run([sys.executable, str(HERE / f"{script}.py"), *args], check=True)
