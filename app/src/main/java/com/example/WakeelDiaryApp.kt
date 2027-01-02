package com.example

import android.app.Application
import com.example.billing.SubscriptionManager
import com.example.cloud.CloudRepository
import com.example.data.DiaryRepository
import com.example.data.WakeelDatabase
import com.example.network.DsjApiClient
import com.example.notifications.ReminderScheduler
import com.google.firebase.firestore.FirebaseFirestore

class AppContainer(application: Application) {
    val database: WakeelDatabase = WakeelDatabase.getInstance(application)
    val apiClient: DsjApiClient = DsjApiClient(application)
    val repository: DiaryRepository = DiaryRepository(database.diaryDao(), apiClient)
    val reminderScheduler: ReminderScheduler = ReminderScheduler(application)
    val subscriptionManager: SubscriptionManager = SubscriptionManager()
    val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(
        application.getString(R.string.firestore_database_id),
    )
    val cloudRepository: CloudRepository = CloudRepository(firestore)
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
