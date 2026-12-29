#!/usr/bin/env bash
# Sign the same universal APK locally and in CI. Only the verified APK is published.
set -euo pipefail

: "${ANDROID_HOME:?}" "${KEYSTORE_FILE:?}" "${KEY_ALIAS:?}" "${KEYSTORE_PASSWORD:?}" "${KEY_PASSWORD:?}"
: "${RELEASE_VERSION:?}" "${RELEASE_VERSION_CODE:?}"
tools="$ANDROID_HOME/build-tools/37.0.0"
unsigned=modules/instances/app/build/outputs/apk/release/app-release-unsigned.apk
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

printf '%s' "$KEYSTORE_FILE" | base64 --decode > "$work/release.jks"
unset KEYSTORE_FILE
"$tools/zipalign" -P 16 -f 4 "$unsigned" "$work/aligned.apk"
"$tools/apksigner" sign --ks "$work/release.jks" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEY_PASSWORD \
  --out "$work/signed.apk" "$work/aligned.apk"
unset KEYSTORE_PASSWORD KEY_PASSWORD
"$tools/zipalign" -c -P 16 4 "$work/signed.apk"
"$tools/apksigner" verify --verbose --print-certs "$work/signed.apk" > "$work/signature"
# Keep upgrades compatible with the certificate used for the published APK.
grep -Fq 'certificate SHA-256 digest: 2a7ab560169b6f326f84319c37b105578cb583e5724f09e6c6f9db750fb59b1f' "$work/signature"
"$tools/aapt2" dump badging "$work/signed.apk" > "$work/badging"
grep -F "package: name='com.markettwits.waifupics' versionCode='$RELEASE_VERSION_CODE' versionName='$RELEASE_VERSION'" "$work/badging"
mkdir -p release-assets
cp "$work/signed.apk" "release-assets/WaifuPics-v$RELEASE_VERSION-android-universal.apk"
