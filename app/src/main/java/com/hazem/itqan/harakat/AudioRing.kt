package com.hazem.itqan.harakat

/**
 * The last [capacity] samples of a take's audio, addressed by their position since the take began (sample 0 is the
 * first one pushed to the engine, so engine times map straight onto it).
 */
class AudioRing(private val capacity: Int) {
    private val buf = FloatArray(capacity)
    /** Samples appended since the take began. */
    @Volatile var total = 0L
        private set

    @Synchronized
    fun clear() {
        total = 0L
    }

    @Synchronized
    fun append(samples: FloatArray) {
        var t = total
        for (x in samples) {
            buf[(t % capacity).toInt()] = x
            t++
        }
        total = t
    }

    /** Samples [from] (inclusive) to [to] (exclusive), clipped to what is still kept; null when nothing of it is left. */
    @Synchronized
    fun slice(from: Long, to: Long): FloatArray? {
        val start = maxOf(from, total - capacity, 0L)
        val end = minOf(to, total)
        if (end <= start) return null
        return FloatArray((end - start).toInt()) { i -> buf[((start + i) % capacity).toInt()] }
    }
}
