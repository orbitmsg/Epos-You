package ru.eposyou.app.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ru.eposyou.app.MainActivity
import ru.eposyou.app.R
import ru.eposyou.app.data.local.SessionStore
import ru.eposyou.app.data.model.ProgressSubject
import ru.eposyou.app.data.model.cleanSubjectTitle
import ru.eposyou.app.data.remote.EposApiException
import ru.eposyou.app.data.remote.EposClient
import java.util.concurrent.TimeUnit

object MarksNotifier {
    const val CHANNEL_ID = "epos_marks_channel"
    const val EXTRA_SUBJECT_NAME = "open_subject_name"
    const val EXTRA_MARK_DATE = "open_mark_date"
    private const val WORK_NAME = "epos_marks_periodic_check"
    private const val FAST_WORK_NAME = "epos_marks_fast_check"

    private val json = Json { ignoreUnknownKeys = true }
    val authRefreshMutex = Mutex()

    suspend fun fetchProgressWithRefresh(
        store: SessionStore,
        client: EposClient
    ): List<ProgressSubject>? {
        val session = store.loadSession() ?: return null
        return try {
            client.fetchProgress(session.eposCookie, session.studentProfileId, session.academicYearId)
        } catch (e: EposApiException) {
            if (e.code != 401 && e.code != 403) throw e
            val updated = authRefreshMutex.withLock {
                val latest = store.loadSession() ?: throw e
                if (latest.eposCookie != session.eposCookie) {
                    latest
                } else {
                    val refreshed = client.authenticateWithToken(latest.authenticationToken)
                    val next = latest.copy(
                        eposCookie = refreshed.cookie,
                        authenticationToken = refreshed.refreshToken
                    )
                    store.saveSession(next)
                    next
                }
            }
            client.fetchProgress(updated.eposCookie, updated.studentProfileId, updated.academicYearId)
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = mgr.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Новые оценки",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Уведомления о выставленных оценках в ЭПОС"
                }
                mgr.createNotificationChannel(channel)
            }
        }
    }

    fun schedulePeriodicChecks(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<MarksCheckWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
        scheduleFastNextCheck(context)
        scheduleNextAlarm(context)
    }

    fun scheduleNextAlarm(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, MarksAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            202701,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = System.currentTimeMillis() + 2 * 60 * 1000L
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    fun scheduleFastNextCheck(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<MarksCheckWorker>()
            .setInitialDelay(2, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            FAST_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private data class MarkEntry(
        val key: String,
        val subjectRaw: String,
        val subjectClean: String,
        val markText: String,
        val date: String?
    )

    fun checkAndNotifyNewMarks(
        context: Context,
        store: SessionStore,
        progress: List<ProgressSubject>
    ): Int {
        if (progress.isEmpty()) return 0

        val entries = mutableListOf<MarkEntry>()
        val currentCounts = linkedMapOf<String, Int>()
        val sampleByKey = linkedMapOf<String, MarkEntry>()

        for (subj in progress) {
            val rawName = subj.subjectName?.trim().orEmpty()
            val cleanName = cleanSubjectTitle(rawName).ifBlank { "Предмет" }
            for (period in subj.periods.orEmpty()) {
                for (m in period.marks.orEmpty()) {
                    val rawVal = m.fiveDisplay()
                    if (rawVal.isBlank()) continue
                    val cleanVal = rawVal.replace(',', '.').toDoubleOrNull()
                        ?.toBigDecimal()?.stripTrailingZeros()?.toPlainString() ?: rawVal
                    val key = "$rawName|${m.date.orEmpty()}|$cleanVal|${m.controlFormName.orEmpty()}"
                    val entry = MarkEntry(
                        key = key,
                        subjectRaw = rawName,
                        subjectClean = cleanName,
                        markText = cleanVal,
                        date = m.date
                    )
                    entries.add(entry)
                    currentCounts[key] = (currentCounts[key] ?: 0) + 1
                    sampleByKey.putIfAbsent(key, entry)
                }
            }
        }

        val prevJson = store.loadMarksSnapshot()
        store.saveMarksSnapshot(json.encodeToString(currentCounts))

        // First run: save baseline silently without spamming old marks.
        if (prevJson.isNullOrBlank()) return 0

        val prevCounts = runCatching {
            json.decodeFromString<Map<String, Int>>(prevJson)
        }.getOrElse { return 0 }

        val newEntries = mutableListOf<MarkEntry>()
        for ((key, curCount) in currentCounts) {
            val prevCount = prevCounts[key] ?: 0
            if (curCount > prevCount) {
                val sample = sampleByKey[key] ?: continue
                repeat(curCount - prevCount) {
                    newEntries.add(sample)
                }
            }
        }

        if (newEntries.isEmpty()) return 0

        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return 0
        }

        val nm = NotificationManagerCompat.from(context)
        newEntries.take(6).forEachIndexed { idx, entry ->
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_SUBJECT_NAME, entry.subjectRaw)
                putExtra(EXTRA_MARK_DATE, entry.date)
            }
            val notifId = ((System.currentTimeMillis() and 0x7FFFFFFF).toInt()) + idx
            val pi = PendingIntent.getActivity(
                context,
                notifId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Epos You")
                .setContentText("${entry.subjectClean} ${entry.markText}")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            nm.notify(notifId, notification)
        }
        return newEntries.size
    }

    fun sendTestNotification(
        context: Context,
        subjectRaw: String = "ООД.01 Русский язык",
        markText: String = "5",
        date: String? = null
    ) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val cleanName = cleanSubjectTitle(subjectRaw).ifBlank { "Предмет" }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SUBJECT_NAME, subjectRaw)
            putExtra(EXTRA_MARK_DATE, date)
        }
        val notifId = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Epos You")
            .setContentText("$cleanName $markText")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        NotificationManagerCompat.from(context).notify(notifId, notification)
    }
}
