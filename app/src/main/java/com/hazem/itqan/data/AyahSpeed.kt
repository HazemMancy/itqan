package com.hazem.itqan.data

/** The listening speeds offered: ×0.7 to ×1.5 in steps of 0.1, kept in tenths. */
object AyahSpeed {
    const val MIN = 7
    const val MAX = 15
    val ALL: List<Int> = (MIN..MAX).toList()

    /** "1.0", "0.7", "1.5". */
    fun label(tenths: Int): String = "%d.%d".format(java.util.Locale.US, tenths / 10, tenths % 10)
}
