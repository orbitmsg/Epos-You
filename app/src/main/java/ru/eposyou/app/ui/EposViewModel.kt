package ru.eposyou.app.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.eposyou.app.data.local.AppPreferences
import ru.eposyou.app.data.local.FontChoice
import ru.eposyou.app.data.local.SessionStore
import ru.eposyou.app.data.local.ThemeMode
import ru.eposyou.app.data.local.UserSession
import ru.eposyou.app.data.model.DiaryMarkModel
import ru.eposyou.app.data.model.HomeworkResponseItem
import ru.eposyou.app.data.model.ProgressSubject
import ru.eposyou.app.data.model.PtpitGroup
import ru.eposyou.app.data.model.PtpitLesson
import ru.eposyou.app.data.model.ScheduleItem
import ru.eposyou.app.data.remote.EposApiException
import ru.eposyou.app.data.remote.EposClient
import ru.eposyou.app.data.remote.PtpitClient
import ru.eposyou.app.notifications.MarksNotifier
import ru.eposyou.app.util.FioFormatter
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

sealed interface AuthState {
    data object LoggedOut : AuthState
    data object GosuslugiWebView : AuthState
    data object ExchangingCode : AuthState
    data class Authenticated(val session: UserSession) : AuthState
}

private fun initialScheduleDay(today: LocalDate = LocalDate.now()): LocalDate =
    if (today.dayOfWeek == DayOfWeek.SUNDAY) today.plusDays(1) else today

data class NotificationTarget(
    val subjectName: String,
    val dateStr: String?
)

data class DiaryUiState(
    val authState: AuthState = AuthState.LoggedOut,
    val preferences: AppPreferences = AppPreferences(),
    val selectedDay: LocalDate = initialScheduleDay(),
    val selectedWeekStart: LocalDate = selectedDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
    val schedule: List<ScheduleItem> = emptyList(),
    val progress: List<ProgressSubject> = emptyList(),
    val weekMarks: List<DiaryMarkModel> = emptyList(),
    val homeworks: List<HomeworkResponseItem> = emptyList(),
    val ptpitGroups: List<PtpitGroup> = emptyList(),
    val ptpitLessons: List<PtpitLesson> = emptyList(),
    val pendingNotificationTarget: NotificationTarget? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class EposViewModel(application: Application) : AndroidViewModel(application) {
    private val store = SessionStore(application)
    private val client = EposClient()
    private val ptpitClient = PtpitClient()
    private val isoDate = DateTimeFormatter.ISO_LOCAL_DATE
    private val ruDate = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    private val _uiState = MutableStateFlow(
        DiaryUiState(
            authState = store.loadSession()?.let { AuthState.Authenticated(it) } ?: AuthState.LoggedOut,
            preferences = store.loadPreferences()
        )
    )
    val uiState: StateFlow<DiaryUiState> = _uiState.asStateFlow()

    init {
        if (_uiState.value.authState is AuthState.Authenticated) {
            refreshAll()
        }
        viewModelScope.launch {
            while (isActive) {
                delay(2 * 60 * 1000L)
                val auth = _uiState.value.authState as? AuthState.Authenticated ?: continue
                runCatching {
                    val prog = withSessionRefresh(auth.session) { s ->
                        client.fetchProgress(s.eposCookie, s.studentProfileId, s.academicYearId)
                    }
                    MarksNotifier.checkAndNotifyNewMarks(getApplication(), store, prog)
                    _uiState.update { it.copy(progress = prog) }
                }
            }
        }
    }

    fun openLessonFromNotification(subjectName: String, dateStr: String?) {
        val parsedDay = parseMarkDate(dateStr)
        if (parsedDay != null && parsedDay.dayOfWeek != DayOfWeek.SUNDAY) {
            val newWeekStart = parsedDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val weekChanged = newWeekStart != _uiState.value.selectedWeekStart
            _uiState.update {
                it.copy(
                    selectedDay = parsedDay,
                    selectedWeekStart = newWeekStart,
                    pendingNotificationTarget = NotificationTarget(subjectName, dateStr)
                )
            }
            if (weekChanged) {
                refreshWeekScheduleOnly()
            }
        } else {
            _uiState.update {
                it.copy(pendingNotificationTarget = NotificationTarget(subjectName, dateStr))
            }
        }
    }

    fun clearNotificationTarget() {
        _uiState.update { it.copy(pendingNotificationTarget = null) }
    }

    private fun parseMarkDate(dateStr: String?): LocalDate? {
        val raw = dateStr?.trim()?.take(10) ?: return null
        return runCatching { LocalDate.parse(raw, isoDate) }.getOrNull()
            ?: runCatching { LocalDate.parse(raw, ruDate) }.getOrNull()
    }

    fun startGosuslugiLogin() {
        _uiState.update { it.copy(authState = AuthState.GosuslugiWebView, errorMessage = null) }
    }

    fun cancelLogin() {
        _uiState.update { it.copy(authState = AuthState.LoggedOut, errorMessage = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun onEposTokenReceived(token: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(authState = AuthState.ExchangingCode, errorMessage = null) }
            runCatching {
                val auth = client.authenticateWithToken(token)
                val aclUser = client.fetchAclUser(auth.cookie, auth.profileId)
                val students = client.fetchStudents(auth.cookie, auth.profileId)
                val student = students.firstOrNull()
                    ?: throw IllegalStateException("Данные ученика не найдены для этого аккаунта")

                val fioFull = listOfNotNull(
                    aclUser?.lastName?.trim()?.takeIf(String::isNotEmpty),
                    aclUser?.firstName?.trim()?.takeIf(String::isNotEmpty),
                    aclUser?.middleName?.trim()?.takeIf(String::isNotEmpty)
                ).joinToString(" ").ifBlank {
                    student.userName.trim()
                }
                val fioShort = FioFormatter.format(
                    aclUser?.lastName,
                    aclUser?.firstName,
                    aclUser?.middleName
                ).ifBlank {
                    FioFormatter.formatFromFullName(student.userName)
                }.ifBlank {
                    FioFormatter.formatFromFullName(student.shortName)
                }

                val matchedProfile = aclUser?.profiles?.firstOrNull { it.id == auth.profileId }
                    ?: aclUser?.profiles?.firstOrNull()
                val schoolName = matchedProfile?.school?.shortName
                    ?: matchedProfile?.school?.name
                    ?: ""
                val className = student.classUnit?.name.orEmpty()
                val groupIdsCsv = student.groups.map { it.id }.distinct().joinToString(",")
                val periodSchedules = client.fetchPeriodSchedules(auth.cookie, student.id)
                val academicYearId = periodSchedules.firstOrNull { it.academicYearId != null }?.academicYearId

                val session = UserSession(
                    authenticationToken = auth.refreshToken,
                    eposCookie = auth.cookie,
                    userId = aclUser?.id ?: student.userId.toLong(),
                    profileId = if (auth.profileId != 0L) auth.profileId else student.userId.toLong(),
                    studentProfileId = student.id,
                    fioShort = fioShort,
                    fioFull = fioFull,
                    schoolName = schoolName,
                    className = className,
                    groupIdsCsv = groupIdsCsv,
                    academicYearId = academicYearId,
                    profiles = aclUser?.profiles.orEmpty()
                )
                store.saveSession(session)
                _uiState.update { it.copy(authState = AuthState.Authenticated(session), errorMessage = null) }
                refreshAll()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        authState = AuthState.LoggedOut,
                        errorMessage = err.message ?: "Не удалось войти через Госуслуги"
                    )
                }
            }
        }
    }

    fun refreshAll() {
        val auth = _uiState.value.authState as? AuthState.Authenticated ?: return
        val weekStart = _uiState.value.selectedWeekStart
        val weekEnd = weekStart.plusDays(6)

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val activeSession = runCatching {
                ensureSessionMetadata(auth.session)
            }.getOrElse { auth.session }

            supervisorScope {
                val scheduleDef = async {
                    runCatching {
                        withSessionRefresh(activeSession) { s ->
                            client.fetchSchedule(
                                s.eposCookie,
                                s.studentProfileId,
                                weekStart.format(isoDate),
                                weekEnd.format(isoDate),
                                s.groupIdsCsv
                            )
                        }
                    }
                }
                val progressDef = async {
                    runCatching {
                        withSessionRefresh(activeSession) { s ->
                            client.fetchProgress(s.eposCookie, s.studentProfileId, s.academicYearId)
                        }
                    }
                }
                val homeworkDef = async {
                    runCatching {
                        withSessionRefresh(activeSession) { s ->
                            client.fetchHomeworks(
                                s.eposCookie,
                                s.studentProfileId,
                                weekStart.minusDays(7).format(ruDate),
                                weekEnd.plusDays(14).format(ruDate)
                            )
                        }
                    }
                }
                val ptpitDef = async {
                    runCatching {
                        fetchPtpitForWeek(activeSession, weekStart.format(isoDate))
                    }
                }
                val weekMarksDef = async {
                    runCatching {
                        withSessionRefresh(activeSession) { s ->
                            client.fetchMarksByStudent(
                                s.eposCookie,
                                s.studentProfileId,
                                weekStart.format(ruDate),
                                weekEnd.format(ruDate)
                            )
                        }
                    }
                }

                val schedRes = scheduleDef.await()
                val progRes = progressDef.await()
                val hwRes = homeworkDef.await()
                val ptpitRes = ptpitDef.await().getOrNull()
                val weekMarksRes = weekMarksDef.await().getOrNull()

                progRes.getOrNull()?.let { prog ->
                    MarksNotifier.checkAndNotifyNewMarks(getApplication(), store, prog)
                }

                val firstFailure = listOfNotNull(
                    progRes.exceptionOrNull(),
                    hwRes.exceptionOrNull(),
                    schedRes.exceptionOrNull()
                ).firstOrNull()

                _uiState.update { cur ->
                    val stillAuth = cur.authState is AuthState.Authenticated
                    cur.copy(
                        schedule = schedRes.getOrElse { cur.schedule },
                        progress = progRes.getOrElse { cur.progress },
                        weekMarks = weekMarksRes ?: cur.weekMarks,
                        homeworks = hwRes.getOrElse { cur.homeworks },
                        ptpitLessons = ptpitRes ?: cur.ptpitLessons,
                        isLoading = false,
                        errorMessage = if (stillAuth) {
                            firstFailure?.message ?: cur.errorMessage
                        } else {
                            cur.errorMessage
                        }
                    )
                }
            }
        }
    }

    private suspend fun ensureSessionMetadata(session: UserSession): UserSession {
        if (session.groupIdsCsv.isNotBlank() && session.academicYearId != null && session.fioFull.isNotBlank()) {
            return session
        }
        return withSessionRefresh(session) { s ->
            var groupIds = s.groupIdsCsv
            var fioFull = s.fioFull
            var className = s.className
            if (groupIds.isBlank() || fioFull.isBlank() || className.isBlank()) {
                val students = client.fetchStudents(s.eposCookie, s.profileId)
                val student = students.firstOrNull { it.id == s.studentProfileId } ?: students.firstOrNull()
                if (student != null) {
                    if (groupIds.isBlank()) {
                        groupIds = student.groups.map { it.id }.distinct().joinToString(",")
                    }
                    if (fioFull.isBlank()) {
                        fioFull = student.userName.trim()
                    }
                    if (className.isBlank()) {
                        className = student.classUnit?.name.orEmpty()
                    }
                }
            }
            var yearId = s.academicYearId
            if (yearId == null) {
                yearId = client.fetchPeriodSchedules(s.eposCookie, s.studentProfileId)
                    .firstOrNull { it.academicYearId != null }?.academicYearId
            }
            val updated = s.copy(
                groupIdsCsv = groupIds,
                academicYearId = yearId,
                fioFull = fioFull,
                className = className
            )
            store.saveSession(updated)
            _uiState.update { it.copy(authState = AuthState.Authenticated(updated)) }
            updated
        }
    }

    fun selectDay(day: LocalDate) {
        val newWeekStart = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekChanged = newWeekStart != _uiState.value.selectedWeekStart
        _uiState.update { it.copy(selectedDay = day, selectedWeekStart = newWeekStart) }
        if (weekChanged) {
            refreshWeekScheduleOnly()
        }
    }

    fun shiftWeek(deltaWeeks: Long) {
        val newStart = _uiState.value.selectedWeekStart.plusWeeks(deltaWeeks)
        _uiState.update { it.copy(selectedWeekStart = newStart, selectedDay = newStart) }
        refreshWeekScheduleOnly()
    }

    private fun refreshWeekScheduleOnly() {
        val auth = _uiState.value.authState as? AuthState.Authenticated ?: return
        val weekStart = _uiState.value.selectedWeekStart
        val weekEnd = weekStart.plusDays(6)
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            supervisorScope {
                val schedDef = async {
                    runCatching {
                        withSessionRefresh(auth.session) { session ->
                            client.fetchSchedule(
                                session.eposCookie,
                                session.studentProfileId,
                                weekStart.format(isoDate),
                                weekEnd.format(isoDate),
                                session.groupIdsCsv
                            )
                        }
                    }
                }
                val ptpitDef = async {
                    runCatching { fetchPtpitForWeek(auth.session, weekStart.format(isoDate)) }
                }
                val weekMarksDef = async {
                    runCatching {
                        withSessionRefresh(auth.session) { session ->
                            client.fetchMarksByStudent(
                                session.eposCookie,
                                session.studentProfileId,
                                weekStart.format(ruDate),
                                weekEnd.format(ruDate)
                            )
                        }
                    }
                }

                val schedRes = schedDef.await()
                val ptpitRes = ptpitDef.await().getOrNull()
                val weekMarksRes = weekMarksDef.await().getOrNull()

                _uiState.update { cur ->
                    cur.copy(
                        schedule = schedRes.getOrElse { cur.schedule },
                        weekMarks = weekMarksRes ?: cur.weekMarks,
                        ptpitLessons = ptpitRes ?: cur.ptpitLessons,
                        isLoading = false,
                        errorMessage = null
                    )
                }
            }
        }
    }

    private suspend fun fetchPtpitForWeek(session: UserSession, weekStartIso: String): List<PtpitLesson> {
        var groups = _uiState.value.ptpitGroups
        if (groups.isEmpty()) {
            groups = ptpitClient.fetchGroups()
            if (groups.isNotEmpty()) {
                _uiState.update { it.copy(ptpitGroups = groups) }
            }
        }

        var groupId = _uiState.value.preferences.ptpitGroupId
        if (groupId == null && groups.isNotEmpty() && session.className.isNotBlank()) {
            val targetNorm = normalizeGroupName(session.className)
            val matched = findBestPtpitGroup(groups, targetNorm)
            if (matched != null) {
                groupId = matched.id
                val updatedPrefs = _uiState.value.preferences.copy(
                    ptpitGroupId = matched.id,
                    ptpitGroupName = matched.name
                )
                store.savePreferences(updatedPrefs)
                _uiState.update { it.copy(preferences = updatedPrefs) }
            }
        }

        var lessons = if (groupId != null) {
            ptpitClient.fetchTimetable(groupId, weekStartIso)
        } else {
            emptyList()
        }
        if (lessons.isEmpty() && groups.isNotEmpty() && session.className.isNotBlank()) {
            val best = findBestPtpitGroup(groups, normalizeGroupName(session.className))
            if (best != null && best.id != groupId) {
                val bestLessons = ptpitClient.fetchTimetable(best.id, weekStartIso)
                if (bestLessons.isNotEmpty()) {
                    groupId = best.id
                    lessons = bestLessons
                    val updatedPrefs = _uiState.value.preferences.copy(
                        ptpitGroupId = best.id,
                        ptpitGroupName = best.name
                    )
                    store.savePreferences(updatedPrefs)
                    _uiState.update { it.copy(preferences = updatedPrefs) }
                }
            }
        }
        android.util.Log.d(
            "EposYou",
            "PTPIT class='${session.className}' groupId=$groupId week=$weekStartIso groups=${groups.size} lessons=${lessons.size}"
        )
        return lessons
    }

    fun selectPtpitGroup(group: PtpitGroup) {
        val updated = _uiState.value.preferences.copy(
            ptpitGroupId = group.id,
            ptpitGroupName = group.name
        )
        store.savePreferences(updated)
        _uiState.update { it.copy(preferences = updated) }
        refreshWeekScheduleOnly()
    }

    private fun normalizeGroupName(name: String): String =
        name.lowercase().replace(Regex("[\\s\\-_]+"), "")

    private fun isSubsequence(needle: String, haystack: String): Boolean {
        if (needle.isEmpty()) return false
        var ni = 0
        for (ch in haystack) {
            if (ch == needle[ni]) {
                ni++
                if (ni == needle.length) return true
            }
        }
        return false
    }

    private fun findBestPtpitGroup(groups: List<PtpitGroup>, targetNorm: String): PtpitGroup? {
        if (targetNorm.isBlank()) return null
        groups.firstOrNull { normalizeGroupName(it.name) == targetNorm }?.let { return it }
        groups
            .filter {
                val gn = normalizeGroupName(it.name)
                gn.length >= 3 && (gn.contains(targetNorm) || targetNorm.contains(gn))
            }
            .sortedWith(
                compareBy<PtpitGroup> { it.name.endsWith("п", ignoreCase = true) }
                    .thenByDescending { normalizeGroupName(it.name).length }
            )
            .firstOrNull()
            ?.let { return it }
        val targetDigits = targetNorm.takeWhile { it.isDigit() }
        return groups
            .filter { g ->
                val gn = normalizeGroupName(g.name)
                (targetDigits.isEmpty() || gn.startsWith(targetDigits)) && isSubsequence(targetNorm, gn)
            }
            .sortedWith(
                compareBy<PtpitGroup> { it.name.endsWith("п", ignoreCase = true) }
                    .thenBy { normalizeGroupName(it.name).length }
            )
            .firstOrNull()
    }

    private suspend fun <T> withSessionRefresh(
        session: UserSession,
        block: suspend (UserSession) -> T
    ): T {
        return try {
            block(session)
        } catch (e: EposApiException) {
            if (e.code == 401 || e.code == 403) {
                val updated = MarksNotifier.authRefreshMutex.withLock {
                    val latest = store.loadSession()
                        ?: throw EposApiException(401, "Сессия ЭПОС истекла")
                    if (latest.eposCookie != session.eposCookie) {
                        latest
                    } else {
                        val tokenToUse = latest.authenticationToken
                        try {
                            val refreshed = client.authenticateWithToken(tokenToUse)
                            val next = latest.copy(
                                eposCookie = refreshed.cookie,
                                authenticationToken = refreshed.refreshToken
                            )
                            store.saveSession(next)
                            _uiState.update { it.copy(authState = AuthState.Authenticated(next)) }
                            next
                        } catch (refreshErr: Exception) {
                            android.util.Log.e("EposYou", "Session refresh failed: ${refreshErr.message}", refreshErr)
                            if (refreshErr is EposApiException && (refreshErr.code == 401 || refreshErr.code == 403)) {
                                store.clearSession()
                                _uiState.update {
                                    it.copy(
                                        authState = AuthState.LoggedOut,
                                        schedule = emptyList(),
                                        progress = emptyList(),
                                        weekMarks = emptyList(),
                                        homeworks = emptyList(),
                                        isLoading = false,
                                        errorMessage = "Сессия ЭПОС истекла. Войдите заново через Госуслуги"
                                    )
                                }
                            }
                            throw refreshErr
                        }
                    }
                }
                block(updated)
            } else {
                throw e
            }
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        val updated = _uiState.value.preferences.copy(themeMode = mode)
        store.savePreferences(updated)
        _uiState.update { it.copy(preferences = updated) }
    }

    fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        val updated = transform(_uiState.value.preferences)
        store.savePreferences(updated)
        _uiState.update { it.copy(preferences = updated) }
    }

    fun resetUiPreferences() {
        updatePreferences { cur ->
            AppPreferences(
                ptpitGroupId = cur.ptpitGroupId,
                ptpitGroupName = cur.ptpitGroupName
            )
        }
    }

    fun updateDynamicColor(enabled: Boolean) = updatePreferences { it.copy(dynamicColor = enabled) }

    fun updateHideNavLabels(hide: Boolean) = updatePreferences { it.copy(hideNavLabels = hide) }

    fun updateNewYear2027(enabled: Boolean) = updatePreferences { it.copy(newYear2027 = enabled) }

    fun updateFontChoice(choice: FontChoice) = updatePreferences { it.copy(fontChoice = choice) }

    fun importCustomFont(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            runCatching {
                withContext(Dispatchers.IO) {
                    val fileName = resolveFileName(uri) ?: "custom_font.ttf"
                    val target = File(ctx.filesDir, "custom_user_font.ttf")
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    } ?: throw IllegalStateException("Не удалось прочитать файл шрифта")
                    target.absolutePath to fileName
                }
            }.onSuccess { (path, name) ->
                val updated = _uiState.value.preferences.copy(
                    fontChoice = FontChoice.CUSTOM,
                    customFontPath = path,
                    customFontName = name
                )
                store.savePreferences(updated)
                _uiState.update { it.copy(preferences = updated) }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Ошибка загрузки шрифта") }
            }
        }
    }

    private fun resolveFileName(uri: Uri): String? {
        val ctx = getApplication<Application>()
        return ctx.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }

    fun logout() {
        store.clearSession()
        _uiState.update {
            it.copy(
                authState = AuthState.LoggedOut,
                schedule = emptyList(),
                progress = emptyList(),
                homeworks = emptyList(),
                errorMessage = null
            )
        }
    }
}
