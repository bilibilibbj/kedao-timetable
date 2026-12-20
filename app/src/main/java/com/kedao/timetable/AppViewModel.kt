package com.kedao.timetable

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kedao.timetable.data.AgendaEvent
import com.kedao.timetable.data.AppSettings
import com.kedao.timetable.data.Course
import com.kedao.timetable.data.CourseDraft
import com.kedao.timetable.data.CourseSession
import com.kedao.timetable.data.DEFAULT_PERIOD_COUNT
import com.kedao.timetable.data.MAX_PERIOD_COUNT
import com.kedao.timetable.data.ParsedCourse
import com.kedao.timetable.data.ScheduleLogic
import com.kedao.timetable.data.StartupTab
import com.kedao.timetable.data.ThemeMode
import com.kedao.timetable.data.TimetableSnapshot
import com.kedao.timetable.data.TimetableStore
import com.kedao.timetable.data.defaultPeriods
import com.kedao.timetable.data.demoSnapshot
import com.kedao.timetable.data.isValid
import com.kedao.timetable.data.toCourse
import com.kedao.timetable.data.toDraft
import com.kedao.timetable.data.validateExamSchedule
import com.kedao.timetable.ai.AiCourseClient
import com.kedao.timetable.ocr.MlKitOcrEngine
import com.kedao.timetable.parser.AiCourseParser
import com.kedao.timetable.parser.ParseResult
import com.kedao.timetable.parser.RawTable
import com.kedao.timetable.parser.ScheduleParser
import com.kedao.timetable.parser.TextCourseParser
import com.kedao.timetable.notify.AgendaEventNotifier
import com.kedao.timetable.notify.CourseNotifier
import com.kedao.timetable.notify.ReminderScheduler
import com.kedao.timetable.update.ReleaseInfo
import com.kedao.timetable.update.UpdateChecker
import com.kedao.timetable.update.UpdateResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

enum class MainTab { TIMETABLE, TODAY, SETTINGS }

fun StartupTab.toMainTab(): MainTab = when (this) {
    StartupTab.TIMETABLE -> MainTab.TIMETABLE
    StartupTab.TODAY -> MainTab.TODAY
}

data class ReviewState(
    val candidates: List<ParsedCourse>,
    val checked: Set<Int>,
    val source: String,
    val warnings: List<String> = emptyList(),
    val overwrite: Boolean = false,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val store = TimetableStore(application)
    private var ocrEngine: MlKitOcrEngine? = null

    var courses by mutableStateOf(emptyList<Course>())
        private set
    var events by mutableStateOf(emptyList<AgendaEvent>())
        private set
    var settings by mutableStateOf(AppSettings())
        private set
    var today by mutableStateOf(LocalDate.now())
        private set
    var selectedTab by mutableStateOf(MainTab.TIMETABLE)
    var selectedWeekOverride by mutableStateOf<Int?>(null)
        private set
    var reviewState by mutableStateOf<ReviewState?>(null)
        private set
    var uiMessage by mutableStateOf<String?>(null)
        private set
    var mainNavigationRequest by mutableIntStateOf(0)
        private set
    /** Set only when the daily foreground check finds a newer version. */
    var autoUpdate by mutableStateOf<ReleaseInfo?>(null)
        private set
    /** Incremented when the auto-update prompt asks Settings to open its update flow. */
    var updateCheckRequest by mutableIntStateOf(0)
        private set
    private var dailyUpdateCheckRunning = false

    init {
        val snapshot = store.load()
        courses = snapshot.courses
        events = snapshot.events
        settings = snapshot.settings
        selectedTab = settings.startupTab.toMainTab()
        CourseNotifier.ensureChannel(application)
        ReminderScheduler.reschedule(application)
    }

    val currentWeek: Int
        get() = ScheduleLogic.currentWeek(settings.semesterStart, settings.totalWeeks, today)

    val selectedWeek: Int
        get() = (selectedWeekOverride ?: currentWeek).coerceIn(1, settings.totalWeeks.coerceAtLeast(1))

    val isInSemester: Boolean
        get() = ScheduleLogic.isInSemester(settings.semesterStart, settings.totalWeeks, today)

    fun refreshToday() {
        val now = LocalDate.now()
        if (now != today) today = now
    }

    fun goToWeek(week: Int) {
        val clamped = week.coerceIn(1, settings.totalWeeks.coerceAtLeast(1))
        selectedWeekOverride = if (clamped == currentWeek) null else clamped
    }

    fun goToCurrentWeek() {
        selectedWeekOverride = null
    }

    fun openTodayFromNotification() {
        selectedTab = MainTab.TODAY
        mainNavigationRequest += 1
    }

    /** Applies the configured page when the launcher activity is brought to front. */
    fun openStartupPage() {
        selectedTab = settings.startupTab.toMainTab()
        mainNavigationRequest += 1
    }

    private fun defaultGitcodeRepo(): String = if (
        BuildConfig.GITCODE_OWNER.isNotBlank() && BuildConfig.GITCODE_REPO.isNotBlank()
    ) {
        "${BuildConfig.GITCODE_OWNER}/${BuildConfig.GITCODE_REPO}"
    } else {
        ""
    }

    private fun defaultGithubRepo(): String = if (
        BuildConfig.GITHUB_OWNER.isNotBlank() && BuildConfig.GITHUB_REPO.isNotBlank()
    ) {
        "${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}"
    } else {
        ""
    }

    /**
     * Runs the update check at most once per local calendar day, when the app comes to
     * the foreground. No prompt is shown for up-to-date or failed checks; manual
     * "检查更新" in Settings remains available at any time. Only a newer version that
     * was actually found is exposed through [autoUpdate].
     */
    fun maybeCheckDailyUpdate() {
        val todayEpochDay = LocalDate.now().toEpochDay()
        if (dailyUpdateCheckRunning || !UpdateChecker.isDailyCheckDue(settings.lastUpdateCheckDay, todayEpochDay)) {
            return
        }
        settings = settings.copy(lastUpdateCheckDay = todayEpochDay)
        persist(reschedule = false)
        dailyUpdateCheckRunning = true
        val gitcodeRepo = settings.gitcodeRepo.trim().ifBlank { defaultGitcodeRepo() }
        val githubRepo = settings.githubRepo.trim().ifBlank { defaultGithubRepo() }
        viewModelScope.launch {
            try {
                val result = UpdateChecker.check(BuildConfig.VERSION_NAME, gitcodeRepo, githubRepo)
                if (result is UpdateResult.Available) {
                    autoUpdate = result.latest
                }
            } catch (_: Exception) {
                // A background check must never crash or interrupt the first open of the day.
            } finally {
                dailyUpdateCheckRunning = false
            }
        }
    }

    fun dismissAutoUpdatePrompt() {
        autoUpdate = null
    }

    /** The auto prompt's "去更新": go to Settings and open the regular update flow. */
    fun openUpdateFromAutoPrompt() {
        autoUpdate = null
        selectedTab = MainTab.SETTINGS
        updateCheckRequest += 1
        mainNavigationRequest += 1
    }

    fun consumeUpdateCheckRequest() {
        updateCheckRequest = 0
    }

    fun consumeMessage() {
        uiMessage = null
    }

    fun postMessage(message: String) {
        uiMessage = message
    }

    // ------------------------------------------------------------------
    // Course mutations
    // ------------------------------------------------------------------

    fun suggestColorIndex(): Int {
        if (courses.isEmpty()) return 0
        val counts = IntArray(com.kedao.timetable.data.COURSE_COLOR_COUNT)
        courses.forEach { counts[it.colorIndex.coerceIn(0, counts.lastIndex)]++ }
        return counts.indices.minByOrNull { counts[it] } ?: 0
    }

    fun newCourseDraft(): CourseDraft {
        val todayDay = today.dayOfWeek.value
        // When weekends are hidden on the timetable, start a new course on a weekday
        // so it is immediately visible after saving.
        val defaultDay = if (!settings.showWeekend && todayDay >= 6) 1 else todayDay
        return CourseDraft(
            dayOfWeek = defaultDay,
            startPeriod = 1,
            endPeriod = 2,
            weeks = (1..settings.totalWeeks).toSet(),
            colorIndex = suggestColorIndex(),
        )
    }

    fun upsertCourse(draft: CourseDraft): Boolean {
        if (!draft.isValid(MAX_PERIOD_COUNT)) return false
        ensurePeriodsCover(draft.endPeriod)
        if (!draft.isValid(settings.periods.size)) return false
        val course = draft.toCourse()
        val existing = courses.indexOfFirst { it.id == course.id }
        courses = if (existing >= 0) {
            courses.toMutableList().also { it[existing] = course }.sortedCourses()
        } else {
            (courses + course).sortedCourses()
        }
        persist(cancelActive = true)
        return true
    }

    /**
     * Updates only the exam schedule of an existing course. Blank date/time clears
     * the exam; otherwise the date/start/end must be valid. Course reminders are
     * unrelated, so no alarm reschedule is needed.
     */
    fun updateCourseExam(
        courseId: String,
        examDate: String,
        examStart: String,
        examEnd: String,
        examLocation: String,
    ): Boolean {
        val index = courses.indexOfFirst { it.id == courseId }
        if (index < 0) return false
        val date = examDate.trim()
        val start = examStart.trim()
        val end = examEnd.trim()
        val location = examLocation.trim()
        val clearing = date.isBlank() && start.isBlank() && end.isBlank() && location.isBlank()
        if (!clearing && validateExamSchedule(date, start, end) != null) return false
        val updated = courses[index].copy(
            examDate = date,
            examStart = start,
            examEnd = end,
            examLocation = location,
        )
        courses = courses.toMutableList().also { it[index] = updated }.sortedCourses()
        persist(reschedule = false)
        return true
    }

    fun deleteCourse(courseId: String) {
        courses = courses.filterNot { it.id == courseId }
        persist(cancelActive = true)
    }

    fun clearCourses() {
        courses = emptyList()
        selectedWeekOverride = null
        persist(cancelActive = true)
    }

    // ------------------------------------------------------------------
    // Manual agenda events (shown in 今日)
    // ------------------------------------------------------------------

    fun eventsOn(date: LocalDate): List<AgendaEvent> =
        events.filter { it.date == date }.sortedBy { it.start }

    fun eventsAfter(date: LocalDate): List<AgendaEvent> =
        events.filter { it.date > date }
            .sortedWith(compareBy<AgendaEvent> { it.date }.thenBy { it.start }.thenBy { it.title })

    fun upsertEvent(event: AgendaEvent): Boolean {
        val normalized = event.copy(
            title = event.title.trim(),
            location = event.location.trim(),
            note = event.note.trim(),
            colorIndex = event.colorIndex.coerceIn(0, com.kedao.timetable.data.COURSE_COLOR_COUNT - 1),
        )
        if (!normalized.isValid()) return false
        val existing = events.indexOfFirst { it.id == normalized.id }
        if (existing >= 0) AgendaEventNotifier.cancel(getApplication(), events[existing])
        events = if (existing >= 0) {
            events.toMutableList().also { it[existing] = normalized }.sortedEvents()
        } else {
            (events + normalized).sortedEvents()
        }
        persist()
        return true
    }

    fun deleteEvent(eventId: String) {
        events.firstOrNull { it.id == eventId }?.let {
            AgendaEventNotifier.cancel(getApplication(), it)
        }
        events = events.filterNot { it.id == eventId }
        persist()
    }

    fun loadDemo() {
        val snapshot = demoSnapshot(today)
        courses = snapshot.courses
        // AI credentials are local preferences, not part of the demo timetable.
        settings = snapshot.settings.copy(
            aiBaseUrl = settings.aiBaseUrl,
            aiModel = settings.aiModel,
            aiApiKey = settings.aiApiKey,
        )
        selectedWeekOverride = null
        selectedTab = MainTab.TIMETABLE
        AgendaEventNotifier.cancelAllActive(getApplication())
        persist(cancelActive = true)
        postMessage("已载入示例课表，可在设置中清空或继续修改")
    }

    // ------------------------------------------------------------------
    // Settings
    // ------------------------------------------------------------------

    fun setSemesterStart(date: LocalDate) {
        if (date == settings.semesterStart) return
        settings = settings.copy(semesterStart = date)
        selectedWeekOverride = null
        persist(cancelActive = true)
    }

    fun setTotalWeeks(weeks: Int) {
        val clamped = weeks.coerceIn(1, 40)
        if (clamped == settings.totalWeeks) return
        settings = settings.copy(totalWeeks = clamped)
        if (selectedWeekOverride != null && selectedWeekOverride!! > clamped) selectedWeekOverride = null
        persist(cancelActive = true)
    }

    fun setShowWeekend(show: Boolean) {
        settings = settings.copy(showWeekend = show)
        persist(reschedule = false)
    }

    fun setDynamicColor(enabled: Boolean) {
        settings = settings.copy(dynamicColor = enabled)
        persist(reschedule = false)
    }

    fun setThemeMode(mode: ThemeMode) {
        settings = settings.copy(themeMode = mode)
        persist(reschedule = false)
    }

    fun setStartupTab(tab: StartupTab) {
        if (settings.startupTab == tab) return
        settings = settings.copy(startupTab = tab)
        persist(reschedule = false)
    }

    fun setGithubRepo(repo: String) {
        val normalized = repo.trim()
        if (settings.githubRepo == normalized) return
        settings = settings.copy(githubRepo = normalized)
        persist(reschedule = false)
    }

    fun setGitcodeRepo(repo: String) {
        val normalized = repo.trim()
        if (settings.gitcodeRepo == normalized) return
        settings = settings.copy(gitcodeRepo = normalized)
        persist(reschedule = false)
    }

    fun setRemindersEnabled(enabled: Boolean) {
        if (!enabled) AgendaEventNotifier.cancelAllActive(getApplication())
        settings = settings.copy(remindersEnabled = enabled)
        persist(cancelActive = true)
    }

    fun setReminderMinutes(minutes: Int) {
        AgendaEventNotifier.cancelAllActive(getApplication())
        settings = settings.copy(reminderMinutes = minutes.coerceIn(1, 120))
        persist(cancelActive = true)
    }

    fun setLiveUpdatesEnabled(enabled: Boolean) {
        settings = settings.copy(liveUpdatesEnabled = enabled)
        persist(cancelActive = true)
    }

    fun setBackgroundGuardEnabled(enabled: Boolean) {
        settings = settings.copy(backgroundGuardEnabled = enabled)
        persist(cancelActive = false)
    }

    fun updatePeriod(index: Int, start: java.time.LocalTime, end: java.time.LocalTime) {
        if (index !in settings.periods.indices || start >= end) return
        val periods = settings.periods.toMutableList()
        periods[index] = periods[index].copy(start = start, end = end)
        settings = settings.copy(periods = periods)
        persist(cancelActive = true)
    }

    fun resetPeriods() {
        val count = maxOf(DEFAULT_PERIOD_COUNT, maxUsedPeriod()).coerceAtMost(MAX_PERIOD_COUNT)
        settings = settings.copy(periods = defaultPeriods(count))
        persist(cancelActive = true)
    }

    /**
     * Changes the total number of periods while keeping classes attached to their
     * period numbers. Reducing below a period used by a course is rejected so no
     * course can become invisible or silently truncated.
     */
    fun setPeriodCount(count: Int): Boolean {
        val desired = count.coerceIn(1, MAX_PERIOD_COUNT)
        if (desired < maxUsedPeriod()) return false
        val current = settings.periods
        if (desired == current.size) return true
        val updated = if (desired > current.size) {
            current + defaultPeriods(desired).drop(current.size)
        } else {
            current.take(desired)
        }
        if (updated == current) return true
        settings = settings.copy(periods = updated)
        persist(cancelActive = true)
        return true
    }

    fun setLastEduUrl(url: String) {
        if (url == settings.lastEduUrl) return
        settings = settings.copy(lastEduUrl = url)
        persist(reschedule = false)
    }

    fun setAiBaseUrl(url: String) {
        val value = url.trim()
        if (value == settings.aiBaseUrl) return
        settings = settings.copy(aiBaseUrl = value)
        persist(reschedule = false)
    }

    fun setAiModel(model: String) {
        val value = model.trim()
        if (value == settings.aiModel) return
        settings = settings.copy(aiModel = value)
        persist(reschedule = false)
    }

    fun setAiApiKey(apiKey: String) {
        val value = apiKey.trim()
        if (value == settings.aiApiKey) return
        settings = settings.copy(aiApiKey = value)
        persist(reschedule = false)
    }

    fun isAiConfigured(): Boolean {
        if (settings.aiBaseUrl.isBlank() || settings.aiModel.isBlank() || settings.aiApiKey.isBlank()) return false
        return runCatching { AiCourseParser.endpointFor(settings.aiBaseUrl) }.isSuccess
    }

    fun sendTestNotification(): Boolean {
        return CourseNotifier.showTest(
            context = getApplication(),
            liveUpdatesEnabled = settings.liveUpdatesEnabled,
        )
    }

    // ------------------------------------------------------------------
    // Import review
    // ------------------------------------------------------------------

    fun parseWebTables(tables: List<RawTable>): ParseResult =
        ScheduleParser.parseTables(tables, settings.totalWeeks, settings.periods)

    fun beginReview(result: ParseResult, source: String): Boolean {
        val candidates = result.courses
        if (candidates.isEmpty()) return false
        if (ensurePeriodsCover(candidates.maxOfOrNull { it.endPeriod } ?: 0)) {
            persist(cancelActive = false)
        }
        reviewState = ReviewState(
            candidates = candidates,
            checked = candidates.indices.toSet(),
            source = source,
            warnings = result.warnings,
            overwrite = false,
        )
        return true
    }

    fun setReviewOverwrite(overwrite: Boolean) {
        reviewState = reviewState?.copy(overwrite = overwrite)
    }

    fun toggleReviewChecked(index: Int) {
        val state = reviewState ?: return
        if (index !in state.candidates.indices) return
        val checked = state.checked.toMutableSet()
        if (!checked.add(index)) checked.remove(index)
        reviewState = state.copy(checked = checked)
    }

    fun setAllReviewChecked(checked: Boolean) {
        val state = reviewState ?: return
        reviewState = state.copy(checked = if (checked) state.candidates.indices.toSet() else emptySet())
    }

    fun updateReviewCandidate(index: Int, draft: CourseDraft) {
        val state = reviewState ?: return
        if (index !in state.candidates.indices || !draft.isValid(MAX_PERIOD_COUNT)) return
        if (ensurePeriodsCover(draft.endPeriod)) {
            persist(cancelActive = false)
        }
        val old = state.candidates[index]
        val replacement = ParsedCourse(
            name = draft.name.trim(),
            teacher = draft.teacher.trim(),
            location = draft.location.trim(),
            dayOfWeek = draft.dayOfWeek,
            startPeriod = draft.startPeriod,
            endPeriod = draft.endPeriod,
            weeks = draft.weeks.toSortedSet(),
            colorIndex = draft.colorIndex,
            note = draft.note.trim(),
            warnings = emptyList(),
        )
        val candidates = state.candidates.toMutableList()
        candidates[index] = replacement
        val missingWeeks = candidates.count { it.warnings.contains(TextCourseParser.WARNING_MISSING_WEEKS) }
        val refreshedWarnings = state.warnings
            .filterNot { it.contains("未识别到周次，已按全学期处理") }
            .toMutableList()
        if (missingWeeks > 0) {
            refreshedWarnings += ScheduleParser.WARNING_SUMMARY_MISSING_WEEKS.format(missingWeeks)
        }
        reviewState = state.copy(
            candidates = candidates,
            warnings = refreshedWarnings,
        )
    }

    fun removeReviewCandidate(index: Int) {
        val state = reviewState ?: return
        if (index !in state.candidates.indices) return
        val candidates = state.candidates.toMutableList().also { it.removeAt(index) }
        val checked = state.checked
            .filter { it != index }
            .map { if (it > index) it - 1 else it }
            .toSet()
        reviewState = state.copy(candidates = candidates, checked = checked)
    }

    /** Commits candidates and returns how many were imported (0 if nothing was selected). */
    fun commitReview(): Int {
        val state = reviewState ?: return 0
        val selected = state.candidates.filterIndexed { index, course ->
            index in state.checked && course.name.isNotBlank() && course.weeks.isNotEmpty() &&
                course.dayOfWeek in 1..7 && course.startPeriod in 1..MAX_PERIOD_COUNT &&
                course.endPeriod in course.startPeriod..MAX_PERIOD_COUNT
        }
        if (selected.isEmpty()) return 0
        ensurePeriodsCover(selected.maxOf { it.endPeriod })

        val resultCourses: List<Course> = if (state.overwrite || courses.isEmpty()) {
            selected.map { it.toCourse() }
        } else {
            val merged = courses.toMutableList()
            for (candidate in selected) {
                val existingIndex = merged.indexOfFirst { existing ->
                    existing.name.trim() == candidate.name.trim() &&
                        existing.teacher.trim() == candidate.teacher.trim() &&
                        existing.dayOfWeek == candidate.dayOfWeek &&
                        existing.startPeriod == candidate.startPeriod &&
                        existing.endPeriod == candidate.endPeriod
                }
                if (existingIndex >= 0) {
                    val existing = merged[existingIndex]
                    merged[existingIndex] = existing.copy(
                        weeks = (existing.weeks + candidate.weeks).toSortedSet(),
                        location = existing.location.ifBlank { candidate.location },
                        note = existing.note.ifBlank { candidate.note },
                    )
                } else {
                    merged += candidate.toCourse()
                }
            }
            merged
        }

        courses = resultCourses.sortedCourses()
        reviewState = null
        selectedWeekOverride = null
        selectedTab = MainTab.TIMETABLE
        persist(cancelActive = true)
        postMessage("已导入 ${selected.size} 门课程")
        return selected.size
    }

    // ------------------------------------------------------------------
    // OCR
    // ------------------------------------------------------------------

    suspend fun recognizeImage(bitmap: Bitmap): ParseResult {
        val engine = ocrEngine ?: MlKitOcrEngine().also { ocrEngine = it }
        val prepared = prepareForOcr(bitmap)
        try {
            val page = engine.recognize(prepared)
            return withContext(Dispatchers.Default) {
                ScheduleParser.parseOcr(page, settings.totalWeeks, settings.periods)
            }
        } finally {
            if (prepared !== bitmap) prepared.recycle()
        }
    }

    suspend fun recognizeImageWithAi(bitmap: Bitmap): ParseResult {
        if (!isAiConfigured()) {
            throw IllegalStateException("AI 识别尚未配置，请先在 设置 → AI 识别 中填写服务商地址、模型和 API Key。")
        }
        return AiCourseClient.recognize(settings, bitmap)
    }

    /**
     * Low-resolution screenshots are the main cause of dropped Chinese characters in
     * OCR. Upscale modest images (at most 2x, longest side ~2200px) before recognition;
     * this costs a little memory but substantially improves small timetable text.
     */
    private fun prepareForOcr(bitmap: Bitmap): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= 0 || longest >= 2200) return bitmap
        val scale = minOf(2200f / longest, 2f)
        if (scale <= 1.05f) return bitmap
        return runCatching {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        }.getOrDefault(bitmap)
    }

    // ------------------------------------------------------------------

    private fun persist(reschedule: Boolean = true, cancelActive: Boolean = false) {
        store.save(TimetableSnapshot(courses = courses, settings = settings, events = events))
        if (reschedule) {
            ReminderScheduler.reschedule(getApplication(), cancelActive)
        }
    }

    private fun List<Course>.sortedCourses(): List<Course> =
        sortedWith(compareBy<Course> { it.dayOfWeek }.thenBy { it.startPeriod }.thenBy { it.name })

    private fun List<AgendaEvent>.sortedEvents(): List<AgendaEvent> =
        sortedWith(compareBy<AgendaEvent> { it.date }.thenBy { it.start }.thenBy { it.title })

    private fun maxUsedPeriod(): Int = courses.maxOfOrNull { it.endPeriod } ?: 0

    /**
     * Extends the configured period list (preserving existing custom times) until it
     * covers [required]. Returns true when the list grew.
     */
    private fun ensurePeriodsCover(required: Int): Boolean {
        val target = required.coerceIn(1, MAX_PERIOD_COUNT)
        if (target <= settings.periods.size) return false
        val expanded = settings.periods + defaultPeriods(target).drop(settings.periods.size)
        settings = settings.copy(periods = expanded)
        return true
    }

    fun sessionsFor(date: LocalDate): List<CourseSession> =
        ScheduleLogic.sessionsOn(courses, settings, date)

    override fun onCleared() {
        ocrEngine?.close()
        super.onCleared()
    }
}
