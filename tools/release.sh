#!/bin/zsh
# Builds the three release APKs into dist/ and signs them so that they also install over versions up to 1.15, which were signed
# with this Mac's debug key. (Plain builds from Android Studio install over 1.16 and later, or on a phone without TubeNest.)
set -e
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
SIGN=$(ls -d ~/Library/Android/sdk/build-tools/*/apksigner | tail -1)
value() { sed -n "s/^$1=//p" keystore/keystore.properties; }
export KEY_PASS="$(value storePassword)"
OLD=(--ks ~/.android/debug.keystore --ks-key-alias androiddebugkey --ks-pass pass:android)
NEW=(--ks "$(value storeFile)" --ks-key-alias "$(value keyAlias)" --ks-pass env:KEY_PASS)
# The old key's word that the new one may take over. Holds no secrets.
[ -f tools/signing-lineage ] || "$SIGN" rotate --out tools/signing-lineage --old-signer "${OLD[@]}" --new-signer "${NEW[@]}"
mkdir -p dist
for pair in arm64-v8a:phone armeabi-v7a:older-car-units any:any-device; do
  ./gradlew :app:assembleRelease -Pabi=${pair%%:*} --console=plain -q
  "$SIGN" sign "${OLD[@]}" --next-signer "${NEW[@]}" --lineage tools/signing-lineage --out dist/TubeNest-${pair##*:}.apk app/build/outputs/apk/release/app-release.apk
  rm -f dist/TubeNest-${pair##*:}.apk.idsig
  [ ${pair%%:*} = arm64-v8a ] && cp app/build/outputs/apk/release/app-release.apk app/build/plain-release.apk || true
done
ls -l dist
