#!/usr/bin/env python3
"""Restore binary project files from their base64 copies.

- app/b64/**.b64 (+ optional .b64.partN chunks) -> app/** (launcher icon, signing key)
- app/assets/index-v2.gz.b64.part*                -> app/assets/index.html (gzip + base64)
  (falls back to the older app/assets/index.html.gz.b64.part* chunks if the v2 ones are absent)

If a "<name>.b64.fix" file sits next to a .b64 file, its "index=char" lines
patch the base64 text before decoding (repairs copy typos from manual edits).
"""
import base64, gzip, pathlib

root = pathlib.Path(__file__).resolve().parent.parent
app = root / "app"


def read_b64(f):
    text = f.read_text().strip()
    for p in sorted(f.parent.glob(f.name + ".part*")):
        text += p.read_text().strip()
    fix = f.with_name(f.name + ".fix")
    if fix.exists():
        chars = list(text)
        for line in fix.read_text().splitlines():
            line = line.strip()
            if "=" in line:
                idx, ch = line.split("=", 1)
                chars[int(idx)] = ch
        text = "".join(chars)
    return text


src = app / "b64"
for f in sorted(src.rglob("*.b64")):
    dest = app / f.relative_to(src).with_suffix("")
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_bytes(base64.b64decode(read_b64(f)))
    print("restored", dest.relative_to(root))

parts = sorted(app.glob("assets/index-v2.gz.b64.part*"))
if not parts:
    parts = sorted(app.glob("assets/index.html.gz.b64.part*"))
if parts:
    blob = "".join(p.read_text().strip() for p in parts)
    out = app / "assets" / "index.html"
    out.write_bytes(gzip.decompress(base64.b64decode(blob)))
    print("restored", out.relative_to(root), f"({out.stat().st_size} bytes)")
