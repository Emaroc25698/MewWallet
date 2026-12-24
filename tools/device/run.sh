#!/bin/bash
# Runs on a CI emulator: device tests first, then a walk through the app with screenshots.
mkdir -p shots; FAIL=0
adb logcat -c
./gradlew connectedDebugAndroidTest || FAIL=1
cp -r app/build/reports/androidTests shots/ 2>/dev/null; cp -r app/build/outputs/androidTest-results shots/ 2>/dev/null
adb uninstall com.mewwallet.app >/dev/null 2>&1
adb install -r app/build/outputs/apk/debug/app-debug.apk || FAIL=1
python3 tools/device/walk.py || FAIL=1
adb logcat -d -b crash > shots/crash.txt
adb logcat -d | grep -E "AndroidRuntime|ActivityManager: ANR" > shots/errors.txt
grep -q "com.mewwallet.app" shots/crash.txt && { echo "APP CRASHED"; head -40 shots/crash.txt; FAIL=1; }
exit $FAIL
