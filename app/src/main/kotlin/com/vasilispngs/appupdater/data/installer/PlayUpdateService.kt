package com.vasilispngs.appupdater.data.installer

import android.app.Notification
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle
import android.os.SystemClock
import com.vasilispngs.appupdater.AppUpdaterApplication
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.data.model.ErrorCode
import com.vasilispngs.appupdater.data.model.Failure
import com.vasilispngs.appupdater.data.model.InstallEvent
import com.vasilispngs.appupdater.data.model.PlayUpdate
import com.vasilispngs.appupdater.ui.latestOnPlay
import com.vasilispngs.appupdater.ui.text
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class PlayUpdateService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val running = HashMap<Int, Job>()
    private val retrying = ConcurrentHashMap.newKeySet<Int>()

    override fun onStartJob(params: JobParameters): Boolean {
        retrying.remove(params.jobId)
        val update = params.extras.toPlayUpdate()
        val notifications = getSystemService(NotificationManager::class.java)
        createUpdatesChannel()
        setNotification(params, params.jobId, progress(update, null), JOB_END_NOTIFICATION_POLICY_REMOVE)
        val onProgress = rateLimited { setNotification(params, params.jobId, progress(update, it), JOB_END_NOTIFICATION_POLICY_REMOVE) }
        running[params.jobId] = scope.launch {
            val currentJob = coroutineContext[Job]
            try {
                val event = (application as AppUpdaterApplication).container.installs.runPlayUpdate(
                    update,
                    isRetrying = { params.jobId in retrying },
                    onSize = { updateEstimatedNetworkBytes(params, it.coerceAtLeast(0), 0) },
                    onProgress = onProgress
                )
                event?.let { notifications.notify(update.packageName, RESULT_ID, result(update, it)) }
                jobFinished(params, false)
            } finally {
                if (running[params.jobId] === currentJob) running.remove(params.jobId)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        val retry = params.stopReason in RETRYABLE_STOP_REASONS
        if (retry) retrying.add(params.jobId)
        running.remove(params.jobId)?.cancel()
        val update = params.extras.toPlayUpdate()
        val installs = (application as AppUpdaterApplication).container.installs
        if (retry) {
            installs.markPlayPending(update.packageName)
            return true
        }
        installs.clearPlayState(update.packageName)
        if (params.stopReason != JobParameters.STOP_REASON_CANCELLED_BY_APP &&
            params.stopReason != JobParameters.STOP_REASON_USER
        ) {
            val event = InstallEvent.Failed(Failure.NotInstalled, ErrorCode.Named("STOP_REASON_${params.stopReason}"))
            installs.report(event)
            getSystemService(NotificationManager::class.java).notify(update.packageName, RESULT_ID, result(update, event))
        }
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun progress(update: PlayUpdate, progress: Float?): Notification =
        Notification.Builder(this, UPDATES_CHANNEL)
            .setSmallIcon(R.drawable.ic_updates)
            .setContentTitle(update.appName)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setProgress(PERCENT, ((progress ?: 0f) * PERCENT).toInt(), progress == null)
            .setContentIntent(openApp())
            .setOngoing(true)
            .build()

    private fun result(update: PlayUpdate, event: InstallEvent): Notification =
        Notification.Builder(this, UPDATES_CHANNEL)
            .setSmallIcon(R.drawable.ic_updates)
            .apply {
                when (event) {
                    is InstallEvent.Failed -> details(update.appName, event.text(resources))
                    is InstallEvent.FinishedFromPlay ->
                        details(getString(R.string.update_installed, event.appName), event.latestOnPlay(resources))
                    else -> setContentTitle(event.text(resources))
                }
            }
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()

    private fun Notification.Builder.details(title: String, text: String) {
        setContentTitle(title)
        setContentText(text)
        setStyle(Notification.BigTextStyle().bigText(text))
    }

    companion object {
        private const val RESULT_ID = 1
        private const val JOB_ID_BASE = 1_000
        private const val JOB_ID_SPAN = 1_000_000_000
        private const val PERCENT = 100
        private const val PACKAGE_NAME = "package_name"
        private const val APP_NAME = "app_name"
        private const val VERSION_NAME = "version_name"
        private const val VERSION_CODE = "version_code"
        private const val LATEST = "latest"
        private const val PROGRESS_INTERVAL_MILLIS = 200L
        private val RETRYABLE_STOP_REASONS = setOf(
            JobParameters.STOP_REASON_CONSTRAINT_CONNECTIVITY,
            JobParameters.STOP_REASON_DEVICE_STATE,
            JobParameters.STOP_REASON_PREEMPT,
            JobParameters.STOP_REASON_SYSTEM_PROCESSING
        )

        private fun jobId(packageName: String): Int =
            JOB_ID_BASE + ((packageName.hashCode() and Int.MAX_VALUE) % JOB_ID_SPAN)

        private fun rateLimited(post: (Float?) -> Unit): (Float?) -> Unit {
            val posted = AtomicLong(SystemClock.elapsedRealtime())
            return { progress ->
                val now = SystemClock.elapsedRealtime()
                if (progress == null) {
                    posted.set(now)
                    post(null)
                } else {
                    val last = posted.get()
                    if (now - last >= PROGRESS_INTERVAL_MILLIS && posted.compareAndSet(last, now)) {
                        post(progress)
                    }
                }
            }
        }

        internal fun schedule(context: Context, update: PlayUpdate): Boolean =
            context.getSystemService(JobScheduler::class.java).schedule(
                JobInfo.Builder(jobId(update.packageName), ComponentName(context, PlayUpdateService::class.java))
                    .setUserInitiated(true)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setExtras(update.toExtras())
                    .build()
            ) == JobScheduler.RESULT_SUCCESS

        internal fun cancel(context: Context, packageName: String) {
            context.getSystemService(JobScheduler::class.java)?.cancel(jobId(packageName))
        }

        internal fun pendingPackages(context: Context): Set<String> =
            context.getSystemService(JobScheduler::class.java)
                ?.allPendingJobs
                .orEmpty()
                .filter { it.service.className == PlayUpdateService::class.java.name }
                .mapNotNull { it.extras.getString(PACKAGE_NAME)?.takeIf(String::isNotEmpty) }
                .toSet()

        private fun PlayUpdate.toExtras(): PersistableBundle = PersistableBundle().apply {
            putString(PACKAGE_NAME, packageName)
            putString(APP_NAME, appName)
            putString(VERSION_NAME, versionName)
            putLong(VERSION_CODE, versionCode)
            putBoolean(LATEST, latest)
        }

        private fun PersistableBundle.toPlayUpdate(): PlayUpdate = PlayUpdate(
            packageName = getString(PACKAGE_NAME).orEmpty(),
            appName = getString(APP_NAME).orEmpty(),
            versionName = getString(VERSION_NAME).orEmpty(),
            versionCode = getLong(VERSION_CODE),
            latest = getBoolean(LATEST)
        )
    }
}
