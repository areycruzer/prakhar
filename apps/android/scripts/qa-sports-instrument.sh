#!/bin/sh
# Test the installed debug APK on a disposable Android 14 emulator.
set -eu
serial=${1:?Pass the serial for a disposable Android emulator}
case "$serial" in
  emulator-[0-9]*) ;;
  *) echo "Use a disposable emulator serial" >&2; exit 1 ;;
esac

source_dir="$(cd "$(dirname "$0")/sports-instrument" && pwd)"
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
[ -n "$sdk" ] || { echo "Set ANDROID_HOME to the Android SDK" >&2; exit 1; }
tools="$sdk/build-tools/34.0.0"
platform="$sdk/platforms/android-34/android.jar"
scratch="$(mktemp -d)"
trap 'rm -rf "$scratch"' EXIT HUP INT TERM
mkdir "$scratch/classes" "$scratch/dex"

javac --release 8 -classpath "$platform" -d "$scratch/classes" "$source_dir/SportSmoke.java"
"$tools/d8" --min-api 28 --lib "$platform" --output "$scratch/dex" \
  "$scratch/classes/org/prakhar/field/qa/sports/SportSmoke.class"
"$tools/aapt2" link --manifest "$source_dir/AndroidManifest.xml" -I "$platform" -o "$scratch/raw.apk"
zip -qj "$scratch/raw.apk" "$scratch/dex/classes.dex"
"$tools/zipalign" -f 4 "$scratch/raw.apk" "$scratch/aligned.apk"
"$tools/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android \
  --key-pass pass:android --out "$scratch/sports-instrument.apk" "$scratch/aligned.apk"
adb -s "$serial" install -r "$scratch/sports-instrument.apk"
adb -s "$serial" shell am instrument -w org.prakhar.field.qa.sports/.SportSmoke > "$scratch/result"
cat "$scratch/result"
[ "$(awk '/^PASS / { n++ } END { print n + 0 }' "$scratch/result")" -eq 16 ]
