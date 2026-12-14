#!/usr/bin/env bash
# Build the WebView APK that shows the current TubeReap web app.
#
# The APK is a shell around the live UI: it loads localhost:8080 when the
# Termux server runs on the phone, otherwise the public Serveo URL. Downloads
# go through Android's DownloadManager into the public Downloads folder.
#
# Requirements (all available in Termux):
#   openjdk (javac, keytool), aapt2, d8, apksigner, zip, curl
#
# The Android platform jar is downloaded on first use into android/android.jar
# (ignored by git). Override with ANDROID_JAR=/path.
set -euo pipefail

VERSION="0.0.1A"
VERSION_NAME="$VERSION (ALPHA)"
VERSION_CODE="3"

HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$HERE/.." && pwd)"
BUILD="$HERE/build-webapk"
MANIFEST="$HERE/AndroidManifest.xml"
SDK_JAR="${ANDROID_JAR:-$HERE/android.jar}"
KEYSTORE="$HERE/tubereap-release.keystore"
SOURCES="$HERE/webview-src"
APK="$HERE/TubeReap-$VERSION.apk"

for tool in javac keytool aapt2 d8 apksigner zip; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        echo "missing required tool: $tool" >&2
        exit 1
    fi
done

if [ ! -f "$SDK_JAR" ] || ! unzip -l "$SDK_JAR" 'android/view/WindowInsets$Type.class' >/dev/null 2>&1; then
    echo "downloading Android 37 platform jar..."
    mkdir -p "$(dirname "$SDK_JAR")"
    curl -fL -o "$SDK_JAR.tmp" \
        https://raw.githubusercontent.com/Sable/android-platforms/master/android-37/android.jar
    mv "$SDK_JAR.tmp" "$SDK_JAR"
fi

if [ ! -d "$SOURCES" ]; then
    echo "missing webview sources: $SOURCES" >&2
    exit 1
fi

rm -rf "$BUILD"
mkdir -p "$BUILD/classes" "$BUILD/dex" "$BUILD/gen"

echo "compiling resources..."
aapt2 compile --dir "$HERE/res" -o "$BUILD/res.zip"

echo "linking resources..."
aapt2 link -o "$BUILD/base.apk" -I "$SDK_JAR" \
    --manifest "$MANIFEST" \
    -R "$BUILD/res.zip" \
    --java "$BUILD/gen" \
    --auto-add-overlay \
    --min-sdk-version 28 \
    --target-sdk-version 37 \
    --version-code "$VERSION_CODE" \
    --version-name "$VERSION_NAME"

echo "compiling Java..."
javac -source 8 -target 8 -Xlint:-options -bootclasspath "$SDK_JAR" \
    -d "$BUILD/classes" \
    $(find "$SOURCES" -name '*.java' -print) \
    $(find "$BUILD/gen" -name '*.java' -print)

echo "converting to DEX..."
d8 --lib "$SDK_JAR" --min-api 28 --output "$BUILD/dex" \
    $(find "$BUILD/classes" -name '*.class' -print)

echo "packaging..."
(cd "$BUILD/dex" && zip -q "$BUILD/base.apk" classes.dex)

if [ ! -f "$KEYSTORE" ]; then
    echo "creating the project release keystore..."
    keytool -genkeypair -keystore "$KEYSTORE" -alias tubereap \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -storepass tubereap -keypass tubereap \
        -dname "CN=TubeReap, OU=Release, O=TubeReap, L=Termux, C=US"
fi

echo "signing..."
apksigner sign \
    --ks "$KEYSTORE" --ks-key-alias tubereap \
    --ks-pass pass:tubereap --key-pass pass:tubereap \
    --v4-signing-enabled false \
    --out "$APK" "$BUILD/base.apk"

apksigner verify --verbose --print-certs "$APK"
echo "APK written to $APK"
ls -lh "$APK"
