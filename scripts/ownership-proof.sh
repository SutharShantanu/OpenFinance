#!/bin/bash
# Builds the APK that proves ownership of the signing key for Android developer verification.
# Usage: scripts/ownership-proof.sh snippet.txt out.apk     (snippet.txt: the text shown in the console)
# Signs like every local release build does. The text is removed again and never committed.
set -euo pipefail
snippet=$1 out=$2
cd "$(dirname "$0")/.."
asset=app/src/main/assets/adi-registration.properties
[ -s "$snippet" ] || { echo "No text in $snippet"; exit 1; }
[ ! -e "$asset" ] || { echo "$asset exists already; look at it first"; exit 1; }
trap 'rm -f "$asset"; rmdir app/src/main/assets 2>/dev/null || true' EXIT
mkdir -p app/src/main/assets; cp "$snippet" "$asset"
${GRADLE:-./gradlew} :app:assembleRelease
cp app/build/outputs/apk/release/app-release.apk "$out"
unzip -p "$out" assets/adi-registration.properties | cmp - "$snippet"
tools=$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/build-tools/* | sort -V | tail -1)
"$tools/aapt2" dump packagename "$out"
"$tools/apksigner" verify --print-certs "$out" | grep "SHA-256" | head -1
