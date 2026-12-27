#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
if [ -z "${JAVA_HOME:-}" ] && [ -d "$HOME/workspace/tools/jdk" ]; then JAVA_HOME="$HOME/workspace/tools/jdk"; fi
if [ -n "${JAVA_HOME:-}" ]; then export JAVA_HOME; export PATH="$JAVA_HOME/bin:$PATH"; fi
SDK="${ANDROID_SDK:-${ANDROID_HOME:-$HOME/workspace/tools/android-sdk}}"
if [ -d "$SDK/build-tools/36.0.0" ]; then
  BT="$SDK/build-tools/36.0.0"
else
  BT="$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -n 1)"
fi
ANDROID_JAR="$SDK/platforms/android-36/android.jar"
OUT_DIR="${OUT_DIR:-.}"; mkdir -p "$OUT_DIR"
# Launcher icons ship base64-encoded (icons-base64/); restore if missing.
if [ ! -f res/mipmap-xxxhdpi/ic_launcher.png ] && [ -d icons-base64 ]; then
  find icons-base64 -name '*.b64' | while read -r f; do
    rel="${f#icons-base64/}"; rel="${rel%.b64}"
    mkdir -p "res/$(dirname "$rel")"
    base64 -d "$f" > "res/$rel"
  done
fi
# Signing key: reuse the private keystore if provided, else create a local one.
KEYSTORE="${LIPI_KEYSTORE:-private/release.keystore}"
KEYPASS_FILE="${LIPI_KEYPASS_FILE:-private/keystore-password.txt}"
rm -rf build/gen build/classes build/dex build/compiled.zip build/unsigned.apk build/aligned.apk
mkdir -p build/gen build/classes build/dex
"$BT/aapt2" compile --dir res -o build/compiled.zip
ASSETS_ARG=""
if [ -d assets ]; then ASSETS_ARG="-A assets"; fi
"$BT/aapt2" link -o build/unsigned.apk -I "$ANDROID_JAR" --manifest AndroidManifest.xml \
  --java build/gen --min-sdk-version 26 --target-sdk-version 36 \
  --version-code 18 --version-name 1.2.0 $ASSETS_ARG build/compiled.zip
find src build/gen -name '*.java' > build/sources.txt
javac -encoding UTF-8 -source 8 -target 8 -classpath "$ANDROID_JAR" -d build/classes @build/sources.txt
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output build/dex $(find build/classes -name '*.class')
cd build/dex && zip -q ../unsigned.apk classes.dex && cd ../..
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
if [ ! -f "$KEYSTORE" ]; then
  mkdir -p "$(dirname "$KEYSTORE")" && chmod 700 "$(dirname "$KEYSTORE")"
  if [ ! -f "$KEYPASS_FILE" ]; then
    python3 -c "import secrets,string; print(''.join(secrets.choice(string.ascii_letters+string.digits) for _ in range(24)))" > "$KEYPASS_FILE"
    chmod 600 "$KEYPASS_FILE"
  fi
  keytool -genkeypair -keystore "$KEYSTORE" -alias lipikeyboard -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass "$(cat "$KEYPASS_FILE")" -keypass "$(cat "$KEYPASS_FILE")" \
    -dname "CN=Lipi Keyboard, O=Adda, C=BD" >/dev/null 2>&1
  chmod 600 "$KEYSTORE"
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-key-alias lipikeyboard \
  --ks-pass "file:$KEYPASS_FILE" --out "$OUT_DIR/LipiKeyboard.apk" build/aligned.apk
rm -f "$OUT_DIR/LipiKeyboard.apk.idsig"
echo "Built: $OUT_DIR/LipiKeyboard.apk"
