#!/usr/bin/env python3
"""도감의 새로고침 버튼이 받아 갈 내용을 build/catalog에 나눠 적는다. 아티팩트 DB의 catalog/meta, catalog/p0, p1...로 올린다.

    python3 plugin/tools/catalog_docs.py     (catalog/items.html을 만든 뒤)
"""
import datetime
import hashlib
import json
from pathlib import Path

PLUGIN = Path(__file__).resolve().parents[1]
LIMIT = 200_000  # 문서 하나는 256KiB까지다

html = (PLUGIN / "catalog/items.html").read_text()
start = html.index('id="data">') + len('id="data">')
text = json.dumps(json.loads(html[start:html.index("</script>", start)]), ensure_ascii=False, separators=(",", ":"))
stamp = hashlib.sha1(text.encode()).hexdigest()[:12]
parts, size = [[]], 0
for c in text:
    n = len(json.dumps(c, ensure_ascii=False).encode()) - 2
    if size + n > LIMIT:
        parts.append([])
        size = 0
    parts[-1].append(c)
    size += n
out = PLUGIN / "build/catalog"
out.mkdir(parents=True, exist_ok=True)
for old in out.glob("*.json"):
    old.unlink()
now = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds")
(out / "meta.json").write_text(json.dumps({"stamp": stamp, "at": now, "parts": len(parts)}))
for i, p in enumerate(parts):
    (out / f"p{i}.json").write_text(json.dumps({"stamp": stamp, "text": "".join(p)}, ensure_ascii=False))
print(stamp, len(parts), "조각")
