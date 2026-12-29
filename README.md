# TXT Reader for Android

A lightweight offline TXT novel reader for Android, packaged as a single APK (no runtime dependencies, no Gradle required to build).

## Features

- **Local TXT import** – pick one or more `.txt` files from the phone; chapters are auto-detected from `第N章` headings (or split into fixed-size blocks when no headings exist).
- **Built-in books** – full-text Chinese web novels can be bundled into the APK as `app/assets/seed-*.txt` (not stored in this repository because of size).
- **Reader** – 5 page-turn animations (simulation / cover / slide / vertical scroll / none), reading settings (font size, 8 fonts, 14 background themes, page-turn mode, line height), brightness dimmer, eye-care tint, auto-read, a one-tap **听书** (Listen) button in the reader bottom bar in place of the old night-mode shortcut, catalog drawer, history, progress saved automatically (exact chapter + scroll position restored in every page-turn mode, including vertical scroll). Chapters continue seamlessly: in vertical scroll mode the next chapter is appended automatically as you approach the chapter end (and short chapters are padded until scrollable), so you keep reading without tapping 下一章; page-turn modes also roll over to the next chapter when turning past the last page, including auto-read.
- **Shelf** – tap the **×** button on a cover to delete that single book, or long-press a cover (long press is protected against the Android text-selection/context menu), or tap **多选** (multi-select) to pick several books and delete them in one go.
- **Online search** – built-in free source (bxwx9.org) plus Legado/阅读-style JSON book-source import (HTML/CSS rules only; JS and JSON rule sources are not supported). Whole books can be downloaded straight into the shelf; newly imported book sources are enabled by default.
- **Listen mode (built-in offline voice)** – reads chapters aloud sentence by sentence with a clear female Chinese voice bundled inside the APK (sherpa-onnx runtime + vits-melo-tts-zh_en 44.1 kHz model, no network and no system TTS engine required). Pitch / speed / volume are adjusted per sentence from the text (dialogue, anger, sadness, excitement, …) to give an emotional "big-sister" tone. A system-TTS engine can be selected in Settings as a fallback. Tapping *开启听书* from the home Settings tab automatically opens the most recently read book (or the first book on the shelf) and continues from the last reading position. The previous 8 kHz / 8-voice aishell3 model has been removed and replaced by the single 44.1 kHz MeloTTS voice (清晰女声), with output peak normalization for louder, clearer playback.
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
APK_NAME=TXTReader-v1.21.apk bash app/build.sh
```

The build also needs the bundled offline TTS files (not stored in git) under `app/vendor/`:

```
app/vendor/sherpa-classes.jar                 classes.jar from sherpa-onnx-2.0.4.aar
app/vendor/kotlin-stdlib.jar                  kotlin-stdlib-1.9.24.jar
app/vendor/jni/arm64-v8a/libonnxruntime.so    from the same AAR (arm64-v8a)
app/vendor/jni/arm64-v8a/libsherpa-onnx-jni.so
app/vendor/assets/tts/{model.onnx,lexicon.txt,tokens.txt,phone.fst,date.fst,number.fst,new_heteronym.fst}
                                              from vits-melo-tts-zh_en.tar.bz2
```

The `Fetch bundled TTS engine and voice model` step of the workflow downloads and unpacks them automatically (public GitHub / Maven URLs).

Optionally place `seed-*.txt` files under `app/assets/` (plus matching entries in `SEEDS` inside `index.html`) to bundle books into the APK.

## Continuous build & updates

Every push that changes `app/**` or the workflow file triggers `.github/workflows/release.yml`: the runner builds the APK with the project keystore and publishes/updates the GitHub Release `v<versionName>` with asset `TXTReader-v<versionName>.apk`.

Installed apps poll `https://api.github.com/repos/Foxzhang9527/TXT-Reader-Android/releases/latest`. If the release tag is newer than the installed `versionName`, a banner appears on the shelf; tapping it downloads the APK and hands it to the system installer. Because the signing key is identical, the new version installs over the old one and keeps all books and reading progress.

To ship a new version: bump `android:versionCode` and `android:versionName` in `app/AndroidManifest.xml`, push to `main`, wait for the workflow to finish.

## Notes

- Release APKs built by CI do not contain the bundled novels, to keep the repository small; existing installs keep their books across updates.
- Release APKs ship the offline TTS engine and voice model (about 170 MB extra, arm64-v8a devices only).
- The built-in online source and imported book sources scrape third-party free websites. They are meant for personal reading only; sites may change or go offline at any time.
- `app/bookpage.keystore` (restored from `app/b64/`) is a personal signing key with a documented password; it is published only so that automatic update builds keep the same signature.
