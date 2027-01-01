package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.WakeelDiaryApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        val app = context.applicationContext as? WakeelDiaryApp ?: run {
            pendingResult.finish()
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val cases = app.container.repository.allCasesWithDetails.first()
                val settings = app.container.repository.getSettings()
                app.container.reminderScheduler.rescheduleAll(cases, settings)
                DailyCaseSyncJobService.schedulePeriodicSync(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
