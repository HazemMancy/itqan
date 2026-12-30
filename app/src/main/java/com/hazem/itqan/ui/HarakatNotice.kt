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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.hazem.itqan.R
import com.hazem.itqan.harakat.HarakatModel
import com.hazem.itqan.ui.theme.Palette

/**
 * The tashkeel and tajweed model (itqan-aio run 4) is a fine-tuned copy of the Quranic Teacher (Quran Muaalem), whose licence
 * (QML 1.0, section 2.1) asks that every reader see its notice before first use, in the app's language and always in
 * Arabic too. From 1.17.0 the check is always on, so the recitation screen shows this once, before the first recitation and
 * its download ([HarakatModel.noticeSeen]); the model isn't used until then. The notice stays in About afterwards.
 */
@Composable
fun HarakatNoticeDialog(onOk: () -> Unit, onLater: () -> Unit) {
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
        confirmButton = { TextButton(onClick = onOk) { Text(stringResource(R.string.harakat_notice_ok), color = Palette.GreenText) } },
        dismissButton = { TextButton(onClick = onLater) { Text(stringResource(R.string.harakat_notice_off), color = Palette.Muted) } },
    )
}
