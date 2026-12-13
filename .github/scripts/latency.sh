#!/usr/bin/env bash
# Runs the latency test on the emulator, then turns its log lines into notes on the workflow run.
set -u
adb logcat -c || true
adb logcat -G 16M || true
status=0
./gradlew -Pitqan.x86=true connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.hazem.itqan.LatencyBenchmark 2>&1 | tee /tmp/gradle.txt
status=${PIPESTATUS[0]}
adb logcat -d -s ItqanLatency:I | sed -n 's/.*ItqanLatency: //p' > /tmp/latency.txt || true
cat /tmp/latency.txt
# GitHub shows only ten notes per step, so the lines go in one note (%0A is a line break there).
# A note holds about 4 KB, so the lines go in notes of 12 lines (the summaries first), and the whole file is published.
if [ -s /tmp/latency.txt ]; then
  { grep '^SUMMARY' /tmp/latency.txt; grep -v '^SUMMARY' /tmp/latency.txt; } | sed 's/%/%25/g' | split -l 12 - /tmp/latnote.
  for f in /tmp/latnote.*; do echo "::notice title=Latency::$(awk '{printf "%s%s", (NR>1 ? "%0A" : ""), $0}' "$f")"; done
fi
# The test's own failure, if any, and the end of the log.
{
  echo "== crash buffer"; adb logcat -d -b crash | tail -n 60
  echo "== app, test runner, low memory and native crash lines"
  adb logcat -d | grep -E "TestRunner|AndroidRuntime|AssertionError|com\.hazem\.itqan|lowmemorykiller|Low on memory|Killing|DEBUG *:|libc *:" | grep -v ItqanLatency | tail -n 150
  echo "== gradle"; grep -E "FAILED|Exception|Error|error:|e: |Test.*>|tests completed|Process crashed|Instrumentation" /tmp/gradle.txt | tail -n 40
  echo "== test report"; find app/build/outputs/androidTest-results -name '*.xml' -exec grep -h -A15 -E "<failure|<error" {} + 2>/dev/null | head -n 60
} > /tmp/latency-log.txt 2>&1 || true
if [ "$status" != 0 ]; then
  grep -E "AssertionError|Exception|FATAL|signal|Killing|failed" /tmp/latency-log.txt | head -n 5 | while IFS= read -r l; do echo "::error title=Test::${l}"; done
fi
exit $status
