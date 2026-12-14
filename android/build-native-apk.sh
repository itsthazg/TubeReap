#!/usr/bin/env bash
# Legacy native APK: the old Java UI around the `tubereap` CLI binary.
#
# The current TubeReap APK is the WebView build in android/build-apk.sh.
# This script is kept for the standalone native front end in src/.
#
# Requirements (all available in Termux):
#   rustc/cargo, openjdk (javac, keytool), aapt2, d8, apksigner, zip, curl
#
# The Android platform jar is downloaded on first use into
# android/android.jar (ignored by git). Override with ANDROID_JAR=/path.
set -euo pipefail

VERSION="0.0.1A"
VERSION_NAME="$VERSION (ALPHA)"
VERSION_CODE="2"

HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$HERE/.." && pwd)"
BUILD="$HERE/build"
MANIFEST="$HERE/AndroidManifest-native.xml"
SDK_JAR="${ANDROID_JAR:-$HERE/android.jar}"
KEYSTORE="$HERE/tubereap-release.keystore"
APK="$HERE/TubeReap-$VERSION-native.apk"

for tool in cargo javac keytool aapt2 d8 apksigner zip strip; do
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

echo "building the Rust binary..."
cargo build --release --manifest-path "$REPO/rust/tubereap/Cargo.toml"

case "$(uname -m)" in
    aarch64|arm64) ABI="arm64-v8a" ;;
    armv7l|armv8l) ABI="armeabi-v7a" ;;
    x86_64) ABI="x86_64" ;;
    i686|i386) ABI="x86" ;;
    *) echo "unsupported ABI: $(uname -m)" >&2; exit 1 ;;
esac

rm -rf "$BUILD"
mkdir -p "$BUILD/assets" "$BUILD/classes" "$BUILD/dex" "$BUILD/gen"
mkdir -p "$BUILD/lib/$ABI"
# The binary is packaged as a native library so that targetSdk >= 29 can
# still exec() it: Android only allows executing files from the read-only
# native library directory.
cp "$REPO/rust/tubereap/target/release/tubereap" "$BUILD/lib/$ABI/libtubereap.so"
strip "$BUILD/lib/$ABI/libtubereap.so"
if [ -d "$HERE/assets" ]; then
    cp -R "$HERE/assets/." "$BUILD/assets/"
fi

echo "compiling resources..."
aapt2 compile --dir "$HERE/res" -o "$BUILD/res.zip"

echo "linking resources..."
aapt2 link -o "$BUILD/base.apk" -I "$SDK_JAR" \
    --manifest "$MANIFEST" \
    -R "$BUILD/res.zip" \
    -A "$BUILD/assets" \
    --java "$BUILD/gen" \
    --auto-add-overlay \
    --min-sdk-version 28 \
    --target-sdk-version 37 \
    --version-code "$VERSION_CODE" \
    --version-name "$VERSION_NAME"

echo "compiling Java..."
javac -source 8 -target 8 -Xlint:-options -bootclasspath "$SDK_JAR" \
    -d "$BUILD/classes" \
    $(find "$HERE/src" -name '*.java' -print) \
    $(find "$BUILD/gen" -name '*.java' -print)

echo "converting to DEX..."
d8 --lib "$SDK_JAR" --min-api 28 --output "$BUILD/dex" \
    $(find "$BUILD/classes" -name '*.class' -print)

echo "packaging..."
(cd "$BUILD/dex" && zip -q "$BUILD/base.apk" classes.dex)
(cd "$BUILD" && zip -q "$BUILD/base.apk" "lib/$ABI/libtubereap.so")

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
