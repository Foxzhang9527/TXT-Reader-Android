# TXT Reader for Android

A lightweight offline TXT novel reader for Android, packaged as a single APK (no runtime dependencies, no Gradle required to build).

## Features

- **Local TXT import** – pick one or more `.txt` files from the phone; chapters are auto-detected from `第N章` headings (or split into fixed-size blocks when no headings exist).
- **Built-in books** – full-text Chinese web novels can be bundled into the APK as `app/assets/seed-*.txt` (not stored in this repository because of size).
- **Reader** – 5 page-turn animations (simulation / cover / slide / vertical scroll / none), reading settings (font size, 8 fonts, 14 background themes, page-turn mode, line height), brightness dimmer, eye-care tint, auto-read, a one-tap **听书** (Listen) button in the reader bottom bar in place of the old night-mode shortcut, catalog drawer, history, progress saved automatically (exact chapter + scroll position restored in every page-turn mode, including vertical scroll). Chapters continue seamlessly: in vertical scroll mode the next chapter is appended automatically as you approach the chapter end (and short chapters are padded until scrollable), so you keep reading without tapping 下一章; page-turn modes also roll over to the next chapter when turning past the last page, including auto-read.
- **Shelf** – long-press a cover to delete that single book (protected against the Android text-selection/context menu), or tap **多选** (multi-select) to pick several books and delete them in one go.
- **Online search** – built-in free source (bxwx9.org) plus Legado/阅读-style JSON book-source import (HTML/CSS rules only; JS and JSON rule sources are not supported). Whole books can be downloaded straight into the shelf; newly imported book sources are enabled by default.
- **Listen mode (built-in offline voice)** – reads chapters aloud sentence by sentence with the bundled **Kokoro v1.1 full-precision Chinese model** (sherpa-onnx runtime + kokoro-multi-lang-v1_1, 24 kHz, 103 speakers, no network and no system TTS engine required). Six Chinese female voices are selectable in Settings (自然女声 / 温柔女声 / 清亮女声 / 知性女声 / 御姐女声 / 清甜女声), with pitch / speed / volume adjusted per sentence from the text (dialogue, anger, sadness, excitement, …) and peak normalization for loud, clear playback. A system-TTS engine can be selected in Settings as a fallback. Tapping *开启听书* from the home Settings tab automatically opens the most recently read book (or the first book on the shelf) and continues from the last reading position. The previous MeloTTS model and the older 8 kHz aishell3 model have been removed.
- **In-app update (works without a proxy in mainland China)** – on startup (and via the *检查更新* link on the shelf) the app first reads `latest.json` from `raw.githubusercontent.com`, falling back to the jsDelivr mirror; the manifest points `apk_url` at a direct domestic CDN download (usually `aka.doubaocdn.com`). If both manifests are unreachable it falls back to the GitHub Releases API. A newer version shows a banner and offers to download the APK through the system download manager.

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
APK_NAME=TXTReader-v1.24.apk bash app/build.sh
```

The build also needs the bundled offline TTS files (not stored in git) under `app/vendor/`:

```
app/vendor/sherpa-classes.jar                 classes.jar from sherpa-onnx-2.0.4.aar
app/vendor/kotlin-stdlib.jar                  kotlin-stdlib-1.9.24.jar
app/vendor/jni/arm64-v8a/libonnxruntime.so    from the same AAR (arm64-v8a)
app/vendor/jni/arm64-v8a/libsherpa-onnx-jni.so
app/vendor/assets/tts/{model.onnx,voices.bin,tokens.txt,lexicon-us-en.txt,lexicon-zh.txt,
  phone-zh.fst,date-zh.fst,number-zh.fst,espeak-ng-data/,dict/}
                                              from kokoro-multi-lang-v1_1.tar.bz2
```

The `Fetch bundled TTS engine and voice model` step of the workflow downloads and unpacks them automatically (public GitHub / Maven URLs).

Optionally place `seed-*.txt` files under `app/assets/` (plus matching entries in `SEEDS` inside `index.html`) to bundle books into the APK.

## Continuous build & updates

Every push that changes `app/**` or the workflow file triggers `.github/workflows/release.yml`: the runner builds the APK with the project keystore and publishes/updates the GitHub Release `v<versionName>` with asset `TXTReader-v<versionName>.apk`.

Installed apps read `latest.json` from `https://raw.githubusercontent.com/Foxzhang9527/TXT-Reader-Android/main/latest.json`, then `https://cdn.jsdelivr.net/gh/Foxzhang9527/TXT-Reader-Android@main/latest.json`, and fall back to `https://api.github.com/repos/Foxzhang9527/TXT-Reader-Android/releases/latest`. If the version is newer than the installed `versionName`, a banner appears on the shelf; tapping it downloads the APK from `apk_url` (a direct domestic CDN link) and hands it to the system installer. Because the signing key is identical, the new version installs over the old one and keeps all books and reading progress.

To ship a new version:

1. Bump `android:versionCode` and `android:versionName` in `app/AndroidManifest.xml` and push to `main`; wait for the workflow to finish.
2. Upload the built APK to the CDN and get its direct URL.
3. Run `python3 tools/make_update_manifest.py --apk <apk> --url <cdn-url> --notes "..."` and push the updated `latest.json` to `main`.

## Notes

- Release APKs built by CI do not contain the bundled novels, to keep the repository small; existing installs keep their books across updates.
- Release APKs ship the offline TTS engine and full Kokoro v1.1 model (about 400 MB extra, arm64-v8a devices only); the APK is large (~450 MB).
- The built-in online source and imported book sources scrape third-party free websites. They are meant for personal reading only; sites may change or go offline at any time.
- `app/bookpage.keystore` (restored from `app/b64/`) is a copy of a personal signing key with a documented password; it is published only so that automatic update builds keep the same signature.
