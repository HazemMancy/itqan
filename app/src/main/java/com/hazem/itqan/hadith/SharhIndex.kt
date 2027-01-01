package com.hazem.itqan.hadith

import android.content.Context
import java.nio.ByteBuffer

/** How a commentary goes with a hadith that the commentary on its own book gives no entry of its own (the numbers are sharh6.py's KINDS). */
enum class SharhKind {
    /** No commentary confirmed. */
    NONE,

    /** Another commentator on the same book, on this very hadith. */
    OWN,

    /** The commentator speaks of this hadith inside his comment on the one beside it. */
    PART,

    /** The commentator explains the chapter's narrations together, this one among them. */
    CHAPTER,

    /** The same hadith, explained where another collection (or another place of the same book) has it. */
    SAME,

    /** The hadith only refers to another ("the like of it"), and this is the commentary on that one. */
    REFERENCE,

    /** The same wording told by someone other than this narrator. */
    TEXT,
}

/** One row of the index: entry [entry] of [book] explains the hadith; [via] is the hadith of ours that the entry was written on (0: none of ours). */
data class SharhLink(val kind: SharhKind, val book: SharhBook, val entry: Int, val via: Int)

/**
 * Which commentary goes with each hadith that [SharhData.BOOKS] have no entry on: known before anything is downloaded, so the
 * sharh tab can offer the right book. Built with the packs by .github/scripts/sharh6.py; only confirmed links are in it.
 */
class SharhIndex(private val data: ByteBuffer) {
    private val count: Int

    init {
        require(data.getInt(0) == MAGIC) { "not a sharh index" }
        count = data.getInt(4)
        require(data.capacity() == HEAD + count * ROW) { "sharh index cut short" }
    }

    /** How many rows it has. */
    val rows: Int get() = count

    private fun hadith(row: Int) = data.getInt(HEAD + row * ROW)

    /** The first row of [hadithId] or, when it has none, of the hadith after it. */
    private fun first(hadithId: Int): Int {
        var lo = 0
        var hi = count
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (hadith(mid) < hadithId) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /**
     * The commentaries for [hadithId], the closest first. Null when the commentary on its book has its own entry (look in
     * [SharhData.forBook]); empty when none is confirmed.
     */
    fun links(hadithId: Int): List<SharhLink>? {
        var row = first(hadithId)
        if (row >= count || hadith(row) != hadithId) return null
        val out = ArrayList<SharhLink>()
        while (row < count && hadith(row) == hadithId) {
            val at = HEAD + row * ROW
            val kind = SharhKind.entries[(data.get(at + 13).toInt() and 0xff) / 8]
            if (kind != SharhKind.NONE) {
                out.add(SharhLink(kind, SharhData.ALL[data.get(at + 12).toInt() and 0xff], data.getInt(at + 4), data.getInt(at + 8)))
            }
            row++
        }
        return out
    }

    companion object {
        private const val MAGIC = 0x53485831 // "SHX1"
        private const val HEAD = 8
        private const val ROW = 14
        @Volatile private var loaded: SharhIndex? = null

        /** The index in the app. Off the main thread the first time. */
        fun get(context: Context): SharhIndex = loaded ?: synchronized(this) {
            loaded ?: SharhIndex(ByteBuffer.wrap(com.hazem.itqan.data.DataFiles.open(context, "hadith/sharh-index.bin").use { it.readBytes() })).also { loaded = it }
        }
    }
}
