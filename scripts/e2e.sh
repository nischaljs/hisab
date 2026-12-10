#!/usr/bin/env bash
# Runs on a booted emulator. Proves the learning loop: one confirmation, then automatic reading.
set -euo pipefail

APP=io.github.nischaljs.hisab
RUNNER=$APP.test/androidx.test.runner.AndroidJUnitRunner
FIRST="Dear Customer, NPR 450.00 has been debited for BHATBHATENI on 09-12-2026. Ref 88213"
SECOND="Dear Customer, NPR 1,200.00 has been debited for SALEWA SHOP on 10-12-2026. Ref 88355"
CLEAR="Your A/C XXXX1234 has been debited by NPR 75.00 for tea. Avl Bal NPR 8,975.50"
WALLET_LOAD="Dear Customer, Your 012##00573 has been withdrawn by NPR 500.00 on 10/12/2026 10:00:00, Remarks: eSewa Load 98123 Download App: https://example.com"

run_test() {
    local output
    output=$(adb shell am instrument -w -e class "$APP.$1" "$RUNNER")
    echo "$output"
    grep -q "OK (" <<<"$output" || { adb logcat -d | grep -E "AndroidRuntime|Hisab" | tail -40; return 1; }
}

show_ledger_failures() {
    find ledger/build/outputs/androidTest-results -name '*.xml' -exec grep -h -A12 '<failure' {} + || true
}

./gradlew :ledger:connectedDebugAndroidTest || { show_ledger_failures; exit 1; }

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm grant "$APP" android.permission.RECEIVE_SMS
adb shell pm grant "$APP" android.permission.READ_SMS

run_test "SetupTest#opensOnWelcome"

adb emu sms send 9800000001 "$FIRST"
run_test "SetupTest#walksSetupAndTeachesFirstMessage"

adb emu sms send 9800000001 "$SECOND"
run_test "LearningFlowTest#readsSecondMessageAutomatically"

adb emu sms send 9800000001 "$CLEAR"
run_test "LearningFlowTest#savesClearMessageWithoutAsking"

adb emu sms send 9800000001 "$WALLET_LOAD"
run_test "LearningFlowTest#walletLoadIsATransferNotSpending"

run_test "LearningFlowTest#showsMonthInBikramSambat"

run_test "ExportTest#warnsBeforeExportingToCsv"

run_test "MonthSummaryTest#showsThisMonthFromActivity"
