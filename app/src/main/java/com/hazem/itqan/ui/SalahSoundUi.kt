package com.hazem.itqan.ui

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.SOUND_DEFAULT
import com.hazem.itqan.data.SOUND_SILENT
import com.hazem.itqan.data.SOUND_SOFT
import com.hazem.itqan.data.SOUND_VIBRATE
import com.hazem.itqan.data.SalahSettings
import com.hazem.itqan.salah.Adhans
import com.hazem.itqan.salah.MyAdhans
import com.hazem.itqan.salah.Salah
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Under "Prayer alerts": one row per prayer with the sound it makes, and the switch for playing it on a silent phone.
 * Tapping a row opens [SoundDialog].
 */
@Composable
internal fun PrayerSoundRows(s: SalahSettings, set: ((SalahSettings) -> SalahSettings) -> Unit) {
    val context = LocalContext.current
    var editing by rememberSaveable { mutableStateOf(-1) }
    Spacer(Modifier.height(6.dp))
    Text(stringResource(R.string.sound_title), style = MaterialTheme.typography.bodyMedium)
    // 1.12.0 put the new adhans in place of the reader's own adhan once: one tap brings theirs back.
    val before = s.soundsBefore
    if (before != null && before != s.sounds) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 6.dp).background(Palette.NextBg, RoundedCornerShape(14.dp)).padding(start = 12.dp, end = 4.dp, top = 10.dp),
        ) {
            Text(stringResource(R.string.sound_new_adhan_note), style = MaterialTheme.typography.bodySmall, color = Palette.Ink)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { set { it.copy(soundsBefore = null) } }) {
                    Text(stringResource(R.string.sound_keep_new), color = Palette.Muted)
                }
                TextButton(onClick = {
                    before.distinct().forEach { v -> Adhans.byId(v.removePrefix("adhan:"))?.takeIf { v.startsWith("adhan:") }?.let { Adhans.download(context, it) } }
                    set { it.copy(sounds = before, soundsBefore = null) }
                }) {
                    Text(stringResource(R.string.sound_restore_mine), color = Palette.GreenText)
                }
            }
        }
    }
    Salah.PRAYERS.forEachIndexed { p, i ->
        if (p !in s.alertPrayers) return@forEachIndexed
        Row(
            Modifier.fillMaxWidth().clickable { editing = p }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Salah.NAMES[i]), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(soundLabel(s.sounds[p]), style = MaterialTheme.typography.bodySmall, color = Palette.GreenText, maxLines = 1)
        }
    }
    SwitchRow(stringResource(R.string.sound_when_silent), stringResource(R.string.sound_when_silent_sub), s.adhanWhenSilent) { on ->
        set { it.copy(adhanWhenSilent = on) }
    }
    if (editing >= 0) {
        SoundDialog(
            editing, s.sounds[editing], onDismiss = { editing = -1 },
            // A removed adhan of the reader's own: every prayer that used it goes back to the phone's sound.
            onRemoved = { gone ->
                set {
                    val before = it.soundsBefore?.map { v -> if (v == gone) SOUND_DEFAULT else v }
                    it.copy(
                        sounds = it.sounds.map { v -> if (v == gone) SOUND_DEFAULT else v },
                        soundsBefore = before?.takeIf { b -> b.any { v -> v.startsWith("file:") } },
                    )
                }
            },
        ) { value, all ->
            if (all) {
                // The Fajr adhan goes to Fajr and the other adhan to the other four prayers; any other sound goes to all.
                val sounds = List(5) { q -> Adhans.fitFor(value, Salah.PRAYERS[q] == Salah.FAJR) }
                sounds.distinct().forEach { v -> Adhans.byId(v.removePrefix("adhan:"))?.takeIf { v.startsWith("adhan:") }?.let { Adhans.download(context, it) } }
                set { it.copy(sounds = sounds) }
            } else set { it.copy(sounds = it.sounds.toMutableList().also { l -> l[editing] = value }) }
        }
    }
}

/** What a sound setting is called: the adhan's name, the ringtone's title or the file's name. */
@Composable
internal fun soundLabel(value: String): String {
    val context = LocalContext.current
    val arabic = isArabic()
    val fallback = when {
        value == SOUND_VIBRATE -> stringResource(R.string.sound_vibrate)
        value == SOUND_SILENT -> stringResource(R.string.sound_silent)
        value.startsWith("adhan:") -> Adhans.byId(value.removePrefix("adhan:"))?.name(arabic) ?: stringResource(R.string.sound_default)
        value.startsWith("ringtone:") -> stringResource(R.string.sound_ringtone)
        value.startsWith("file:") -> stringResource(R.string.sound_file)
        else -> stringResource(R.string.sound_default)
    }
    val name by produceState<String?>(null, value) {
        this.value = withContext(Dispatchers.IO) { uriName(context, value) }
    }
    return name ?: fallback
}

private fun uriName(context: Context, value: String): String? = runCatching {
    when {
        value.startsWith("ringtone:") ->
            RingtoneManager.getRingtone(context, Uri.parse(value.removePrefix("ringtone:")))?.getTitle(context)
        value.startsWith("file:") && Uri.parse(value.removePrefix("file:")).scheme == "file" ->
            Uri.parse(value.removePrefix("file:")).path?.let { java.io.File(it).nameWithoutExtension }
        value.startsWith("file:") -> context.contentResolver.query(
            Uri.parse(value.removePrefix("file:")), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null,
        )?.use { c -> if (c.moveToFirst()) c.getString(0)?.substringBeforeLast('.') else null }
        else -> null
    }
}.getOrNull()

private fun soundUri(context: Context, value: String): Uri? = when {
    value.startsWith("adhan:") -> Adhans.uri(context, value.removePrefix("adhan:"))
    value.startsWith("ringtone:") -> Uri.parse(value.removePrefix("ringtone:"))
    value.startsWith("file:") -> Uri.parse(value.removePrefix("file:"))
    value == SOUND_DEFAULT -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    else -> null
}

/**
 * The sound for one prayer: Android's notification sound, an Itqan adhan (downloaded from our repository), one of the
 * phone's sounds, any audio file on the phone, vibration only, or silent. "Listen" plays the choice here; "All
 * prayers" gives every prayer the same sound.
 */
@Composable
private fun SoundDialog(
    prayer: Int,
    current: String,
    onDismiss: () -> Unit,
    onRemoved: (String) -> Unit,
    onPick: (String, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val arabic = isArabic()
    var choice by rememberSaveable { mutableStateOf(current) }
    var all by rememberSaveable { mutableStateOf(false) }
    val preview = remember { mutableStateOf<MediaPlayer?>(null) }
    fun stopPreview() {
        preview.value?.runCatching { stop(); release() }
        preview.value = null
    }
    DisposableEffect(Unit) { onDispose { stopPreview() } }

    val ringtoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        @Suppress("DEPRECATION")
        val uri = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (uri != null) choice = "ringtone:$uri"
    }
    val scope = rememberCoroutineScope()
    // The reader's own adhans, kept in the app; "busy" while one is being added (with its progress, if known).
    var mine by remember { mutableStateOf(MyAdhans.list(context)) }
    var busy by remember { mutableStateOf<Float?>(null) }
    var failed by remember { mutableStateOf<MyAdhans.Reason?>(null) }
    var askLink by remember { mutableStateOf(false) }
    fun added(f: java.io.File) {
        mine = MyAdhans.list(context)
        choice = MyAdhans.value(f)
    }
    fun add(work: suspend () -> java.io.File) {
        busy = 0f
        failed = null
        scope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { work() } }
            busy = null
            r.onSuccess { added(it) }.onFailure { failed = (it as? MyAdhans.Failed)?.reason ?: MyAdhans.Reason.NOT_AUDIO }
        }
    }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) add { MyAdhans.import(context, uri) }
    }
    if (askLink) LinkDialog(onDismiss = { askLink = false }) { link ->
        askLink = false
        add { MyAdhans.download(context, link) { p -> scope.launch { busy = p } } }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sound_for, stringResource(Salah.NAMES[Salah.PRAYERS[prayer]]))) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                SoundOption(stringResource(R.string.sound_default), choice == SOUND_DEFAULT) { choice = SOUND_DEFAULT }
                for (a in Adhans.forPrayer(Salah.PRAYERS[prayer] == Salah.FAJR)) {
                    val st by Adhans.state(context, a).collectAsStateWithLifecycle()
                    val id = "adhan:${a.id}"
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            SoundOption(a.name(arabic), choice == id, enabled = st == Adhans.State.Ready) { choice = id }
                        }
                        when (val x = st) {
                            Adhans.State.Ready -> {}
                            is Adhans.State.Downloading -> CircularProgressIndicator(
                                progress = { x.fraction }, modifier = Modifier.size(22.dp), color = Palette.Green, strokeWidth = 2.dp,
                            )
                            else -> TextButton(onClick = { Adhans.download(context, a) }) {
                                Text(
                                    stringResource(if (x is Adhans.State.Failed) R.string.sound_retry else R.string.sound_download, num(((a.bytes + 500_000) / 1_000_000).coerceAtLeast(1))),
                                    color = Palette.GreenText,
                                )
                            }
                        }
                    }
                }
                SoundOption(
                    if (choice.startsWith("ringtone:")) soundLabel(choice) else stringResource(R.string.sound_pick_ringtone),
                    choice.startsWith("ringtone:"),
                ) {
                    ringtoneLauncher.launch(
                        Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                            .putExtra(
                                RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                if (choice.startsWith("ringtone:")) Uri.parse(choice.removePrefix("ringtone:")) else null,
                            ),
                    )
                }
                for (f in mine) {
                    val id = MyAdhans.value(f)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { SoundOption(f.nameWithoutExtension, choice == id) { choice = id } }
                        TextButton(onClick = {
                            if (choice == id) choice = SOUND_DEFAULT
                            onRemoved(id)
                            MyAdhans.delete(f)
                            mine = MyAdhans.list(context)
                        }) { Text(stringResource(R.string.sound_remove), color = Palette.Muted) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        TextButton(enabled = busy == null, onClick = { fileLauncher.launch(arrayOf("audio/*")) }) {
                            Text(stringResource(R.string.sound_add_file), color = Palette.GreenText)
                        }
                        TextButton(enabled = busy == null, onClick = { askLink = true }) {
                            Text(stringResource(R.string.sound_add_link), color = Palette.GreenText)
                        }
                    }
                    busy?.let { p ->
                        if (p > 0f) CircularProgressIndicator(progress = { p }, modifier = Modifier.size(20.dp), color = Palette.Green, strokeWidth = 2.dp)
                        else CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Palette.Green, strokeWidth = 2.dp)
                    }
                }
                failed?.let { r ->
                    Text(
                        stringResource(
                            when (r) {
                                MyAdhans.Reason.NOT_HTTPS -> R.string.sound_add_not_https
                                MyAdhans.Reason.TOO_BIG -> R.string.sound_add_too_big
                                MyAdhans.Reason.NETWORK -> R.string.sound_add_network
                                MyAdhans.Reason.NOT_AUDIO -> R.string.sound_add_not_audio
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                    )
                }
                SoundOption(stringResource(R.string.sound_vibrate), choice == SOUND_VIBRATE) { choice = SOUND_VIBRATE }
                SoundOption(stringResource(R.string.sound_silent), choice == SOUND_SILENT) { choice = SOUND_SILENT }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val uri = soundUri(context, choice)
                    if (uri != null) {
                        val playing = preview.value != null
                        TextButton(onClick = {
                            if (playing) stopPreview() else {
                                stopPreview()
                                preview.value = runCatching {
                                    MediaPlayer().apply {
                                        setAudioAttributes(
                                            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                                        )
                                        setDataSource(context, uri)
                                        setOnCompletionListener { stopPreview() }
                                        setOnPreparedListener { it.start() }
                                        prepareAsync()
                                    }
                                }.getOrNull()
                            }
                        }) { Text(stringResource(if (playing) R.string.sound_stop else R.string.sound_listen), color = Palette.GreenText) }
                    }
                    Row(
                        Modifier.clickable { all = !all }.background(if (all) Palette.Green else Palette.Line, RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) { Text(stringResource(R.string.sound_all), style = MaterialTheme.typography.labelMedium, color = if (all) Color.White else Palette.Ink) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { stopPreview(); onPick(choice, all); onDismiss() }) { Text(stringResource(R.string.sound_save), color = Palette.GreenText) }
        },
        dismissButton = {
            TextButton(onClick = { stopPreview(); onDismiss() }) { Text(stringResource(R.string.cancel), color = Palette.Muted) }
        },
    )
}

@Composable
private fun SoundOption(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = if (enabled) onClick else null, enabled = enabled, colors = RadioButtonDefaults.colors(selectedColor = Palette.Green))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = if (enabled) Palette.Ink else Palette.Muted)
    }
}

/**
 * The counter in the notification shade: from [SalahSettings.countdownBefore] minutes before each chosen prayer (or
 * sunrise) it counts down, and from the adhan (or sunrise) it counts up for [SalahSettings.countdownAfter] minutes.
 * With sunrise chosen, an alert at sunrise too, by vibration, a soft chime or silent ([SalahSettings.sunriseSound]). It works on Android 8 and
 * up, on the lock screen too; on Android 16 it also shows as a chip in the status bar.
 */
@Composable
internal fun CounterRows(
    s: SalahSettings,
    noPlace: Boolean,
    set: ((SalahSettings) -> SalahSettings) -> Unit,
    turnOn: ((SalahSettings) -> SalahSettings) -> Unit,
) {
    SwitchRow(
        stringResource(R.string.counter_setting),
        stringResource(if (noPlace) R.string.salah_needs_place else R.string.counter_setting_sub),
        s.countdown,
    ) { on -> if (on) turnOn { it.copy(countdown = true) } else set { it.copy(countdown = false) } }
    if (!s.countdown) return
    // The five prayers and sunrise, in the order of the day; sunrise starts off.
    // One row when each name has room (with the phone's text size), otherwise two rows of three, so no name is cut.
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        val perRow = if (maxWidth / Salah.COUNTER_CHOICES.size >= 66.dp * LocalDensity.current.fontScale) Salah.COUNTER_CHOICES.size else 3
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in Salah.COUNTER_CHOICES.chunked(perRow)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (p in row) {
                    val on = p in s.countdownPrayers
                    Box(
                        Modifier
                            .weight(1f)
                            .background(if (on) Palette.Green else Palette.Line, RoundedCornerShape(50))
                            .clickable { set { it.copy(countdownPrayers = if (on) it.countdownPrayers - p else it.countdownPrayers + p) } }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(stringResource(Salah.nameOf(p)), style = MaterialTheme.typography.labelMedium, color = if (on) Color.White else Palette.Ink, maxLines = 1) }
                }
            }
        }
    }
    if (Salah.SUNRISE_CHOICE in s.countdownPrayers) {
        // At sunrise itself: vibration, Itqan's soft chime, or silent. Never an adhan.
        Text(stringResource(R.string.sunrise_alert_title), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
        Text(stringResource(R.string.sunrise_alert_sub), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((value, label) in listOf(SOUND_VIBRATE to R.string.sound_vibrate_short, SOUND_SOFT to R.string.sound_soft, SOUND_SILENT to R.string.sound_silent_short)) {
                val on = s.sunriseSound == value
                Box(
                    Modifier
                        .weight(1f)
                        .background(if (on) Palette.Green else Palette.Line, RoundedCornerShape(50))
                        .clickable { set { it.copy(sunriseSound = value) } }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = if (on) Color.White else Palette.Ink, maxLines = 1) }
            }
        }
    }
    Stepper(stringResource(R.string.counter_before), s.countdownBefore, 5, 120, step = 5) { v -> set { it.copy(countdownBefore = v) } }
    Stepper(stringResource(R.string.counter_after), s.countdownAfter, 0, 120, step = 5) { v -> set { it.copy(countdownAfter = v) } }
}

/** Asks for the https link of an audio file to add as an adhan. */
@Composable
private fun LinkDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var link by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sound_add_link_title)) },
        text = {
            Column {
                Text(stringResource(R.string.sound_add_link_text), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(link, { link = it }, singleLine = true, placeholder = { Text("https://") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = link.trim().startsWith("https://"), onClick = { onAdd(link.trim()) }) {
                Text(stringResource(R.string.sound_add_link_go), color = Palette.GreenText)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
    )
}
