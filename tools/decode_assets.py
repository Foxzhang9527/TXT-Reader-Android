#!/usr/bin/env python3
"""Restore binary/text project files from their repository-safe copies.

- app/b64/**.b64 (+ optional .b64.partN chunks) -> app/** (launcher icon, signing key)
- app/assets/index-v2.gz.b64.part*                -> app/assets/index.html (gzip + base64)
  (falls back to the older app/assets/index.html.gz.b64.part* chunks if the v2 ones are absent)
- app/assets/page-patch-v3.gz.b64.part*           -> JSON [[old,new],...] rules applied to index.html
- app/assets/page-patch-v4.gz.b64.part*           -> more rules applied on top of v3 (if present)
- app/assets/page-patch-v5.gz.b64.part*           -> more rules applied on top of v4 (if present)
- app/assets/page-patch-v6.gz.b64.part*           -> more rules applied on top of v5 (if present)
- app/assets/page-patch-v7.gz.b64.part*           -> more rules applied on top of v6 (if present)
- app/assets/page-patch-v8.gz.b64.part*           -> more rules applied on top of v7 (if present)
- app/assets/page-patch-v9.gz.b64.part*           -> rules applied on top of v8 (if present)
- app/assets/page-patch-v10.gz.b64.part*          -> rules applied on top of v9 (if present)
- app/assets/page-patch-v11.gz.b64.part*          -> rules applied on top of v10 (if present)
- app/assets/page-patch-v12.gz.b64.part*          -> rules applied on top of v11 (if present)
- app/assets/page-patch-v13.gz.b64.part*          -> rules applied on top of v12 (if present)
- app/assets/page-patch-v14.gz.b64.part*          -> rules applied on top of v13 (if present)
- app/assets/page-patch-v15.gz.b64.part*          -> rules applied on top of v14 (if present)
- app/assets/page-patch-v16.gz.b64.part*          -> rules applied on top of v15 (if present)
- app/assets/page-patch-v17.gz.b64.part*          -> rules applied on top of v16 (if present)
- app/assets/page-patch-v18.gz.b64.part*          -> rules applied on top of v17 (if present)
- app/assets/page-patch-v19.gz.b64.part*          -> rules applied on top of v18 (if present)
- app/b64src/**.gz.b64.partNN                     -> app/src/** (Java sources, gzip + base64)

If a "<name>.b64.fix" file sits next to a .b64 file, its "index=char" lines
patch the base64 text before decoding (repairs copy typos from manual edits).
"""
import base64, gzip, json, pathlib, sys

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

    for pname in ("page-patch-v3.gz.b64.part*", "page-patch-v4.gz.b64.part*", "page-patch-v5.gz.b64.part*", "page-patch-v6.gz.b64.part*", "page-patch-v7.gz.b64.part*", "page-patch-v8.gz.b64.part*", "page-patch-v9.gz.b64.part*", "page-patch-v10.gz.b64.part*", "page-patch-v11.gz.b64.part*", "page-patch-v12.gz.b64.part*", "page-patch-v13.gz.b64.part*", "page-patch-v14.gz.b64.part*", "page-patch-v15.gz.b64.part*", "page-patch-v16.gz.b64.part*", "page-patch-v17.gz.b64.part*", "page-patch-v18.gz.b64.part*", "page-patch-v19.gz.b64.part*", "page-patch-v20.gz.b64.part*", "page-patch-v21.gz.b64.part*", "page-patch-v22.gz.b64.part*", "page-patch-v23.gz.b64.part*", "page-patch-v24.gz.b64.part*", "page-patch-v25.gz.b64.part*", "page-patch-v26.gz.b64.part*", "page-patch-v27.gz.b64.part*", "page-patch-v28.gz.b64.part*", "page-patch-v29.gz.b64.part*", "page-patch-v30.gz.b64.part*", "page-patch-v31.gz.b64.part*", "page-patch-v32.gz.b64.part*", "page-patch-v33.gz.b64.part*", "page-patch-v34.gz.b64.part*", "page-patch-v35.gz.b64.part*", "page-patch-v36.gz.b64.part*", "page-patch-v37.gz.b64.part*", "page-patch-v38.gz.b64.part*", "page-patch-v39.gz.b64.part*", "page-patch-v40.gz.b64.part*", "page-patch-v41.gz.b64.part*", "page-patch-v42.gz.b64.part*", "page-patch-v43.gz.b64.part*", "page-patch-v44.gz.b64.part*", "page-patch-v45.gz.b64.part*", "page-patch-v46.gz.b64.part*", "page-patch-v47.gz.b64.part*", "page-patch-v48.gz.b64.part*", "page-patch-v49.gz.b64.part*", "page-patch-v50.gz.b64.part*", "page-patch-v51.gz.b64.part*"):
        patch = sorted(app.glob("assets/" + pname))
        if not patch:
            continue
        raw = gzip.decompress(base64.b64decode("".join(p.read_text().strip() for p in patch)))
        rules = json.loads(raw.decode("utf-8"))
        text = out.read_text(encoding="utf-8")
        for i, rule in enumerate(rules):
            old, new = rule[0], rule[1]
            if text.count(old) != 1:
                print(f"PAGE PATCH FAILED at {pname} rule {i}")
                sys.exit(1)
            text = text.replace(old, new, 1)
        out.write_bytes(text.encode("utf-8"))
        print("patched", out.relative_to(root), pname, f"({out.stat().st_size} bytes, {len(rules)} rules)")

jroot = app / "b64src"
for first in sorted(jroot.rglob("*.part00")):
    base = first.name[:-len(".part00")]          # e.g. MainActivity.java.gz.b64
    rel = first.relative_to(jroot).parent
    blob = "".join(p.read_text().strip() for p in sorted(first.parent.glob(base + ".part*")))
    dest = app / "src" / rel / base[:-len(".gz.b64")]
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_bytes(gzip.decompress(base64.b64decode(blob)))
    print("restored", dest.relative_to(root), f"({dest.stat().st_size} bytes)")
