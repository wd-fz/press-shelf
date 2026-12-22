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
adb -e shell settings put system screen_off_timeout 1800000
adb -e shell input keyevent KEYCODE_WAKEUP
adb -e shell wm dismiss-keyguard
adb -e shell input keyevent KEYCODE_HOME
# sys.boot_completed can precede the launcher's first frame on a cold emulator.
for attempt in {1..20}; do
    if adb -e shell dumpsys window | grep -i 'mCurrentFocus=.*launcher' >/dev/null; then break; fi
    sleep 1
done
namespace=org.wd_fz.pressshelf
if [[ $# == 1 ]]; then
    package="$namespace"
    # Only the fresh CI AVD is used. The old APK creates its own v1 schema.
    tools="$ANDROID_HOME/build-tools/37.0.0"
    old=PressShelf-1.2.0.apk
    echo "a17440ecacc8e27891125a8a6eccefc66ece47685a61ab15a0b70298b7ab7344  $old" | sha256sum -c -
    signer() { "$tools/apksigner" verify --print-certs "$1" | grep 'certificate SHA-256 digest:'; }
    test "$(signer "$old")" = "$(signer "$1")"
    # On a cold AVD, restarting adbd can close the transport before the
    # "root" request returns. Verify the new daemon before seeding the old DB.
    for attempt in 1 2 3; do
        timeout 20 adb -e root || echo "Checking adbd after transport restart (attempt $attempt)"
        if timeout 20 adb -e wait-for-device &&
            [[ $(timeout 5 adb -e shell id -u | tr -d '\r') == 0 ]]; then
            break
        fi
        if [[ $attempt == 3 ]]; then
            echo "Cannot access the disposable emulator database." >&2
            exit 1
        fi
    done
    adb -e install "$old"
    adb -e shell am start -W -n "$package/$namespace.MainActivity"
    db="/data/user/0/$package/no_backup/library.db"
    for attempt in {1..30}; do
        if adb -e shell test -s "$db"; then break; fi
        sleep 1
    done
    sleep 3
    adb -e shell am force-stop "$package"
    adb -e pull "$db" "$RUNNER_TEMP/old.db"
    python3 "$(dirname "$0")/upgrade.py" seed "$RUNNER_TEMP/old.db"
    adb -e push "$RUNNER_TEMP/old.db" /data/local/tmp/sample.db
    adb -e shell "cat /data/local/tmp/sample.db > '$db'"
    adb -e install -r "$1"
else
    package="$namespace.pilot"
    adb -e install androidApp/build/outputs/apk/pilot/*.apk
fi
component="$package/$namespace.MainActivity"
adb -e shell wm dismiss-keyguard
adb -e shell am start -W -n "$component"
for attempt in {1..10}; do
    if adb -e shell uiautomator dump /sdcard/start.xml >/dev/null &&
        adb -e exec-out cat /sdcard/start.xml >"$RUNNER_TEMP/start.xml" &&
        grep -Fq "package=\"$package\"" "$RUNNER_TEMP/start.xml" &&
        grep -Fq 'Search articles' "$RUNNER_TEMP/start.xml" &&
        grep -Fq 'New article' "$RUNNER_TEMP/start.xml"; then
        echo "$package opened with a search field and standalone article action."
        break
    fi
    # On a cold hosted emulator System UI can stall while the app is already
    # running. Only dismiss that system process's dialog. Keep all app checks.
    if adb -e shell dumpsys window | grep -E 'mCurrentFocus=.*Application Not Responding: com\.android\.systemui\}' >/dev/null &&
        grep -Fq "System UI isn't responding" "$RUNNER_TEMP/start.xml"; then
        python3 - "$RUNNER_TEMP/start.xml" <<'PY'
import re
import subprocess
import sys
import xml.etree.ElementTree as xml

for node in xml.parse(sys.argv[1]).iter("node"):
    if node.get("package") == "android" and node.get("text") == "Wait":
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
        print("Waiting for the emulator's System UI to recover.")
        subprocess.run(["adb", "-e", "shell", "input", "tap",
                        str((x1 + x2) // 2), str((y1 + y2) // 2)], check=True)
        break
PY
    fi
    if [[ $attempt == 1 || $attempt == 4 || $attempt == 10 ]]; then
        adb -e shell dumpsys window | grep -E 'mCurrentFocus=|mFocusedApp=' || true
        # This is a fresh emulator with an empty library. Log the visible screen on failure.
        grep -oE '(package|text|content-desc)="[^"]+"' "$RUNNER_TEMP/start.xml" |
            sort -u | head -40 || true
    fi
    if [[ $attempt == 4 ]] && adb -e shell pidof "$package" >/dev/null; then
        adb -e shell input keyevent KEYCODE_WAKEUP
        adb -e shell wm dismiss-keyguard
        adb -e shell am start -W -n "$component"
    fi
    if [[ $attempt == 10 ]]; then
        adb -e logcat -d -b crash
        exit 1
    fi
    sleep 2
done
# The signed release runs on a clean signing runner without the Gradle build.
if [[ $# == 1 ]]; then
    adb -e shell am force-stop "$package"
    adb -e shell "ls $db.v1-*.bak"
    adb -e pull "$db" "$RUNNER_TEMP/upgraded.db"
    python3 "$(dirname "$0")/upgrade.py" verify "$RUNNER_TEMP/upgraded.db"

    # Exercise a cold start with the switch already enabled on a signed APK.
    python3 "$(dirname "$0")/upgrade.py" enable-refresh "$RUNNER_TEMP/upgraded.db"
    adb -e push "$RUNNER_TEMP/upgraded.db" /data/local/tmp/sample.db
    adb -e shell "cat /data/local/tmp/sample.db > '$db'"
    adb -e shell am start -W -n "$component"
    for attempt in {1..30}; do
        if adb -e shell cmd jobscheduler get-job-state "$package" 71 >"$RUNNER_TEMP/refresh-job" 2>&1 &&
            grep -Eq 'waiting|ready|pending|active' "$RUNNER_TEMP/refresh-job" &&
            adb -e shell pidof "$package" >/dev/null; then
            echo "Signed APK restored the background refresh schedule on cold start."
            exit 0
        fi
        sleep 1
    done
    cat "$RUNNER_TEMP/refresh-job"
    adb -e logcat -d -b crash
    exit 1
fi
./gradlew :shared:connectedAndroidDeviceTest :androidApp:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.auditReaders=true --continue --stacktrace
adb -e logcat -d -s ReaderAudit:I

# Gradle collects the DOCX files written by the instrumentation target before
# uninstalling it. Stage just this device's two exports alongside test results.
samples=androidApp/build/reports/installed
mkdir -p "$samples"
for file in offline.docx sourced.docx; do
    mapfile -t matches < <(find androidApp/build/outputs/connected_android_test_additional_output -name "$file")
    [[ ${#matches[@]} == 1 ]] || { echo "Expected exactly one $file"; exit 1; }
    cp "${matches[0]}" "$samples/"
done
