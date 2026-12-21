#!/usr/bin/env bash
# This check expects a fresh, hosted Linux runner with the Android SDK.
set -euo pipefail
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
image='system-images;android-36;default;x86_64'
if [[ ! -w /dev/kvm ]]; then
    sudo chgrp "$(id -gn)" /dev/kvm
    sudo chmod g+rw /dev/kvm
fi
sdkmanager 'emulator' "$image" >"$RUNNER_TEMP/sdk.log"
printf 'no\n' | avdmanager create avd -n shelf -k "$image" --device pixel_5
emulator -avd shelf -no-window -no-audio -no-boot-anim -no-snapshot \
    -gpu swiftshader_indirect -no-metrics >"$RUNNER_TEMP/emulator.log" 2>&1 &
trap 'adb -e emu kill >/dev/null 2>&1 || true' EXIT

if ! timeout 240 bash -c 'adb -e wait-for-device
    until adb -e shell getprop sys.boot_completed | grep -q 1; do sleep 2; done'; then
    tail -80 "$RUNNER_TEMP/emulator.log"
    exit 1
fi
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do
    adb -e shell settings put global "$scale" 0
done
adb -e shell input keyevent 82
adb -e install androidApp/build/outputs/apk/pilot/*.apk
adb -e shell am start -W -n org.pressshelf.pilot/org.pressshelf.MainActivity
for attempt in {1..10}; do
    adb -e shell uiautomator dump /sdcard/start.xml >/dev/null || true
    if adb -e exec-out cat /sdcard/start.xml | grep 'Choose sources' | grep 'New handout' >/dev/null; then
        echo "Installed pilot opened with an empty library and standalone handout action."
        break
    fi
    if [[ $attempt == 10 ]]; then
        adb -e logcat -d -b crash
        exit 1
    fi
    sleep 2
done
./gradlew :shared:connectedAndroidDeviceTest :androidApp:connectedDebugAndroidTest --continue --stacktrace
