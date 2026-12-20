#!/usr/bin/env bash
set -euo pipefail
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
sha256sum -c ezBookkeeping.apk.sha256
mkdir -p screenshots
sudo chown "$USER" /dev/kvm
system="system-images;android-35;google_apis;x86_64"
sdkmanager "$system" "emulator" "platform-tools" > "$RUNNER_TEMP/sdk-install.log"
echo no | avdmanager create avd -f -n test -k "$system" -d pixel_6
emulator -avd test -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot -no-metrics > "$RUNNER_TEMP/emulator.log" 2>&1 &
pid=$!
trap 'adb logcat -b crash -d | tail -50; tail -15 "$RUNNER_TEMP/emulator.log"; kill "$pid" || true' EXIT
timeout 140 adb wait-for-device
timeout 180 bash -c 'until adb shell getprop sys.boot_completed | grep -q 1; do sleep 2; done'
adb shell input keyevent 82
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb install ezBookkeeping.apk
python3 .github/smoke.py
