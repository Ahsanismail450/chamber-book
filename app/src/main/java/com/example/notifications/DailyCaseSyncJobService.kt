package com.example.notifications

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.WakeelDiaryApp
import com.example.network.NetworkResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Best-effort periodic 24-hour background sync using Android's native JobScheduler.
 * Refreshes pending online-linked cases via GET /casedetail/{uuid} (zero captcha required
 * once UUID is saved; no automatic captcha solving). Preserves all lawyer-owned notes
 * and manual dates, flags failed refreshes for manual verification, and notifies on changes.
 */
class DailyCaseSyncJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var syncJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val app = applicationContext as? WakeelDiaryApp ?: return false
        syncJob = serviceScope.launch {
            var needsReschedule = false
            try {
                val repo = app.container.repository
                val scheduler = app.container.reminderScheduler
                val settings = repo.getSettings()
                val isUrdu = settings.language == "ur"

                val targets = repo.getAllActiveCasesSnapshot()
                    .filter {
                        !it.status.contains("disposed", true) &&
                            it.uuid.isNotBlank() &&
                            !it.tag.equals("Sample", ignoreCase = true)
                    }

                if (targets.isNotEmpty()) {
                    var updatedCount = 0
                    var consecutiveFailures = 0
                    val changedLines = mutableListOf<String>()

                    for (item in targets) {
                        when (val res = repo.refreshCase(item.id)) {
                            is NetworkResult.Success -> {
                                updatedCount++
                                consecutiveFailures = 0
                                val updated = res.data
                                if (updated.changedFlag && updated.changeMessage.isNotBlank() && updated.changeMessage != item.changeMessage) {
                                    val label = if (isUrdu && updated.titleUr.isNotBlank()) updated.titleUr else updated.titleEn
                                    changedLines.add("• #${updated.caseNo} $label: ${updated.changeMessage}")
                                }
                            }
                            is NetworkResult.Error -> {
                                consecutiveFailures++
                                if (consecutiveFailures >= 3) {
                                    needsReschedule = true
                                    break
                                }
                            }
                        }
                    }

                    // Reschedule 1-day, morning, and 1-hour-before hearing alerts with fresh dates
                    val allCases = repo.allCasesWithDetails.first()
                    scheduler.rescheduleAll(allCases, settings)

                    if (changedLines.isNotEmpty()) {
                        scheduler.sendAutoSyncSummaryNotification(
                            changedSummaries = changedLines,
                            checkedCount = updatedCount,
                            isUrdu = isUrdu,
                        )
                    }
                }
            } catch (_: Exception) {
                needsReschedule = true
            } finally {
                jobFinished(params, needsReschedule)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        syncJob?.cancel()
        return true
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val JOB_ID = 24001
        private const val INTERVAL_24H_MS = 24L * 60L * 60L * 1000L

        fun schedulePeriodicSync(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            // Avoid canceling/resetting an already scheduled 24h job unnecessarily
            val existing = scheduler.getPendingJob(JOB_ID)
            if (existing != null) return

            val component = ComponentName(context, DailyCaseSyncJobService::class.java)
            val jobInfo = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(INTERVAL_24H_MS)
                .setPersisted(true)
                .setBackoffCriteria(30L * 60L * 1000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build()

            runCatching { scheduler.schedule(jobInfo) }
        }
    }
}
