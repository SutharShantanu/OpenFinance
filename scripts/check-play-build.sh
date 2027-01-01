#!/bin/bash
# Fails when a Google Play build still holds SMS access or the in-app updater.
# Usage: scripts/check-play-build.sh app/build/outputs/apk/play/app-play.apk
set -euo pipefail
apk=$1
aapt2=$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/build-tools/*/aapt2 | sort -V | tail -1)
bad=0
manifest=$("$aapt2" dump xmltree --file AndroidManifest.xml "$apk")
for word in READ_SMS RECEIVE_SMS SEND_SMS READ_PHONE_STATE REQUEST_INSTALL_PACKAGES BROADCAST_SMS SMS_RECEIVED BankSmsReceiver MANAGE_EXTERNAL_STORAGE QUERY_ALL_PACKAGES; do
  if grep -q "$word" <<<"$manifest"; then echo "manifest: $word"; bad=1; fi
done
dir=$(mktemp -d); trap 'rm -rf "$dir"' EXIT
unzip -q "$apk" 'classes*.dex' -d "$dir"
# Class and text traces that only the removed features leave behind.
for word in 'content://sms' 'android/telephony/SmsManager' 'android.permission.READ_SMS' 'android.permission.SEND_SMS' 'canRequestPackageInstalls' 'application/vnd.android.package-archive' 'api.github.com' 'update.apk'; do
  if grep -qaF "$word" "$dir"/*.dex; then echo "code: $word"; bad=1; fi
done
[ $bad = 0 ] && echo "OK: no SMS access and no in-app updater"
exit $bad
