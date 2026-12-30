"""Video build only: the take reads a sound file in place of the microphone, when one is there: each start takes the next one (mic1, mic2...). Nothing else changes.  feed.py REL_DIR"""
import sys
f = sys.argv[1] + "/app/src/main/java/com/hazem/itqan/recite/ReciteViewModel.kt"
s = open(f, encoding="utf-8").read()
old = "        val fed = testAudio\n"
assert s.count(old) == 1
new = """        val fed = testAudio ?: (1..9).map { java.io.File(getApplication<Application>().getExternalFilesDir(null), "mic$it.s16") }.firstOrNull { it.exists() }?.let { f -> f.readBytes().also { f.delete() } }?.let { b ->
            android.util.Log.i("ItqanFeed", "start")
            val sh = java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer(); FloatArray(sh.remaining()) { sh.get(it) / 32768f }
        }
"""
open(f, "w", encoding="utf-8").write(s.replace(old, new))
# The emulator draws and thinks slower than a phone: the take runs on a clock three times slower (sound, waits, notes; the
# script slows the animations too) and the recording is sped up three times, so the app keeps up as it does on a phone.
import re
s = open(f, encoding="utf-8").read()
s = s.replace("SystemClock.elapsedRealtime()", "slowNow()").replace("if (wait > 0) Thread.sleep(wait)", "if (wait > 0) Thread.sleep(wait * 3)")
s = re.sub(r"\bdelay\((TICK_MS|EARLY_HOLD_MS|ROLL_WAIT_MS|2_000)\)", r"delay(\1 * 3L)", s)
s += "\ninternal fun slowNow() = SystemClock.elapsedRealtime() / 3\n"
open(f, "w", encoding="utf-8").write(s)
g = sys.argv[1] + "/app/src/main/java/com/hazem/itqan/ui/ReciteScreen.kt"
t = open(g, encoding="utf-8").read()
assert t.count("delay(MISTAKE_NOTE_MS)") == 1
open(g, "w", encoding="utf-8").write(t.replace("delay(MISTAKE_NOTE_MS)", "delay(MISTAKE_NOTE_MS * 3L)"))
