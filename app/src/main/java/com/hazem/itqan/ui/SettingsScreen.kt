package com.hazem.itqan.ui

import androidx.compose.foundation.horizontalScroll
import com.hazem.itqan.data.HarakatAlert
import androidx.compose.foundation.text.selection.SelectionContainer
import com.hazem.itqan.applyTheme
import com.hazem.itqan.data.ThemeMode
import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.AlertStrength
import com.hazem.itqan.harakat.AccurateModel
import com.hazem.itqan.harakat.HarakatModel
import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.DetectSpeed
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Store
import com.hazem.itqan.listen.AyahPlayer
import com.hazem.itqan.reminder.Reminder
import com.hazem.itqan.ui.theme.Palette
import com.hazem.itqan.ui.theme.QuranStyle
import com.hazem.itqan.update.UpdateState
import com.hazem.itqan.update.Updater
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private const val LINKEDIN = "https://www.linkedin.com/in/hazemmancy"
private const val FACEBOOK = "https://www.facebook.com/share/1d8VQej3cJ/"
private const val REPO_URL = "https://github.com/HazemMancy/itqan"

@Composable
fun SettingsScreen(quran: Quran, store: Store, data: AppData, onBack: () -> Unit, onAbout: () -> Unit, onLatency: () -> Unit = {}, onDownloads: () -> Unit = {}, onReminders: () -> Unit = {}, onBackup: () -> Unit = {}) {
    val context = LocalContext.current
    val s = data.settings
    val arabic = isArabic()

    fun setReminder(on: Boolean, hour: Int = s.reminderHour, minute: Int = s.reminderMinute) {
        store.updateSettings { it.copy(reminderOn = on, reminderHour = hour, reminderMinute = minute) }
        Reminder.schedule(context, on, hour, minute)
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        setReminder(granted)
    }

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineSmall)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CrashCard()

            // Language
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.background(Palette.Line, RoundedCornerShape(50)).padding(3.dp)) {
                    listOf("ar" to "العربية", "en" to "English").forEach { (tag, label) ->
                        val on = (tag == "ar") == arabic
                        Box(
                            Modifier
                                .weight(1f)
                                .background(if (on) Palette.Green else Color.Transparent, RoundedCornerShape(50))
                                .clickable { if (!on) AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag)) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else Palette.Ink)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.settings_language_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }

            // Light or dark
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.background(Palette.Line, RoundedCornerShape(50)).padding(3.dp)) {
                    listOf(
                        ThemeMode.SYSTEM to R.string.theme_system,
                        ThemeMode.LIGHT to R.string.theme_light,
                        ThemeMode.DARK to R.string.theme_dark,
                    ).forEach { (mode, label) ->
                        val on = s.theme == mode
                        Box(
                            Modifier
                                .weight(1f)
                                .background(if (on) Palette.Green else Color.Transparent, RoundedCornerShape(50))
                                .clickable {
                                    if (!on) {
                                        store.updateSettings { it.copy(theme = mode) }
                                        applyTheme(mode)
                                    }
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else Palette.Ink)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.settings_theme_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }

            // Mushaf and listening
            ItqanCard(padding = 16.dp) {
                var pickReciter by remember { mutableStateOf(false) }
                Text(stringResource(R.string.settings_mushaf), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                SwitchRow(stringResource(R.string.settings_two_pages), stringResource(R.string.settings_two_pages_sub), s.mushafTwoPages) { on ->
                    store.updateSettings { it.copy(mushafTwoPages = on) }
                }
                SwitchRow(stringResource(R.string.settings_fit_width), stringResource(R.string.settings_fit_width_sub), s.mushafFitWidth) { on ->
                    store.updateSettings { it.copy(mushafFitWidth = on) }
                }
                SwitchRow(stringResource(R.string.settings_mushaf_night), stringResource(R.string.settings_mushaf_night_sub), s.mushafNight) { on ->
                    store.updateSettings { it.copy(mushafNight = on) }
                }
                SwitchRow(stringResource(R.string.settings_recite_continue), stringResource(R.string.settings_recite_continue_sub), s.reciteContinue) { on ->
                    store.updateSettings { it.copy(reciteContinue = on) }
                }
                Row(Modifier.fillMaxWidth().clickable { pickReciter = true }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_reciter), style = MaterialTheme.typography.bodyLarge)
                        Text(chosenReciterName(s), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                    Icon(ItqanIcons.Expand, contentDescription = null, tint = Palette.Muted, modifier = Modifier.size(20.dp))
                }
                if (pickReciter) {
                    ReciterPicker(chosenReciter(s), onDismiss = { pickReciter = false }) { id ->
                        pickReciter = false
                        store.updateSettings { withReciter(it, id) }
                    }
                }
            }

            // The reminders of the awrad, all in one place. The older daily reminder shows only where it is still on.
            LinkCard(ItqanIcons.Bell, stringResource(R.string.reminders_title), stringResource(R.string.reminders_settings_sub), onClick = onReminders)
            if (s.reminderOn) ItqanCard(padding = 16.dp) {
                val time = LocalTime.of(s.reminderHour, s.reminderMinute)
                val timeText = localDigits(
                    time.format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a")),
                    arabic,
                )
                SwitchRow(stringResource(R.string.settings_remind), stringResource(R.string.settings_remind_sub, timeText), s.reminderOn) { on ->
                    val needsPermission = Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    if (on && needsPermission) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else setReminder(on)
                }
                if (s.reminderOn) {
                    HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Palette.Line)
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            TimePickerDialog(context, { _, h, m -> setReminder(true, h, m) }, s.reminderHour, s.reminderMinute, DateFormat.is24HourFormat(context)).show()
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.settings_remind_time), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(timeText, style = MaterialTheme.typography.titleSmall, color = Palette.GreenText)
                    }
                }
            }

            // Font size
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.settings_font), style = MaterialTheme.typography.titleSmall)
                var scale by remember(s.fontScale) { mutableFloatStateOf(s.fontScale) }
                Text(
                    quran.ayah(1, 1).text,
                    style = QuranStyle.copy(fontSize = QuranStyle.fontSize * scale, lineHeight = QuranStyle.lineHeight * scale, textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
                Slider(
                    value = scale,
                    onValueChange = { scale = it },
                    onValueChangeFinished = { store.updateSettings { it.copy(fontScale = scale) } },
                    valueRange = 0.8f..1.6f,
                    steps = 7,
                    colors = SliderDefaults.colors(thumbColor = Palette.Green, activeTrackColor = Palette.Green, inactiveTrackColor = Palette.Line),
                )
            }

            // Recitation and privacy
            ItqanCard(padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.settings_riwaya), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.settings_hafs), style = MaterialTheme.typography.bodyMedium, color = Palette.GreenText)
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Palette.Line)
                SwitchRow(stringResource(R.string.settings_mistake_vibrate), stringResource(R.string.settings_mistake_vibrate_sub), s.mistakeVibrate) { on ->
                    store.updateSettings { it.copy(mistakeVibrate = on) }
                }
                Spacer(Modifier.height(6.dp))
                SwitchRow(stringResource(R.string.settings_mistake_sound), stringResource(R.string.settings_mistake_sound_sub), s.mistakeSound) { on ->
                    store.updateSettings { it.copy(mistakeSound = on) }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.settings_detect_speed), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.settings_detect_speed_sub), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetectSpeed.entries.forEach { level ->
                        FilterChip(
                            selected = s.detectSpeed == level,
                            onClick = { store.updateSettings { it.copy(detectSpeed = level) } },
                            label = { Text(stringResource(level.label())) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Palette.GreenTint, selectedLabelColor = Palette.GreenText),
                        )
                    }
                }
                if (s.mistakeVibrate || s.mistakeSound) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.settings_alert_strength), style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AlertStrength.entries.forEach { level ->
                            FilterChip(
                                selected = s.alertStrength == level,
                                onClick = { store.updateSettings { it.copy(alertStrength = level) } },
                                label = { Text(stringResource(level.label())) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Palette.GreenTint, selectedLabelColor = Palette.GreenText),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                HarakatRow(s.harakatCheck, s.harakatModel, onModel = { key ->
                    store.updateSettings { it.copy(harakatModel = key) }
                    // The chosen model is downloaded first, then the others (all stay on the phone).
                    HarakatModel.ensure(context)
                }) { on ->
                    store.updateSettings { it.copy(harakatCheck = on) }
                    if (on) HarakatModel.ensure(context)
                }
                // Test builds only: the speed check of the new model, to send back from a real phone.
                if (com.hazem.itqan.BuildConfig.DEBUG && s.harakatCheck) {
                    TextButton(onClick = onLatency) { Text(stringResource(R.string.settings_aio_bench), color = Palette.GreenText) }
                }
                DelayRow()
                if (s.harakatCheck) {
                    // A tashkeel mistake is announced more lightly than a word mistake (1.10.0).
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.settings_harakat_alert), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.settings_harakat_alert_sub), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    Spacer(Modifier.height(4.dp))
                    // Three chips on one line where they fit, and the last one below where they don't (never cut off).
                    WrapChips {
                        HarakatAlert.entries.forEach { level ->
                            FilterChip(
                                selected = s.harakatAlert == level,
                                onClick = { store.updateSettings { it.copy(harakatAlert = level) } },
                                label = { Text(stringResource(level.label())) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Palette.GreenTint, selectedLabelColor = Palette.GreenText),
                            )
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Palette.Line)
                Text(stringResource(R.string.settings_privacy), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }

            // Every download in one place (1.7.2): books, models, the Mushaf pages and the reciters.
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.downloads_title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.downloads_card_sub), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onDownloads).padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(ItqanIcons.Download, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.downloads_open), style = MaterialTheme.typography.bodyLarge, color = Palette.GreenText, modifier = Modifier.weight(1f))
                    Icon(ItqanIcons.ChevronEnd, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
                }
            }

            // Updates
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.settings_updates), style = MaterialTheme.typography.titleSmall)
                // Tapping the version three times opens the hidden speed-measurement screen (Hazem, Dec 30).
                var taps by remember { mutableIntStateOf(0) }
                Text(
                    stringResource(R.string.settings_version, localDigits(Updater.currentVersion, arabic)),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted,
                    modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        taps++
                        if (taps >= 3) {
                            taps = 0
                            onLatency()
                        }
                    },
                )
                Spacer(Modifier.height(10.dp))
                val update by Updater.state.collectAsStateWithLifecycle()
                OutlinedButton(
                    onClick = { Updater.check(quiet = false) { store.updateSettings { it.copy(lastUpdateCheck = System.currentTimeMillis()) } } },
                    enabled = update !is UpdateState.Checking && update !is UpdateState.Downloading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(ItqanIcons.Download, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.settings_check_updates), color = Palette.GreenText)
                }
                when (update) {
                    UpdateState.Checking -> InlineNote(stringResource(R.string.update_checking))
                    UpdateState.UpToDate -> InlineNote(stringResource(R.string.update_none))
                    else -> {}
                }
                Spacer(Modifier.height(6.dp))
                SwitchRow(stringResource(R.string.settings_auto_updates), null, s.autoUpdateCheck) { on ->
                    store.updateSettings { it.copy(autoUpdateCheck = on) }
                }
            }

            // Backup
            LinkCard(ItqanIcons.Cloud, stringResource(R.string.backup_page), stringResource(R.string.backup_page_sub), onClick = onBackup)

            // Developer
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.settings_developer), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.developer_name), style = MaterialTheme.typography.titleMedium, color = Palette.GreenText)
                Text(stringResource(R.string.developer_role), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Spacer(Modifier.height(8.dp))
                LinkRow("LinkedIn") { openUrl(context, LINKEDIN) }
                LinkRow("Facebook") { openUrl(context, FACEBOOK) }
                LinkRow("GitHub") { openUrl(context, REPO_URL) }
            }

            // About
            ItqanCard(Modifier.clickable(onClick = onAbout), padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.settings_about), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Icon(ItqanIcons.Open, contentDescription = null, tint = Palette.Muted, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

fun DetectSpeed.label() = when (this) {
    DetectSpeed.INSTANT -> R.string.detect_instant
    DetectSpeed.BALANCED -> R.string.detect_balanced
    DetectSpeed.CONFIRMED -> R.string.detect_confirmed
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun WrapChips(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

private fun HarakatAlert.label() = when (this) {
    HarakatAlert.VIBRATE -> R.string.harakat_alert_vibrate
    HarakatAlert.VIBRATE_SOUND -> R.string.harakat_alert_sound
    HarakatAlert.SCREEN -> R.string.harakat_alert_screen
}

private fun AlertStrength.label() = when (this) {
    AlertStrength.SOFT -> R.string.alert_soft
    AlertStrength.MEDIUM -> R.string.alert_medium
    AlertStrength.STRONG -> R.string.alert_strong
}

@Composable
internal fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Muted) }
        }
        Spacer(Modifier.size(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            // The theme's outline is the cards' soft line, too faint for a switch that is off (in the dark theme it vanished
            // into the card), so the off thumb and its ring take the muted text colour.
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White, checkedTrackColor = Palette.Green,
                uncheckedThumbColor = Palette.Muted, uncheckedBorderColor = Palette.Muted, uncheckedTrackColor = Palette.Line,
            ),
        )
    }
}

@Composable
internal fun LinkRow(label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Palette.Ink, modifier = Modifier.weight(1f))
        Icon(ItqanIcons.Open, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun InlineNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(top = 6.dp))
}

/** Why the update check or download failed, from the updater's short code. */
@Composable
private fun updateErrorText(code: String): String = when {
    code == "offline" -> stringResource(R.string.mushaf_err_offline)
    code == "timeout" -> stringResource(R.string.mushaf_err_timeout)
    code == "secure" -> stringResource(R.string.mushaf_err_secure)
    code == "limit" -> stringResource(R.string.update_err_limit)
    code == "broken" -> stringResource(R.string.update_err_broken)
    code == "lost" -> stringResource(R.string.update_err_lost)
    code.startsWith("http:") -> stringResource(R.string.mushaf_err_http, num(code.removePrefix("http:").toIntOrNull() ?: 0))
    else -> stringResource(R.string.update_error_network)
}

internal fun openUrl(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private const val CREDITS = """Itqan is free software under the MIT License.
Source code: https://github.com/HazemMancy/itqan
Developed by Hazem ElMancy.

Quran text
The Quran text shown, copied, shared and searched is the King Fahd Glorious Quran Printing Complex's Hafs text (https://qurancomplex.gov.sa), from its Word file UthmanicHafs v22, © KFGQPC, free, and not to be changed or sold. The listening engine follows the Uthmani text from Tanzil (https://tanzil.net), reproduced verbatim as Tanzil asks, taken from Tilawa's reference (ref-v3), built with quran-transcript 0.6.4 (MIT); every word of it reads as the Complex's (checked word by word in the repository, .github/scripts/hafs_layout.py).

Recitation recognition
Tilawa (https://tilawa.dev, github.com/yazinsai/tilawa), MIT License, Copyright (c) 2026 yazinsai. Runs on your phone.
Tilawa v3 listener models, CC BY 4.0, loaded from this app's own copy on GitHub. Trained on: tlog by Tarteel (CC BY 4.0); Salama1429/tarteel-ai-everyayah-Quran, azizbekphd/ikhlas_recitations, obadx/muaalem-annotated-v3, obadx/qdat and sobolev210/quran-recitation-errors (MIT); fawazahmed0/quran-audio (CC0 1.0); rabah2026/Quran-Ayah-Corpus and zaibihassan/Quranic-Recitation-Data (Apache 2.0). Architecture from k2-fsa icefall (Apache 2.0).
ONNX Runtime by Microsoft, MIT License.

Harakat check
The Itqan model (Itqan's own, the default since 1.9.8): the encoder of tarteel-ai/whisper-base-ar-quran (Apache 2.0) with a phoneme head, trained by Itqan (training/ in its repository) to reproduce Quran Muaalem (obadx/muaalem-model-v3_2, github.com/obadx/quran-muaalem, Copyright (c) 2025 obadx) on recordings of the tarteel-ai/everyayah dataset. A derivative of Quran Muaalem, shared under the same terms (Quran Muaalem License 1.0, licenses/QML-1.0-QuranMuaalem.txt), loaded from this app's own copy on GitHub.
The previous model, which can be chosen in Settings: HisnLabs Tajweed v2 (https://huggingface.co/HisnLabs/tajweed-v2), Apache License 2.0, loaded from this app's own copy on GitHub. Its base encoder is tarteel-ai/whisper-base-ar-quran (Apache 2.0) and its teacher labels come from Quran Muaalem. Versions up to 1.8.2 also offered Quran Muaalem itself (Quran Muaalem License 1.0, licenses/QML-1.0-QuranMuaalem.txt) as an optional accurate check.

Mushaf pages
The Hafs Mushaf of the King Fahd Glorious Quran Printing Complex (https://qurancomplex.gov.sa): every page and line as in the Complex's Word file UthmanicHafs v22, each ayah starting on the page and line of the Complex's developer data (hafsData v18), in the Complex's Hafs font (uthmanic_hafs_v22) and surah-title font (QCF2BSML), © KFGQPC, free, and not to be changed or sold. A full copy of the files is kept in Itqan's repository.

Fonts
Amiri Quran, Copyright 2010-2022 The Amiri Quran Project Authors, SIL Open Font License 1.1.
IBM Plex Sans Arabic, Copyright 2017 IBM Corp., SIL Open Font License 1.1.

Adhkar
The text of Hisn al-Muslim (Fortress of the Muslim) by Sa'id bin Ali bin Wahf al-Qahtani, with the book's own reference (takhrij) for each dhikr. The text with tashkeel is from azkar-db (github.com/osamayy/azkar-db, public domain) and the references from the book's footnotes as published in hisn_almuslim_json (github.com/rn0x/hisn_almuslim_json); both were matched and checked by tools/adhkar/build.py in the source code.

Hadith
The hadith texts with tashkeel and their book and chapter numbering are from the Hadith API by fawazahmed0 (github.com/fawazahmed0/hadith-api), released into the public domain under the Unlicense, built into one file by .github/scripts/hadith.py in the source code and kept in this app's own GitHub repository. Their words were then corrected against the printed edition of each book (al-Bukhari: Dar Tawq al-Najat; Muslim, Ibn Maja and the Muwatta': ed. Muhammad Fu'ad 'Abd al-Baqi; Abu Dawud: the Maknaz print; al-Tirmidhi: ed. Ahmad Shakir; al-Nasa'i: ed. 'Abd al-Fattah Abu Ghudda), read in two copies of each from the OpenITI corpus (CC BY-NC-SA 4.0) and a third independent copy: a word was changed only where they agree, and the list of changes is .github/scripts/hadith_fixes.tsv. Arabic chapter titles from the chapter headings of the same books (AhmedBaset/hadith-json). The "similar texts" links are worked out by that script from shared wording; they are not a scholar's takhrij. The rulings shown on the hadiths come from the same source, each with the scholar who made it (al-Albani, Shu'ayb al-Arna'ut, Bashar 'Awwad Ma'ruf, Salim al-Hilali, Zubair 'Ali Za'i); the source also credits four editors of printed editions with rulings that are almost all al-Albani's, and those are not shown. The hadith section takes ideas, not data, from Jami' al-Kutub al-Tis'a.

Musnad Ahmad, Sunan al-Darimi and Taqrib al-Tahdhib
Musnad Ahmad (Mu'assasat al-Risala edition, ed. Shu'ayb al-Arna'ut and others), Sunan al-Darimi (Dar al-Ta'sil edition, with the Dar al-Bashair numbers) and Ibn Hajar's Taqrib al-Tahdhib (ed. Muhammad 'Awwama) are from the OpenITI corpus (github.com/OpenITI), licensed under CC BY-NC-SA 4.0 (https://creativecommons.org/licenses/by-nc-sa/4.0/). Itqan changed the format only, by .github/scripts/hadith_more.py and rijal.py in the source code: page marks removed, one SQLite file per pack, search indexes, links to similar texts, and Ibn Hajar's verdict, generation, death and book symbols picked out of each entry; the wording is not changed. The two packs are shared under the same licence, and copies are kept in this app's own GitHub repository.

Narrators of the chains
Al-Mizzi's Tahdhib al-Kamal fi Asma' al-Rijal (ed. Bashar 'Awwad Ma'ruf) is from the OpenITI corpus (github.com/OpenITI, 0742Mizzi.TahdhibKamal), licensed under CC BY-NC-SA 4.0 (https://creativecommons.org/licenses/by-nc-sa/4.0/). .github/scripts/isnad.py in the source code reads each chain and keeps a narrator only where al-Mizzi lists him and the narrator next to him as each other's teacher or student (with the book's symbol for the six books) and no other narrator of that name fits; the rest of the chain is left plain. The pack holds the entries it uses, unchanged, and is shared under the same licence; a copy is kept in this app's own GitHub repository.

Sharh, Tahdhib al-Tahdhib and al-Kashif
The commentaries Fath al-Bari (Ibn Hajar, on al-Bukhari), al-Minhaj (al-Nawawi, on Muslim), 'Awn al-Ma'bud (al-'Azimabadi, on Abu Dawud), Tuhfat al-Ahwadhi (al-Mubarakfuri, on al-Tirmidhi), al-Sindi's notes on al-Nasa'i and on Ibn Majah, and al-Muntaqa (al-Baji, on the Muwatta), with Ibn Hajar's Tahdhib al-Tahdhib and al-Dhahabi's al-Kashif, are from the OpenITI corpus (github.com/OpenITI), licensed under CC BY-NC-SA 4.0 (https://creativecommons.org/licenses/by-nc-sa/4.0/). Itqan changed the format only, by .github/scripts/sharh.py and rijal_more.py in the source code: page marks removed, the text cut at each hadith or narrator and and kept only where its link is confirmed: the edition's own number and the wording agree (al-Baji: the hadith quoted word for word), or a narrator's name, order and book symbols agree with the Taqrib; the wording is not changed. The packs are shared under the same licence, and copies are kept in this app's own GitHub repository. The takhrij tab lists texts with the same wording, split by the companion where al-Mizzi's book settles who he is; it is not a scholar's takhrij.

More commentaries
For the hadiths these leave out: al-Qastallani's Irshad al-Sari, al-Nawawi's al-Minhaj by whole chapters, Ibn Raslan's Sharh Sunan Abi Dawud, al-Saharanpuri's Badhl al-Majhud, al-Mubarakfuri's Tuhfat al-Ahwadhi, al-Zurqani on the Muwatta, al-Suyuti on al-Nasa'i, al-Sindi on Ibn Majah, 'Ali al-Qari's Mirqat al-Mafatih, al-Munawi's Fayd al-Qadir and al-Shawkani's Nayl al-Awtar, from the OpenITI corpus (github.com/OpenITI), licensed under CC BY-NC-SA 4.0 (https://creativecommons.org/licenses/by-nc-sa/4.0/). Changes made by Itqan, by .github/scripts/sharh6.py in the source code: each text cut into the parts that explain a hadith; page marks, the hadith book printed beside the commentary, footnote marks and the publisher's cross-references removed. The commentators' words are not changed. The packs are shared under the same licence, and copies of them and of their sources are kept in this app's own GitHub repository.
Al-Fath al-Rabbani with Bulugh al-Amani, Ahmad ibn 'Abd al-Rahman al-Banna al-Sa'ati's (d. 1958) commentary on Musnad Ahmad, is in the public domain in Egypt; the text is a typed copy on the Internet Archive (archive.org, item 2222Htm), not compared with the print. Itqan put each footnote under its hadith, with the words its number stands at in «», and left out what others wrote after his death and the notes where the typed copy has gaps.

Tafsir and i'rab
Al-Tafsir al-Muyassar, al-Mukhtasar fi Tafsir al-Quran, al-Sa'di, Ibn Kathir, al-Baghawi, al-Tabari and the i'rab of the Quran are from the database of the Tafsir Center for Quranic Studies (https://tafsir.net), dataset tafsircenter/tafsir-mcp-data, licensed under CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/). Itqan changed the format only: each book is one file, the HTML is turned into plain text and the editors' footnotes are kept apart, by .github/scripts/tafsir.py in the source code; copies are kept in this app's own GitHub repository.

Recitations
Listen and repeat plays recordings by their reciters, as published per ayah by the Islamic Network audio CDN (cdn.islamic.network, alquran.cloud) and, for Ali Jaber, Yasser Al-Dosari, Nasser Al-Qatami, Saud Al-Shuraim, Al-Husary (mujawwad and mu'allim), Abdul Basit (mujawwad), Al-Minshawi (mujawwad) and Mahmoud Ali Al-Banna, by EveryAyah (everyayah.com). Whole-surah recitations (Abdul Rashid Sufi, Al-Husary, Mahmoud Ali Al-Banna and Al-Minshawi, in Hafs and, for some, the riwayat of al-Susi, Khalaf, Qalun, al-Duri and Warsh) are as published by MP3 Quran (mp3quran.net). The publishers describe the recordings as free to use with credit; their copyright stays with the reciters. Copies are kept, unchanged, in this app's own GitHub repository, and the app downloads from there first. Itqan is free and plays them without changes.

Prayer times and qibla
Prayer times are worked out on the phone by Adhan (github.com/batoulapps/adhan-java), MIT License, Copyright (c) 2016 Batoul Apps, and were checked against AlAdhan (aladhan.com) for 14 cities. The qibla is the great-circle direction to the Kaaba. City list from GeoNames (geonames.org), CC BY 4.0.

Adhan
The Fajr adhan and the adhan for the other prayers were supplied by Itqan's developer, Hazem ElMancy, who states that their source explicitly permits redistributing them. The Fajr adhan's volume was lowered by 8 dB so that it no longer distorts; nothing else was changed. Copies, with the original Fajr file, are kept in this app's GitHub repository (resources branch, adhan/v1), and the app downloads them from there.

Hijri date
The first day of each Hijri month as announced by Egypt's Dar al-Ifta (dar-alifta.org) in its crescent statement, and as published in the official Umm al-Qura gazette (uqn.gov.sa) from the Umm al-Qura calendar and the Supreme Court's statements (Saudi Arabia). The months, each with its statement's link, are kept in app/src/main/assets/hijri/months.json in this app's GitHub repository and read from there. Between announcements the date carries on by the Umm al-Qura calendar in Android's ICU library.

Libraries
AndroidX, Jetpack Compose and Kotlin coroutines, Apache License 2.0."""

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val arabic = isArabic()
    var notices by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(stringResource(R.string.about_title), style = MaterialTheme.typography.headlineSmall)
        }
        SelectionContainer { Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = Palette.GreenText)
                Text(stringResource(R.string.settings_version, localDigits(Updater.currentVersion, arabic)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.about_body), style = MaterialTheme.typography.bodyMedium)
            }
            Text(stringResource(R.string.about_sources), style = MaterialTheme.typography.titleMedium, color = Palette.Ink, modifier = Modifier.padding(horizontal = 4.dp))
            Text(stringResource(R.string.about_sources_intro), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(horizontal = 4.dp))
            SOURCES.forEach { src ->
                ItqanCard(padding = 16.dp) {
                    Text(if (arabic) src.titleAr else src.titleEn, style = MaterialTheme.typography.titleSmall, color = Palette.GreenText)
                    Spacer(Modifier.height(6.dp))
                    Text(if (arabic) src.bodyAr else src.bodyEn, style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
                    src.url?.let { url ->
                        Spacer(Modifier.height(4.dp))
                        LinkRow(url.removePrefix("https://")) { openUrl(context, url) }
                    }
                }
            }
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.accurate_notice_title), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.accurate_notice), style = MaterialTheme.typography.bodySmall)
            }
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.about_credits), style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = { notices = !notices }) {
                    Text(stringResource(if (notices) R.string.about_notices_hide else R.string.about_notices_show), color = Palette.GreenText)
                }
                if (notices) {
                    // Licence notices stay in English, the language they are written in.
                    Text(CREDITS, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, textDirection = androidx.compose.ui.text.style.TextDirection.Ltr), color = Palette.Ink)
                }
            }
            Spacer(Modifier.height(16.dp))
        } }
    }
}

/** Shows the update flow wherever it was started: a new version, the download, verification and install. */
@Composable
fun UpdateDialog(store: Store) {
    val context = LocalContext.current
    val state by Updater.state.collectAsStateWithLifecycle()
    val arabic = isArabic()
    val dismiss = { Updater.reset() }
    when (val st = state) {
        is UpdateState.Available -> {
            val r = st.release
            AlertDialog(
                onDismissRequest = dismiss,
                containerColor = Palette.Card,
                title = { Text(stringResource(R.string.update_available_title, localDigits(r.version, arabic))) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (r.notes.isNotBlank()) {
                            Text(stringResource(R.string.update_whats_new), style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            Text(r.notes.trim().take(2000), style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(8.dp))
                        }
                        if (r.apkSize > 0) {
                            val mb = "%.1f".format(java.util.Locale.ROOT, r.apkSize / 1_048_576.0)
                            Text(stringResource(R.string.update_size, localDigits(mb, arabic)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { Updater.download(context, r) }) { Text(stringResource(R.string.update_download), color = Palette.GreenText) }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = {
                            store.updateSettings { it.copy(skippedVersion = r.version) }
                            Updater.reset()
                        }) { Text(stringResource(R.string.update_skip), color = Palette.Muted) }
                        TextButton(onClick = dismiss) { Text(stringResource(R.string.update_later), color = Palette.Muted) }
                    }
                },
            )
        }
        is UpdateState.Downloading -> ProgressDialog(
            stringResource(R.string.update_downloading, localDigits((st.fraction * 100).toInt().toString(), arabic)),
            st.fraction,
        )
        is UpdateState.Verifying -> ProgressDialog(stringResource(R.string.update_verifying), null)
        is UpdateState.ReadyToInstall -> ProgressDialog(stringResource(R.string.update_installing), null)
        is UpdateState.Installing, is UpdateState.Confirm -> {
            val file = if (st is UpdateState.Confirm) st.file else (st as UpdateState.Installing).file
            // Android's update screen is opened from here, by the open screen, which Android always allows.
            if (st is UpdateState.Confirm) {
                LaunchedEffect(st.intent) {
                    runCatching { context.startActivity(st.intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
            // If Android's screen hasn't come up after a few seconds, the same file can go to Android's installer app.
            var slow by remember(st) { mutableStateOf(st is UpdateState.Confirm) }
            LaunchedEffect(st) {
                kotlinx.coroutines.delay(8_000)
                slow = true
            }
            AlertDialog(
                // Closing it keeps the download: the next "Download and install" uses the same file.
                onDismissRequest = { Updater.closeInstall() },
                containerColor = Palette.Card,
                text = {
                    Column {
                        Text(stringResource(R.string.update_installing))
                        if (slow) {
                            Spacer(Modifier.height(8.dp))
                            Text(stringResource(R.string.update_installer_slow), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                    }
                },
                confirmButton = {
                    if (st is UpdateState.Confirm) {
                        TextButton(onClick = {
                            runCatching { context.startActivity(st.intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }) { Text(stringResource(R.string.update_install), color = Palette.GreenText) }
                    }
                },
                dismissButton = {
                    if (slow) {
                        TextButton(onClick = {
                            runCatching { Updater.installWithSystemInstaller(context, file) }
                                .onFailure { openUrl(context, Updater.releasesPage) }
                        }) { Text(stringResource(R.string.update_other_installer), color = Palette.GoldText) }
                    }
                },
            )
        }
        is UpdateState.NeedsPermission -> AlertDialog(
            onDismissRequest = dismiss,
            containerColor = Palette.Card,
            text = { Text(stringResource(R.string.update_allow_unknown)) },
            // The download is kept: once installs are allowed and the user comes back, the install goes on by itself.
            confirmButton = {
                TextButton(onClick = { Updater.install(context, st.release, st.file) }) { Text(stringResource(R.string.update_install), color = Palette.GreenText) }
            },
            dismissButton = {
                TextButton(onClick = { Updater.openInstallPermissionSettings(context) }) { Text(stringResource(R.string.update_open_settings), color = Palette.GoldText) }
            },
        )
        is UpdateState.Failed -> {
            val reason = when (st.reason) {
                UpdateState.Reason.NETWORK -> st.detail?.let { updateErrorText(it) } ?: stringResource(R.string.update_error_network)
                UpdateState.Reason.NO_APK -> stringResource(R.string.update_error_no_apk)
                UpdateState.Reason.CHECKSUM -> stringResource(R.string.update_error_checksum)
                UpdateState.Reason.PACKAGE -> stringResource(R.string.update_error_package)
                UpdateState.Reason.INSTALL -> st.detail ?: "—"
            }
            AlertDialog(
                onDismissRequest = dismiss,
                containerColor = Palette.Card,
                text = { Text(stringResource(R.string.update_error, reason)) },
                confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.ok), color = Palette.GreenText) } },
                // Whatever went wrong here, the release can still be downloaded from GitHub in the browser.
                dismissButton = {
                    TextButton(onClick = { openUrl(context, Updater.releasesPage); dismiss() }) {
                        Text(stringResource(R.string.update_open_releases), color = Palette.GoldText)
                    }
                },
            )
        }
        else -> {}
    }
}

@Composable
private fun ProgressDialog(text: String, fraction: Float?, onDismiss: () -> Unit = {}) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Card,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text)
                if (fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Palette.GreenText, trackColor = Palette.Line)
                else LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = Palette.GreenText, trackColor = Palette.Line)
            }
        },
        confirmButton = {},
    )
}

/**
 * The experimental harakat check: a switch, which model it uses (Itqan's own, or the previous one), and the state of that
 * model (downloaded the first time it is turned on, 23 to 26 MB), with progress while it downloads and a way to try again
 * if the download failed.
 */
@Composable
private fun HarakatRow(on: Boolean, modelKey: String, onModel: (String) -> Unit, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val model by HarakatModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(on, modelKey) {
        HarakatModel.refresh(context)
        // Turned on before, but the model isn't on the phone (or a download was cut off): fetch it again.
        if (on && HarakatModel.state.value == HarakatModel.State.Missing) HarakatModel.ensure(context)
    }
    val size = localDigits("${HarakatModel.Choice.of(modelKey).sizeMb}", isArabic())
    SwitchRow(stringResource(R.string.settings_harakat), stringResource(R.string.settings_harakat_sub, size), on, onChange)
    if (!on) return
    Text(stringResource(R.string.harakat_model_title), style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(4.dp))
    WrapChips {
        for ((choice, label) in listOf(HarakatModel.Choice.AIO to R.string.harakat_model_aio, HarakatModel.Choice.ITQAN to R.string.harakat_model_itqan, HarakatModel.Choice.HISN to R.string.harakat_model_previous)) {
            FilterChip(
                selected = HarakatModel.Choice.of(modelKey) == choice,
                onClick = { if (HarakatModel.Choice.of(modelKey) != choice) onModel(choice.key) },
                label = { Text(stringResource(label)) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Palette.GreenTint, selectedLabelColor = Palette.GreenText),
            )
        }
    }
    Text(stringResource(R.string.harakat_model_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    Spacer(Modifier.height(4.dp))
    when (val m = model) {
        is HarakatModel.State.Downloading -> {
            Text(
                stringResource(R.string.harakat_downloading, localDigits("${(m.fraction * 100).toInt()}", isArabic())),
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Muted,
            )
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(progress = { m.fraction }, modifier = Modifier.fillMaxWidth(), color = Palette.GreenText, trackColor = Palette.Line)
        }
        is HarakatModel.State.Failed -> {
            Text(stringResource(R.string.harakat_failed), style = MaterialTheme.typography.bodySmall, color = Palette.Red)
            TextButton(onClick = { HarakatModel.ensure(context) }) { Text(stringResource(R.string.harakat_retry), color = Palette.GreenText) }
        }
        HarakatModel.State.Ready -> Text(
            stringResource(if (HarakatModel.inUse(context) == HarakatModel.Choice.of(modelKey)) R.string.harakat_ready else R.string.harakat_fallback),
            style = MaterialTheme.typography.bodySmall,
            color = Palette.Muted,
        )
        HarakatModel.State.Missing -> Text(stringResource(R.string.harakat_missing), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    }
}

/**
 * The optional accurate check: turning it on first shows the download size and the Quranic Teacher notice its licence
 * asks for, and starts the download only when the reader agrees. Once on, the model's state shows as for [HarakatRow].
 */
@Composable
private fun AccurateRow(on: Boolean, agreed: Boolean, onAgree: () -> Unit, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val model by AccurateModel.state.collectAsStateWithLifecycle()
    var asking by remember { mutableStateOf(false) }
    LaunchedEffect(on, agreed) {
        AccurateModel.refresh(context)
        // Only once the reader has seen the notice and agreed: the check is on by default, the download never is.
        if (on && agreed && AccurateModel.state.value == AccurateModel.State.Missing) AccurateModel.ensure(context)
    }
    SwitchRow(stringResource(R.string.settings_accurate), stringResource(R.string.settings_accurate_sub), on) { want ->
        if (want && !agreed && !AccurateModel.ready) asking = true else onChange(want)
    }
    if (asking) AccurateConsentDialog(onAgree = { asking = false; onAgree() }, onDismiss = { asking = false })
    val m = model
    if (on) {
        when (m) {
            is AccurateModel.State.Downloading -> {
                Text(
                    stringResource(R.string.accurate_downloading, localDigits("${(m.fraction * 100).toInt()}", isArabic())),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted,
                )
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(progress = { m.fraction }, modifier = Modifier.fillMaxWidth(), color = Palette.GreenText, trackColor = Palette.Line)
            }
            is AccurateModel.State.Failed -> {
                Text(stringResource(R.string.accurate_failed), style = MaterialTheme.typography.bodySmall, color = Palette.Red)
                TextButton(onClick = { AccurateModel.ensure(context) }) { Text(stringResource(R.string.harakat_retry), color = Palette.GreenText) }
            }
            AccurateModel.State.Ready -> Text(stringResource(R.string.accurate_ready), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            AccurateModel.State.Missing -> if (agreed) {
                Text(stringResource(R.string.accurate_missing), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            } else {
                Text(
                    stringResource(R.string.accurate_needs_download, localDigits("${AccurateModel.SIZE_MB}", isArabic())),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.GoldText,
                )
                TextButton(onClick = { asking = true }) { Text(stringResource(R.string.accurate_download), color = Palette.GreenText) }
            }
        }
    }
    if (m == AccurateModel.State.Ready || (!on && m is AccurateModel.State.Downloading)) {
        TextButton(onClick = {
            onChange(false)
            AccurateModel.delete(context)
        }) { Text(stringResource(R.string.accurate_delete), color = Palette.Muted) }
    }
}

/** Saves the progress to a file the reader picks, and brings it back from one (for a new phone or a reinstall). */
@Composable
internal fun BackupCard(store: Store) {
    val context = LocalContext.current
    var note by remember { mutableStateOf<Int?>(null) }
    var pending by remember { mutableStateOf<String?>(null) }
    // The note under the buttons can sit below the screen's edge after the file picker closes, so it is also shown
    // as a short toast.
    LaunchedEffect(note) { note?.let { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show() } }
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = com.hazem.itqan.drive.Backups.text(context)
            note = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
                    R.string.backup_saved
                }.getOrDefault(R.string.backup_save_failed)
            }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)!!.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > 20 * 1024 * 1024) null else String(bytes)
            }
        }.getOrNull()
        val d = text?.let { Store.restore(it, store.current) }
        if (d == null) note = R.string.backup_not_valid else pending = text
    }
    ItqanCard(padding = 16.dp) {
        Text(stringResource(R.string.backup_title), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.backup_sub), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { save.launch("itqan-backup-${java.time.LocalDate.now()}.json") }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.backup_export), color = Palette.GreenText)
            }
            OutlinedButton(onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.backup_import), color = Palette.GreenText)
            }
        }
        note?.let { InlineNote(stringResource(it)) }
    }
    pending?.let { text ->
        AlertDialog(
            onDismissRequest = { pending = null },
            containerColor = Palette.Card,
            title = { Text(stringResource(R.string.backup_import)) },
            text = { Text(stringResource(R.string.backup_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    scope.launch {
                        note = runCatching { com.hazem.itqan.drive.Backups.restore(context, text) }.fold({ if (it) R.string.backup_restored else R.string.backup_not_valid }, { R.string.backup_dhikr_failed })
                    }
                }) { Text(stringResource(R.string.backup_replace), color = Palette.GreenText) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
        )
    }
}

/**
 * When Itqan stopped, or a reminder ran into an error, the report kept on the phone ([com.hazem.itqan.CrashLog]): the
 * reader can share it, by their own choice of app, or delete it. Nothing is sent by itself.
 */
@Composable
private fun CrashCard() {
    val context = LocalContext.current
    var report by remember { mutableStateOf(com.hazem.itqan.CrashLog.read(context)) }
    val text = report ?: return
    ItqanCard(padding = 16.dp) {
        Text(stringResource(R.string.crash_title), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.crash_text), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_SUBJECT, "Itqan crash report")
                    .putExtra(android.content.Intent.EXTRA_TEXT, text)
                runCatching { context.startActivity(android.content.Intent.createChooser(send, null)) }
            }) { Text(stringResource(R.string.crash_share), color = Palette.GreenText) }
            TextButton(onClick = { com.hazem.itqan.CrashLog.clear(context); report = null }) {
                Text(stringResource(R.string.crash_delete), color = Palette.Muted)
            }
        }
    }
}

/**
 * How quickly mistakes showed in the reader's own takes, recorded by itself and kept on the phone (DelayLog): one line
 * on it, and a button that copies the whole record to send.
 */
@Composable
private fun DelayRow() {
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { com.hazem.itqan.recite.DelayLog.refresh(context) }
    val sum by com.hazem.itqan.recite.DelayLog.summary.collectAsStateWithLifecycle()
    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.settings_delay_title), style = MaterialTheme.typography.bodyLarge)
    val parts = sum?.split('|')
    val line = when {
        parts == null -> stringResource(R.string.settings_delay_none)
        parts.size < 3 -> stringResource(R.string.settings_delay_no_marks, parts[0].toInt())
        else -> stringResource(R.string.settings_delay_some, parts[0].toInt(), parts[1].toInt(), "%.1f".format(java.util.Locale.US, parts[2].toLong() / 1000.0))
    }
    Text(line, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    if (sum != null) {
        TextButton(onClick = {
            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Itqan delays", com.hazem.itqan.recite.DelayLog.text(context)))
            android.widget.Toast.makeText(context, context.getString(R.string.settings_delay_copied), android.widget.Toast.LENGTH_SHORT).show()
        }) { Text(stringResource(R.string.settings_delay_copy), color = Palette.GreenText) }
    }
}
