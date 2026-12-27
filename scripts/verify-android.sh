#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-or-later
set -euo pipefail
apk=${1:?Provide APK path}
package=${2:?Provide expected package}
tools="${ANDROID_HOME:?}/build-tools/37.0.0"
"$tools/apksigner" verify --verbose --print-certs "$apk"
badging=$("$tools/aapt2" dump badging "$apk")
grep -F "package: name='$package'" <<<"$badging"
grep -F "application-label:'Ondalira'" <<<"$badging"
grep "^native-code:" <<<"$badging"
sha256sum "$apk"
