package com.hazem.itqan.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.R
import com.hazem.itqan.data.Store
import com.hazem.itqan.harakat.HarakatModel
import com.hazem.itqan.recite.ReciteEngine
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One thing the app still needs to download, with its size in megabytes. */
data class Missing(val label: Int, val mb: Int)

/**
 * Once after each update: says that the models and the reciter audio were kept, or lists what still needs
 * downloading and its size, with a button to fetch it now. A fresh install says nothing (its first launch downloads).
 */
@Composable
fun AfterUpdateDialog(store: Store) {
    val context = LocalContext.current
    val version = BuildConfig.VERSION_NAME
    var missing by remember { mutableStateOf<List<Missing>?>(null) }

    LaunchedEffect(Unit) {
        val seen = store.current.settings.lastSeenVersion
        if (seen == version) return@LaunchedEffect
        val app = context.applicationContext
        val list: List<Missing>? = withContext(Dispatchers.IO) {
            HarakatModel.refresh(app)
            val engine = ReciteEngine.isDownloaded(app)
            val firstInstall = seen == null && !engine && store.current.recitedDays.isEmpty()
            if (firstInstall) {
                null
            } else {
                buildList<Missing> {
                    if (!engine) add(Missing(R.string.kept_missing_engine, ReciteEngine.FIRST_DOWNLOAD_MB))
                    if (with(store.current.settings) { harakatCheck || tajweedCheck } && !HarakatModel.ready) add(Missing(R.string.kept_missing_harakat, HarakatModel.sizeMb(app)))
                }
            }
        }
        store.updateSettings { it.copy(lastSeenVersion = version) }
        missing = list
    }

    val list = missing ?: return
    val arabic = isArabic()
    val close = { missing = null }
    AlertDialog(
        onDismissRequest = close,
        containerColor = Palette.Card,
        title = { Text(stringResource(R.string.kept_title, localDigits(version.substringBefore('-'), arabic))) },
        text = {
            Column {
                if (list.isEmpty()) {
                    Text(stringResource(R.string.kept_all), style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text(stringResource(R.string.kept_some), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    for (m in list) {
                        Text(
                            "• " + stringResource(m.label) + " — " + stringResource(R.string.kept_mb, localDigits(m.mb.toString(), arabic)),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.kept_total, localDigits(list.sumOf { it.mb }.toString(), arabic)),
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.Muted,
                    )
                }
            }
        },
        confirmButton = {
            if (list.isEmpty()) {
                TextButton(onClick = close) { Text(stringResource(R.string.ok), color = Palette.GreenText) }
            } else {
                TextButton(onClick = {
                    for (m in list) when (m.label) {
                        R.string.kept_missing_engine -> ReciteEngine.load(context)
                        R.string.kept_missing_harakat -> HarakatModel.ensure(context)
                    }
                    close()
                }) { Text(stringResource(R.string.kept_download_now), color = Palette.GreenText) }
            }
        },
        dismissButton = {
            if (list.isNotEmpty()) TextButton(onClick = close) { Text(stringResource(R.string.update_later), color = Palette.Muted) }
        },
    )
}
