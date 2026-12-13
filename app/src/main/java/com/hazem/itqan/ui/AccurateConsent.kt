package com.hazem.itqan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.Store
import com.hazem.itqan.ui.theme.Palette
import com.hazem.itqan.harakat.AccurateModel

/**
 * The accurate check's notice and download size, shown before its model is downloaded the first time (its license asks
 * for the notice before first use). Nothing is downloaded until the reader agrees.
 */
@Composable
fun AccurateConsentDialog(onAgree: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Card,
        title = { Text(stringResource(R.string.accurate_dialog_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.accurate_dialog_size, localDigits("${AccurateModel.SIZE_MB}", isArabic())), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.accurate_notice), style = MaterialTheme.typography.bodyMedium, color = Palette.Red)
            }
        },
        confirmButton = { TextButton(onClick = onAgree) { Text(stringResource(R.string.accurate_agree), color = Palette.GreenText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
    )
}

/** Agrees to the accurate check's notice for good, turns the check on and starts its download. */
fun agreeAccurate(store: Store, context: android.content.Context) {
    store.updateSettings { it.copy(accurateCheck = true, accurateAgreed = true) }
    AccurateModel.ensure(context)
}

/**
 * Between takes on the recite screen, when the accurate check is on but its model isn't on the phone: a note with a
 * Download button (which shows the notice first, the first time), the download's progress, or a retry.
 */
@Composable
fun AccurateStatus(store: Store, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val model by AccurateModel.state.collectAsStateWithLifecycle()
    var asking by remember { mutableStateOf(false) }
    if (!data.settings.accurateCheck) return
    val download: () -> Unit = {
        if (data.settings.accurateAgreed) AccurateModel.ensure(context) else asking = true
    }
    when (val m = model) {
        AccurateModel.State.Missing -> Row(
            modifier.fillMaxWidth().background(Palette.NextBg, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.accurate_needs_download, localDigits("${AccurateModel.SIZE_MB}", isArabic())),
                style = MaterialTheme.typography.bodySmall,
                color = Palette.GoldText,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = download) { Text(stringResource(R.string.accurate_download), color = Palette.GreenText) }
        }
        is AccurateModel.State.Downloading -> Column(
            modifier.fillMaxWidth().background(Palette.GreenTint, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(stringResource(R.string.accurate_downloading, num((m.fraction * 100).toInt())), style = MaterialTheme.typography.bodySmall, color = Palette.GreenText)
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(progress = { m.fraction }, modifier = Modifier.fillMaxWidth(), color = Palette.GreenText, trackColor = Palette.Line)
        }
        is AccurateModel.State.Failed -> Row(
            modifier.fillMaxWidth().background(Palette.NextBg, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.accurate_failed), style = MaterialTheme.typography.bodySmall, color = Palette.GoldText, modifier = Modifier.weight(1f))
            TextButton(onClick = download) { Text(stringResource(R.string.harakat_retry), color = Palette.GreenText) }
        }
        else -> {}
    }
    if (asking) AccurateConsentDialog(onAgree = { asking = false; agreeAccurate(store, context) }, onDismiss = { asking = false })
}
