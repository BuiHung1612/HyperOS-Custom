package com.slowbuild.hyperoscustom

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings

/**
 * system_server watches the whitelist keys for us. HyperOS can silently drop this app's own ContentObserver
 * and screen receiver while the service keeps running; this trigger does not depend on either.
 * The job only wakes [GuardService], which owns every write and its throttle.
 */
class WhitelistWatchJob : JobService() {
    private val handler = Handler(Looper.getMainLooper())

    override fun onStartJob(params: JobParameters): Boolean {
        if (!SettingsGuard.isProtectionEnabled(this)) return false
        GuardService.request(this)
        // A content trigger fires once. Scheduling the same ID again replaces jobFinished() and keeps changes
        // made meanwhile. ponytail: fixed wait keeps the job's wakelock while the service repairs.
        handler.postDelayed({
            if (!SettingsGuard.isProtectionEnabled(this) || !schedule(this, force = true)) jobFinished(params, false)
        }, REPAIR_WINDOW_MS)
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        handler.removeCallbacksAndMessages(null)
        return SettingsGuard.isProtectionEnabled(this)
    }

    companion object {
        private const val JOB_ID = 426
        private const val REPAIR_WINDOW_MS = 1_000L

        internal fun watchedUris(context: Context): Set<Uri> =
            SettingsGuard.watchedKeys(context).mapTo(linkedSetOf()) { Settings.System.getUriFor(it) }

        /** Content-trigger jobs cannot be persisted; BootReceiver starts the service, which schedules again. */
        internal fun schedule(context: Context, force: Boolean = false): Boolean = try {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            val uris = watchedUris(context)
            val current = scheduler.getPendingJob(JOB_ID)?.triggerContentUris?.mapTo(hashSetOf()) { it.uri }
            if (!force && current == uris) true
            else scheduler.schedule(JobInfo.Builder(JOB_ID, ComponentName(context, WhitelistWatchJob::class.java))
                .apply { uris.forEach { addTriggerContentUri(JobInfo.TriggerContentUri(it, 0)) } }
                .setTriggerContentUpdateDelay(500).setTriggerContentMaxDelay(2_000).build()) == JobScheduler.RESULT_SUCCESS
        } catch (_: RuntimeException) { false }

        internal fun cancel(context: Context) = try {
            context.getSystemService(JobScheduler::class.java).cancel(JOB_ID)
        } catch (_: RuntimeException) { }
    }
}
