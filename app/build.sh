#!/usr/bin/env bash
# TXT Reader for Android - APK build script (no Gradle: aapt2 + javac + d8 + zipalign + apksigner)
# Works locally and on GitHub Actions runners.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(dirname "$HERE")"

# --- locate Android SDK ---
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [ -z "$SDK" ] || [ ! -d "$SDK" ]; then
  if [ -d /home/user/android-sdk ]; then SDK=/home/user/android-sdk; fi
fi
if [ -z "$SDK" ] || [ ! -d "$SDK" ]; then
  echo "Android SDK not found (set ANDROID_SDK_ROOT)" >&2; exit 1
fi

# --- locate JDK 17 (local box has one outside PATH) ---
if [ -d /home/user/jdk/jdk-17.0.21.1+2/bin ]; then
  export PATH="/home/user/jdk/jdk-17.0.21.1+2/bin:$PATH"
fi

BT="$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -1)"
if [ -n "${ANDROID_BUILD_TOOLS_VERSION:-}" ] && [ -d "$SDK/build-tools/$ANDROID_BUILD_TOOLS_VERSION" ]; then
  BT="$SDK/build-tools/$ANDROID_BUILD_TOOLS_VERSION"
fi
if [ -d "$SDK/platforms/android-35" ]; then
  ANDROID_JAR="$SDK/platforms/android-35/android.jar"
else
  ANDROID_JAR="$(ls "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1)"
fi
[ -x "$BT/aapt2" ] || { echo "aapt2 not found under $BT" >&2; exit 1; }
[ -f "$ANDROID_JAR" ] || { echo "android.jar not found" >&2; exit 1; }

VER="$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' "$HERE/AndroidManifest.xml" | head -1)"
VC="$(sed -n 's/.*android:versionCode="\([0-9]*\)".*/\1/p' "$HERE/AndroidManifest.xml" | head -1)"
OUT="$HERE/build"
NAME="${APK_NAME:-TXT阅读器-v$VER.apk}"

# --- bundled offline TTS (sherpa-onnx engine + Chinese voice model) ---
VENDOR="$HERE/vendor"
SHERPA_JAR="$VENDOR/sherpa-classes.jar"
KOTLIN_JAR="$VENDOR/kotlin-stdlib.jar"
NEO_LIBS=("$VENDOR/jni/arm64-v8a/libonnxruntime.so" "$VENDOR/jni/arm64-v8a/libsherpa-onnx-jni.so")
PROXY_BIN="$VENDOR/jni/arm64-v8a/libmihomo.so"
NEO_ASSETS="$VENDOR/assets/tts"
for f in "$SHERPA_JAR" "$KOTLIN_JAR" "${NEO_LIBS[@]}" "$PROXY_BIN" \
         "$NEO_ASSETS/model.onnx" "$NEO_ASSETS/voices.bin" "$NEO_ASSETS/tokens.txt" \
         "$NEO_ASSETS/lexicon-us-en.txt" "$NEO_ASSETS/lexicon-zh.txt" \
         "$NEO_ASSETS/phone-zh.fst" "$NEO_ASSETS/date-zh.fst" "$NEO_ASSETS/number-zh.fst" \
         "$NEO_ASSETS/espeak-ng-data/phontab" "$NEO_ASSETS/dict/jieba.dict.utf8"; do
  if [ ! -f "$f" ]; then
    echo "missing bundled TTS file: $f" >&2
    echo "(see .github/workflows/release.yml 'Fetch on-device TTS' step for how they are prepared)" >&2
    exit 1
  fi
done

rm -rf "$OUT"
mkdir -p "$OUT"/{gen,cls,dex}

# 0. page + optional bundled books live in assets/ (seed txt files may be absent in CI builds)
ls -la "$HERE/assets/index.html"
ls "$HERE/assets/"seed-*.txt 2>/dev/null || echo "(no bundled seed books in this build)"

# 1. compile resources
"$BT/aapt2" compile --dir "$HERE/res" -o "$OUT/res.zip"

# 2. link resources + pack assets
"$BT/aapt2" link \
  -I "$ANDROID_JAR" \
  --manifest "$HERE/AndroidManifest.xml" \
  -A "$HERE/assets" \
  --java "$OUT/gen" \
  --min-sdk-version 24 \
  --target-sdk-version 34 \
  -o "$OUT/unsigned.apk" \
  "$OUT/res.zip"

# 3. compile Java
find "$HERE/src" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -nowarn \
  -bootclasspath "$ANDROID_JAR" -classpath "$ANDROID_JAR:$SHERPA_JAR:$KOTLIN_JAR" \
  -d "$OUT/cls" @"$OUT/sources.txt"

# 4. dex
find "$OUT/cls" -name '*.class' > "$OUT/classes.txt"
"$BT/d8" --release --min-api 24 --lib "$ANDROID_JAR" \
  --output "$OUT/dex" @"$OUT/classes.txt" "$SHERPA_JAR" "$KOTLIN_JAR"

# 5. add classes.dex to the APK
( cd "$OUT/dex" && zip -q -j "$OUT/unsigned.apk" classes.dex )

# 5b. bundled offline TTS: native libs + voice model, stored (not compressed) so the
#     engine can read assets with AAsset_getBuffer and load .so in place
STAGE="$OUT/apkstage"
mkdir -p "$STAGE/lib/arm64-v8a" "$STAGE/assets/tts"
cp "${NEO_LIBS[@]}" "$PROXY_BIN" "$STAGE/lib/arm64-v8a/"
TD_DIR="$VENDOR/jni/arm64-v8a"
if [ -f "$TD_DIR/libtdjson.so" ] && [ -f "$TD_DIR/libtdjni.so" ]; then
  cp "$TD_DIR/libtdjson.so" "$TD_DIR/libtdjni.so" "$STAGE/lib/arm64-v8a/"
else
  echo "WARN: TDLib native libs not found; Telegram module will be unavailable in this build" >&2
fi
cp -r "$NEO_ASSETS"/* "$STAGE/assets/tts/"
( cd "$STAGE" && zip -0 -q -r "$OUT/unsigned.apk" lib assets )

# 6. align
"$BT/zipalign" -p -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

# 7. sign with the fixed project key (same key across versions so updates install in place)
KS="$HERE/bookpage.keystore"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -alias bookpage -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass bookpage123 -keypass bookpage123 \
    -dname "CN=Shuye Reader, O=Personal, C=CN" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KS" --ks-key-alias bookpage \
  --ks-pass pass:bookpage123 --key-pass pass:bookpage123 \
  --min-sdk-version 24 \
  --out "$OUT/final.apk" "$OUT/aligned.apk"

cp "$OUT/final.apk" "$PROJ/$NAME"
echo "BUILT: $PROJ/$NAME (versionName=$VER versionCode=$VC)"
ls -lh "$PROJ/$NAME"
