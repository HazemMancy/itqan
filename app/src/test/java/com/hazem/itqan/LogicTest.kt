package com.hazem.itqan

import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Plan
import com.hazem.itqan.data.PortionState
import com.hazem.itqan.data.Rating
import com.hazem.itqan.data.Settings
import com.hazem.itqan.data.Srs
import com.hazem.itqan.data.Stage
import com.hazem.itqan.data.Store
import com.hazem.itqan.update.Checksums
import com.hazem.itqan.update.Releases
import com.hazem.itqan.update.Versions
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test fun versions() {
        assertTrue(Versions.isNewer("1.0.1", "1.0.0"))
        assertTrue(Versions.isNewer("v1.10.0", "1.9.9"))
        assertFalse(Versions.isNewer("1.0.0", "1.0.0"))
        assertFalse(Versions.isNewer("1.0", "1.0.0"))
        assertTrue(Versions.isNewer("2.0.0", "1.99.99-debug"))
    }

    @Test fun checksums() {
        val hex = "a".repeat(64)
        assertEquals(hex, Checksums.parse("$hex  itqan-1.0.0.apk\n", "itqan-1.0.0.apk"))
        assertEquals(hex, Checksums.parse("$hex *itqan-1.0.0.apk", "itqan-1.0.0.apk"))
        assertEquals(hex, Checksums.parse(hex, "anything.apk"))
        assertNull(Checksums.parse("$hex  other.apk", "itqan-1.0.0.apk"))
        assertNull(Checksums.parse("not a hash", "itqan-1.0.0.apk"))
    }

    @Test fun releases() {
        val json = JSONObject(
            """{"tag_name":"v1.2.0","body":"Notes","html_url":"https://github.com/x/y/releases/tag/v1.2.0","assets":[
              {"name":"itqan-1.2.0.apk.sha256","browser_download_url":"https://e/sum","size":90},
              {"name":"itqan-1.2.0.apk","browser_download_url":"https://e/apk","size":1234}]}""",
        )
        val r = Releases.parse(json)!!
        assertEquals("1.2.0", r.version)
        assertEquals("itqan-1.2.0.apk", r.apkName)
        assertEquals("https://e/sum", r.checksumUrl)
        assertEquals(1234L, r.apkSize)
        assertNull(Releases.parse(JSONObject("""{"tag_name":"v1","assets":[]}""")))
        assertNull(Releases.parse(JSONObject("""{"tag_name":"v1","prerelease":true,"assets":[{"name":"a.apk","browser_download_url":"u"}]}""")))
    }

    /** Previews are prereleases, which GitHub's /releases/latest leaves out: the list must still find the newest one. */
    @Test fun releaseChannels() {
        fun rel(tag: String, pre: Boolean) =
            """{"tag_name":"$tag","prerelease":$pre,"assets":[{"name":"itqan-${tag.removePrefix("v")}.apk","browser_download_url":"https://e/$tag","size":5}]}"""
        val list = JSONArray(
            "[" + listOf(
                rel("v1.0.9-preview", true),
                rel("v1.1.0-preview", true),
                """{"tag_name":"mushaf-fonts-v2","prerelease":true,"assets":[{"name":"qcf2-001-076.zip","browser_download_url":"u"}]}""",
                rel("v1.0.12-preview", true),
                rel("v1.0.5", false),
            ).joinToString(",") + "]",
        )
        assertEquals("1.1.0-preview", Releases.pick(list, preview = true)!!.version)
        assertEquals("1.0.5", Releases.pick(list, preview = false)!!.version)
        assertNull(Releases.pick(JSONArray("[" + rel("v1.0.12-preview", true) + "]"), preview = false))
        assertTrue(Releases.inChannel("v1.0.12-preview", true))
        assertFalse(Releases.inChannel("mushaf-fonts-v2", true))
        assertFalse(Releases.inChannel("v1.0.12", true))
    }

    @Test fun releaseFeed() {
        val atom = """<feed><entry><link rel="alternate" type="text/html" href="https://github.com/HazemMancy/itqan/releases/tag/mushaf-fonts-v2"/></entry>
            <entry><link rel="alternate" type="text/html" href="https://github.com/HazemMancy/itqan/releases/tag/v1.0.12-preview"/></entry>
            <entry><link rel="alternate" type="text/html" href="https://github.com/HazemMancy/itqan/releases/tag/v1.1.0-preview"/></entry></feed>"""
        val r = Releases.fromFeed(atom, "HazemMancy/itqan", preview = true)!!
        assertEquals("1.1.0-preview", r.version)
        assertEquals("itqan-1.1.0-preview.apk", r.apkName)
        assertEquals("https://github.com/HazemMancy/itqan/releases/download/v1.1.0-preview/itqan-1.1.0-preview.apk", r.apkUrl)
        assertEquals("https://github.com/HazemMancy/itqan/releases/download/v1.1.0-preview/itqan-1.1.0-preview.apk.sha256", r.checksumUrl)
        assertNull(Releases.fromFeed(atom, "HazemMancy/itqan", preview = false))
    }

    @Test fun splitKeepsPortionsShort() {
        val parts = Plan.split(2, List(25) { 10 })
        assertEquals(listOf(Passage(2, 1, 8), Passage(2, 9, 16), Passage(2, 17, 24), Passage(2, 25, 25)), parts)
        assertEquals(listOf(Passage(1, 1, 1)), Plan.split(1, listOf(200)))
    }

    @Test fun srsFirstReviews() {
        val s = PortionState(Passage(1, 1, 7), stage = Stage.REVIEW)
        assertEquals(1, Srs.rate(s, Rating.HARD, 100).intervalDays)
        assertEquals(3, Srs.rate(s, Rating.OKAY, 100).intervalDays)
        assertEquals(107, Srs.rate(s, Rating.EASY, 100).dueDay)
        var x = s
        repeat(20) { x = Srs.rate(x, Rating.EASY, 100) }
        assertEquals(Srs.MAX_INTERVAL, x.intervalDays)
    }

    @Test fun takesGraduateWhenEveryAyahIsSolid() {
        val p = Passage(114, 1, 6)
        val a = Srs.applyTake(PortionState(p), setOf(1, 2, 3), setOf(3), 10)
        assertEquals(Stage.LEARNING, a.stage)
        assertEquals(setOf(1, 2), a.solid)
        val b = Srs.applyTake(a, setOf(3, 4, 5, 6), emptySet(), 11)
        assertEquals(Stage.REVIEW, b.stage)
        assertEquals(12L, b.dueDay)
    }

    @Test fun storeRoundTrip() {
        val p = PortionState(Passage(112, 1, 4), Stage.REVIEW, setOf(1, 2, 3, 4), 3, 2.4, 2, 50, 47, Rating.OKAY)
        val d = AppData(Settings(fontScale = 1.2f, reminderOn = true, telemetry = true), mapOf(p.passage.id to p), setOf(46L, 47L), listOf(p.passage.id))
        val back = Store.decode(Store.encode(d))
        assertEquals(d, back)
    }
}
