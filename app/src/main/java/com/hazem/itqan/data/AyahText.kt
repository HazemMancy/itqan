package com.hazem.itqan.data

import android.content.Context

/**
 * The text of an ayah to show, copy or share: the King Fahd Complex's own text of it ([Ayah.text]), which carries the
 * Mushaf's pause marks, the sajda sign and the rub' sign as the Mushaf prints them.
 *
 * Up to 1.10 the app showed Tanzil's text, to which assets/quran/waqf.txt put the pause marks back; the Complex's text
 * has them already, so [load] has nothing left to read and [text] takes no marks. Both keep their place in the callers.
 */
object AyahText {
    @Suppress("UNUSED_PARAMETER")
    suspend fun load(context: Context): Map<Long, Map<Int, String>> = emptyMap()

    /** The ayah as the Complex's Mushaf writes it. */
    fun text(ayah: Ayah, @Suppress("UNUSED_PARAMETER") marks: Map<Long, Map<Int, String>> = emptyMap()): String = ayah.text

    /** The ayah's number between the ayah-end brackets, in Arabic-Indic digits as in the Mushaf: ﴿١٢﴾. */
    fun number(n: Int): String = "﴿" + n.toString().map { "٠١٢٣٤٥٦٧٨٩"[it - '0'] }.joinToString("") + "﴾"
}
