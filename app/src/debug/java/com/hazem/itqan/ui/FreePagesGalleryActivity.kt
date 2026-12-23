package com.hazem.itqan.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.hazem.itqan.data.Passage
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.recite.WordPos
import com.hazem.itqan.ui.theme.ItqanTheme
import com.hazem.itqan.ui.theme.LocalNightPage
import com.hazem.itqan.ui.theme.Palette

/**
 * Debug builds only: free recitation as the Mushaf page shows it, from a made-up take (Ayat al-Kursi's page: 2:253
 * recited cleanly, 2:254 with a mistake on its third word, 2:255 heard up to its fifth word and its sixth being said),
 * so the UI check can photograph it in portrait, landscape and tablet sizes without a reciter. "night" picks dark.
 */
class FreePagesGalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val night = intent.getBooleanExtra("night", false)
        val recited = (1..60).map { WordPos(2, 253, it) }.toSet() + (1..60).map { WordPos(2, 254, it) } + (1..5).map { WordPos(2, 255, it) }
        val current = WordPos(2, 255, 6)
        val marks = PageMarks(
            passage = Passage(2, 255, 255), hide = false, listening = true, current = current, recited = recited,
            mistakes = setOf(WordPos(2, 254, 3)), clean = emptySet(), shown = emptySet(), next = null, hintUpTo = null,
            playing = null, flashAt = null, flash = 0f, free = true, freeClean = setOf(AyahRef(2, 253)),
        )
        setContent {
            ItqanTheme(dark = night) {
                val twoPages = wideScreen(LocalConfiguration.current)
                CompositionLocalProvider(LocalNightPage provides false) {
                    RecitePages(
                        Passage(2, 255, 255), marks, twoPages, 255,
                        Modifier.fillMaxSize().background(Palette.Cream).padding(8.dp),
                    )
                }
            }
        }
    }
}
