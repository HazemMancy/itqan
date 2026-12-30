package com.hazem.itqan.data

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class Settings(
    val fontScale: Float = 1.0f,
    val reminderOn: Boolean = false,
    val reminderHour: Int = 6,
    val reminderMinute: Int = 0,
    /** Tilawa's anonymous usage counts. Off unless the user turns it on. */
    val autoUpdateCheck: Boolean = true,
    val lastUpdateCheck: Long = 0,
    val skippedVersion: String? = null,
    /** The app version that last opened, to say after an update what was kept and what still needs downloading. */
    val lastSeenVersion: String? = null,
    /** A short vibration the moment a mistake is caught while reciting. */
    val mistakeVibrate: Boolean = true,
    /** A soft tone the moment a mistake is caught while reciting. */
    val mistakeSound: Boolean = true,
    /** How firm the mistake vibration and tone are. */
    val alertStrength: AlertStrength = AlertStrength.STRONG,
    /**
     * How a tashkeel (haraka) mistake is announced: always milder than a word mistake. A light tap of vibration (the
     * default), a light tap and a quiet short tone, or only the colour on the screen.
     */
    val harakatAlert: HarakatAlert = HarakatAlert.VIBRATE,
    /** How soon a suspected wrong or added word is shown and announced. */
    val detectSpeed: DetectSpeed = DetectSpeed.INSTANT,
    /**
     * Experimental: after each ayah, an on-device model checks the harakat, and a letter read with another haraka counts
     * as a mistake, with the same alert and tries. The model is downloaded the first time. On by default since 1.0.8.
     */
    val harakatCheck: Boolean = true,
    /** Tajweed mistakes too (idgham, ikhfa, iqlab, qalqalah), told by the same model as [harakatCheck], on or off by itself. */
    val tajweedCheck: Boolean = true,
    /**
     * The reader has seen the Quranic Teacher notice that itqan-aio run 4 needs before its first use (its licence, QML 1.0).
     * From 1.16.0 there is one tashkeel model and no choice: a model chosen before (itqan-aio run 3, Itqan v3, HisnLabs) is
     * no longer read, and the notice shows once to everyone, including those who saw it for Itqan v3.
     */
    val aioNoticeSeen: Boolean = false,
    /** Listen and repeat: the reciter (an Islamic Network audio edition), and how many times each ayah and the range play. */
    val reciter: String = "ar.husary",
    val ayahRepeat: Int = 3,
    val rangeRepeat: Int = 1,
    /** Listening speed in tenths: 7 (×0.7) to 15 (×1.5), 10 for the reciter's own pace. */
    val listenSpeed: Int = 10,
    /** The whole-surah recitation last chosen ([com.hazem.itqan.listen.SurahAudio]), or "" for none. */
    val surahReciter: String = "",
    /** Listening uses [surahReciter] (whole surahs) instead of [reciter] (ayah by ayah). */
    val listenWhole: Boolean = false,
    /** The Mushaf shows two facing pages in landscape or on a tablet. */
    val mushafTwoPages: Boolean = true,
    /** In landscape or on a tablet: each page fills its width (scrolling down the page) instead of fitting whole. */
    val mushafFitWidth: Boolean = true,
    /** Night reading: the Mushaf pages drawn black with white text, whatever the app's own theme. */
    val mushafNight: Boolean = false,
    /** A riwaya Mushaf colours the words read differently from Hafs (letters in one colour, vowels and signs in another). */
    val riwayaDiffs: Boolean = true,
    /** The book shown beside the Mushaf and when an ayah is held: a [com.hazem.itqan.tafsir.TafsirBook] id. */
    val tafsirBook: String = "saadi",
    /** Recitation: after a page's last ayah, the take goes on to the next page (and surah) by itself. */
    val reciteContinue: Boolean = true,
    /** The accurate check (Quran Muaalem) while reciting and after each ayah, beside the fast one. On by default. */
    val accurateCheck: Boolean = true,
    /** The reader read the model's notice and agreed to its download: nothing is downloaded before. */
    val accurateAgreed: Boolean = false,
    /** The Mushaf page last open. */
    val lastMushafPage: Int = 1,
    /**
     * The riwaya the Mushaf shows: "hafs" (the default Madinah Mushaf) or one of the King Fahd Complex riwayat Mushafs
     * of [com.hazem.itqan.mushaf.RiwayatData] (downloaded on first use).
     */
    val mushafRiwaya: String = "hafs",
    /** Download the whole Mushaf (all page fonts) on its own; off once the reader pauses it. */
    val mushafAutoDownload: Boolean = true,
    /** The memorization goal, if one is set. */
    val goal: Goal? = null,
    /** Light or dark colours: [ThemeMode.SYSTEM] follows the phone's own dark mode. */
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** Prayer times, qibla and the adhkar reminders. */
    val salah: SalahSettings = SalahSettings(),
)

/**
 * Where prayer times are worked out for, how, and which reminders come. Every reminder is off until the reader turns it on.
 * [lat]/[lon] are null until a place is set. [cityTz] is the chosen city's time zone (null: the phone's own zone).
 */
data class SalahSettings(
    val lat: Double? = null,
    val lon: Double? = null,
    /**
     * The place's name as it was shown when it was set, and its country code (for the default method). [placeAr] and
     * [placeEn] hold the city's Arabic and English names, so the name follows the app's language; see [placeName].
     */
    val place: String = "",
    val placeAr: String = "",
    val placeEn: String = "",
    val country: String = "",
    val cityTz: String? = null,
    /** The place comes from the phone's location (true) or a city picked from the list (false). */
    val fromGps: Boolean = true,
    /** A [com.hazem.itqan.salah.PrayerMethod] name, or null for the one used in the place's country. */
    val method: String? = null,
    val hanafi: Boolean = false,
    /** Minutes added to each prayer's time (Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha), to match the local mosque. */
    val adjust: List<Int> = List(6) { 0 },
    /**
     * A notification at each of the five prayers' times, for the prayers in [alertPrayers] (0 Fajr .. 4 Isha). On from
     * 1.9.8, with [countdown] and [dhikr]; see [NOTIF_ON_198].
     */
    val prayerAlerts: Boolean = true,
    val alertPrayers: Set<Int> = setOf(0, 1, 2, 3, 4),
    /**
     * What each prayer's alert sounds like (0 Fajr .. 4 Isha): "default" (Android's notification sound), "adhan:<id>" (an
     * adhan downloaded from Itqan's repo, see [com.hazem.itqan.salah.Adhans]), "ringtone:<uri>" (one of the phone's
     * sounds), "file:<uri>" (an audio file the reader picked), "vibrate" or "silent". From 1.9.9 Itqan's two adhans are
     * the default (see [ADHAN_ON_199]); 1.12.0 made its two new adhans every adhan's sound once (see [ADHAN_ON_1120]).
     */
    val sounds: List<String> = ADHAN_SOUNDS,
    /**
     * The sounds the reader had before 1.12.0 put the new adhans in place of an adhan of their own, kept so they can go
     * back to it in one tap; null once they have, or when they had none of their own.
     */
    val soundsBefore: List<String>? = null,
    /** Play a chosen adhan or sound even with the phone on silent or vibrate (otherwise it only vibrates, or stays quiet). */
    val adhanWhenSilent: Boolean = false,
    /**
     * A live counter in the notification shade and on the lock screen: from [countdownBefore] minutes before each prayer in
     * [countdownPrayers] (0..4 the five prayers, 5 sunrise), counting down to the adhan (or sunrise), then counting up for
     * [countdownAfter] minutes after it.
     */
    val countdown: Boolean = true,
    /**
     * The widget's and the prayer counter's look (1.16.0): "you", glass in the wallpaper's colours (Android 12 and up;
     * before it, light or dark glass by the phone's mode), "dark" or "light" glass.
     */
    val widgetLook: String = "you",
    val countdownPrayers: Set<Int> = setOf(0, 1, 2, 3, 4),
    val countdownBefore: Int = 30,
    val countdownAfter: Int = 30,
    /**
     * With sunrise in the counter ([com.hazem.itqan.salah.Salah.SUNRISE_CHOICE] in [countdownPrayers]), the alert at
     * sunrise: "vibrate", "soft" (Itqan's own soft chime) or "silent". Never an adhan.
     */
    val sunriseSound: String = SOUND_VIBRATE,
    /**
     * Whose month announcements set the Hijri date ([com.hazem.itqan.data.HijriMonths]): "auto" (Egypt's Dar al-Ifta in
     * Egypt, Saudi Arabia's elsewhere), "EG", "SA", or "UQ" (the Umm al-Qura calendar alone); and days added to it.
     */
    val hijriSource: String = "auto",
    val hijriAdjust: Int = 0,
    /** The adhkar after the prayer, [afterMinutes] after each prayer's time. */
    val afterPrayer: Boolean = false,
    val afterMinutes: Int = 15,
    /** Morning adhkar after Fajr, evening adhkar after Asr. */
    val morningEvening: Boolean = false,
    val sleep: Boolean = false,
    val sleepHour: Int = 22,
    val sleepMinute: Int = 30,
    /** A short dhikr ([com.hazem.itqan.adhkar.Adhkar.REMINDERS]) every [dhikrMinutes] minutes between 8:00 and 22:00. */
    val dhikr: Boolean = true,
    val dhikrMinutes: Int = DHIKR_MINUTES_DEFAULT,
    /** Today's wird, [wirdMinutes] after Fajr. */
    val wird: Boolean = false,
    val wirdMinutes: Int = 45,
)

const val SOUND_DEFAULT = "default"
const val SOUND_SOFT = "soft"
const val SOUND_VIBRATE = "vibrate"
const val SOUND_SILENT = "silent"

/** Written with the prayer settings from 1.9.8; settings without it get the three reminders turned on once. */
internal const val NOTIF_ON_198 = "notifOn198"

/**
 * Written with the prayer settings from 1.9.9; settings without it get Itqan's two adhans as every prayer's sound once
 * (Fajr's adhan for Fajr, the other for the four others), even where the reader had chosen another sound. From then on the
 * reader's own choice is kept.
 */
internal const val ADHAN_ON_199 = "adhanOn199"

/**
 * Written with the prayer settings from 1.12.0 (Hazem, Dec 23: "فقط هذه النسخة لإجبارهم على تجربة الأذان الجديد"). Settings
 * without it get the two new adhans once, wherever a prayer played an adhan, Itqan's or the reader's own; a prayer set to
 * the phone's sound, a ringtone, vibration or silence keeps it, and so do the prayer alerts' on/off choices. The reader's
 * own adhans stay on the phone, and the sounds they had are kept in [SalahSettings.soundsBefore] to restore. From then
 * on the reader's own choice is kept, including an adhan they add later. A restored backup never switches again.
 */
internal const val ADHAN_ON_1120 = "adhanOn1120"

/**
 * Each prayer's default sound (0 Fajr .. 4 Isha): Itqan's built-in adhans ([com.hazem.itqan.salah.Adhans]). Fajr's is
 * the earlier Fajr adhan again from 1.15.0 (Hazem, Dec 24), after fajr-v2 from 1.12.0 to 1.14.
 */
val ADHAN_SOUNDS: List<String> = List(5) { if (it == 0) "adhan:fajr-v1" else "adhan:salawat-v2" }

/**
 * Written with the prayer settings from 1.15.0. Settings without it, where Fajr was set to fajr-v2 (the default from
 * 1.12.0 to 1.14), move Fajr to fajr-v1, the default again, once. Any other sound is kept, and so are the alerts' on/off
 * choices. A restored backup never moves.
 */
internal const val FAJR_V1_1150 = "fajrV1_1150"

/** [sounds] with the new adhans in place of every adhan (1.12.0's one-time switch, see [ADHAN_ON_1120]). */
internal fun newAdhans(sounds: List<String>): List<String> =
    sounds.mapIndexed { i, v -> if (v.startsWith("adhan:") || v.startsWith("file:")) ADHAN_SOUNDS[i] else v }

/** The gaps the reader can pick between dhikr reminders, in minutes. */
val DHIKR_MINUTES_CHOICES = listOf(30, 60, 120, 180, 240, 360)
const val DHIKR_MINUTES_DEFAULT = 60

/** The nearest of [DHIKR_MINUTES_CHOICES] to [minutes]. */
fun dhikrChoice(minutes: Int): Int = DHIKR_MINUTES_CHOICES.minBy { kotlin.math.abs(it - minutes) }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * A memorization goal: memorize [juz] (1..30, or 0 for the whole Quran) between [startDay] and [endDay] (epoch days).
 * The plan's portions in that juz are shared out over the days left.
 */
data class Goal(val juz: Int, val startDay: Long, val endDay: Long)

/** How an ayah went across takes: mistakes made, the day of the last one, and clean takes since. */
data class AyahStat(val mistakes: Int = 0, val lastMistakeDay: Long = 0, val cleanRun: Int = 0) {
    /** Still weak: it had a mistake and hasn't been recited cleanly [STRONG_AFTER] times since. */
    val weak: Boolean get() = mistakes > 0 && cleanRun < STRONG_AFTER

    companion object {
        const val STRONG_AFTER = 3
    }
}

/**
 * When a wrong or added word shows. INSTANT: the moment the engine's sound-by-sound comparison with the expected text
 * diverges clearly (a less clear divergence waits one model step). BALANCED: every suspicion waits one model step
 * (1.0.4). CONFIRMED: only once the engine confirms it, after the next word starts (1.0.3 and earlier); the fallback if
 * the faster modes flag too much.
 */
enum class DetectSpeed { INSTANT, BALANCED, CONFIRMED }

/** Mistake alert strength: soft (a tap and a quiet beep), medium, or strong (a firm double buzz and a loud double beep). */
enum class AlertStrength { SOFT, MEDIUM, STRONG }

/** Whether itqan-aio listens: for tashkeel, tajweed or both. */
val Settings.aioCheck: Boolean get() = harakatCheck || tajweedCheck

/** How a tashkeel mistake is announced ([Settings.harakatAlert]). */
enum class HarakatAlert { VIBRATE, VIBRATE_SOUND, SCREEN }

data class AppData(
    val settings: Settings = Settings(),
    val portions: Map<String, PortionState> = emptyMap(),
    val recitedDays: Set<Long> = emptySet(),
    /** Portion ids, most recent first. */
    val recent: List<String> = emptyList(),
    /** Per-ayah mistake history, keyed "surah:ayah". */
    val ayahStats: Map<String, AyahStat> = emptyMap(),
    /** The goal's portions for [goalDay] (passage ids), chosen once at the start of that day so the list stays put. */
    val goalDay: Long = 0,
    val goalToday: List<String> = emptyList(),
    /** The reading and revision goals, their reminders and the to-do list. */
    val awrad: AwradData = AwradData(),
)

/** Everything Itqan remembers, kept on the phone in SharedPreferences as JSON. */
class Store private constructor(private val prefs: SharedPreferences) {
    private val _data = MutableStateFlow(read())
    val data: StateFlow<AppData> = _data.asStateFlow()

    val current: AppData get() = _data.value

    @Synchronized
    /** [now]: written to disk before returning, for a choice that must outlast the app being closed at once (a notice read). */
    fun update(now: Boolean = false, transform: (AppData) -> AppData) {
        val next = transform(_data.value)
        _data.value = next
        write(next, now)
    }

    fun updateSettings(now: Boolean = false, transform: (Settings) -> Settings) = update(now) { it.copy(settings = transform(it.settings)) }

    fun updateAwrad(transform: (AwradData) -> AwradData) = update { d -> transform(d.awrad).let { if (it == d.awrad) d else d.copy(awrad = it) } }

    fun portion(p: Passage): PortionState = current.portions[p.id] ?: PortionState(p)

    fun savePortion(state: PortionState, today: Long = today()) = update { d ->
        d.copy(
            portions = d.portions + (state.passage.id to state),
            recitedDays = d.recitedDays + today,
            recent = (listOf(state.passage.id) + d.recent.filter { it != state.passage.id }).take(12),
        )
    }

    /** Records a take's ayahs in the mistake history: [mistaken] ones add a mistake, [clean] ones add a clean take. */
    fun recordAyahs(mistaken: Collection<Pair<Int, Int>>, clean: Collection<Pair<Int, Int>>, today: Long = today()) = update { d ->
        val stats = d.ayahStats.toMutableMap()
        for ((s, a) in clean) {
            val st = stats["$s:$a"] ?: continue // only ayahs that once had a mistake are tracked
            stats["$s:$a"] = st.copy(cleanRun = st.cleanRun + 1)
        }
        for ((s, a) in mistaken) {
            val st = stats["$s:$a"] ?: AyahStat()
            stats["$s:$a"] = st.copy(mistakes = st.mistakes + 1, lastMistakeDay = today, cleanRun = 0)
        }
        d.copy(ayahStats = stats, recitedDays = if (mistaken.isEmpty() && clean.isEmpty()) d.recitedDays else d.recitedDays + today)
    }

    /** Replaces everything with [d] (a restored backup). */
    fun replaceAll(d: AppData) = update { d }

    /** Takes an ayah off the mistake history. */
    fun forgetAyah(surah: Int, ayah: Int) = update { it.copy(ayahStats = it.ayahStats - "$surah:$ayah") }

    private fun read(): AppData {
        val raw = prefs.getString(KEY, null) ?: return AppData()
        return runCatching { decode(JSONObject(raw)) }.getOrDefault(AppData())
    }

    private fun write(d: AppData, now: Boolean = false) {
        val e = prefs.edit().putString(KEY, encode(d).toString())
        if (now) e.commit() else e.apply()
    }

    companion object {
        private const val KEY = "data.v1"
        @Volatile private var instance: Store? = null

        fun get(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(context.applicationContext.getSharedPreferences("itqan", Context.MODE_PRIVATE)).also { instance = it }
        }

        fun today(): Long = LocalDate.now().toEpochDay()

        private const val BACKUP_APP = "itqan"
        private const val BACKUP_FORMAT = 1

        /**
         * A backup file: the progress, the plan, the mistake history and the settings, as JSON; [hadith] adds the hadith
         * bookmarks and the reader's notes, and [dhikr] the dhikr counts and the tasbih (each kept apart, so a file from
         * an older version restores without them).
         */
        fun backup(d: AppData, appVersion: String, hadith: JSONObject? = null, dhikr: JSONObject? = null): String = JSONObject().apply {
            put("app", BACKUP_APP)
            put("format", BACKUP_FORMAT)
            put("appVersion", appVersion)
            put("savedAt", System.currentTimeMillis())
            put("data", encode(d))
            if (hadith != null) put("hadith", hadith)
            if (dhikr != null) put("dhikr", dhikr)
        }.toString(1)

        /** The hadith bookmarks and notes in a backup file, or null when it has none (an older file, or not a backup). */
        fun hadithPart(text: String): JSONObject? = runCatching { JSONObject(text).optJSONObject("hadith") }.getOrNull()

        /** The dhikr counts and the tasbih in a backup file, or null when it has none (a file from before 1.9.8). */
        fun dhikrPart(text: String): JSONObject? = runCatching { JSONObject(text).optJSONObject("dhikr") }.getOrNull()

        /**
         * Reads a backup file, or returns null when it isn't one. What belongs to this phone only (update checks) stays
         * as it is now.
         */
        fun restore(text: String, now: AppData): AppData? = runCatching {
            val o = JSONObject(text)
            if (o.optString("app") != BACKUP_APP || o.optInt("format", 0) !in 1..BACKUP_FORMAT) return null
            // A backup keeps the adhans it was saved with: 1.12.0's switch to the new adhans happened on this phone already.
            val d = decode(o.getJSONObject("data"), switchAdhans = false)
            d.copy(
                settings = d.settings.copy(
                    lastUpdateCheck = now.settings.lastUpdateCheck,
                    skippedVersion = now.settings.skippedVersion,
                    lastSeenVersion = now.settings.lastSeenVersion,
                    autoUpdateCheck = now.settings.autoUpdateCheck,
                ),
            )
        }.getOrNull()

        private const val AWRAD = "awrad"
        private const val HARAKAT_DEFAULT_ON = "harakatDefaultOn108"
        /**
         * Written from 1.15.0, when itqan-aio became the default: settings without it were saved earlier, when "itqan" was
         * the default, so their "itqan" moves to "aio" once ("hisn", chosen on purpose, stays).
         */
        private const val HARAKAT_AIO_DEFAULT = "harakatAio115"

        fun encodeSalah(s: SalahSettings): JSONObject = JSONObject().apply {
            s.lat?.let { put("lat", it) }
            s.lon?.let { put("lon", it) }
            put("place", s.place)
            put("placeAr", s.placeAr)
            put("placeEn", s.placeEn)
            put("country", s.country)
            putOpt("cityTz", s.cityTz)
            put("fromGps", s.fromGps)
            putOpt("method", s.method)
            put("hanafi", s.hanafi)
            put("adjust", JSONArray(s.adjust))
            put("prayerAlerts", s.prayerAlerts)
            put("alertPrayers", JSONArray(s.alertPrayers.sorted()))
            put("sounds", JSONArray(s.sounds))
            put("adhanWhenSilent", s.adhanWhenSilent)
            put("countdown", s.countdown)
            put("widgetLook", s.widgetLook)
            put("countdownPrayers", JSONArray(s.countdownPrayers.sorted()))
            put("countdownBefore", s.countdownBefore)
            put("countdownAfter", s.countdownAfter)
            put("sunriseSound", s.sunriseSound)
            put("hijriSource", s.hijriSource)
            put("hijriAdjust", s.hijriAdjust)
            put("afterPrayer", s.afterPrayer)
            put("afterMinutes", s.afterMinutes)
            put("morningEvening", s.morningEvening)
            put("sleep", s.sleep)
            put("sleepHour", s.sleepHour)
            put("sleepMinute", s.sleepMinute)
            put("dhikr", s.dhikr)
            put("dhikrMinutes", s.dhikrMinutes)
            put(NOTIF_ON_198, true)
            put(ADHAN_ON_199, true)
            put(FAJR_V1_1150, true)
            put(ADHAN_ON_1120, true)
            s.soundsBefore?.let { put("soundsBefore", JSONArray(it)) }
            put("wird", s.wird)
            put("wirdMinutes", s.wirdMinutes)
        }

        /** [switchAdhans]: apply 1.12.0's one-time switch to the new adhans to settings saved before it (not to a backup). */
        fun decodeSalah(o: JSONObject, switchAdhans: Boolean = true): SalahSettings {
            fun ints(name: String): List<Int>? = o.optJSONArray(name)?.let { a -> List(a.length()) { a.optInt(it) } }
            // Settings saved before 1.9.8 lack the mark: the prayer alerts, the counter and the dhikr reminder come on once
            // for everyone, even where one was off. From then on the reader's own choice is kept.
            val turnOn = !o.has(NOTIF_ON_198)
            val alertPrayers = ints("alertPrayers")?.filter { it in 0..4 }?.toSet() ?: setOf(0, 1, 2, 3, 4)
            // 0..4 the five prayers, 5 sunrise (com.hazem.itqan.salah.Salah.SUNRISE_CHOICE).
            val countdownPrayers = ints("countdownPrayers")?.filter { it in 0..5 }?.toSet() ?: setOf(0, 1, 2, 3, 4)
            fun sounds(name: String) = o.optJSONArray(name)?.takeIf { it.length() == 5 }
                ?.let { a -> List(5) { a.optString(it, SOUND_DEFAULT).ifBlank { SOUND_DEFAULT } } }
            val saved = if (!o.has(ADHAN_ON_199)) ADHAN_SOUNDS else sounds("sounds") ?: ADHAN_SOUNDS
            val switch = switchAdhans && !o.has(ADHAN_ON_1120)
            val fajrBack = switchAdhans && !o.has(FAJR_V1_1150)
            val soundsNow = (if (switch) newAdhans(saved) else saved)
                .mapIndexed { i, v -> if (fajrBack && i == 0 && v == "adhan:fajr-v2") ADHAN_SOUNDS[0] else v }
            // Kept to restore only where the reader had an adhan of their own; Itqan's earlier adhans stay in the list.
            val before = if (switch) saved.takeIf { b -> b != soundsNow && b.any { it.startsWith("file:") } } else sounds("soundsBefore")
            return SalahSettings(
                lat = if (o.has("lat")) o.optDouble("lat").takeIf { !it.isNaN() } else null,
                lon = if (o.has("lon")) o.optDouble("lon").takeIf { !it.isNaN() } else null,
                place = o.optString("place", ""),
                placeAr = o.optString("placeAr", ""),
                placeEn = o.optString("placeEn", ""),
                country = o.optString("country", ""),
                cityTz = if (o.isNull("cityTz")) null else o.optString("cityTz").ifBlank { null },
                fromGps = o.optBoolean("fromGps", true),
                method = if (o.isNull("method")) null else o.optString("method").ifBlank { null },
                hanafi = o.optBoolean("hanafi", false),
                adjust = ints("adjust")?.takeIf { it.size == 6 }?.map { it.coerceIn(-30, 30) } ?: List(6) { 0 },
                prayerAlerts = turnOn || o.optBoolean("prayerAlerts", true),
                alertPrayers = if (turnOn && alertPrayers.isEmpty()) setOf(0, 1, 2, 3, 4) else alertPrayers,
                sounds = soundsNow,
                soundsBefore = before,
                adhanWhenSilent = o.optBoolean("adhanWhenSilent", false),
                countdown = turnOn || o.optBoolean("countdown", true),
                widgetLook = o.optString("widgetLook", "you").takeIf { it in setOf("you", "dark", "light") } ?: "you",
                countdownPrayers = if (turnOn && countdownPrayers.none { it in 0..4 }) countdownPrayers + setOf(0, 1, 2, 3, 4) else countdownPrayers,
                countdownBefore = o.optInt("countdownBefore", 30).coerceIn(5, 120),
                countdownAfter = o.optInt("countdownAfter", 30).coerceIn(0, 120),
                sunriseSound = o.optString("sunriseSound", SOUND_VIBRATE).takeIf { it in setOf(SOUND_VIBRATE, SOUND_SOFT, SOUND_SILENT) } ?: SOUND_VIBRATE,
                hijriSource = o.optString("hijriSource", "auto").takeIf { it in setOf("auto", "EG", "SA", "UQ") } ?: "auto",
                hijriAdjust = o.optInt("hijriAdjust", 0).coerceIn(-2, 2),
                afterPrayer = o.optBoolean("afterPrayer", false),
                afterMinutes = o.optInt("afterMinutes", 15).coerceIn(0, 60),
                morningEvening = o.optBoolean("morningEvening", false),
                sleep = o.optBoolean("sleep", false),
                sleepHour = o.optInt("sleepHour", 22).coerceIn(0, 23),
                sleepMinute = o.optInt("sleepMinute", 30).coerceIn(0, 59),
                dhikr = turnOn || o.optBoolean("dhikr", true),
                dhikrMinutes = when {
                    o.has("dhikrMinutes") -> dhikrChoice(o.optInt("dhikrMinutes", DHIKR_MINUTES_DEFAULT))
                    // Before 1.9.8 the gap was in hours; a reader who had the reminder on keeps theirs.
                    o.optBoolean("dhikr", false) && o.has("dhikrHours") -> dhikrChoice(o.optInt("dhikrHours", 1).coerceIn(1, 6) * 60)
                    else -> DHIKR_MINUTES_DEFAULT
                },
                wird = o.optBoolean("wird", false),
                wirdMinutes = o.optInt("wirdMinutes", 45).coerceIn(0, 120),
            )
        }

        fun encode(d: AppData): JSONObject = JSONObject().apply {
            val s = d.settings
            put("settings", JSONObject().apply {
                put("fontScale", s.fontScale.toDouble())
                put("reminderOn", s.reminderOn)
                put("reminderHour", s.reminderHour)
                put("reminderMinute", s.reminderMinute)
                put("autoUpdateCheck", s.autoUpdateCheck)
                put("lastUpdateCheck", s.lastUpdateCheck)
                putOpt("skippedVersion", s.skippedVersion)
                putOpt("lastSeenVersion", s.lastSeenVersion)
                put("mistakeVibrate", s.mistakeVibrate)
                put("mistakeSound", s.mistakeSound)
                put("harakatCheck", s.harakatCheck)
                put("tajweedCheck", s.tajweedCheck)
                put(HARAKAT_DEFAULT_ON, true)
                put(HARAKAT_AIO_DEFAULT, true)
                put("aioNoticeSeen", s.aioNoticeSeen)
                put("alertStrength", s.alertStrength.name)
                put("harakatAlert", s.harakatAlert.name)
                put("detectSpeed", s.detectSpeed.name)
                put("reciter", s.reciter)
                put("ayahRepeat", s.ayahRepeat)
                put("rangeRepeat", s.rangeRepeat)
                put("listenSpeed", s.listenSpeed)
                put("surahReciter", s.surahReciter)
                put("listenWhole", s.listenWhole)
                put("mushafTwoPages", s.mushafTwoPages)
                put("mushafFitWidth", s.mushafFitWidth)
                put("mushafNight", s.mushafNight)
                put("riwayaDiffs", s.riwayaDiffs)
                put("tafsirBook", s.tafsirBook)
                put("reciteContinue", s.reciteContinue)
                put("accurateOn", s.accurateCheck)
                put("accurateAgreed", s.accurateAgreed)
                put("lastMushafPage", s.lastMushafPage)
                put("mushafRiwaya", s.mushafRiwaya)
                put("mushafAutoDownload", s.mushafAutoDownload)
                put("theme", s.theme.name)
                put("salah", encodeSalah(s.salah))
                s.goal?.let { g ->
                    put("goal", JSONObject().apply {
                        put("juz", g.juz)
                        put("start", g.startDay)
                        put("end", g.endDay)
                    })
                }
            })
            put("portions", JSONArray().apply {
                d.portions.values.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.passage.id)
                        put("stage", p.stage.name)
                        put("solid", JSONArray(p.solid.sorted()))
                        put("interval", p.intervalDays)
                        put("ease", p.ease)
                        put("reps", p.reps)
                        put("due", p.dueDay)
                        put("last", p.lastDay)
                        putOpt("rating", p.lastRating?.name)
                    })
                }
            })
            put("days", JSONArray(d.recitedDays.sorted()))
            put("recent", JSONArray(d.recent))
            put("ayahStats", JSONObject().apply {
                d.ayahStats.forEach { (k, v) -> put(k, JSONArray(listOf(v.mistakes, v.lastMistakeDay, v.cleanRun))) }
            })
            put("goalDay", d.goalDay)
            put("goalToday", JSONArray(d.goalToday))
            put(AWRAD, Awrad.encode(d.awrad))
        }

        fun decode(o: JSONObject, switchAdhans: Boolean = true): AppData {
            val s = o.optJSONObject("settings") ?: JSONObject()
            val settings = Settings(
                fontScale = s.optDouble("fontScale", 1.0).toFloat(),
                reminderOn = s.optBoolean("reminderOn", false),
                reminderHour = s.optInt("reminderHour", 6),
                reminderMinute = s.optInt("reminderMinute", 0),
                autoUpdateCheck = s.optBoolean("autoUpdateCheck", true),
                lastUpdateCheck = s.optLong("lastUpdateCheck", 0),
                skippedVersion = if (s.isNull("skippedVersion")) null else s.optString("skippedVersion"),
                lastSeenVersion = if (s.isNull("lastSeenVersion")) null else s.optString("lastSeenVersion"),
                mistakeVibrate = s.optBoolean("mistakeVibrate", true),
                mistakeSound = s.optBoolean("mistakeSound", true),
                // 1.0.8 turns the check on for everyone once; after that the reader's choice stands.
                harakatCheck = if (s.has(HARAKAT_DEFAULT_ON)) s.optBoolean("harakatCheck", true) else true,
                // Until the reader sets it, tajweed goes with the tashkeel check: who turned that off isn't asked for the model.
                tajweedCheck = s.optBoolean("tajweedCheck", if (s.has(HARAKAT_DEFAULT_ON)) s.optBoolean("harakatCheck", true) else true),
                aioNoticeSeen = s.optBoolean("aioNoticeSeen", false),
                alertStrength = AlertStrength.entries.firstOrNull { it.name == s.optString("alertStrength") } ?: AlertStrength.STRONG,
                detectSpeed = DetectSpeed.entries.firstOrNull { it.name == s.optString("detectSpeed") } ?: DetectSpeed.INSTANT,
                harakatAlert = HarakatAlert.entries.firstOrNull { it.name == s.optString("harakatAlert") } ?: HarakatAlert.VIBRATE,
                reciter = s.optString("reciter", "ar.husary").ifBlank { "ar.husary" },
                ayahRepeat = s.optInt("ayahRepeat", 3).coerceIn(1, 20),
                rangeRepeat = s.optInt("rangeRepeat", 1).coerceIn(1, 20),
                listenSpeed = s.optInt("listenSpeed", 10).coerceIn(AyahSpeed.MIN, AyahSpeed.MAX),
                surahReciter = s.optString("surahReciter", "").takeIf { com.hazem.itqan.listen.SurahAudio.isWhole(it) } ?: "",
                listenWhole = s.optBoolean("listenWhole", false) && com.hazem.itqan.listen.SurahAudio.isWhole(s.optString("surahReciter", "")),
                mushafTwoPages = s.optBoolean("mushafTwoPages", true),
                mushafFitWidth = s.optBoolean("mushafFitWidth", true),
                mushafNight = s.optBoolean("mushafNight", false),
                riwayaDiffs = s.optBoolean("riwayaDiffs", true),
                tafsirBook = s.optString("tafsirBook", "saadi"),
                reciteContinue = s.optBoolean("reciteContinue", true),
                accurateCheck = s.optBoolean("accurateOn", true),
                accurateAgreed = s.optBoolean("accurateAgreed", false),
                lastMushafPage = s.optInt("lastMushafPage", 1).coerceIn(1, Mushaf.PAGES),
                mushafRiwaya = s.optString("mushafRiwaya", "hafs").ifBlank { "hafs" },
                mushafAutoDownload = s.optBoolean("mushafAutoDownload", true),
                theme = ThemeMode.entries.firstOrNull { it.name == s.optString("theme") } ?: ThemeMode.SYSTEM,
                salah = decodeSalah(s.optJSONObject("salah") ?: JSONObject(), switchAdhans),
                goal = s.optJSONObject("goal")?.let { g ->
                    Goal(g.optInt("juz", 30).coerceIn(0, 30), g.optLong("start"), g.optLong("end"))
                },
            )
            val portions = mutableMapOf<String, PortionState>()
            o.optJSONArray("portions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val p = arr.getJSONObject(i)
                    val passage = Passage.parse(p.getString("id")) ?: continue
                    val solid = p.optJSONArray("solid")?.let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() } ?: emptySet()
                    portions[passage.id] = PortionState(
                        passage = passage,
                        stage = runCatching { Stage.valueOf(p.getString("stage")) }.getOrDefault(Stage.NEW),
                        solid = solid,
                        intervalDays = p.optInt("interval", 0),
                        ease = p.optDouble("ease", 2.3),
                        reps = p.optInt("reps", 0),
                        dueDay = p.optLong("due", 0),
                        lastDay = p.optLong("last", 0),
                        lastRating = if (p.isNull("rating")) null else runCatching { Rating.valueOf(p.getString("rating")) }.getOrNull(),
                    )
                }
            }
            val days = o.optJSONArray("days")?.let { a -> (0 until a.length()).map { a.getLong(it) }.toSet() } ?: emptySet()
            val recent = o.optJSONArray("recent")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            val stats = mutableMapOf<String, AyahStat>()
            o.optJSONObject("ayahStats")?.let { obj ->
                for (k in obj.keys()) {
                    val a = obj.optJSONArray(k) ?: continue
                    stats[k] = AyahStat(a.optInt(0), a.optLong(1), a.optInt(2))
                }
            }
            val goalToday = o.optJSONArray("goalToday")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            val data = AppData(settings, portions, days, recent, stats, o.optLong("goalDay", 0), goalToday)
            // Data from before the awrad has no such part: the goal and the reminders the reader had carry over once.
            return o.optJSONObject(AWRAD)?.let { data.copy(awrad = Awrad.decode(it)) } ?: Awrad.migrate(data)
        }
    }
}

/** Derived views of the learner's progress, used by Today, Review and Progress. */
class Progress(private val quran: Quran, private val plan: List<Passage>, private val data: AppData) {
    fun state(p: Passage): PortionState = data.portions[p.id] ?: PortionState(p)

    /** The first portion in the plan that hasn't reached review. Null when the whole plan is done. */
    val currentWird: PortionState? by lazy { plan.asSequence().map(::state).firstOrNull { it.stage != Stage.REVIEW } }

    fun due(today: Long): List<PortionState> =
        data.portions.values.filter { it.stage == Stage.REVIEW && it.dueDay <= today }.sortedBy { it.dueDay }

    fun dueOn(day: Long): Int = data.portions.values.count { it.stage == Stage.REVIEW && it.dueDay == day }

    fun upcoming(today: Long, limit: Int = 6): List<PortionState> =
        data.portions.values.filter { it.stage == Stage.REVIEW && it.dueDay > today }.sortedBy { it.dueDay }.take(limit)

    /** Ayahs that are solid: every ayah of a portion in review, plus the solid ones of portions being learned. */
    val solidAyahs: Set<Pair<Int, Int>> by lazy {
        data.portions.values.flatMap { p ->
            val ayahs = if (p.stage == Stage.REVIEW) (p.passage.fromAyah..p.passage.toAyah).toSet() else p.solid
            ayahs.map { p.passage.surah to it }
        }.toSet()
    }

    val memorizedSurahs: Int by lazy {
        quran.surahs.count { s -> (1..s.ayahCount).all { (s.number to it) in solidAyahs } }
    }

    /** Percent memorized of each juz, index 0 = juz 1. */
    val juzPercent: IntArray by lazy {
        val counts = IntArray(30)
        solidAyahs.forEach { (s, a) -> counts[quran.juzOf(s, a) - 1]++ }
        IntArray(30) { i -> if (quran.juzSizes[i] == 0) 0 else (counts[i] * 100 / quran.juzSizes[i]) }
    }

    val recent: List<PortionState> by lazy { data.recent.mapNotNull { id -> Passage.parse(id)?.let(::state) } }

    /** Days in a row with a recitation, up to today (or up to yesterday, while today has none yet). */
    fun streak(today: Long): Int = Streaks.current(data.recitedDays, today)

    /** The ayahs still weak in the mistake history, the most missed first. */
    val weakAyahs: List<Pair<Pair<Int, Int>, AyahStat>> by lazy {
        data.ayahStats.mapNotNull { (k, v) ->
            val (s, a) = k.split(':').map { it.toIntOrNull() ?: 0 }.let { it.getOrElse(0) { 0 } to it.getOrElse(1) { 0 } }
            if (v.weak && s in 1..114 && a in 1..quran.surah(s).ayahCount) (s to a) to v else null
        }.sortedWith(compareByDescending<Pair<Pair<Int, Int>, AyahStat>> { it.second.mistakes }.thenByDescending { it.second.lastMistakeDay })
    }

    /** The plan's portions the goal covers, in plan order. */
    fun goalPortions(goal: Goal): List<Passage> =
        if (goal.juz == 0) plan else plan.filter { quran.juzOf(it.surah, it.fromAyah) == goal.juz }

    /** The goal's portions still to memorize (not yet in review). */
    fun goalLeft(goal: Goal): List<Passage> = goalPortions(goal).filter { state(it).stage != Stage.REVIEW }

    fun words(p: Passage): Int = quran.ayahs(p).sumOf { it.words.size }
}

/** Streak counting over the days with a recitation (epoch days). */
object Streaks {
    fun current(days: Set<Long>, today: Long): Int {
        var d = if (today in days) today else today - 1
        var n = 0
        while (d in days) {
            n++
            d--
        }
        return n
    }

    fun longest(days: Set<Long>): Int {
        var best = 0
        var run = 0
        var prev = Long.MIN_VALUE
        for (d in days.sorted()) {
            run = if (d == prev + 1) run + 1 else 1
            best = maxOf(best, run)
            prev = d
        }
        return best
    }
}

/** Shares a goal's portions out over the days left. */
object GoalPlan {
    /** Words to memorize each day to finish [leftWords] by [endDay] (at least one day). */
    fun dailyWords(leftWords: Int, today: Long, endDay: Long): Int {
        val days = maxOf(1L, endDay - today + 1)
        return ((leftWords + days - 1) / days).toInt()
    }

    /**
     * Today's portions: the next ones in order until they reach [daily] words (always at least one, and never more
     * than the goal has left). [words] gives a portion's word count.
     */
    fun today(left: List<Passage>, daily: Int, words: (Passage) -> Int): List<Passage> {
        val out = ArrayList<Passage>()
        var sum = 0
        for (p in left) {
            if (out.isNotEmpty() && sum >= daily) break
            out += p
            sum += words(p)
        }
        return out
    }
}

/** The place's name in the app's language: the city's Arabic or English name, or [SalahSettings.place] for a place set before 1.9.6. */
fun SalahSettings.placeName(arabic: Boolean): String = (if (arabic) placeAr else placeEn).ifBlank { place }

fun SalahSettings.placeName(context: android.content.Context): String =
    placeName(context.resources.configuration.locales[0].language == "ar")
