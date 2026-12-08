package ru.eposyou.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class MarksTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val subject = intent.getStringExtra("subject") ?: "ОП.07 Компьютерные сети"
        val mark = intent.getStringExtra("mark") ?: "5"
        val date = intent.getStringExtra("date")
        MarksNotifier.sendTestNotification(
            context = context,
            subjectRaw = subject,
            markText = mark,
            date = date
        )
    }
}
