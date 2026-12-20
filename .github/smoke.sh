#!/usr/bin/env bash
set -euo pipefail
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
export ANDROID_USER_HOME="$RUNNER_TEMP/android-home"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
mkdir -p "$ANDROID_AVD_HOME"
sha256sum -c ezBookkeeping.apk.sha256
mkdir -p screenshots
sudo chown "$USER" /dev/kvm
system="system-images;android-35;google_apis;x86_64"
timeout 300 sdkmanager "$system" "emulator" "platform-tools" | tr '\r' '\n' | tail -6
echo no | avdmanager create avd -f -n test -k "$system" -d pixel_6
if [[ ! -f "$ANDROID_AVD_HOME/test.ini" ]]; then
  ini=$(find "$RUNNER_TEMP" "$HOME" -type f -name test.ini -path '*/avd/*' -print -quit)
  test -f "$ini"
  export ANDROID_AVD_HOME="$(dirname "$ini")"
fi
emulator -list-avds
emulator -avd test -no-window -no-audio -no-boot-anim -gpu software -no-snapshot -camera-back none > "$RUNNER_TEMP/emulator.log" 2>&1 &
pid=$!
trap 'timeout 8 adb logcat -b crash -d | tail -50 || true; tail -24 "$RUNNER_TEMP/emulator.log"; kill "$pid" || true' EXIT
for i in {1..70}; do
  kill -0 "$pid" || exit 1
  if adb get-state 2>/dev/null | grep -q device; then break; fi
  sleep 2
done
timeout 180 bash -c 'until adb shell getprop sys.boot_completed | grep -q 1; do sleep 2; done'
adb shell wm size 1080x2200
adb shell wm density 360
adb shell input keyevent 82
adb shell settings put secure show_ime_with_hard_keyboard 0
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb install -r ezBookkeeping.apk
python3 -u .github/smoke.py
