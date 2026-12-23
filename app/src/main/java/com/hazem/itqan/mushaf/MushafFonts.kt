package com.hazem.itqan.mushaf

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.hazem.itqan.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The fonts of the Hafs Mushaf, both inside the app: the King Fahd Complex's own Hafs font (uthmanic_hafs_v22.ttf,
 * KFGQPC "Uthmanic Hafs" v22, the font of its Word file from which [MushafLayout]'s pages are built), which draws every
 * word and ayah-end mark of the 604 pages, and its surah-title and basmala font (QCF2BSML).
 *
 * Up to 1.10, each page had its own downloaded KFGQPC QCF v2 font (604 files, about 200 MB) with the line layout of the
 * Quranic Universal Library; [removeOldDownload] takes those files off the phone.
 */
object MushafFonts {
    @Volatile private var hafs: Typeface? = null
    @Volatile private var titles: Typeface? = null

    /** The Complex's Hafs font. */
    fun hafs(context: Context): Typeface =
        hafs ?: (ResourcesCompat.getFont(context.applicationContext, R.font.uthmanic_hafs_v22) ?: Typeface.DEFAULT).also { hafs = it }

    /** The font of a page of the Hafs Mushaf: the Complex's Hafs font, for every page. */
    suspend fun page(context: Context, @Suppress("UNUSED_PARAMETER") page: Int): Typeface = withContext(Dispatchers.IO) { hafs(context) }

    /** The surah-title and basmala font, from the app's assets. */
    fun titles(context: Context): Typeface =
        titles ?: Typeface.createFromAsset(context.applicationContext.assets, "mushaf/QCF2BSML.ttf").also { titles = it }

    /** Deletes the page fonts and packs that versions up to 1.10 downloaded. Reads the disk: off the main thread. */
    suspend fun removeOldDownload(context: Context) = withContext(Dispatchers.IO) {
        val dir = File(context.applicationContext.filesDir, "mushaf")
        for (name in listOf("qcf2", "packs")) runCatching { File(dir, name).takeIf { it.exists() }?.deleteRecursively() }
    }
}
