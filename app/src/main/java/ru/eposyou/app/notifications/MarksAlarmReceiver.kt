package ru.eposyou.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ru.eposyou.app.data.local.SessionStore
import ru.eposyou.app.data.remote.EposApiException
import ru.eposyou.app.data.remote.EposClient

class MarksAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            var keepAlive = true
            try {
                val store = SessionStore(appContext)
                if (store.loadSession() == null) {
                    keepAlive = false
                } else {
                    val progress = MarksNotifier.fetchProgressWithRefresh(store, EposClient())
                    if (progress != null) {
                        MarksNotifier.checkAndNotifyNewMarks(appContext, store, progress)
                    }
                }
            } catch (e: EposApiException) {
                if (e.code == 401 || e.code == 403) {
                    keepAlive = false
                }
            } catch (_: Throwable) {
                // Keep alarm chain alive on transient network failure.
            } finally {
                if (keepAlive) {
                    MarksNotifier.scheduleNextAlarm(appContext)
                }
                pendingResult.finish()
            }
        }
    }
}
