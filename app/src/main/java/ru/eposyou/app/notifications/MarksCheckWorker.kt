package ru.eposyou.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ru.eposyou.app.data.local.SessionStore
import ru.eposyou.app.data.remote.EposApiException
import ru.eposyou.app.data.remote.EposClient

class MarksCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = SessionStore(applicationContext)
        if (store.loadSession() == null) return Result.success()
        val client = EposClient()

        return try {
            val progress = MarksNotifier.fetchProgressWithRefresh(store, client) ?: return Result.success()
            MarksNotifier.checkAndNotifyNewMarks(applicationContext, store, progress)
            MarksNotifier.scheduleFastNextCheck(applicationContext)
            Result.success()
        } catch (e: EposApiException) {
            if (e.code == 401 || e.code == 403) {
                Result.failure()
            } else {
                MarksNotifier.scheduleFastNextCheck(applicationContext)
                Result.retry()
            }
        } catch (_: Throwable) {
            MarksNotifier.scheduleFastNextCheck(applicationContext)
            Result.retry()
        }
    }
}
