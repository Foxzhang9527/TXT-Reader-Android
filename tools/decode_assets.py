#!/usr/bin/env python3
"""Restore project files from repo-safe copies (gzip+base64 chunks and incremental page patches)."""
import base64, gzip, json, pathlib, re, sys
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

parts = sorted(app.glob("assets/index-v2.gz.b64.part*")) or sorted(app.glob("assets/index.html.gz.b64.part*"))
if parts:
    blob = "".join(p.read_text().strip() for p in parts)
    out = app / "assets" / "index.html"
    out.write_bytes(gzip.decompress(base64.b64decode(blob)))
    print("restored", out.relative_to(root), f"({out.stat().st_size} bytes)")
    seen = {}
    for p in sorted(app.glob("assets/page-patch-v*.gz.b64.part*")):
        m = re.match(r"(page-patch-v\d+)\.gz\.b64\.part", p.name)
        if m:
            seen.setdefault(m.group(1), []).append(p)
    for name in sorted(seen, key=lambda n: int(re.search(r"v(\d+)", n).group(1))):
        blob = "".join(p.read_text().strip() for p in seen[name])
        rules = json.loads(gzip.decompress(base64.b64decode(blob)).decode("utf-8"))
        text = out.read_text(encoding="utf-8")
        for i, (old, new) in enumerate(rules):
            if text.count(old) != 1:
                print(f"PAGE PATCH FAILED at {name}.gz.b64 rule {i}")
                sys.exit(1)
            text = text.replace(old, new, 1)
        out.write_bytes(text.encode("utf-8"))
        print("patched", out.relative_to(root), name + ".gz.b64", f"({out.stat().st_size} bytes, {len(rules)} rules)")

jroot = app / "b64src"
for first in sorted(jroot.rglob("*.part00")):
    base = first.name[:-len(".part00")]
    blob = "".join(p.read_text().strip() for p in sorted(first.parent.glob(base + ".part*")))
    dest = app / "src" / first.relative_to(jroot).parent / base[:-len(".gz.b64")]
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_bytes(gzip.decompress(base64.b64decode(blob)))
    print("restored", dest.relative_to(root), f"({dest.stat().st_size} bytes)")
