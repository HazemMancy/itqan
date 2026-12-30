package com.hazem.itqan.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.aioCheck
import com.hazem.itqan.harakat.HarakatModel
import com.hazem.itqan.ui.theme.Palette

/**
 * The tashkeel model (itqan-aio run 4, 1.16.0) is a fine-tuned copy of the Quranic Teacher (Quran Muaalem), whose licence
 * (QML 1.0, section 2.1) asks that every reader see its notice before first use, in the app's language and always in
 * Arabic too. So while the check is on and the reader hasn't seen the notice, it shows here once, to everyone, including
 * those who used run 3 or saw it for Itqan v3, and the model isn't used until then ([HarakatModel.noticeSeen]). The
 * reader can go on with it or turn the check off. The notice stays in About afterwards.
 */
@Composable
fun HarakatNoticeDialog(store: Store) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val s = data.settings
    if (!s.aioCheck || s.aioNoticeSeen) return
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        containerColor = Palette.Card,
        title = { Text(stringResource(R.string.harakat_notice_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.harakat_notice_intro), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.accurate_notice), style = MaterialTheme.typography.bodyMedium, color = Palette.Red)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                store.updateSettings(now = true) { it.copy(aioNoticeSeen = true) }
                HarakatModel.ensure(context)
            }) { Text(stringResource(R.string.harakat_notice_ok), color = Palette.GreenText) }
        },
        dismissButton = {
            TextButton(onClick = {
                store.updateSettings(now = true) { it.copy(harakatCheck = false, tajweedCheck = false) }
            }) { Text(stringResource(R.string.harakat_notice_off), color = Palette.Muted) }
        },
    )
}
