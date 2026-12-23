#!/usr/bin/env bash
# Runs CounterTest on the emulator and turns its log lines into notes on the run.
set -u
adb logcat -c || true
# Maven Central sometimes answers "429 Too Many Requests" to GitHub's machines before the test has begun: only then, and
# never after a test has failed, wait a little and start again.
for try in 1 2 3 4; do
  ./gradlew -Pitqan.x86=true connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.hazem.itqan.CounterTest 2>&1 | tee /tmp/counter-gradle.log
  status=${PIPESTATUS[0]}
  { [ "$status" != 0 ] && grep -q "status code 429" /tmp/counter-gradle.log && [ "$try" != 4 ]; } || break
  sleep $((try * 60))
done
adb logcat -d -s ItqanCounterTest:I | tr -d '\r' | sed -n 's/.*ItqanCounterTest: //p' | while IFS= read -r l; do echo "::notice title=API ${API}::$l"; done
if [ "$status" != 0 ]; then
  find app/build/outputs/androidTest-results -name '*.xml' -exec grep -h -A6 -E "<failure|<error" {} + 2>/dev/null | head -n 20 | while IFS= read -r l; do echo "::error title=API ${API}::$l"; done
fi
exit $status
