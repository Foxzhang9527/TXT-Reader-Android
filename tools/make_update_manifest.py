#!/usr/bin/env python3
"""Write latest.json at the repository root for the in-app updater.

The app reads this manifest from raw.githubusercontent.com (jsDelivr mirror as
fallback) so it does not depend on api.github.com, and downloads the APK from
the direct url stored in "apk_url" (normally a domestic CDN link).

Usage:
  python3 tools/make_update_manifest.py --apk path/to/TXTReader-v1.24.apk \
      --url https://aka.doubaocdn.com/s/xxxx --notes "What changed"
"""
import argparse, hashlib, json, pathlib, re

root = pathlib.Path(__file__).resolve().parent.parent
manifest_xml = (root / "app" / "AndroidManifest.xml").read_text(encoding="utf-8")
version = re.search(r'android:versionName="([^"]+)"', manifest_xml).group(1)

ap = argparse.ArgumentParser()
ap.add_argument("--apk", required=True, help="built APK used to compute sha256")
ap.add_argument("--url", required=True, help="direct APK url (CDN mirror)")
ap.add_argument("--fallback", default="", help="fallback APK url (defaults to GitHub Release asset)")
ap.add_argument("--notes", default="", help="short release notes shown in the update prompt")
args = ap.parse_args()

apk = pathlib.Path(args.apk)
h = hashlib.sha256()
with apk.open("rb") as f:
    for chunk in iter(lambda: f.read(1 << 20), b""):
        h.update(chunk)

fallback = args.fallback or (
    "https://github.com/Foxzhang9527/TXT-Reader-Android/releases/download/"
    "v%s/TXTReader-v%s.apk" % (version, version)
)
data = {
    "version": version,
    "apk_url": args.url,
    "fallback_url": fallback,
    "sha256": h.hexdigest(),
    "notes": args.notes,
}
out = root / "latest.json"
out.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(out)
print(out.read_text(encoding="utf-8"))
