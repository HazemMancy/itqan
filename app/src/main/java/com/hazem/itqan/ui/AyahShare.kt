package com.hazem.itqan.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.data.AyahText
import com.hazem.itqan.data.Quran
import com.hazem.itqan.ui.theme.Palette
import com.hazem.itqan.ui.theme.QuranStyle

/**
 * Held down on an ayah: its text with full tashkeel, and buttons to copy it or share it with another app. What is copied
 * or shared is the ayah's text, its number between the ayah-end brackets, and the surah's name and the ayah's number:
 * "تَبَـٰرَكَ ٱلَّذِى … قَدِيرٌ ﴿١﴾" then "[سورة الملك، الآية ١]".
 */
@Composable
fun AyahShareDialog(quran: Quran, ref: AyahRef, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val marks by produceState<Map<Long, Map<Int, String>>?>(null) { value = AyahText.load(context) }
    val ayah = quran.ayah(ref.surah, ref.ayah)
    val body = AyahText.text(ayah, marks ?: emptyMap()) + " " + AyahText.number(ref.ayah)
    val source = stringResource(R.string.ayah_share_ref, surahLabel(quran.surah(ref.surah)), num(ref.ayah))
    val full = "$body\n[$source]"
    val copied = stringResource(R.string.ayah_copied)
    val shareTitle = stringResource(R.string.ayah_share)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mushaf_ayah_title, surahLabel(quran.surah(ref.surah)), num(ref.ayah))) },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                Text(body, style = QuranStyle.copy(fontSize = 22.sp, lineHeight = 46.sp), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { copyAyah(context, full, copied); onDismiss() }) {
                    Icon(ItqanIcons.Copy, contentDescription = null, tint = Palette.GreenText)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.ayah_copy), color = Palette.GreenText)
                }
                TextButton(onClick = { shareAyah(context, full, shareTitle); onDismiss() }) {
                    Icon(ItqanIcons.Share, contentDescription = null, tint = Palette.GreenText)
                    Spacer(Modifier.width(6.dp))
                    Text(shareTitle, color = Palette.GreenText)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close), color = Palette.Muted) } },
    )
}

internal fun copyAyah(context: Context, text: String, done: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("ayah", text))
    // Android 13 and later show their own note when something is copied.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, done, Toast.LENGTH_SHORT).show()
}

internal fun shareAyah(context: Context, text: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
