#!/usr/bin/env bash
# For a fresh disposable CI runner only. Leaves existing devices untouched.
set -euo pipefail
test "${GITHUB_ACTIONS:-}" = true
apk=${1:?Provide debug x86_64 APK}
package=io.github.abhimanyuraj8252.ondalira.debug
mkdir -p evidence
bash scripts/verify-android.sh "$apk" "$package" | tee evidence/verification.txt
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
for attempt in 1 2 3; do
  if sdkmanager 'platform-tools' 'emulator' 'system-images;android-35;google_apis;x86_64'; then break; fi
  if [[ "$attempt" == 3 ]]; then exit 1; fi
  sleep $((attempt * 15))
done
# Both tools must use the same runner-local directories.
export ANDROID_USER_HOME="${RUNNER_TEMP:?}/ondalira-android"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
printf 'no\n' | avdmanager --verbose create avd --force --name ondalira_ci \
  --package 'system-images;android-35;google_apis;x86_64' \
  --path "$ANDROID_AVD_HOME/ondalira_ci.avd"
test -s "$ANDROID_AVD_HOME/ondalira_ci.ini"
test -s "$ANDROID_AVD_HOME/ondalira_ci.avd/config.ini"
emulator -list-avds | tee evidence/avds.txt
grep -Fxq ondalira_ci evidence/avds.txt
export ANDROID_SERIAL=emulator-5580
emulator -avd ondalira_ci -port 5580 -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect >evidence/emulator.log 2>&1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
for attempt in $(seq 80); do
  if ! kill -0 "$pid" 2>/dev/null; then
    cat evidence/emulator.log
    exit 1
  fi
  if [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then
    booted=true
    break
  fi
  sleep 3
done
test "${booted:-}" = true
adb shell input keyevent 82
adb install "$apk"
for attempt in first reinstall; do
  if [[ "$attempt" = reinstall ]]; then adb install -r "$apk"; fi
  # Launcher apps resolve the enabled alias and send it an explicit intent. The
  # implicit am start command uses DEFAULT matching, which LAUNCHER filters omit.
  adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN \
    -c android.intent.category.LAUNCHER -p "$package" | tee "evidence/resolve-$attempt.txt"
  component=$(tr -d '\r' <"evidence/resolve-$attempt.txt" | tail -n 1)
  if [[ "$component" != "$package/"* ]]; then
    echo "No enabled launcher activity for $package"
    exit 1
  fi
  adb shell am start -W -S -n "$component" -a android.intent.action.MAIN \
    -c android.intent.category.LAUNCHER | tee "evidence/start-$attempt.txt"
  grep -q 'Status: ok' "evidence/start-$attempt.txt"
  sleep 8
  adb exec-out screencap -p >"evidence/$attempt.png"
  adb logcat -d -b crash >"evidence/crash-$attempt.log"
  adb shell pidof "$package"
  if grep -Fq "Process: $package," "evidence/crash-$attempt.log"; then exit 1; fi
done
test_apk=$(find app/build/outputs/apk/androidTest -name '*.apk' -print -quit)
test -s "$test_apk"
adb install -t "$test_apk"
timeout 90 adb shell am instrument -w -r -e class io.github.abhimanyuraj8252.ondalira.ui.preferences.TimeScriptDeviceTest \
  "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee evidence/sandbox.txt
grep -Fq 'OK (1 test)' evidence/sandbox.txt
timeout 90 adb shell am instrument -w -r -e class io.github.abhimanyuraj8252.ondalira.ui.preferences.HiddenPlaybackTest \
  "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee evidence/hidden-playback.txt
grep -Fq 'OK (1 test)' evidence/hidden-playback.txt
adb shell pm grant "$package" android.permission.POST_NOTIFICATIONS
adb shell pm grant "$package" android.permission.READ_MEDIA_VIDEO
adb shell pm grant "$package" android.permission.READ_MEDIA_AUDIO
timeout 90 adb shell am instrument -w -r -e class io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginLayoutTest \
  "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee evidence/plugin-layout.txt
grep -Fq 'OK (1 test)' evidence/plugin-layout.txt
for name in plugins quick-scene quick-scene-dark downloads add-links storage-plan video credits config about legal profile positions filters folder-tools charts; do
  adb exec-out run-as "$package" cat "files/$name.png" >"evidence/$name.png"
  test -s "evidence/$name.png"
done
