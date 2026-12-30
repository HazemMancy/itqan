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
