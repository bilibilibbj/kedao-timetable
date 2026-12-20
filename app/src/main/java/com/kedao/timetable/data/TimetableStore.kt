package com.kedao.timetable.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

class TimetableStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("kedao_state", Context.MODE_PRIVATE)

    @Synchronized
    fun load(): TimetableSnapshot {
        val raw = prefs.getString(KEY_STATE, null) ?: return TimetableSnapshot()
        return runCatching { decode(raw) }.getOrElse { TimetableSnapshot() }
    }

    @Synchronized
    fun save(snapshot: TimetableSnapshot) {
        prefs.edit().putString(KEY_STATE, encode(snapshot)).apply()
    }

    @Synchronized
    fun clear() {
        prefs.edit().remove(KEY_STATE).apply()
    }

    private fun encode(snapshot: TimetableSnapshot): String {
        val root = JSONObject()
        root.put("version", 2)
        root.put("courses", JSONArray().apply {
            snapshot.courses.forEach { course ->
                put(JSONObject().apply {
                    put("id", course.id)
                    put("name", course.name)
                    put("teacher", course.teacher)
                    put("location", course.location)
                    put("dayOfWeek", course.dayOfWeek)
                    put("startPeriod", course.startPeriod)
                    put("endPeriod", course.endPeriod)
                    put("weeks", JSONArray(course.weeks.sorted()))
                    put("colorIndex", course.colorIndex)
                    put("note", course.note)
                    put("examDate", course.examDate)
                    put("examStart", course.examStart)
                    put("examEnd", course.examEnd)
                    put("examLocation", course.examLocation)
                })
            }
        })
        root.put("events", JSONArray().apply {
            snapshot.events.forEach { event ->
                put(JSONObject().apply {
                    put("id", event.id)
                    put("title", event.title)
                    put("date", event.date.toString())
                    put("start", event.start.toString())
                    put("end", event.end.toString())
                    put("location", event.location)
                    put("note", event.note)
                    put("colorIndex", event.colorIndex)
                })
            }
        })
        val settings = snapshot.settings
        root.put("settings", JSONObject().apply {
            put("semesterStart", settings.semesterStart.toString())
            put("totalWeeks", settings.totalWeeks)
            put("showWeekend", settings.showWeekend)
            put("dynamicColor", settings.dynamicColor)
            put("themeMode", settings.themeMode.name)
            put("startupTab", settings.startupTab.name)
            put("gitcodeRepo", settings.gitcodeRepo)
            put("githubRepo", settings.githubRepo)
            put("lastUpdateCheckDay", settings.lastUpdateCheckDay)
            put("remindersEnabled", settings.remindersEnabled)
            put("reminderMinutes", settings.reminderMinutes)
            put("liveUpdatesEnabled", settings.liveUpdatesEnabled)
            put("backgroundGuardEnabled", settings.backgroundGuardEnabled)
            put("lastEduUrl", settings.lastEduUrl)
            put("aiBaseUrl", settings.aiBaseUrl)
            put("aiModel", settings.aiModel)
            put("aiApiKey", settings.aiApiKey)
            put("periods", JSONArray().apply {
                settings.periods.forEach { period ->
                    put(JSONObject().apply {
                        put("start", period.start.toString())
                        put("end", period.end.toString())
                    })
                }
            })
        })
        return root.toString()
    }

    private fun decode(raw: String): TimetableSnapshot {
        val root = JSONObject(raw)
        val courses = mutableListOf<Course>()
        root.optJSONArray("courses")?.let { array ->
            for (i in 0 until array.length()) {
                val json = array.optJSONObject(i) ?: continue
                val weeks = buildSet {
                    json.optJSONArray("weeks")?.let { weekArray ->
                        for (j in 0 until weekArray.length()) add(weekArray.optInt(j))
                    }
                }.filter { it in 1..60 }.toSet()
                val day = json.optInt("dayOfWeek", 1)
                val start = json.optInt("startPeriod", 1).coerceIn(1, MAX_PERIOD_COUNT)
                val end = json.optInt("endPeriod", start).coerceIn(start, MAX_PERIOD_COUNT)
                val name = json.optString("name").trim()
                if (name.isEmpty() || day !in 1..7 || weeks.isEmpty()) continue
                courses += Course(
                    id = json.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                    name = name,
                    teacher = json.optString("teacher"),
                    location = json.optString("location"),
                    dayOfWeek = day,
                    startPeriod = start,
                    endPeriod = end,
                    weeks = weeks,
                    colorIndex = json.optInt("colorIndex", autoColorIndex(name)).coerceIn(0, COURSE_COLOR_COUNT - 1),
                    note = json.optString("note"),
                    examDate = json.optString("examDate"),
                    examStart = json.optString("examStart"),
                    examEnd = json.optString("examEnd"),
                    examLocation = json.optString("examLocation"),
                )
            }
        }
        val events = mutableListOf<AgendaEvent>()
        root.optJSONArray("events")?.let { array ->
            for (i in 0 until array.length()) {
                val json = array.optJSONObject(i) ?: continue
                val title = json.optString("title").trim()
                val date = runCatching { LocalDate.parse(json.optString("date")) }.getOrNull() ?: continue
                val start = runCatching { LocalTime.parse(json.optString("start")) }.getOrNull() ?: continue
                val end = runCatching { LocalTime.parse(json.optString("end")) }.getOrNull() ?: continue
                if (title.isEmpty() || end <= start) continue
                events += AgendaEvent(
                    id = json.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                    title = title,
                    date = date,
                    start = start,
                    end = end,
                    location = json.optString("location").trim(),
                    note = json.optString("note").trim(),
                    colorIndex = json.optInt("colorIndex", autoColorIndex(title)).coerceIn(0, COURSE_COLOR_COUNT - 1),
                )
            }
        }
        val defaults = AppSettings()
        val json = root.optJSONObject("settings")
        val settings = if (json == null) {
            defaults
        } else {
            val periods = mutableListOf<PeriodTime>()
            json.optJSONArray("periods")?.let { array ->
                for (i in 0 until array.length()) {
                    val p = array.optJSONObject(i) ?: continue
                    val start = runCatching { LocalTime.parse(p.optString("start")) }.getOrNull() ?: continue
                    val end = runCatching { LocalTime.parse(p.optString("end")) }.getOrNull() ?: continue
                    periods += PeriodTime(start, end)
                }
            }
            val requiredPeriods = courses.maxOfOrNull { it.endPeriod } ?: 0
            val resolvedPeriods = when {
                periods.isEmpty() -> defaultPeriods(
                    maxOf(DEFAULT_PERIOD_COUNT, requiredPeriods).coerceAtMost(MAX_PERIOD_COUNT)
                )
                periods.size > MAX_PERIOD_COUNT -> periods.take(MAX_PERIOD_COUNT)
                periods == legacyDefaultPeriods() -> defaultPeriods(
                    maxOf(DEFAULT_PERIOD_COUNT, requiredPeriods).coerceAtMost(MAX_PERIOD_COUNT)
                )
                periods.size < requiredPeriods -> periods + defaultPeriods(requiredPeriods).drop(periods.size)
                else -> periods
            }
            AppSettings(
                semesterStart = runCatching { LocalDate.parse(json.optString("semesterStart")) }
                    .getOrElse { defaults.semesterStart },
                totalWeeks = json.optInt("totalWeeks", defaults.totalWeeks).coerceIn(1, 40),
                showWeekend = json.optBoolean("showWeekend", defaults.showWeekend),
                dynamicColor = json.optBoolean("dynamicColor", defaults.dynamicColor),
                themeMode = runCatching { ThemeMode.valueOf(json.optString("themeMode", defaults.themeMode.name)) }
                    .getOrElse { defaults.themeMode },
                startupTab = runCatching { StartupTab.valueOf(json.optString("startupTab", defaults.startupTab.name)) }
                    .getOrElse { defaults.startupTab },
                gitcodeRepo = json.optString("gitcodeRepo", defaults.gitcodeRepo),
                githubRepo = json.optString("githubRepo", defaults.githubRepo),
                lastUpdateCheckDay = json.optLong("lastUpdateCheckDay", defaults.lastUpdateCheckDay),
                remindersEnabled = json.optBoolean("remindersEnabled", defaults.remindersEnabled),
                reminderMinutes = json.optInt("reminderMinutes", defaults.reminderMinutes).coerceIn(1, 120),
                liveUpdatesEnabled = json.optBoolean("liveUpdatesEnabled", defaults.liveUpdatesEnabled),
                backgroundGuardEnabled = json.optBoolean("backgroundGuardEnabled", defaults.backgroundGuardEnabled),
                periods = resolvedPeriods,
                lastEduUrl = json.optString("lastEduUrl", ""),
                aiBaseUrl = json.optString("aiBaseUrl", ""),
                aiModel = json.optString("aiModel", ""),
                aiApiKey = json.optString("aiApiKey", ""),
            )
        }
        return TimetableSnapshot(
            courses = courses.sortedWith(compareBy<Course> { it.dayOfWeek }.thenBy { it.startPeriod }.thenBy { it.name }),
            settings = settings,
            events = events.sortedWith(
                compareBy<AgendaEvent> { it.date }.thenBy { it.start }.thenBy { it.title }
            ),
        )
    }

    private companion object {
        const val KEY_STATE = "state_v1"
    }
}
