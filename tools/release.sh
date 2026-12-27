#!/bin/zsh
# Builds one signed APK for each kind of CPU, and one for all of them, into dist/. See docs/releasing.md.
#   --old-key   also makes copies that install over versions signed with the debug key (1.15 and older)
set -e
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
SIGN=$(ls -d "${ANDROID_HOME:-$HOME/Library/Android/sdk}"/build-tools/*/apksigner | tail -1)
[ -f keystore/keystore.properties ] || { echo "keystore/keystore.properties is missing, see docs/releasing.md" >&2; exit 1; }
VERSION=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
value() { sed -n "s/^$1=//p" keystore/keystore.properties; }

mkdir -p dist
for abi in arm64-v8a armeabi-v7a x86_64 any; do
  out=PlayNKeep-$VERSION-${abi/#any/universal}.apk
  ./gradlew :app:assembleRelease -Pabi=$abi --console=plain -q
  cp app/build/outputs/apk/release/app-release.apk dist/$out
  "$SIGN" verify dist/$out
  if [ "$1" = --old-key ]; then
    mkdir -p dist/old-key
    KEY_PASS="$(value storePassword)" "$SIGN" sign --ks ~/.android/debug.keystore --ks-key-alias androiddebugkey --ks-pass pass:android \
      --next-signer --ks "$(value storeFile)" --ks-key-alias "$(value keyAlias)" --ks-pass env:KEY_PASS \
      --lineage tools/signing-lineage --v4-signing-enabled false --out dist/old-key/$out dist/$out
  fi
done
(cd dist && shasum -a 256 PlayNKeep-$VERSION-*.apk > SHA256SUMS.txt)
ls -l dist
