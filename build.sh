#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ]; then
  for candidate in "$HOME/Android/Sdk" "$HOME/Library/Android/sdk" "/usr/lib/android-sdk"; do
    if [ -d "$candidate/platforms" ]; then
      SDK="$candidate"
      break
    fi
  done
fi
if [ -z "$SDK" ] || [ ! -d "$SDK" ]; then
  echo "找不到 Android SDK。请设置 ANDROID_HOME，或把 SDK 装到默认位置。" >&2
  exit 1
fi

ANDROID_JAR="$SDK/platforms/android-34/android.jar"
if [ ! -f "$ANDROID_JAR" ]; then
  echo "缺少 $ANDROID_JAR。请先执行: sdkmanager \"platforms;android-34\"" >&2
  exit 1
fi

BT_DIR="${ANDROID_BUILD_TOOLS:-}"
if [ -z "$BT_DIR" ] || [ ! -d "$BT_DIR" ]; then
  BT_DIR="$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -1 || true)"
fi
if [ -z "$BT_DIR" ] || [ ! -d "$BT_DIR" ]; then
  echo "找不到 Android build-tools。请先执行: sdkmanager \"build-tools;34.0.0\"" >&2
  exit 1
fi

AAPT2="$BT_DIR/aapt2"
D8="$BT_DIR/d8"
ZIPALIGN="$BT_DIR/zipalign"
APKSIGNER="$BT_DIR/apksigner"
if [ ! -x "$AAPT2" ] || [ ! -x "$D8" ] || [ ! -x "$APKSIGNER" ]; then
  echo "build-tools 中缺少 aapt2、d8 或 apksigner：$BT_DIR" >&2
  exit 1
fi
if [ ! -x "$ZIPALIGN" ]; then
  ZIPALIGN="$(command -v zipalign || true)"
fi
if [ -z "$ZIPALIGN" ]; then
  echo "找不到 zipalign" >&2
  exit 1
fi
for tool in javac keytool zip; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "缺少命令: $tool（需要 JDK 17+ 与 zip）" >&2
    exit 1
  fi
done

BUILD=build
DIST=dist
APK_NAME="PhigrosChartClicker.apk"
rm -rf "$BUILD" "$DIST"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$DIST"

"$AAPT2" compile --dir res -o "$BUILD/res.zip"
"$AAPT2" link -o "$BUILD/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml \
  --java "$BUILD/gen" \
  --min-sdk-version 21 \
  --target-sdk-version 29 \
  --version-code 1 \
  --version-name 0.1.1 \
  "$BUILD/res.zip"

find src "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
javac --release 8 -encoding UTF-8 -d "$BUILD/classes" -classpath "$ANDROID_JAR" @"$BUILD/sources.txt"

mapfile -t CLASS_FILES < <(find "$BUILD/classes" -name '*.class' | sort)
"$BT_DIR/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$BUILD/dex" "${CLASS_FILES[@]}"

cp "$BUILD/unsigned.apk" "$BUILD/unsigned-dex.apk"
(cd "$BUILD/dex" && zip -q -u ../unsigned-dex.apk classes.dex)
"$ZIPALIGN" -f -p 4 "$BUILD/unsigned-dex.apk" "$BUILD/aligned.apk"

KEYSTORE="${KEYSTORE:-keystore/debug.jks}"
if [ -n "${KEYSTORE_JKS:-}" ] && [ ! -f "$KEYSTORE" ]; then
  mkdir -p "$(dirname "$KEYSTORE")"
  echo "$KEYSTORE_JKS" | base64 -d > "$KEYSTORE"
fi
KEY_ALIAS="${KEY_ALIAS:-debug}"
STORE_PASS="${STORE_PASS:-android}"
KEY_PASS="${KEY_PASS:-android}"
mkdir -p "$(dirname "$KEYSTORE")"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -storepass "$STORE_PASS" -keypass "$KEY_PASS" \
    -alias "$KEY_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Phigros Chart Clicker"
fi

OUT="$DIST/$APK_NAME"
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass "pass:$STORE_PASS" --key-pass "pass:$KEY_PASS" \
  --ks-key-alias "$KEY_ALIAS" --out "$OUT" "$BUILD/aligned.apk"
"$APKSIGNER" verify "$OUT" > "$BUILD/verify.txt"
echo "APK: $OUT"
