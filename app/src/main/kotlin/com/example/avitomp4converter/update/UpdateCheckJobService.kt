package com.example.avitomp4converter.update

import android.annotation.SuppressLint
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.avitomp4converter.data.AppPreferences

@SuppressLint("SpecifyJobSchedulerIdRange")
class UpdateCheckJobService : JobService() {

    companion object {
        private const val JOB_ID = 4001
        private const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L // Every 6 hours in background

        fun schedulePeriodic(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (scheduler.allPendingJobs.any { it.id == JOB_ID }) return

            val component = ComponentName(context, UpdateCheckJobService::class.java)
            val jobInfo = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .setPeriodic(CHECK_INTERVAL_MS)
                .build()

            runCatching { scheduler.schedule(jobInfo) }
        }

        fun cancelPeriodic(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            runCatching { scheduler.cancel(JOB_ID) }
        }
    }

    override fun onStartJob(params: JobParameters?): Boolean {
        val settings = AppPreferences.load(applicationContext)
        if (!settings.autoUpdateEnabled) {
            jobFinished(params, false)
            return false
        }

        GitHubUpdateManager.checkForUpdates(
            context = applicationContext,
            manual = false,
            onComplete = { jobFinished(params, false) }
        )
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}
