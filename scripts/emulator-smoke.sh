#!/usr/bin/env bash
# For a fresh disposable CI runner only. Leaves existing devices untouched.
set -euo pipefail
test "${GITHUB_ACTIONS:-}" = true
apk=${1:?Provide debug x86_64 APK}
package=io.github.abhimanyuraj8252.ondalira.debug
mkdir -p evidence
bash scripts/verify-android.sh "$apk" "$package" | tee evidence/verification.txt
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
sdkmanager 'platform-tools' 'emulator' 'system-images;android-35;google_apis;x86_64'
echo no | avdmanager create avd -n ondalira_ci -k 'system-images;android-35;google_apis;x86_64'
export ANDROID_SERIAL=emulator-5580
emulator -avd ondalira_ci -port 5580 -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect >evidence/emulator.log 2>&1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
timeout 240 bash -c 'until adb shell getprop sys.boot_completed 2>/dev/null | grep -q 1; do sleep 3; done'
adb shell input keyevent 82
adb install "$apk"
for attempt in first reinstall; do
  if [[ "$attempt" = reinstall ]]; then adb install -r "$apk"; fi
  adb shell am start -W -S -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p "$package" | tee "evidence/start-$attempt.txt"
  grep -q 'Status: ok' "evidence/start-$attempt.txt"
  sleep 8
  adb exec-out screencap -p >"evidence/$attempt.png"
  adb logcat -d -b crash >"evidence/crash-$attempt.log"
  adb shell pidof "$package"
  if grep -Fq "Process: $package," "evidence/crash-$attempt.log"; then exit 1; fi
done
