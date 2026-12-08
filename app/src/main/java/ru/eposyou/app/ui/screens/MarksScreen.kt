package ru.eposyou.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.Composable
import ru.eposyou.app.ui.components.PushDownPullToRefreshBox
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.eposyou.app.data.model.MarkItem
import ru.eposyou.app.data.model.MarkPeriod
import ru.eposyou.app.data.model.ProgressSubject
import ru.eposyou.app.data.model.cleanSubjectTitle
import ru.eposyou.app.ui.theme.LocalAppPreferences
import ru.eposyou.app.ui.theme.SnowDriftsOverlay
import ru.eposyou.app.ui.theme.cardPaddingFromPrefs
import ru.eposyou.app.ui.theme.cardShapeFromPrefs

private fun stripTrailingZeros(value: String?): String? {
    val raw = value?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
    val normalized = raw.replace(',', '.')
    val num = normalized.toDoubleOrNull() ?: return raw
    val formatted = num.toBigDecimal().stripTrailingZeros().toPlainString()
    return formatted
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarksScreen(
    progress: List<ProgressSubject>,
    isLoading: Boolean,
    newYear2027: Boolean = false,
    onRefresh: () -> Unit
) {
    val activePeriods = remember(progress) {
        val allNames = progress.flatMap { it.periods.orEmpty() }
            .mapNotNull { it.name?.takeIf(String::isNotBlank) }
            .distinct()
        val nonEmpty = allNames.filter { pName ->
            progress.any { subj ->
                val p = subj.periods?.firstOrNull { it.name == pName } ?: return@any false
                val avgStr = stripTrailingZeros(p.avgFiveText)
                val finalStr = stripTrailingZeros(p.finalMarkText)
                !p.marks.isNullOrEmpty() ||
                    (avgStr != null && avgStr != "0") ||
                    (finalStr != null && finalStr != "0")
            }
        }
        nonEmpty.ifEmpty { allNames }
    }
    var selectedPeriodIndex by remember(activePeriods) {
        mutableIntStateOf((activePeriods.size - 1).coerceAtLeast(0))
    }
    var detailSubject by remember { mutableStateOf<Pair<ProgressSubject, MarkPeriod?>?>(null) }

    val activePeriodName = activePeriods.getOrNull(selectedPeriodIndex)
    val activePeriodRange = remember(progress, activePeriodName) {
        val p = activePeriodName?.let { name ->
            progress.firstNotNullOfOrNull { subj ->
                subj.periods?.firstOrNull { it.name == name && (!it.start.isNullOrBlank() || !it.end.isNullOrBlank()) }
            }
        }
        val start = p?.start?.trim()?.takeIf(String::isNotEmpty)
        val end = p?.end?.trim()?.takeIf(String::isNotEmpty)
        if (start != null && end != null) "$start – $end" else null
    }

    val visibleSubjects = remember(progress, activePeriodName) {
        progress.mapNotNull { subject ->
            val period = activePeriodName?.let { name ->
                subject.periods?.firstOrNull { it.name == name }
            } ?: subject.periods?.lastOrNull()

            val avgStr = stripTrailingZeros(period?.avgFiveText ?: subject.avgFiveText)
            val finalStr = stripTrailingZeros(period?.finalMarkText)
            val hasMarks = !period?.marks.isNullOrEmpty()
            val hasAvg = avgStr != null && avgStr != "0"
            val hasFinal = finalStr != null && finalStr != "0"

            if (hasMarks || hasAvg || hasFinal) {
                subject to period
            } else {
                null
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Оценки", fontWeight = FontWeight.SemiBold) }
        )

        if (activePeriods.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(activePeriods.indices.toList()) { idx ->
                    FilterChip(
                        selected = idx == selectedPeriodIndex,
                        shape = CircleShape,
                        onClick = { selectedPeriodIndex = idx },
                        label = { Text(activePeriods[idx]) }
                    )
                }
            }
        }
        if (activePeriodRange != null) {
            Text(
                text = "Период: $activePeriodRange",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }

        PushDownPullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            if (visibleSubjects.isEmpty() && !isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Grade,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Оценок пока нет",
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
                    items(visibleSubjects) { (subject, period) ->
                        SubjectMarksCard(
                            subject = subject,
                            period = period,
                            newYear2027 = newYear2027,
                            onClick = { detailSubject = subject to period }
                        )
                    }
                }
            }
        }
    }

    detailSubject?.let { (subject, period) ->
        val avgText = stripTrailingZeros(period?.avgFiveText ?: subject.avgFiveText)
        val marks = period?.marks.orEmpty()
        ModalBottomSheet(
            onDismissRequest = { detailSubject = null },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        text = cleanSubjectTitle(subject.subjectName).ifBlank { "Предмет" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (avgText != null) {
                    item {
                        Text(
                            text = "Средний балл ${avgText.replace('.', ',')}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                val finalText = stripTrailingZeros(period?.finalMarkText)
                item {
                    val attestationValue = finalText ?: "Не выставлена"
                    Text(
                        text = "Оценка за аттестационный период: $attestationValue",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (finalText != null) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (finalText != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                item {
                    HorizontalDivider()
                }
                if (marks.isEmpty()) {
                    item {
                        Text(
                            text = "За выбранный период оценок нет",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(marks) { mark ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RegularMarkCircle(mark)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mark.controlFormName ?: "Оценка",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                val subtitle = listOfNotNull(
                                    mark.date?.take(10),
                                    mark.topicName?.takeIf(String::isNotBlank)
                                ).joinToString(" • ")
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectMarksCard(
    subject: ProgressSubject,
    period: MarkPeriod?,
    newYear2027: Boolean,
    onClick: () -> Unit
) {
    val avgFive = stripTrailingZeros(period?.avgFiveText ?: subject.avgFiveText)
    val finalMark = stripTrailingZeros(period?.finalMarkText)
    val summaryMark = finalMark ?: avgFive

    ElevatedCard(
        onClick = onClick,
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
                    text = cleanSubjectTitle(subject.subjectName).ifBlank { "Предмет" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (summaryMark != null) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = summaryMark,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }

            val marks = period?.marks.orEmpty()
            if (marks.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(9999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        marks.forEach { mark ->
                            val raw = mark.fiveDisplay().ifBlank { "?" }
                            val valueText = stripTrailingZeros(raw) ?: raw
                            val weight = if (LocalAppPreferences.current.showMarkWeights) (mark.weight ?: 1) else 1
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = valueText,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (weight > 1) {
                                    Text(
                                        text = "×$weight",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                        modifier = Modifier.padding(start = 2.dp)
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
private fun RegularMarkCircle(mark: MarkItem) {
    val raw = mark.fiveDisplay().ifBlank { "?" }
    val valueText = stripTrailingZeros(raw) ?: raw
    val weight = mark.weight ?: 1

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (weight > 1) {
                    Text(
                        text = "×$weight",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier.padding(start = 2.dp)
                    )
                }
            }
        }
    }
}
