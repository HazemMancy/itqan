package com.hazem.itqan.ui

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.DHIKR_MINUTES_CHOICES
import com.hazem.itqan.data.SalahSettings
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.placeName
import com.hazem.itqan.salah.Cities
import com.hazem.itqan.salah.City
import com.hazem.itqan.salah.Locate
import com.hazem.itqan.salah.PrayerMethod
import com.hazem.itqan.salah.Salah
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.ui.theme.Palette
import com.hazem.itqan.widget.SalahWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Where and how prayer times are worked out, and which prayer and adhkar reminders come. All reminders start off. */
@Composable
fun SalahSettingsScreen(store: Store, onBack: () -> Unit, onCity: () -> Unit) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val s = data.settings.salah
    val arabic = isArabic()
    val scope = rememberCoroutineScope()

    fun set(transform: (SalahSettings) -> SalahSettings) {
        store.updateSettings { it.copy(salah = transform(it.salah)) }
        scope.launch(Dispatchers.Default) {
            SalahAlarms.schedule(context)
            SalahWidget.update(context)
        }
    }

    var locating by remember { mutableStateOf(false) }
    var locateError by remember { mutableStateOf<Int?>(null) }
    // The city list is read once, ahead of time, so naming the place costs nothing when the reader taps.
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Cities.all(context) } }
    suspend fun usePlace(loc: android.location.Location) {
        val city = withContext(Dispatchers.Default) { Cities.nearest(Cities.all(context), loc.latitude, loc.longitude) }
        val country = city?.country ?: runCatching { android.icu.util.TimeZone.getRegion(java.util.TimeZone.getDefault().id) }.getOrDefault("")
        set {
            it.copy(
                lat = loc.latitude, lon = loc.longitude, fromGps = true, cityTz = null, country = country,
                place = city?.label(arabic) ?: "%.3f, %.3f".format(java.util.Locale.ROOT, loc.latitude, loc.longitude),
                placeAr = city?.label(true) ?: "", placeEn = city?.label(false) ?: "",
            )
        }
    }
    // The place the phone already knows shows at once; a fresh fix then replaces it only if it is over 1 km away.
    fun locate() {
        locating = true
        locateError = null
        scope.launch {
            val t0 = android.os.SystemClock.elapsedRealtime()
            val quick = Locate.lastKnown(context)
            if (quick != null) {
                usePlace(quick)
                locating = false
                android.util.Log.i("ItqanLocate", "known place shown after ${android.os.SystemClock.elapsedRealtime() - t0} ms")
            }
            val fresh = Locate.fresh(context, if (quick != null) 20_000 else 12_000)
            android.util.Log.i("ItqanLocate", "fresh fix ${if (fresh != null) "after" else "none within"} ${android.os.SystemClock.elapsedRealtime() - t0} ms")
            if (fresh != null && (quick == null || fresh.distanceTo(quick) > 1_000)) usePlace(fresh)
            if (quick == null && fresh == null) {
                locateError = if (!Locate.enabled(context)) R.string.salah_locate_off else R.string.salah_locate_failed
            }
            locating = false
        }
    }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) locate() else locateError = R.string.salah_locate_denied
    }

    // A reminder switched on asks for the notification permission first (Android 13+).
    var pendingOn by remember { mutableStateOf<((SalahSettings) -> SalahSettings)?>(null) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pendingOn?.let { if (granted) set(it) }
        pendingOn = null
    }
    fun turnOn(transform: (SalahSettings) -> SalahSettings) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingOn = transform
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else set(transform)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch(Dispatchers.Default) { SalahAlarms.schedule(context) }
    }
    var pickMethod by remember { mutableStateOf(false) }
    val anyReminder = s.prayerAlerts || s.countdown || s.afterPrayer || s.morningEvening || s.sleep || s.dhikr || data.awrad.reminders.values.any { it.on }

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(stringResource(R.string.salah_settings), style = MaterialTheme.typography.headlineSmall)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Place
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.salah_place), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                val lat = s.lat
                val lon = s.lon
                Text(
                    if (lat == null || lon == null) stringResource(R.string.salah_place_none)
                    else s.placeName(arabic) + "\n" + localDigits("%.4f, %.4f".format(java.util.Locale.ROOT, lat, lon), arabic),
                    style = MaterialTheme.typography.bodyMedium, color = if (lat == null) Palette.Muted else Palette.Ink,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PillButton(stringResource(R.string.salah_use_location), ItqanIcons.MyLocation) {
                        if (Locate.allowed(context)) locate()
                        else locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                    TextButton(onClick = onCity) { Text(stringResource(R.string.salah_pick_city), color = Palette.GreenText) }
                    if (locating) CircularProgressIndicator(Modifier.size(20.dp), color = Palette.GreenText, strokeWidth = 2.dp)
                }
                locateError?.let { InlineNote(stringResource(it)) }
                InlineNote(stringResource(R.string.salah_location_note))
            }

            // Method
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.salah_method), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                val auto = s.method == null
                Row(Modifier.fillMaxWidth().clickable { pickMethod = true }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Salah.method(s).label), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (auto) stringResource(R.string.salah_method_auto_sub) else stringResource(R.string.salah_method_chosen_sub),
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                        )
                    }
                    Icon(ItqanIcons.Expand, contentDescription = null, tint = Palette.Muted)
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.salah_asr), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Segmented(
                    listOf(stringResource(R.string.salah_asr_shafi), stringResource(R.string.salah_asr_hanafi)),
                    if (s.hanafi) 1 else 0,
                ) { i -> set { it.copy(hanafi = i == 1) } }
                Spacer(Modifier.height(10.dp))
                var showAdjust by rememberSaveable { mutableStateOf(s.adjust.any { it != 0 }) }
                Row(Modifier.fillMaxWidth().clickable { showAdjust = !showAdjust }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.salah_adjust), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Icon(ItqanIcons.Expand, contentDescription = null, tint = Palette.Muted)
                }
                if (showAdjust) {
                    for (i in 0..5) {
                        Stepper(stringResource(Salah.NAMES[i]), s.adjust[i], -30, 30, signed = true) { v ->
                            set { it.copy(adjust = it.adjust.toMutableList().also { l -> l[i] = v }) }
                        }
                    }
                    InlineNote(stringResource(R.string.salah_adjust_note))
                }
                if (Salah.method(s) == PrayerMethod.UMM_AL_QURA) InlineNote(stringResource(R.string.salah_ramadan_note))
            }

            HijriCard(s) { set(it) }

            // Reminders
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.salah_reminders), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                val noPlace = s.lat == null
                SwitchRow(stringResource(R.string.salah_prayer_alerts), stringResource(if (noPlace) R.string.salah_needs_place else R.string.salah_prayer_alerts_sub), s.prayerAlerts) { on ->
                    if (on) turnOn { it.copy(prayerAlerts = true) } else set { it.copy(prayerAlerts = false) }
                }
                if (s.prayerAlerts) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Salah.PRAYERS.forEachIndexed { p, i ->
                            val on = p in s.alertPrayers
                            Box(
                                Modifier
                                    .weight(1f)
                                    .background(if (on) Palette.Green else Palette.Line, RoundedCornerShape(50))
                                    .clickable { set { it.copy(alertPrayers = if (on) it.alertPrayers - p else it.alertPrayers + p) } }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text(stringResource(Salah.NAMES[i]), style = MaterialTheme.typography.labelMedium, color = if (on) Color.White else Palette.Ink, maxLines = 1) }
                        }
                    }
                    PrayerSoundRows(s) { set(it) }
                }
                CounterRows(s, noPlace, set = { set(it) }, turnOn = { turnOn(it) })
                SwitchRow(stringResource(R.string.salah_after_prayer), stringResource(if (noPlace) R.string.salah_needs_place else R.string.salah_after_prayer_sub), s.afterPrayer) { on ->
                    if (on) turnOn { it.copy(afterPrayer = true) } else set { it.copy(afterPrayer = false) }
                }
                if (s.afterPrayer) Stepper(stringResource(R.string.salah_after_minutes), s.afterMinutes, 5, 60, step = 5) { v -> set { it.copy(afterMinutes = v) } }
                SwitchRow(stringResource(R.string.salah_morning_evening), stringResource(if (noPlace) R.string.salah_needs_place else R.string.salah_morning_evening_sub), s.morningEvening) { on ->
                    if (on) turnOn { it.copy(morningEvening = true) } else set { it.copy(morningEvening = false) }
                }
                val sleepAt = LocalTime.of(s.sleepHour, s.sleepMinute)
                SwitchRow(
                    stringResource(R.string.salah_sleep),
                    stringResource(R.string.salah_sleep_sub, localDigits(sleepAt.format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a")), arabic)),
                    s.sleep,
                ) { on -> if (on) turnOn { it.copy(sleep = true) } else set { it.copy(sleep = false) } }
                if (s.sleep) {
                    TextButton(onClick = {
                        TimePickerDialog(context, { _, h, m -> set { it.copy(sleepHour = h, sleepMinute = m) } }, s.sleepHour, s.sleepMinute, DateFormat.is24HourFormat(context)).show()
                    }) { Text(stringResource(R.string.salah_sleep_time), color = Palette.GreenText) }
                }
                SwitchRow(stringResource(R.string.salah_dhikr), stringResource(R.string.salah_dhikr_sub), s.dhikr) { on ->
                    if (on) turnOn { it.copy(dhikr = true) } else set { it.copy(dhikr = false) }
                }
                if (s.dhikr) DhikrEvery(s.dhikrMinutes, arabic) { v -> set { it.copy(dhikrMinutes = v) } }
                // 1.12.1: one place for everything that keeps the adhan and the counter on time on this phone: Android's
                // own settings, read and opened in one tap each, and the maker's battery manager, opened on its page.
                if (anyReminder) {
                    var showSteps by remember { mutableStateOf(false) }
                    var missing by remember { mutableStateOf<Int?>(null) }
                    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                        scope.launch(Dispatchers.IO) {
                            missing = com.hazem.itqan.salah.AdhanReliability.check(context).count { it.state == com.hazem.itqan.salah.AdhanReliability.State.MISSING }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth().background(Palette.NextBg, RoundedCornerShape(14.dp)).padding(12.dp)) {
                        Column {
                            Text(stringResource(R.string.reliable_title), style = MaterialTheme.typography.titleSmall)
                            // A late adhan in the last week is said here, quietly (1.16.0: no window pops up for it).
                            val late = remember { com.hazem.itqan.salah.SalahAlarms.lastLate(context)?.takeIf { System.currentTimeMillis() - it.second < 7L * 86_400_000L }?.let { (it.first + 30) / 60 } }
                            if (late != null && late >= 1) {
                                Text(
                                    stringResource(R.string.reliable_late, pluralStringResource(R.plurals.minute_count, late.toInt(), localDigits(late.toString(), arabic))),
                                    style = MaterialTheme.typography.bodySmall, color = Palette.Red,
                                )
                            }
                            missing?.let { n ->
                                Text(
                                    if (n > 0) stringResource(R.string.reliable_row, n) else stringResource(R.string.reliable_row_done),
                                    style = MaterialTheme.typography.bodySmall, color = if (n > 0) Palette.Red else Palette.Muted,
                                )
                            }
                            TextButton(onClick = { showSteps = true }) { Text(stringResource(R.string.reliable_show), color = Palette.GreenText) }
                        }
                    }
                    if (showSteps) AdhanReliableDialog { showSteps = false }
                }
                InlineNote(stringResource(R.string.salah_reminders_note))
            }

            // Home screen widget
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.widget_title), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.widget_description), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Spacer(Modifier.height(10.dp))
                var asked by remember { mutableStateOf(false) }
                PillButton(stringResource(R.string.widget_add), ItqanIcons.Widgets) { asked = true; if (!SalahWidget.requestPin(context)) asked = false }
                if (asked) InlineNote(stringResource(R.string.widget_added_note))
                Spacer(Modifier.height(10.dp))
                // The widget's look, shared by the prayer counter (1.16.0). Wallpaper colours need Android 12; before it
                // the first choice follows the phone's light or dark mode.
                Text(stringResource(R.string.widget_look), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(4.dp))
                WrapChips {
                    listOf(
                        "you" to if (android.os.Build.VERSION.SDK_INT >= 31) R.string.widget_look_you else R.string.widget_look_auto,
                        "dark" to R.string.widget_look_dark,
                        "light" to R.string.widget_look_light,
                    ).forEach { (key, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = s.widgetLook == key,
                            onClick = { if (s.widgetLook != key) set { it.copy(widgetLook = key) } },
                            label = { Text(stringResource(label)) },
                            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(selectedContainerColor = Palette.GreenTint, selectedLabelColor = Palette.GreenText),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                var weatherOn by remember { mutableStateOf(com.hazem.itqan.widget.Weather.enabled(context)) }
                SwitchRow(stringResource(R.string.weather_setting), stringResource(R.string.weather_setting_note), weatherOn) { on ->
                    weatherOn = on
                    com.hazem.itqan.widget.Weather.setEnabled(context, on)
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (pickMethod) {
        val autoMethod = PrayerMethod.forCountry(s.country)
        AlertDialog(
            onDismissRequest = { pickMethod = false },
            title = { Text(stringResource(R.string.salah_method)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    item {
                        MethodRow(stringResource(R.string.salah_method_auto, stringResource(autoMethod.label)), s.method == null) {
                            set { it.copy(method = null) }; pickMethod = false
                        }
                    }
                    items(PrayerMethod.entries) { m ->
                        MethodRow(stringResource(m.label), s.method == m.name) { set { it.copy(method = m.name) }; pickMethod = false }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickMethod = false }) { Text(stringResource(R.string.close), color = Palette.Muted) } },
        )
    }
}

@Composable
private fun MethodRow(label: String, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = on, onClick = onClick, colors = RadioButtonDefaults.colors(selectedColor = Palette.Green))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun Segmented(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Palette.Line, RoundedCornerShape(50)).padding(3.dp)) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .background(if (on) Palette.Green else Color.Transparent, RoundedCornerShape(50))
                    .clickable { if (!on) onSelect(i) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else Palette.Ink) }
        }
    }
}

@Composable
internal fun Stepper(label: String, value: Int, min: Int, max: Int, step: Int = 1, signed: Boolean = false, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        TextButton(onClick = { onChange((value - step).coerceAtLeast(min)) }, enabled = value > min) { Text("−", style = MaterialTheme.typography.titleLarge, color = Palette.GreenText) }
        Text(
            num(value).let { if (signed && value > 0) "+$it" else it },
            style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(40.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        TextButton(onClick = { onChange((value + step).coerceAtMost(max)) }, enabled = value < max) { Text("+", style = MaterialTheme.typography.titleLarge, color = Palette.GreenText) }
    }
}

/** Picking the city by hand, from the offline GeoNames list, in Arabic or English. */
@Composable
fun CityPickerScreen(store: Store, onBack: () -> Unit) {
    val context = LocalContext.current
    val arabic = isArabic()
    var all by remember { mutableStateOf<List<City>>(emptyList()) }
    LaunchedEffect(Unit) { all = withContext(Dispatchers.IO) { Cities.all(context) } }
    var query by rememberSaveable { mutableStateOf("") }
    // The reader's country: the one their place is in, else the phone's network or SIM country, else its language's.
    val home = remember {
        store.current.settings.salah.country.ifBlank {
            val tm = context.getSystemService(android.content.Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
            listOfNotNull(tm?.networkCountryIso, tm?.simCountryIso, java.util.Locale.getDefault().country)
                .firstOrNull { it.length == 2 }.orEmpty()
        }.uppercase()
    }
    fun countryName(cc: String, ar: Boolean) = java.util.Locale("", cc).getDisplayCountry(java.util.Locale(if (ar) "ar" else "en"))
    // With nothing typed: the reader's country, then the Arab countries, then the rest, each under its name, with its
    // capital and the seat of each governorate, province or emirate first.
    val groups = remember(all, home) { Cities.byCountry(all, home) }
    val results = remember(all, query, home) {
        Cities.search(all, query, home, countryNames = { cc -> listOf(countryName(cc, true), countryName(cc, false)) })
    }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(stringResource(R.string.salah_pick_city), style = MaterialTheme.typography.headlineSmall)
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            singleLine = true,
            leadingIcon = { Icon(ItqanIcons.Search, contentDescription = null, tint = Palette.Muted) },
            placeholder = { Text(stringResource(R.string.salah_city_search)) },
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Green, cursorColor = Palette.Green),
        )
        Spacer(Modifier.height(8.dp))
        val pick: (City) -> Unit = { c ->
            store.updateSettings {
                it.copy(salah = it.salah.copy(lat = c.lat, lon = c.lon, place = c.label(arabic), placeAr = c.label(true), placeEn = c.label(false), country = c.country, cityTz = c.tz, fromGps = false))
            }
            scope.launch(Dispatchers.Default) {
                SalahAlarms.schedule(context)
                SalahWidget.update(context)
            }
            onBack()
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (query.isBlank()) {
                for ((cc, cities) in groups) {
                    item(key = "country|$cc") {
                        Text(
                            countryName(cc, arabic),
                            style = MaterialTheme.typography.titleSmall, color = Palette.GreenText,
                            modifier = Modifier.fillMaxWidth().background(Palette.Cream).padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 4.dp),
                        )
                    }
                    items(cities, key = { "${it.name}|${it.lat}|${it.lon}" }) { c -> CityRow(c, arabic, null) { pick(c) } }
                }
            } else {
                items(results, key = { "${it.name}|${it.lat}|${it.lon}" }) { c -> CityRow(c, arabic, countryName(c.country, arabic)) { pick(c) } }
            }
        }
    }
}

/** A city of the picker: its name, then its other name, the governorate or province it is the seat of, and [country]. */
@Composable
private fun CityRow(c: City, arabic: Boolean, country: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 10.dp)) {
        Text(c.label(arabic), style = MaterialTheme.typography.bodyLarge)
        Text(
            listOfNotNull(if (arabic) c.name else c.arabic, c.region(arabic), country).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
        )
    }
}

/** How often the dhikr reminder comes: half an hour to six hours, in two rows of three. */
@Composable
private fun DhikrEvery(minutes: Int, arabic: Boolean, onPick: (Int) -> Unit) {
    val labels = mapOf(
        30 to R.string.dhikr_every_30, 60 to R.string.dhikr_every_60, 120 to R.string.dhikr_every_120,
        180 to R.string.dhikr_every_180, 240 to R.string.dhikr_every_240, 360 to R.string.dhikr_every_360,
    )
    Text(stringResource(R.string.salah_dhikr_every), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
    for (row in DHIKR_MINUTES_CHOICES.chunked(3)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in row) {
                val on = m == minutes
                Box(
                    Modifier
                        .weight(1f)
                        .background(if (on) Palette.Green else Palette.Line, RoundedCornerShape(50))
                        .clickable { onPick(m) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        localDigits(stringResource(labels.getValue(m)), arabic),
                        style = MaterialTheme.typography.labelMedium, color = if (on) Color.White else Palette.Ink, maxLines = 1,
                    )
                }
            }
        }
    }
}
