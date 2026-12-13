#!/usr/bin/env bash
# Runs the latency test on the emulator, then turns its log lines into notes on the workflow run.
set -u
adb logcat -c || true
adb logcat -G 16M || true
status=0
./gradlew -Pitqan.x86=true connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.hazem.itqan.LatencyBenchmark || status=$?
adb logcat -d -s ItqanLatency:I | sed -n 's/.*ItqanLatency: //p' > /tmp/latency.txt || true
cat /tmp/latency.txt
while IFS= read -r line; do
  echo "::notice title=Latency::${line}"
done < /tmp/latency.txt
if [ ! -s /tmp/latency.txt ]; then
  adb logcat -d | grep -iE "itqan|tilawa|AndroidRuntime|TestRunner" | tail -n 60 | while IFS= read -r l; do echo "::notice title=Log::${l}"; done
fi
exit $status
