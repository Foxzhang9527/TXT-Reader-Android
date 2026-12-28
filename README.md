# TXT Reader for Android

A lightweight offline TXT novel reader for Android, packaged as a single APK (no runtime dependencies, no Gradle required to build).

## Features

- **Local TXT import** – pick one or more `.txt` files from the phone; chapters are auto-detected from `第N章` headings (or split into fixed-size blocks when no headings exist).
- **Built-in books** – full-text Chinese web novels can be bundled into the APK as `app/assets/seed-*.txt` (not stored in this repository because of size).
- **Reader** – 5 page-turn animations (simulation / cover / slide / vertical scroll / none), 6 themes, brightness dimmer, eye-care tint, font size + font family (serif / sans / kai), line-height, auto-read, catalog drawer, progress saved automatically.
- **Shelf** – long-press a cover to delete one book, or tap **多选** (multi-select) to pick several books and delete them in one go.
- **Online search** – built-in free source (bxwx9.org) plus Legado/阅读-style JSON book-source import (HTML/CSS rules only; JS and JSON rule sources are not supported). Whole books can be downloaded straight into the shelf.
- **In-app update** – on startup (and via the *检查更新* link on the shelf) the app queries the latest GitHub Release of this repository and offers to download a newer APK through the system download manager.

## Project layout

```
app/
  AndroidManifest.xml        package com.shuye.reader, versionCode / versionName
  build.sh                   aapt2 + javac + d8 + zipalign + apksigner build (no Gradle)
  src/com/shuye/reader/      MainActivity (WebView host + native bridges)
  assets/index.html.gz.b64.part*  gzip+base64 of assets/index.html (restored by tools/decode_assets.py)
  res/values/strings.xml     app name
  b64/                       base64 copies of binary files (launcher icon, signing key)
tools/decode_assets.py       restores app/b64/* into place
.github/workflows/release.yml  builds an APK and publishes a GitHub Release on push
```

## Build locally

Requirements: JDK 17, Android SDK (build-tools + a platform jar).

```bash
python3 tools/decode_assets.py      # once, restores icons + signing keystore
APK_NAME=TXTReader-v1.8.apk bash app/build.sh
```

Optionally place `seed-*.txt` files under `app/assets/` (plus matching entries in `SEEDS` inside `index.html`) to bundle books into the APK.

## Continuous build & updates

Every push that changes `app/**` or the workflow file triggers `.github/workflows/release.yml`: the runner builds the APK with the project keystore and publishes/updates the GitHub Release `v<versionName>` with asset `TXTReader-v<versionName>.apk`.

Installed apps poll `https://api.github.com/repos/Foxzhang9527/TXT-Reader-Android/releases/latest`. If the release tag is newer than the installed `versionName`, a banner appears on the shelf; tapping it downloads the APK and hands it to the system installer. Because the signing key is identical, the new version installs over the old one and keeps all books and reading progress.

To ship a new version: bump `android:versionCode` and `android:versionName` in `app/AndroidManifest.xml`, push to `main`, wait for the workflow to finish.

## Notes

- Release APKs built by CI do not contain the bundled novels, to keep the repository small; existing installs keep their books across updates.
- The built-in online source and imported book sources scrape third-party free websites. They are meant for personal reading only; sites may change or go offline at any time.
- `app/bookpage.keystore` (restored from `app/b64/`) is a personal signing key with a documented password; it is published only so that automatic update builds keep the same signature.
