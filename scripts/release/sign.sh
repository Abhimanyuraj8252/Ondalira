#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-or-later
set -euo pipefail
umask 077
# Pinned permanent release certificate (io.github.abhimanyuraj8252.ondalira), stored in GitHub 'release' environment secrets.
# Rotated once at v3.5.1 because the legacy v3.5.0 key (0c1bd6b7...) was lost; NEVER change this value again.
PINNED_OWNER_CERT_SHA256="19d5aaec7e26bfae95d6ef4b03ddc78830e1a91c8863884d459e984cd170d593"
PREV_V350_MAX_VERSION_CODE=30999994
: "${ANDROID_KEYSTORE_B64:?}" "${ANDROID_STORE_PASSWORD:?}" "${ANDROID_ALIAS:?}" "${ANDROID_CERT_SHA256:?}"
: "${ANDROID_HOME:?}" "${RUNNER_TEMP:?}" "${GITHUB_REF_NAME:?}"
[[ "$GITHUB_REF_NAME" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]
[[ "$ANDROID_CERT_SHA256" == "$PINNED_OWNER_CERT_SHA256" ]] || {
  echo "ERROR: ANDROID_CERT_SHA256 does not match pinned permanent owner certificate!" >&2
  echo "Refusing to sign with a different key (would break seamless user updates)." >&2
  exit 1
}
ks=$(mktemp "$RUNNER_TEMP/signing-XXXXXX")
trap 'rm -f -- "$ks"' EXIT
printf '%s' "$ANDROID_KEYSTORE_B64" | base64 --decode >"$ks"
unset ANDROID_KEYSTORE_B64
tools="$ANDROID_HOME/build-tools/37.0.0"
input_directory=${APK_INPUT_DIRECTORY:-unsigned}
mkdir signed
for abi in universal arm64-v8a armeabi-v7a x86 x86_64; do
  source="$input_directory/app-$abi-standard-release-unsigned.apk"
  if [[ ! -f "$source" ]]; then
    source="$input_directory/app-standard-$abi-release-unsigned.apk"
  fi
  test -s "$source"
  out="signed/Ondalira-$abi-$GITHUB_REF_NAME.apk"
  "$tools/apksigner" sign --ks "$ks" --ks-key-alias "$ANDROID_ALIAS" --ks-pass env:ANDROID_STORE_PASSWORD --key-pass env:ANDROID_STORE_PASSWORD --out "$out" "$source"
  "$tools/apksigner" verify --verbose --print-certs "$out" >"$out.certificate"
  grep -Fx 'Number of signers: 1' "$out.certificate"
  actual=$(awk '/certificate SHA-256 digest:/{print $NF}' "$out.certificate" | sort -u)
  [[ "$actual" == "$PINNED_OWNER_CERT_SHA256" ]]
  "$tools/aapt2" dump badging "$out" >"$out.info"
  grep -F "package: name='io.github.abhimanyuraj8252.ondalira'" "$out.info" | grep -F "versionName='${GITHUB_REF_NAME#v}'"
  if [[ "$GITHUB_REF_NAME" != "v3.5.0" ]]; then
    vcode=$(sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" "$out.info" | head -n1)
    [[ -n "$vcode" && "$vcode" -gt "$PREV_V350_MAX_VERSION_CODE" ]] || {
      echo "ERROR: $out versionCode ($vcode) must be > $PREV_V350_MAX_VERSION_CODE for seamless updates!" >&2
      exit 1
    }
  fi
  "$tools/zipalign" -c -P 16 4 "$out"
done
(cd signed && sha256sum *.apk >SHA256SUMS)
