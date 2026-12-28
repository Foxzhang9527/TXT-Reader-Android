#!/usr/bin/env python3
"""Restore binary project files from their base64 copies.

- app/b64/**.b64            -> app/** (launcher icon, signing key)
- app/assets/index.html.gz.b64.partN -> app/assets/index.html (gzip + base64)
"""
import base64, gzip, pathlib

root = pathlib.Path(__file__).resolve().parent.parent
app = root / "app"

src = app / "b64"
for f in sorted(src.rglob("*.b64")):
    dest = app / f.relative_to(src).with_suffix("")
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_bytes(base64.b64decode(f.read_text()))
    print("restored", dest.relative_to(root))

parts = sorted(app.glob("assets/index.html.gz.b64.part*"))
if parts:
    blob = "".join(p.read_text().strip() for p in parts)
    out = app / "assets" / "index.html"
    out.write_bytes(gzip.decompress(base64.b64decode(blob)))
    print("restored", out.relative_to(root), f"({out.stat().st_size} bytes)")
