package com.hazem.itqan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.hazem.itqan.R
import com.hazem.itqan.salah.AdhanReliability
import com.hazem.itqan.salah.AdhanReliability.State
import com.hazem.itqan.salah.AdhanReliability.Step
import com.hazem.itqan.salah.MakerBattery
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "Keep the adhan on time" (1.12.1): this phone's steps, each done, still to do, or not readable by an app (the maker's
 * own battery manager), with one button each that opens the right screen. Read again each time the reader comes back
 * from a settings page. [lateMinutes]: how late the last adhan came, when that is why the dialog opened.
 */
@Composable
fun AdhanReliableDialog(lateMinutes: Long? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var round by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { round++ }
    val items by produceState<List<AdhanReliability.Item>?>(null, round) {
        value = withContext(Dispatchers.IO) { AdhanReliability.check(context) }
    }
    val maker = remember { MakerBattery.maker() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reliable_title)) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                if (lateMinutes != null) {
                    Text(stringResource(R.string.reliable_late, pluralStringResource(R.plurals.minute_count, lateMinutes.toInt(), localDigits(lateMinutes.toString(), isArabic()))), style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
                    Spacer(Modifier.height(6.dp))
                }
                Text(stringResource(R.string.reliable_intro), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Spacer(Modifier.height(8.dp))
                val list = items
                if (list != null) {
                    // What is still to do first, then what can't be read, then what is done.
                    for (item in list.sortedBy { when (it.state) { State.MISSING -> 0; State.UNKNOWN -> 1; State.DONE -> 2 } }) {
                        StepRow(item, maker) { AdhanReliability.open(context, item) }
                    }
                    if (AdhanReliability.allDone(list)) {
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.reliable_done_all), style = MaterialTheme.typography.bodySmall, color = Palette.GreenText)
                    }
                    if (list.any { it.step == Step.MAKER }) {
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.reliable_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.reliable_close), color = Palette.GreenText) } },
    )
}

@Composable
private fun StepRow(item: AdhanReliability.Item, maker: MakerBattery.Maker?, onOpen: () -> Unit) {
    val context = LocalContext.current
    val (title, how) = when (item.step) {
        Step.NOTIFICATIONS -> stringResource(R.string.reliable_step_notifications) to stringResource(R.string.reliable_how_notifications)
        Step.CHANNELS -> stringResource(R.string.reliable_step_channels) to stringResource(R.string.reliable_how_channels)
        Step.EXACT -> stringResource(R.string.reliable_step_exact) to stringResource(R.string.reliable_how_exact)
        Step.BATTERY -> stringResource(R.string.reliable_step_battery) to stringResource(R.string.reliable_how_battery)
        Step.BACKGROUND -> stringResource(R.string.reliable_step_background) to stringResource(R.string.reliable_how_background)
        Step.UNUSED -> stringResource(R.string.reliable_step_unused) to stringResource(R.string.reliable_how_unused)
        Step.MAKER -> stringResource(R.string.reliable_step_maker, maker?.let { context.getString(it.ar) } ?: "") to
            stringResource(maker?.how ?: R.string.maker_how_generic)
    }
    val (badge, color) = when (item.state) {
        State.DONE -> stringResource(R.string.reliable_done) to Palette.GreenText
        State.MISSING -> stringResource(R.string.reliable_missing) to Palette.Red
        State.UNKNOWN -> stringResource(R.string.reliable_unknown) to Palette.Muted
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).background(Palette.NextBg, RoundedCornerShape(12.dp)).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(6.dp))
            Text(badge, style = MaterialTheme.typography.labelMedium, color = color)
        }
        Text(how, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        if (item.state != State.DONE) {
            TextButton(
                onClick = onOpen,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                modifier = Modifier.align(Alignment.End).heightIn(min = 36.dp),
            ) { Text(stringResource(R.string.reliable_open), color = Palette.GreenText) }
        }
    }
}
