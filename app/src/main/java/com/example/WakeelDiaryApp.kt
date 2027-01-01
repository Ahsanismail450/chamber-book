package com.example

import android.app.Application
import com.example.billing.SubscriptionManager
import com.example.data.DiaryRepository
import com.example.data.WakeelDatabase
import com.example.network.DsjApiClient
import com.example.notifications.ReminderScheduler

class AppContainer(application: Application) {
    val database: WakeelDatabase = WakeelDatabase.getInstance(application)
    val apiClient: DsjApiClient = DsjApiClient(application)
    val repository: DiaryRepository = DiaryRepository(database.diaryDao(), apiClient)
    val reminderScheduler: ReminderScheduler = ReminderScheduler(application)
    val subscriptionManager: SubscriptionManager = SubscriptionManager()
}

class WakeelDiaryApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.reminderScheduler.ensureChannel()
        com.example.notifications.DailyCaseSyncJobService.schedulePeriodicSync(this)
    }
}
