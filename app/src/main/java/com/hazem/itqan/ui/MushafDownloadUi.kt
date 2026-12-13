package com.hazem.itqan.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.Store
import com.hazem.itqan.mushaf.MushafDownload
import com.hazem.itqan.mushaf.MushafDownload.State
import com.hazem.itqan.ui.theme.Palette

private val ErrorRed get() = Palette.Red

private fun mb(bytes: Long): Long = (bytes + 524_288) / 1_048_576

/** The download speed in words: kilobytes a second below one megabyte, megabytes (one decimal) above. */
@Composable
private fun speedText(bytesPerSecond: Long): String =
    if (bytesPerSecond < 1_048_576) stringResource(R.string.mushaf_dl_kbps, num((bytesPerSecond + 512) / 1024))
    else {
        val tenths = (bytesPerSecond * 10 + 524_288) / 1_048_576
        val text = "${tenths / 10}${if (isArabic()) "٫" else "."}${tenths % 10}"
        stringResource(R.string.mushaf_dl_mbps, localDigits(text, isArabic()))
    }

/** Words for a download error code from MushafFonts ("offline", "http:404"...); any other text is shown as it is. */
@Composable
fun mushafErrorText(code: String): String = when {
    code == "offline" -> stringResource(R.string.mushaf_err_offline)
    code == "timeout" -> stringResource(R.string.mushaf_err_timeout)
    code == "lost" -> stringResource(R.string.mushaf_err_lost)
    code == "broken" -> stringResource(R.string.mushaf_err_broken)
    code == "storage" -> stringResource(R.string.mushaf_err_storage)
    code == "secure" -> stringResource(R.string.mushaf_err_secure)
    code.startsWith("http:") -> stringResource(R.string.mushaf_err_http, num(code.removePrefix("http:").toIntOrNull() ?: 0))
    else -> code
}

/**
 * The whole-Mushaf download: how far it has come and a button to pause, resume or try again. Hidden once the Mushaf is
 * complete, unless [showDone] (Settings shows that it is all on the phone).
 */
@Composable
fun MushafDownloadCard(store: Store, modifier: Modifier = Modifier, showDone: Boolean = false) {
    val context = LocalContext.current
    val state by MushafDownload.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (MushafDownload.state.value == State.Unknown) MushafDownload.refresh(context) }
    fun resume() {
        store.updateSettings { it.copy(mushafAutoDownload = true) }
        MushafDownload.start(context)
    }
    when (val s = state) {
        State.Unknown -> Unit
        State.Complete -> if (showDone) {
            ItqanCard(modifier, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(ItqanIcons.Check, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.mushaf_dl_done), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        is State.Running -> DownloadBox(
            modifier,
            stringResource(R.string.mushaf_dl_running, num(s.done), num(s.total), num((s.bytes * 100 / s.totalBytes.coerceAtLeast(1)).toInt())),
            fraction = s.bytes.toFloat() / s.totalBytes.coerceAtLeast(1),
            reason = s.error,
            speed = stringResource(R.string.mushaf_dl_speed, speedText(s.speed)),
            button = stringResource(R.string.mushaf_dl_pause),
        ) {
            store.updateSettings { it.copy(mushafAutoDownload = false) }
            MushafDownload.pause(context)
        }
        is State.Idle -> DownloadBox(
            modifier,
            stringResource(R.string.mushaf_dl_idle, num(s.done), num(s.total), num(MushafDownload.DOWNLOAD_MB)),
            fraction = s.bytes.toFloat() / s.totalBytes.coerceAtLeast(1),
            reason = null,
            button = stringResource(if (s.done == 0) R.string.mushaf_dl_start else R.string.mushaf_dl_resume),
            onClick = ::resume,
        )
        is State.Failed -> DownloadBox(
            modifier,
            stringResource(R.string.mushaf_dl_failed, num(s.done), num(s.total)),
            fraction = s.bytes.toFloat() / s.totalBytes.coerceAtLeast(1),
            reason = s.reason,
            button = stringResource(R.string.retry),
            onClick = ::resume,
        )
    }
}

@Composable
private fun DownloadBox(modifier: Modifier, text: String, fraction: Float, reason: String?, button: String, speed: String? = null, onClick: () -> Unit) {
    ItqanCard(modifier, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(ItqanIcons.Download, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.mushaf_dl_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onClick) { Text(button, color = Palette.GreenText) }
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        if (speed != null) Text(speed, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        if (reason != null) Text(stringResource(R.string.mushaf_dl_reason, mushafErrorText(reason)), style = MaterialTheme.typography.bodySmall, color = ErrorRed)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = Palette.GreenText,
            trackColor = Palette.Line,
        )
    }
}
