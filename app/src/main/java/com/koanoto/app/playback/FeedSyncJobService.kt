package com.koanoto.app.playback

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.koanoto.app.MainActivity
import com.koanoto.app.PodcastApplication
import com.koanoto.app.R
import com.koanoto.app.data.AppLog
import com.koanoto.app.model.Episode
import com.koanoto.app.model.PodcastShow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Zero-dependency native Android JobService for periodic background feed sync,
 * opt-in per-show new-episode notifications, and optional Wi-Fi auto-download of Saved episodes.
 */
class FeedSyncJobService : JobService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runningJob: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as? PodcastApplication ?: return false
        runningJob = scope.launch {
            try {
                val s = app.settingsStore.settings.value
                if (s.backgroundRefresh) {
                    val res = app.repository.refreshAllShowsDetailed()
                    res.notifiedShows.forEach { (show, newEps) ->
                        postNewEpisodesNotification(show, newEps)
                    }
                }
                if (s.autoDownloadSaved) {
                    app.repository.autoDownloadSavedIfWifi()
                }
            } catch (t: Throwable) {
                AppLog.e("FeedSyncJob", "Background sync failed", t)
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        runningJob?.cancel()
        return true
    }

    private fun postNewEpisodesNotification(show: PodcastShow, newEpisodes: List<Episode>) {
        if (newEpisodes.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_NEW_EPISODES,
                "New episodes",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Opt-in notifications when followed shows publish a new episode"
            }
            nm.createNotificationChannel(ch)
        }
        val openIntent = PendingIntent.getActivity(
            this,
            show.id.toInt(),
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val contentText = if (newEpisodes.size == 1) {
            newEpisodes.first().title
        } else {
            "${newEpisodes.size} new episodes · ${newEpisodes.first().title}"
        }
        val notif = NotificationCompat.Builder(this, CHANNEL_NEW_EPISODES)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(show.title)
            .setContentText(contentText)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_BASE_ID + (show.id % 1000).toInt(), notif)
    }

    companion object {
        private const val JOB_ID = 7104
        private const val PERIOD_MS = 4 * 60 * 60 * 1000L // every 4 hours
        private const val CHANNEL_NEW_EPISODES = "koanoto_new_episodes"
        private const val NOTIF_BASE_ID = 6200

        fun syncSchedule(context: Context, enabled: Boolean) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (!enabled) {
                scheduler.cancel(JOB_ID)
                AppLog.i("FeedSyncJob", "Cancelled periodic background sync")
                return
            }
            val component = ComponentName(context.applicationContext, FeedSyncJobService::class.java)
            val info = JobInfo.Builder(JOB_ID, component)
                .setPeriodic(PERIOD_MS)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build()
            scheduler.schedule(info)
            AppLog.i("FeedSyncJob", "Scheduled periodic background sync (4h)")
        }
    }
}
