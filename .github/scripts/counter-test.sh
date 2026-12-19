#!/usr/bin/env bash
# Runs CounterTest on the emulator and turns its log lines into notes on the run.
set -u
adb logcat -c || true
./gradlew -Pitqan.x86=true connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.hazem.itqan.CounterTest
status=$?
adb logcat -d -s ItqanCounterTest:I | tr -d '\r' | sed -n 's/.*ItqanCounterTest: //p' | while IFS= read -r l; do echo "::notice title=API ${API}::$l"; done
if [ "$status" != 0 ]; then
  find app/build/outputs/androidTest-results -name '*.xml' -exec grep -h -A6 -E "<failure|<error" {} + 2>/dev/null | head -n 20 | while IFS= read -r l; do echo "::error title=API ${API}::$l"; done
fi
exit $status
