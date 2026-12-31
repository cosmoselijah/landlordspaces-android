#!/bin/bash
# v3.38.0: installs the test build on the running emulator, runs the map test and collects the steps and pictures.
cd "$(dirname "$0")/.."; mkdir -p /tmp/near
adb install -r -t app/build/outputs/apk/debug/app-debug.apk; adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell rm -rf /data/local/tmp/near; adb shell settings put global hide_error_dialogs 1; for k in hidden_api_policy hidden_api_policy_pre_p_apps hidden_api_policy_p_apps; do adb shell settings put global $k 1; done; # the test reads the page the way a screen reader does
 adb logcat -G 8M; adb logcat -c
timeout 1500 adb shell am instrument -w -r com.landlordspaces.app.test/androidx.test.runner.AndroidJUnitRunner > /tmp/near/run.txt 2>&1
adb logcat -d -s NEARSTEP:I | sed -E 's/^.*NEARSTEP *: //' > /tmp/near/steps.txt; [ "$(wc -l < /tmp/near/steps.txt)" -gt 3 ] || { adb logcat -d -s NEAR703:I | sed -E 's/^.*NEAR703 *: //' > /tmp/near/steps.txt; echo "THE TEST DID NOT END" >> /tmp/near/steps.txt; tail -30 /tmp/near/run.txt >> /tmp/near/steps.txt; }
adb logcat -d -b crash | tail -40 >> /tmp/near/steps.txt; adb pull /data/local/tmp/near/. /tmp/near/ > /dev/null; ls /tmp/near | head -40
