#!/usr/bin/env bash
# Reads facts out of a built APK and fails if one is not what the app promises.
# Usage: scripts/verify_apk.sh app.apk application.id
set -euo pipefail
APK="$1"; APP_ID="$2"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?}}"
BT="$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)"
fail() { echo "FAIL: $1"; exit 1; }

BADGING="$("$BT/aapt2" dump badging "$APK")"
grep -E "^package:|^minSdkVersion|^sdkVersion|^targetSdkVersion|^application-label:|^native-code" <<<"$BADGING"
grep -q "name='$APP_ID'" <<<"$BADGING" || fail "application id"
grep -q "native-code: 'arm64-v8a'$" <<<"$BADGING" || fail "arm64-v8a only"
grep -q "application-label:'Ultraman Nexus PS2'" <<<"$BADGING" || fail "label"
! "$BT/aapt2" dump permissions "$APK" | grep -E "REQUEST_INSTALL_PACKAGES|MANAGE_EXTERNAL_STORAGE" || fail "unwanted permission"

"$BT/apksigner" verify --print-certs "$APK" | head -3
LIST="$(unzip -Z1 "$APK")"
grep -E '^lib/' <<<"$LIST"
grep -qx 'lib/arm64-v8a/libemucore.so' <<<"$LIST" || fail "PS2 runtime (libemucore.so) is missing"
! grep -iE '\.(iso|chd|cso|zso|nrg|mdf|ps2|p2s|rom0|rom1|rom2|erom)$|scph' <<<"$LIST" || fail "game, BIOS or save file inside"
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
unzip -q "$APK" lib/arm64-v8a/libemucore.so -d "$TMP"
file "$TMP/lib/arm64-v8a/libemucore.so"
sha256sum "$APK"; ls -l "$APK" | awk '{print "size: " $5}'
echo "OK"
