#!/usr/bin/env bash
# This check expects a fresh, hosted Linux runner with the Android SDK.
set -euo pipefail
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
export ANDROID_USER_HOME="$HOME/.android"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
image='system-images;android-36;default;x86_64'
if [[ ! -w /dev/kvm ]]; then
    sudo chgrp "$(id -gn)" /dev/kvm
    sudo chmod g+rw /dev/kvm
fi
sdkmanager 'emulator' "$image" >"$RUNNER_TEMP/sdk.log"
printf 'no\n' | avdmanager create avd -n shelf -k "$image" --device pixel_5
avdmanager list avd
emulator -list-avds | grep -Fx shelf
adb start-server
emulator -avd shelf -no-window -no-audio -no-boot-anim -no-snapshot \
    -gpu swiftshader -no-metrics >"$RUNNER_TEMP/emulator.log" 2>&1 &
emulator_pid=$!
trap 'adb -e emu kill >/dev/null 2>&1 || true' EXIT

for attempt in {1..120}; do
    if ! kill -0 "$emulator_pid" 2>/dev/null || [[ $attempt == 120 ]]; then
        tail -80 "$RUNNER_TEMP/emulator.log"
        exit 1
    fi
    if timeout 5 adb -e shell getprop sys.boot_completed 2>/dev/null | grep -q 1; then
        break
    fi
    sleep 2
done
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do
    adb -e shell settings put global "$scale" 0
done
adb -e shell input keyevent 82
namespace=org.wd_fz.pressshelf
if [[ $# == 1 ]]; then
    package="$namespace"
    adb -e install "$1"
else
    package="$namespace.pilot"
    adb -e install androidApp/build/outputs/apk/pilot/*.apk
fi
component="$package/$namespace.MainActivity"
adb -e shell am start -W -n "$component"
for attempt in {1..10}; do
    # A freshly booted launcher may take focus back after the first start.
    if [[ $attempt == 4 ]] && adb -e shell pidof "$package" >/dev/null; then
        adb -e shell am start -W -n "$component"
    fi
    if adb -e shell uiautomator dump /sdcard/start.xml >/dev/null &&
        adb -e exec-out cat /sdcard/start.xml >"$RUNNER_TEMP/start.xml" &&
        grep -Fq "package=\"$package\"" "$RUNNER_TEMP/start.xml" &&
        grep -Fq 'Choose sources' "$RUNNER_TEMP/start.xml" &&
        grep -Fq 'New handout' "$RUNNER_TEMP/start.xml"; then
        echo "$package opened with an empty library and standalone handout action."
        break
    fi
    if [[ $attempt == 10 ]]; then
        adb -e logcat -d -b crash
        exit 1
    fi
    sleep 2
done
# The signed release runs on a clean signing runner without the Gradle build.
if [[ $# == 1 ]]; then exit 0; fi
./gradlew :shared:connectedAndroidDeviceTest :androidApp:connectedDebugAndroidTest --continue --stacktrace

# Gradle collects the DOCX files written by the instrumentation target before
# uninstalling it. Stage just this device's two exports alongside test results.
samples=androidApp/build/reports/installed
mkdir -p "$samples"
for file in offline.docx sourced.docx; do
    mapfile -t matches < <(find androidApp/build/outputs/connected_android_test_additional_output -name "$file")
    [[ ${#matches[@]} == 1 ]] || { echo "Expected exactly one $file"; exit 1; }
    cp "${matches[0]}" "$samples/"
done
