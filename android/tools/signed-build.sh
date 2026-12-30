#!/usr/bin/env bash
# Builds release APKs signed with the permanent key. Android only installs updates that are signed with the same key.
# Needs KEYSTORE_BASE64 and MOODIST_KEYSTORE_PASSWORD. Usage: tools/signed-build.sh <output folder> [version code]
set -euo pipefail
OUT=$(realpath -m "$1")
cd "$(dirname "$0")/.."
: "${KEYSTORE_BASE64:?The secret MOODIST_KEYSTORE_BASE64 is missing}" "${MOODIST_KEYSTORE_PASSWORD:?The secret MOODIST_KEYSTORE_PASSWORD is missing}"
if [ -n "${2:-}" ]; then sed -i "s/versionCode = .*/versionCode = $2/" app/build.gradle.kts; fi
export MOODIST_KEYSTORE=$(mktemp) MOODIST_KEY_ALIAS=moodist MOODIST_KEY_PASSWORD=$MOODIST_KEYSTORE_PASSWORD
trap 'rm -f "$MOODIST_KEYSTORE"' EXIT
printf %s "$KEYSTORE_BASE64" | base64 -di > "$MOODIST_KEYSTORE"
keytool -list -keystore "$MOODIST_KEYSTORE" -storepass:env MOODIST_KEYSTORE_PASSWORD -alias moodist >/dev/null ||
  { echo "The key can't be opened: check the password, the alias and the copied text"; exit 1; }
./gradlew :app:testDebugUnitTest :app:assembleRelease -PsplitAbis --no-configuration-cache --console=plain
mkdir -p "$OUT"
SIGNER=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)/apksigner
for apk in app/build/outputs/apk/release/app-*-release.apk; do
  name=$(basename "$apk" -release.apk)
  cp "$apk" "$OUT/moodist-android-${name#app-}.apk"
  certificate=$("$SIGNER" verify --print-certs "$apk" 2>/dev/null | grep -E 'DN|SHA-256')
  if echo "$certificate" | grep -q 'Android Debug'; then echo "Signed with a throwaway key"; exit 1; fi
  echo "SIGNED ${name#app-} $(stat -c %s "$apk") $(echo "$certificate" | tr '\n' ' ')"
done
