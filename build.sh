#!/usr/bin/env bash
set -euo pipefail

export PATH="/home/sourav/.local/jdk-17/bin:$PATH"
JDK="/home/sourav/.local/jdk-17/bin"
BT="/home/sourav/Android/Sdk/build-tools/34.0.0"
AJAR="/home/sourav/Android/Sdk/platforms/android-34/android.jar"
PROJ="$(cd "$(dirname "$0")" && pwd)"
BUILD="$PROJ/build"
KS="$PROJ/arrays-release.keystore"
OUT_APK="/home/sourav/Downloads/Linux apps/Arrays.apk"

rm -rf "$BUILD"/*
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"

"$BT/aapt2" compile --dir "$PROJ/res" -o "$BUILD/res.zip"
"$BT/aapt2" link \
  -o "$BUILD/unaligned.apk" \
  -I "$AJAR" \
  --manifest "$PROJ/AndroidManifest.xml" \
  --java "$BUILD/gen" \
  "$BUILD/res.zip" \
  --auto-add-overlay

mapfile -t SRCS < <(find "$BUILD/gen" "$PROJ/src" -name "*.java")
"$JDK/javac" -source 11 -target 11 -classpath "$AJAR" -d "$BUILD/classes" "${SRCS[@]}"

mapfile -t CLASSES < <(find "$BUILD/classes" -name "*.class")
"$BT/d8" --lib "$AJAR" --min-api 24 --output "$BUILD/dex" "${CLASSES[@]}"

(cd "$BUILD/dex" && "$JDK/jar" uf "$BUILD/unaligned.apk" classes.dex)
"$BT/zipalign" -f -p 4 "$BUILD/unaligned.apk" "$BUILD/aligned.apk"

"$BT/apksigner" sign \
  --ks "$KS" \
  --ks-key-alias arrays \
  --ks-pass pass:arrays1234 \
  --key-pass pass:arrays1234 \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$OUT_APK" \
  "$BUILD/aligned.apk"

"$BT/apksigner" verify --verbose "$OUT_APK"
ls -lh "$OUT_APK"
