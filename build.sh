#!/bin/sh
# Builds the APK and copies it to dist/.
#
#   ./build.sh             release APK, plus unit tests and lint
#   ./build.sh debug       debug APK only
#   ./build.sh install     release APK, then installs it over adb
#   ./build.sh bundle      signed app bundle (.aab), needs your own key
#
# Needs a JDK (17 or newer) and the Android SDK in ANDROID_HOME. The first run also builds BDK's
# native libraries (about 5 minutes), which needs rustup and the Android NDK.
# Set BITTOOLS_KEYSTORE, BITTOOLS_KEYSTORE_PASSWORD and BITTOOLS_KEY_ALIAS to sign with your own key.
set -eu
cd "$(dirname "$0")"

mode=${1:-release}
case $mode in
    release | install) type=release; tasks=":app:testDebugUnitTest :app:lintRelease :app:assembleRelease" ;;
    bundle)
        [ -n "${BITTOOLS_KEYSTORE:-}" ] || { echo "A bundle needs your own key. Set BITTOOLS_KEYSTORE." >&2; exit 1; }
        type=release; tasks=":app:testDebugUnitTest :app:lintRelease :app:bundleRelease" ;;
    debug) type=debug; tasks=":app:assembleDebug" ;;
    *) sed -n '2,11s/^# \{0,1\}//p' "$0"; exit 2 ;;
esac

if [ -z "${ANDROID_HOME:-}" ]; then
    export ANDROID_HOME="$HOME/Android/Sdk"
    [ -d "$ANDROID_HOME" ] || { echo "Android SDK not found. Set ANDROID_HOME." >&2; exit 1; }
fi

for abi in arm64-v8a armeabi-v7a x86_64; do
    [ -f "bdk/src/main/jniLibs/$abi/libbdkffi.so" ] || { ./scripts/build-bdk.sh; break; }
done

[ -n "${BITTOOLS_KEYSTORE:-}" ] || export BITTOOLS_DEBUG_SIGN=1

# shellcheck disable=SC2086
./gradlew $tasks

mkdir -p dist
if [ "$mode" = bundle ]; then
    cp app/build/outputs/bundle/release/app-release.aab dist/bittools-release.aab
    echo "Built dist/bittools-release.aab"
    exit 0
fi
apk=dist/bittools-$type.apk
cp "app/build/outputs/apk/$type/app-$type.apk" "$apk"
echo "Built $apk"

[ "$mode" != install ] || adb install -r "$apk"
