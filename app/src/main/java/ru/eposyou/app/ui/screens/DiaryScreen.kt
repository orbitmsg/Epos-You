package ru.eposyou.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import ru.eposyou.app.ui.components.PushDownPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.eposyou.app.R
import ru.eposyou.app.data.model.DiaryMarkModel
import ru.eposyou.app.data.model.HomeworkResponseItem
import ru.eposyou.app.data.model.ProgressSubject
import ru.eposyou.app.data.model.PtpitLesson
import ru.eposyou.app.data.model.ScheduleItem
import ru.eposyou.app.data.model.cleanSubjectTitle
import ru.eposyou.app.ui.NotificationTarget
import ru.eposyou.app.ui.components.buildLinkifiedText
import ru.eposyou.app.ui.theme.SnowDriftsOverlay
import ru.eposyou.app.ui.theme.cardPaddingFromPrefs
import ru.eposyou.app.ui.theme.cardShapeFromPrefs
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryScreen(
    weekStart: LocalDate,
    selectedDay: LocalDate,
    schedule: List<ScheduleItem>,
    progress: List<ProgressSubject>,
    weekMarks: List<DiaryMarkModel>,
    homeworks: List<HomeworkResponseItem> = emptyList(),
    ptpitLessons: List<PtpitLesson>,
    isLoading: Boolean,
    newYear2027: Boolean = false,
    pendingNotificationTarget: NotificationTarget? = null,
    onClearNotificationTarget: () -> Unit = {},
    onSelectDay: (LocalDate) -> Unit,
    onShiftWeek: (Long) -> Unit,
    onRefresh: () -> Unit
) {
    val ruLocale = Locale("ru", "RU")
    val dayFmt = DateTimeFormatter.ofPattern("EE", ruLocale)
    val dateFmt = DateTimeFormatter.ofPattern("d MMM", ruLocale)
    val days = (0L..5L).map { weekStart.plusDays(it) }

    val dayIndex = ChronoUnit.DAYS.between(weekStart, selectedDay).toInt().coerceIn(0, 5)
    val pagerState = rememberPagerState(initialPage = dayIndex, pageCount = { days.size })
    val chipsRowState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var selectedLessonDetail by remember { mutableStateOf<LessonDetailData?>(null) }

    LaunchedEffect(dayIndex) {
        if (pagerState.currentPage != dayIndex) {
            pagerState.animateScrollToPage(dayIndex)
        }
        chipsRowState.animateScrollToItem(dayIndex)
    }

    LaunchedEffect(pagerState.currentPage) {
        val targetDay = days[pagerState.currentPage]
        if (targetDay != selectedDay) {
            onSelectDay(targetDay)
        }
    }

    LaunchedEffect(pendingNotificationTarget, schedule, ptpitLessons, homeworks, selectedDay) {
        val target = pendingNotificationTarget ?: return@LaunchedEffect
        val targetClean = cleanSubjectTitle(target.subjectName)
        val selIso = selectedDay.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val selRu = selectedDay.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
        val daySched = schedule
            .filter { it.isoDateTime?.startsWith(selIso) == true }
            .sortedBy { it.lessonNumber ?: 0 }
        val dayPt = ptpitLessons.filter { it.date == selIso }.sortedBy { it.num ?: 0 }
        val paired = pairDayLessons(daySched, dayPt)
        val matchedPair = paired.firstOrNull { (lesson, pt) ->
            val t = cleanSubjectTitle(pt?.subjectName ?: lesson.subjectName ?: lesson.lessonName)
            t.equals(targetClean, ignoreCase = true)
        }
        if (matchedPair != null) {
            val (lesson, pt) = matchedPair
            val extraHw = findStudentHomeworks(homeworks, lesson.subjectId, targetClean, selIso, selRu)
            selectedLessonDetail = buildLessonDetailData(lesson, pt, emptyList(), extraHw)
            onClearNotificationTarget()
        } else {
            val ptOnly = dayPt.firstOrNull {
                cleanSubjectTitle(it.subjectName).equals(targetClean, ignoreCase = true)
            }
            if (ptOnly != null) {
                val extraHw = findStudentHomeworks(homeworks, null, targetClean, selIso, selRu)
                selectedLessonDetail = buildPtpitOnlyDetailData(ptOnly, extraHw)
                onClearNotificationTarget()
            }
        }
    }

    var weekMenuExpanded by remember { mutableStateOf(false) }
    val weekEnd = weekStart.plusDays(5)
    val weekPillText = remember(weekStart, weekEnd) {
        val startFmt = DateTimeFormatter.ofPattern("d", ruLocale)
        val endFmt = DateTimeFormatter.ofPattern("d MMM", ruLocale)
        if (weekStart.month == weekEnd.month) {
            "${weekStart.format(startFmt)}–${weekEnd.format(endFmt)}"
        } else {
            "${weekStart.format(endFmt)} – ${weekEnd.format(endFmt)}"
        }
    }
    val statusText = if (isLoading) {
        "обновление..."
    } else {
        selectedDay.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", ruLocale))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_notification),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(28.dp)
                    )
                    AnimatedContent(
                        targetState = isLoading,
                        transitionSpec = {
                            fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                        },
                        label = "headerStatus"
                    ) { loading ->
                        if (loading) {
                            TelegramUpdatingStatus()
                        } else {
                            Text(
                                text = "ЭПОС You",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            actions = {
                Box(modifier = Modifier.padding(end = 8.dp)) {
                    Surface(
                        onClick = { weekMenuExpanded = true },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = weekPillText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Выбрать неделю",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = weekMenuExpanded,
                        onDismissRequest = { weekMenuExpanded = false },
                        shape = RoundedCornerShape(22.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = null)
                            },
                            text = { Text("Предыдущая неделя") },
                            onClick = {
                                weekMenuExpanded = false
                                onShiftWeek(-1)
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(Icons.Rounded.Today, contentDescription = null)
                            },
                            text = { Text("Текущая неделя") },
                            onClick = {
                                weekMenuExpanded = false
                                val today = LocalDate.now()
                                val target = if (today.dayOfWeek == java.time.DayOfWeek.SUNDAY) today.plusDays(1) else today
                                onSelectDay(target)
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                            },
                            text = { Text("Следующая неделя") },
                            onClick = {
                                weekMenuExpanded = false
                                onShiftWeek(1)
                            }
                        )
                    }
                }
            }
        )

        LazyRow(
            state = chipsRowState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(days.size) { index ->
                val day = days[index]
                val selected = pagerState.currentPage == index
                FilterChip(
                    selected = selected,
                    shape = CircleShape,
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage(index)
                        }
                    },
                    label = {
                        Text(
                            text = "${day.format(dayFmt).replaceFirstChar { it.uppercase() }}, ${day.format(dateFmt)}"
                        )
                    }
                )
            }
        }

        PushDownPullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val pageDay = days[page]
                val pageIso = pageDay.format(DateTimeFormatter.ISO_LOCAL_DATE)
                val pageRuDate = pageDay.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                val dayLessons = schedule
                    .filter { item -> item.isoDateTime?.startsWith(pageIso) == true }
                    .sortedBy { it.lessonNumber ?: 0 }

                val dayPtpit = ptpitLessons
                    .filter { it.date == pageIso }
                    .sortedBy { it.num ?: 0 }

                val pairedLessons = pairDayLessons(dayLessons, dayPtpit)
                val matchedPtpitIds = pairedLessons.mapNotNull { it.second?.id }.toSet()
                val extraPtpit = dayPtpit.filter { it.id !in matchedPtpitIds }

            val weekMarksByLessonId = remember(weekMarks) {
                weekMarks
                    .filter { it.scheduleLessonId != null }
                    .groupBy { it.scheduleLessonId!! }
            }

            val marksBySubject = remember(progress, pageIso) {
                progress.associate { subj ->
                    val name = subj.subjectName?.trim().orEmpty()
                    val dayMarks = subj.periods.orEmpty()
                        .flatMap { it.marks.orEmpty() }
                        .filter { m ->
                            val d = m.date.orEmpty()
                            d.startsWith(pageIso) || d.startsWith(pageRuDate)
                        }
                    name to dayMarks
                }
            }

            val subjectLessonIds = remember(dayLessons) {
                dayLessons.groupBy { it.subjectName?.trim().orEmpty() }
                    .mapValues { (_, list) -> list.map { it.id } }
            }

            if (pairedLessons.isEmpty() && extraPtpit.isEmpty() && !isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.EventBusy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "На этот день уроков нет",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(pairedLessons, key = { it.first.id }) { (lesson, ptpit) ->
                        val subjKey = lesson.subjectName?.trim().orEmpty()
                        val exactMarks = weekMarksByLessonId[lesson.id].orEmpty()
                        val todayMarkTexts = if (exactMarks.isNotEmpty()) {
                            exactMarks.map { formatCleanMark(it.fiveDisplay()) }
                        } else {
                            val sameSubjIds = subjectLessonIds[subjKey].orEmpty()
                            val hasExactForSubjToday = sameSubjIds.any { id ->
                                weekMarksByLessonId[id]?.isNotEmpty() == true
                            }
                            if (hasExactForSubjToday) {
                                emptyList()
                            } else {
                                val dayMarks = marksBySubject[subjKey].orEmpty()
                                val totalSame = sameSubjIds.size.coerceAtLeast(1)
                                val occIdx = sameSubjIds.indexOf(lesson.id).coerceAtLeast(0)
                                val slice = if (totalSame <= 1) {
                                    dayMarks
                                } else if (occIdx == totalSame - 1) {
                                    dayMarks.drop(occIdx)
                                } else {
                                    listOfNotNull(dayMarks.getOrNull(occIdx))
                                }
                                slice.map { formatCleanMark(it.fiveDisplay()) }
                            }
                        }
                        val lessonClean = cleanSubjectTitle(ptpit?.subjectName ?: lesson.subjectName ?: lesson.lessonName)
                        val extraHw = remember(homeworks, lesson.subjectId, lessonClean, pageIso) {
                            findStudentHomeworks(homeworks, lesson.subjectId, lessonClean, pageIso, pageRuDate)
                        }
                        LessonCard(
                            lesson = lesson,
                            ptpit = ptpit,
                            todayMarkTexts = todayMarkTexts,
                            extraHomeworks = extraHw,
                            newYear2027 = newYear2027,
                            onClick = { selectedLessonDetail = it }
                        )
                    }
                    items(extraPtpit, key = { "ptpit_${it.id}" }) { ptpit ->
                        val lessonClean = cleanSubjectTitle(ptpit.subjectName)
                        val extraHw = remember(homeworks, lessonClean, pageIso) {
                            findStudentHomeworks(homeworks, null, lessonClean, pageIso, pageRuDate)
                        }
                        PtpitOnlyLessonCard(
                            ptpit = ptpit,
                            extraHomeworks = extraHw,
                            newYear2027 = newYear2027,
                            onClick = { selectedLessonDetail = it }
                        )
                    }
                }
            }
        }
        }
    }

    selectedLessonDetail?.let { detail ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedLessonDetail = null },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            LessonDetailSheet(detail = detail)
        }
    }
}

private data class LessonDetailData(
    val title: String,
    val timeText: String,
    val roomPhrase: String,
    val isDo: Boolean,
    val teacherName: String,
    val marks: List<String>,
    val homeworks: List<String>,
    val note: String,
    val isCancelled: Boolean,
    val isReplaced: Boolean
)

private fun isPlaceholderHomework(text: String): Boolean {
    val norm = text.trim().lowercase()
    return norm.isEmpty() || norm == "не задано" || norm == "нет" || norm == "-" || norm == "—"
}

private fun findStudentHomeworks(
    homeworks: List<HomeworkResponseItem>,
    subjectId: Int?,
    lessonCleanTitle: String,
    pageIso: String,
    pageRuDate: String
): List<String> {
    if (homeworks.isEmpty()) return emptyList()
    return homeworks.mapNotNull { item ->
        val entry = item.homeworkEntry ?: return@mapNotNull null
        val desc = entry.description?.trim()?.takeUnless(::isPlaceholderHomework) ?: return@mapNotNull null
        val hwMeta = entry.homework
        val targetDate = hwMeta?.datePreparedFor?.trim().orEmpty()
        val dateMatches = targetDate.startsWith(pageIso) || targetDate.startsWith(pageRuDate)
        if (!dateMatches) return@mapNotNull null

        val hwSubjId = hwMeta?.subject?.id ?: hwMeta?.subjectId
        val hwSubjClean = cleanSubjectTitle(hwMeta?.subject?.name ?: hwMeta?.subjectName)
        val subjMatches = (subjectId != null && subjectId != 0 && hwSubjId == subjectId) ||
            (lessonCleanTitle.isNotBlank() && hwSubjClean.equals(lessonCleanTitle, ignoreCase = true))
        if (subjMatches) desc else null
    }.distinct()
}

private fun pairDayLessons(
    dayLessons: List<ScheduleItem>,
    dayPtpit: List<PtpitLesson>
): List<Pair<ScheduleItem, PtpitLesson?>> {
    val matchedPtpitIds = mutableSetOf<Int>()
    val pass1 = dayLessons.map { lesson ->
        val lessonTime = lesson.isoDateTime?.substringAfter('T', "")?.take(5)
        val lessonClean = cleanSubjectTitle(lesson.subjectName ?: lesson.lessonName)
        val candidates = if (!lessonTime.isNullOrBlank()) {
            dayPtpit.filter { p -> p.id !in matchedPtpitIds && p.timeStart == lessonTime }
        } else {
            emptyList()
        }
        val match = candidates.firstOrNull {
            cleanSubjectTitle(it.subjectName).equals(lessonClean, ignoreCase = true)
        } ?: candidates.firstOrNull()
        if (match != null) matchedPtpitIds.add(match.id)
        lesson to match
    }
    return pass1.map { (lesson, initialMatch) ->
        if (initialMatch != null) {
            lesson to initialMatch
        } else {
            val lessonClean = cleanSubjectTitle(lesson.subjectName ?: lesson.lessonName)
            val matchBySubject = dayPtpit.firstOrNull { p ->
                p.id !in matchedPtpitIds &&
                    cleanSubjectTitle(p.subjectName).equals(lessonClean, ignoreCase = true) &&
                    p.num != null &&
                    p.num == lesson.lessonNumber
            } ?: dayPtpit.firstOrNull { p ->
                p.id !in matchedPtpitIds &&
                    cleanSubjectTitle(p.subjectName).equals(lessonClean, ignoreCase = true)
            }
            if (matchBySubject != null) matchedPtpitIds.add(matchBySubject.id)
            lesson to matchBySubject
        }
    }
}

private fun buildLessonDetailData(
    lesson: ScheduleItem,
    ptpit: PtpitLesson?,
    todayMarkTexts: List<String>,
    extraHomeworks: List<String> = emptyList()
): LessonDetailData {
    val timeText = (ptpit?.timeStart?.take(5)?.takeIf { it.isNotBlank() }
        ?: lesson.isoDateTime?.substringAfter('T', "")?.take(5))
        .orEmpty()
    val timeEnd = ptpit?.timeEnd?.take(5)?.takeIf { it.isNotBlank() }
    val timeRange = if (!timeEnd.isNullOrBlank() && timeText.isNotBlank()) "с $timeText до $timeEnd" else timeText
    val ptpitRoomRaw = ptpit?.roomName?.trim().orEmpty()
    val isDo = isDistanceLesson(lesson) || ptpitRoomRaw.equals("ДО", ignoreCase = true)
    val roomPhrase = if (isDo) {
        ""
    } else {
        formatRoomPhrase(ptpitRoomRaw).ifBlank { formatRoomPhrase(lesson.roomName) }
    }
    val ptpitTitle = ptpit?.subjectName?.let(::cleanSubjectTitle)?.takeIf { it.isNotBlank() }
    val rawTitle = ptpitTitle ?: cleanSubjectTitle(lesson.subjectName ?: lesson.lessonName).ifBlank { "Урок" }
    val hw = lesson.homeworksToVerify.orEmpty() + lesson.homeworksToGive.orEmpty()
    val hwText = (hw.mapNotNull { it.description?.trim()?.takeUnless(::isPlaceholderHomework) } + extraHomeworks).distinct()
    val teacherName = ptpit?.teacherFullName().orEmpty()
    return LessonDetailData(
        title = rawTitle,
        timeText = timeRange,
        roomPhrase = roomPhrase,
        isDo = isDo,
        teacherName = teacherName,
        marks = todayMarkTexts,
        homeworks = hwText,
        note = ptpit?.note?.trim().orEmpty(),
        isCancelled = lesson.cancelled == true,
        isReplaced = lesson.replaced == true
    )
}

private fun buildPtpitOnlyDetailData(
    ptpit: PtpitLesson,
    extraHomeworks: List<String> = emptyList()
): LessonDetailData {
    val isDo = ptpit.roomName.equals("ДО", ignoreCase = true)
    val title = cleanSubjectTitle(ptpit.subjectName).ifBlank { "Пара" }
    val timeText = ptpit.timeStart?.take(5).orEmpty()
    val timeEnd = ptpit.timeEnd?.take(5)?.takeIf { it.isNotBlank() }
    val timeRange = if (!timeEnd.isNullOrBlank() && timeText.isNotBlank()) "с $timeText до $timeEnd" else timeText
    val roomPhrase = if (isDo) "" else formatRoomPhrase(ptpit.roomName)
    return LessonDetailData(
        title = title,
        timeText = timeRange,
        roomPhrase = roomPhrase,
        isDo = isDo,
        teacherName = ptpit.teacherFullName(),
        marks = emptyList(),
        homeworks = extraHomeworks.distinct(),
        note = ptpit.note?.trim().orEmpty(),
        isCancelled = false,
        isReplaced = false
    )
}

@Composable
private fun TelegramUpdatingStatus() {
    val transition = rememberInfiniteTransition(label = "tgTypingDots")
    val elapsed by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tgTypingPhase"
    )
    val dotColor = MaterialTheme.colorScheme.onSurface
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "Соединение",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = dotColor,
            modifier = Modifier.alignByBaseline()
        )
        Canvas(
            modifier = Modifier
                .width(20.dp)
                .height(4.dp)
                .alignBy { it.measuredHeight }
        ) {
            val side = 3.4.dp.toPx()
            val gap = 3.2.dp.toPx()
            val topY = size.height - side
            for (i in 0..2) {
                var p = elapsed - i * 0.22f
                if (p < 0f) p += 1f
                val wave = if (p < 0.55f) {
                    kotlin.math.sin((p / 0.55f) * Math.PI).toFloat()
                } else {
                    0f
                }
                val alpha = 0.22f + 0.78f * wave
                drawRect(
                    color = dotColor.copy(alpha = alpha),
                    topLeft = androidx.compose.ui.geometry.Offset(i * (side + gap), topY),
                    size = androidx.compose.ui.geometry.Size(side, side)
                )
            }
        }
    }
}

private fun formatRoomPhrase(roomName: String?): String {
    val raw = roomName?.trim().orEmpty()
    if (raw.isEmpty()) return ""
    val explicitMatch = Regex("""(?:каб\.?|ауд\.?|№)\s*(\d+[а-яА-Яa-zA-Z]?)""", RegexOption.IGNORE_CASE).find(raw)
    val roomNum = explicitMatch?.groupValues?.getOrNull(1)
        ?: Regex("""\d{2,4}[а-яА-Яa-zA-Z]?""").find(raw)?.value
        ?: Regex("""\d+[а-яА-Яa-zA-Z]?""").find(raw)?.value
    return if (!roomNum.isNullOrBlank()) "кабинет $roomNum" else ""
}

private fun isDistanceLesson(lesson: ScheduleItem): Boolean {
    val s = lesson.subjectName.orEmpty()
    val l = lesson.lessonName.orEmpty()
    val t = lesson.lessonType.orEmpty()
    return s.contains("*Д*", ignoreCase = true) ||
        l.contains("*Д*", ignoreCase = true) ||
        s.contains("ДО", ignoreCase = false) ||
        t.contains("distant", ignoreCase = true) ||
        t.contains("remote", ignoreCase = true)
}

private fun formatCleanMark(rawValue: String): String {
    val raw = rawValue.ifBlank { "?" }
    return raw.replace(',', '.').toDoubleOrNull()
        ?.toBigDecimal()?.stripTrailingZeros()?.toPlainString() ?: raw
}

@Composable
private fun LessonCard(
    lesson: ScheduleItem,
    ptpit: PtpitLesson?,
    todayMarkTexts: List<String>,
    extraHomeworks: List<String>,
    newYear2027: Boolean,
    onClick: (LessonDetailData) -> Unit
) {
    val timeText = (ptpit?.timeStart?.take(5)?.takeIf { it.isNotBlank() }
        ?: lesson.isoDateTime?.substringAfter('T', "")?.take(5))
        .orEmpty()
    val timeEnd = ptpit?.timeEnd?.take(5)?.takeIf { it.isNotBlank() }
    val timePhrase = when {
        !timeEnd.isNullOrBlank() && timeText.isNotBlank() -> "с $timeText до $timeEnd"
        timeText.isNotBlank() -> "в $timeText"
        else -> ""
    }

    val ptpitRoomRaw = ptpit?.roomName?.trim().orEmpty()
    val ptpitIsDo = ptpitRoomRaw.equals("ДО", ignoreCase = true)
    val isDo = isDistanceLesson(lesson) || ptpitIsDo

    val roomPhrase = if (isDo) {
        ""
    } else {
        formatRoomPhrase(ptpitRoomRaw).ifBlank { formatRoomPhrase(lesson.roomName) }
    }

    val ptpitTitle = ptpit?.subjectName
        ?.let(::cleanSubjectTitle)
        ?.takeIf { it.isNotBlank() }

    val rawTitle = ptpitTitle
        ?: cleanSubjectTitle(lesson.subjectName ?: lesson.lessonName).ifBlank { "Урок" }

    val timeAndRoom = buildList {
        if (timePhrase.isNotBlank()) add(timePhrase)
        if (roomPhrase.isNotBlank()) add(roomPhrase)
    }.joinToString(", ")

    val statusSuffix = buildList {
        if (lesson.cancelled == true) add("Отменён")
        if (lesson.replaced == true) add("Замена")
    }.joinToString(" • ")

    val subtitle = listOf(timeAndRoom, statusSuffix)
        .filter { it.isNotBlank() }
        .joinToString(" • ")

    ElevatedCard(
        onClick = {
            onClick(buildLessonDetailData(lesson, ptpit, todayMarkTexts, extraHomeworks))
        },
        modifier = Modifier.fillMaxWidth(),
        shape = cardShapeFromPrefs(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (lesson.cancelled == true) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(cardPaddingFromPrefs())) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = rawTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (isDo) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(9999.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "в ДО",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (subtitle.isNotBlank() || todayMarkTexts.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (todayMarkTexts.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(9999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                todayMarkTexts.forEach { clean ->
                                    Text(
                                        text = clean,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

        }
            if (newYear2027) {
                SnowDriftsOverlay(modifier = Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@Composable
private fun PtpitOnlyLessonCard(
    ptpit: PtpitLesson,
    extraHomeworks: List<String>,
    newYear2027: Boolean,
    onClick: (LessonDetailData) -> Unit
) {
    val isDo = ptpit.roomName.equals("ДО", ignoreCase = true)
    val title = cleanSubjectTitle(ptpit.subjectName).ifBlank { "Пара" }
    val timeText = ptpit.timeStart?.take(5).orEmpty()
    val timeEnd = ptpit.timeEnd?.take(5)?.takeIf { it.isNotBlank() }
    val timePhrase = when {
        !timeEnd.isNullOrBlank() && timeText.isNotBlank() -> "с $timeText до $timeEnd"
        timeText.isNotBlank() -> "в $timeText"
        else -> ""
    }
    val roomPhrase = if (isDo) "" else formatRoomPhrase(ptpit.roomName)
    val subtitle = buildList {
        if (timePhrase.isNotBlank()) add(timePhrase)
        if (roomPhrase.isNotBlank()) add(roomPhrase)
    }.joinToString(", ")

    ElevatedCard(
        onClick = {
            onClick(buildPtpitOnlyDetailData(ptpit, extraHomeworks))
        },
        modifier = Modifier.fillMaxWidth(),
        shape = cardShapeFromPrefs(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(cardPaddingFromPrefs())) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (isDo) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(9999.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "в ДО",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
            if (newYear2027) {
                SnowDriftsOverlay(modifier = Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@Composable
private fun LessonDetailSheet(detail: LessonDetailData) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (detail.isDo) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(9999.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "в ДО",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
        item {
            val infoLine = buildList {
                if (detail.timeText.isNotBlank()) add(detail.timeText)
                if (detail.roomPhrase.isNotBlank()) add(detail.roomPhrase)
                if (detail.isCancelled) add("Отменён")
                if (detail.isReplaced) add("Замена")
            }.joinToString(" • ")
            if (infoLine.isNotBlank()) {
                Text(
                    text = infoLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (detail.marks.isNotEmpty()) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Оценка за урок:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(9999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            detail.marks.forEach { m ->
                                Text(
                                    text = m,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }
        item { HorizontalDivider() }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Преподаватель",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = detail.teacherName.ifBlank { "Не указан" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (detail.note.isNotBlank()) {
            item {
                val accentColor = MaterialTheme.colorScheme.primary
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Примечание",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = buildLinkifiedText(detail.note, accentColor),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
        item {
            val accentColor = MaterialTheme.colorScheme.primary
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Домашнее задание",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (detail.homeworks.isEmpty()) {
                    Text(
                        text = "Не задано",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    detail.homeworks.forEach { hwItem ->
                        Text(
                            text = buildLinkifiedText(hwItem, accentColor),
                            style = MaterialTheme.typography.bodyLarge,
                            color = accentColor
                        )
                    }
                }
            }
        }
    }
}
