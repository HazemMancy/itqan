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
    val telemetry: Boolean = false,
    val autoUpdateCheck: Boolean = true,
    val lastUpdateCheck: Long = 0,
    val skippedVersion: String? = null,
    /** A short vibration the moment a mistake is caught while reciting. */
    val mistakeVibrate: Boolean = true,
    /** A soft tone the moment a mistake is caught while reciting. */
    val mistakeSound: Boolean = true,
    /** Experimental: Tilawa's pronunciation checks (harakat, makharij, madd, shadda, ghunna...) shown as gentle notes. */
    val tajweedCheck: Boolean = false,
    /** How firm the mistake vibration and tone are. */
    val alertStrength: AlertStrength = AlertStrength.STRONG,
    /** How soon a suspected wrong or added word is shown and announced. */
    val detectSpeed: DetectSpeed = DetectSpeed.INSTANT,
    /**
     * Experimental: after each ayah, an on-device model (HisnLabs Tajweed v2) checks the harakat, and a letter read with
     * another haraka counts as a mistake, with the same alert and tries. The model is downloaded the first time.
     */
    val harakatCheck: Boolean = false,
)

/**
 * When a wrong or added word shows. INSTANT: the moment the engine's sound-by-sound comparison with the expected text
 * diverges clearly (a less clear divergence waits one model step). BALANCED: every suspicion waits one model step
 * (1.0.4). CONFIRMED: only once the engine confirms it, after the next word starts (1.0.3 and earlier); the fallback if
 * the faster modes flag too much.
 */
enum class DetectSpeed { INSTANT, BALANCED, CONFIRMED }

/** Mistake alert strength: soft (a tap and a quiet beep), medium, or strong (a firm double buzz and a loud double beep). */
enum class AlertStrength { SOFT, MEDIUM, STRONG }

data class AppData(
    val settings: Settings = Settings(),
    val portions: Map<String, PortionState> = emptyMap(),
    val recitedDays: Set<Long> = emptySet(),
    /** Portion ids, most recent first. */
    val recent: List<String> = emptyList(),
)

/** Everything Itqan remembers, kept on the phone in SharedPreferences as JSON. */
class Store private constructor(private val prefs: SharedPreferences) {
    private val _data = MutableStateFlow(read())
    val data: StateFlow<AppData> = _data.asStateFlow()

    val current: AppData get() = _data.value

    @Synchronized
    fun update(transform: (AppData) -> AppData) {
        val next = transform(_data.value)
        _data.value = next
        write(next)
    }

    fun updateSettings(transform: (Settings) -> Settings) = update { it.copy(settings = transform(it.settings)) }

    fun portion(p: Passage): PortionState = current.portions[p.id] ?: PortionState(p)

    fun savePortion(state: PortionState, today: Long = today()) = update { d ->
        d.copy(
            portions = d.portions + (state.passage.id to state),
            recitedDays = d.recitedDays + today,
            recent = (listOf(state.passage.id) + d.recent.filter { it != state.passage.id }).take(12),
        )
    }

    private fun read(): AppData {
        val raw = prefs.getString(KEY, null) ?: return AppData()
        return runCatching { decode(JSONObject(raw)) }.getOrDefault(AppData())
    }

    private fun write(d: AppData) {
        prefs.edit().putString(KEY, encode(d).toString()).apply()
    }

    companion object {
        private const val KEY = "data.v1"
        @Volatile private var instance: Store? = null

        fun get(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(context.applicationContext.getSharedPreferences("itqan", Context.MODE_PRIVATE)).also { instance = it }
        }

        fun today(): Long = LocalDate.now().toEpochDay()

        fun encode(d: AppData): JSONObject = JSONObject().apply {
            val s = d.settings
            put("settings", JSONObject().apply {
                put("fontScale", s.fontScale.toDouble())
                put("reminderOn", s.reminderOn)
                put("reminderHour", s.reminderHour)
                put("reminderMinute", s.reminderMinute)
                put("telemetry", s.telemetry)
                put("autoUpdateCheck", s.autoUpdateCheck)
                put("lastUpdateCheck", s.lastUpdateCheck)
                putOpt("skippedVersion", s.skippedVersion)
                put("mistakeVibrate", s.mistakeVibrate)
                put("mistakeSound", s.mistakeSound)
                put("tajweedCheck", s.tajweedCheck)
                put("harakatCheck", s.harakatCheck)
                put("alertStrength", s.alertStrength.name)
                put("detectSpeed", s.detectSpeed.name)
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
        }

        fun decode(o: JSONObject): AppData {
            val s = o.optJSONObject("settings") ?: JSONObject()
            val settings = Settings(
                fontScale = s.optDouble("fontScale", 1.0).toFloat(),
                reminderOn = s.optBoolean("reminderOn", false),
                reminderHour = s.optInt("reminderHour", 6),
                reminderMinute = s.optInt("reminderMinute", 0),
                telemetry = s.optBoolean("telemetry", false),
                autoUpdateCheck = s.optBoolean("autoUpdateCheck", true),
                lastUpdateCheck = s.optLong("lastUpdateCheck", 0),
                skippedVersion = if (s.isNull("skippedVersion")) null else s.optString("skippedVersion"),
                mistakeVibrate = s.optBoolean("mistakeVibrate", true),
                mistakeSound = s.optBoolean("mistakeSound", true),
                tajweedCheck = s.optBoolean("tajweedCheck", false),
                harakatCheck = s.optBoolean("harakatCheck", false),
                alertStrength = AlertStrength.entries.firstOrNull { it.name == s.optString("alertStrength") } ?: AlertStrength.STRONG,
                detectSpeed = DetectSpeed.entries.firstOrNull { it.name == s.optString("detectSpeed") } ?: DetectSpeed.INSTANT,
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
            return AppData(settings, portions, days, recent)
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
}
