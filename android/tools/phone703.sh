#!/bin/bash
# v3.38.0, v3.39.0: installs the test build on the running emulator, drives a route (positions go in through the emulator's own GPS), then runs the map test, and collects the steps and pictures.
cd "$(dirname "$0")/.."; mkdir -p /tmp/near
adb install -r -t app/build/outputs/apk/debug/app-debug.apk; adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell rm -rf /data/local/tmp/near; adb shell settings put global hide_error_dialogs 1; for k in hidden_api_policy hidden_api_policy_pre_p_apps hidden_api_policy_p_apps; do adb shell settings put global $k 1; done; # the test reads the page the way a screen reader does
[ -f ~/.emulator_console_auth_token ] && adb push ~/.emulator_console_auth_token /data/local/tmp/near_console > /dev/null
adb logcat -G 8M; RUN=com.landlordspaces.app.test/androidx.test.runner.AndroidJUnitRunner
one() { # class, tag, file
  adb logcat -c; timeout 1500 adb shell am instrument -w -r -e class com.landlordspaces.app.$1 $RUN > /tmp/near/$3.run.txt 2>&1
  adb logcat -d -s $2:I | sed -E "s/^.*$2 *: //" > /tmp/near/$3.txt; [ "$(wc -l < /tmp/near/$3.txt)" -gt 3 ] || { adb logcat -d -s NEAR703:I | sed -E 's/^.*NEAR703 *: //' > /tmp/near/$3.txt; echo "THE TEST DID NOT END" >> /tmp/near/$3.txt; tail -30 /tmp/near/$3.run.txt >> /tmp/near/$3.txt; }
  adb logcat -d -b crash | tail -40 >> /tmp/near/$3.txt; }
one NavPhoneTest NAVSTEP nav; for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION; do adb shell pm revoke com.landlordspaces.app android.permission.$p; done # taking a permission away closes the app, so it is done between the tests
[ -f tools/only-nav ] || one NearMapPhoneTest NEARSTEP near
cat /tmp/near/nav.txt /tmp/near/near.txt > /tmp/near/steps.txt 2>/dev/null; adb pull /data/local/tmp/near/. /tmp/near/ > /dev/null; ls /tmp/near | head -60
