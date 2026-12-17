package com.koanoto.app.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.MediaBrowserServiceCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.koanoto.app.MainActivity
import com.koanoto.app.PodcastApplication
import com.koanoto.app.R
import com.koanoto.app.model.Episode
import com.koanoto.app.model.EpisodeState
import com.koanoto.app.model.QueueEntry
import com.koanoto.app.model.SavedSortOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground MediaBrowserServiceCompat supporting lock-screen / Bluetooth controls,
 * background playback survival after swiping the app from Android Recents,
 * and an Android Auto browse tree (Saved & Inbox).
 */
class PodcastMediaService : MediaBrowserServiceCompat() {

    companion object {
        private const val CHANNEL_ID = "koanoto_playback"
        private const val NOTIF_ID = 5201
        private const val ACTION_SKIP_BACK = "com.koanoto.app.SKIP_BACK"
        private const val ACTION_TOGGLE = "com.koanoto.app.TOGGLE"
        private const val ACTION_SKIP_FWD = "com.koanoto.app.SKIP_FWD"

        private const val ROOT_ID = "koanoto_root"
        private const val TAB_SAVED = "koanoto_saved"
        private const val TAB_INBOX = "koanoto_inbox"
        private const val EP_PREFIX = "ep:"

        @Volatile var onPlayPause: (() -> Unit)? = null
        @Volatile var onSkipBack: (() -> Unit)? = null
        @Volatile var onSkipForward: (() -> Unit)? = null
        @Volatile var onSeekToMs: ((Long) -> Unit)? = null

        @Volatile private var lastTitle: String = ""
        @Volatile private var lastShow: String = ""
        @Volatile private var lastPlaying: Boolean = false
        @Volatile private var lastPositionMs: Long = 0L
        @Volatile private var lastDurationMs: Long = 0L
        @Volatile private var lastSpeed: Float = 1.0f
        @Volatile private var lastArt: Bitmap? = null

        fun sync(
            context: Context,
            active: Boolean,
            playing: Boolean,
            title: String,
            showTitle: String,
            positionMs: Long,
            durationMs: Long,
            speed: Float,
            artwork: Bitmap?,
        ) {
            if (!active || title.isBlank()) {
                lastPlaying = false
                runCatching { context.stopService(Intent(context, PodcastMediaService::class.java)) }
                return
            }
            lastTitle = title
            lastShow = showTitle
            lastPlaying = playing
            lastPositionMs = positionMs
            lastDurationMs = durationMs
            lastSpeed = speed
            lastArt = artwork
            val intent = Intent(context, PodcastMediaService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }

    private lateinit var session: MediaSessionCompat
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val app: PodcastApplication?
        get() = application as? PodcastApplication

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        session = MediaSessionCompat(this, "KoanotoSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { handleToggle() }
                override fun onPause() { handleToggle() }
                override fun onSkipToNext() { handleSkipForward() }
                override fun onSkipToPrevious() { handleSkipBack() }
                override fun onFastForward() { handleSkipForward() }
                override fun onRewind() { handleSkipBack() }
                override fun onSeekTo(pos: Long) { handleSeekTo(pos) }
                override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
                    val id = mediaId?.removePrefix(EP_PREFIX)?.toLongOrNull() ?: return
                    playEpisodeFromBackground(id)
                }
            })
            isActive = true
        }
        sessionToken = session.sessionToken
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SKIP_BACK -> handleSkipBack()
            ACTION_TOGGLE -> handleToggle()
            ACTION_SKIP_FWD -> handleSkipForward()
        }
        updateSessionAndNotification()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playing seamlessly if the user swipes Koanoto from Recents while listening.
        if (!lastPlaying) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    // ---- Android Auto / MediaBrowser browse tree ----

    override fun onGetRoot(
        clientPackageName: String,
        clientUid: Int,
        rootHints: Bundle?,
    ): BrowserRoot = BrowserRoot(ROOT_ID, null)

    override fun onLoadChildren(
        parentId: String,
        result: Result<MutableList<MediaBrowserCompat.MediaItem>>,
    ) {
        when (parentId) {
            ROOT_ID -> {
                val items = mutableListOf(
                    browsableFolder(TAB_SAVED, "Saved", "Episodes you kept to listen to"),
                    browsableFolder(TAB_INBOX, "Inbox", "Latest from shows you follow"),
                )
                result.sendResult(items)
            }
            TAB_SAVED -> {
                result.detach()
                serviceScope.launch {
                    val a = app
                    val list = if (a == null) {
                        mutableListOf()
                    } else {
                        val order = a.settingsStore.settings.value.savedSortOrder
                        val raw = a.database.getQueue()
                        val sorted = when (order) {
                            SavedSortOrder.LAST_SAVED -> raw.sortedByDescending { it.queueId }
                            SavedSortOrder.PUBLISHED -> raw.sortedWith(
                                compareByDescending<QueueEntry> { it.episode.publishedAt }.thenByDescending { it.queueId }
                            )
                        }
                        sorted.map { playableItem(it.episode) }.toMutableList()
                    }
                    result.sendResult(list)
                }
            }
            TAB_INBOX -> {
                result.detach()
                serviceScope.launch {
                    val a = app
                    val list = a?.database?.getInboxEpisodes()
                        ?.take(40)
                        ?.map { playableItem(it) }
                        ?.toMutableList()
                        ?: mutableListOf()
                    result.sendResult(list)
                }
            }
            else -> result.sendResult(mutableListOf())
        }
    }

    private fun browsableFolder(id: String, title: String, subtitle: String): MediaBrowserCompat.MediaItem {
        val desc = MediaDescriptionCompat.Builder()
            .setMediaId(id)
            .setTitle(title)
            .setSubtitle(subtitle)
            .build()
        return MediaBrowserCompat.MediaItem(desc, MediaBrowserCompat.MediaItem.FLAG_BROWSABLE)
    }

    private fun playableItem(ep: Episode): MediaBrowserCompat.MediaItem {
        val desc = MediaDescriptionCompat.Builder()
            .setMediaId("$EP_PREFIX${ep.id}")
            .setTitle(ep.title)
            .setSubtitle(ep.showTitle)
            .apply {
                if (ep.effectiveArtwork.isNotBlank()) {
                    setIconUri(Uri.parse(ep.effectiveArtwork))
                }
            }
            .build()
        return MediaBrowserCompat.MediaItem(desc, MediaBrowserCompat.MediaItem.FLAG_PLAYABLE)
    }

    private fun playEpisodeFromBackground(episodeId: Long) {
        val a = app ?: return
        serviceScope.launch {
            val ep = a.database.getEpisodeById(episodeId) ?: return@launch
            val show = a.database.getShowById(ep.showId)
            val s = a.settingsStore.settings.value
            if (ep.state == EpisodeState.NEW || ep.state == EpisodeState.ARCHIVED) {
                a.database.updateEpisodeState(ep.id, EpisodeState.IN_PROGRESS)
            }
            a.settingsStore.lastEpisodeId = ep.id
            withContext(Dispatchers.Main) {
                a.player.playEpisode(
                    episode = ep,
                    speed = show?.speedOverride ?: s.defaultSpeed,
                    skipIntroSec = show?.skipIntroSec ?: 0,
                    skipOutroSec = show?.skipOutroSec ?: 0,
                    autoPlay = true,
                    volumeLeveling = s.volumeLeveling,
                )
                lastTitle = ep.title
                lastShow = ep.showTitle
                lastPlaying = true
                lastPositionMs = (ep.positionSec * 1000.0).toLong()
                lastDurationMs = (ep.durationSec * 1000.0).toLong()
                lastSpeed = show?.speedOverride ?: s.defaultSpeed
                updateSessionAndNotification()
            }
        }
    }

    private fun handleToggle() {
        val cb = onPlayPause
        if (cb != null) {
            cb()
            return
        }
        val a = app ?: return
        val s = a.settingsStore.settings.value
        a.player.togglePlayPause(s.smartRewind)
        lastPlaying = !lastPlaying
        updateSessionAndNotification()
    }

    private fun handleSkipBack() {
        val cb = onSkipBack
        if (cb != null) {
            cb()
            return
        }
        val a = app ?: return
        a.player.seekRelative(-a.settingsStore.settings.value.skipBackSec.toDouble())
    }

    private fun handleSkipForward() {
        val cb = onSkipForward
        if (cb != null) {
            cb()
            return
        }
        val a = app ?: return
        a.player.seekRelative(a.settingsStore.settings.value.skipForwardSec.toDouble())
    }

    private fun handleSeekTo(posMs: Long) {
        val cb = onSeekToMs
        if (cb != null) {
            cb(posMs)
            return
        }
        app?.player?.seekTo(posMs / 1000.0)
    }

    private fun updateSessionAndNotification() {
        val state = if (lastPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackStateCompat.ACTION_FAST_FORWARD or
                        PlaybackStateCompat.ACTION_REWIND or
                        PlaybackStateCompat.ACTION_SEEK_TO
                )
                .setState(state, lastPositionMs, if (lastPlaying) lastSpeed else 0f)
                .build()
        )
        session.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, lastTitle)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, lastShow)
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, lastDurationMs)
                .apply { lastArt?.let { putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, it) } }
                .build()
        )
        if (lastTitle.isNotBlank()) {
            startForeground(NOTIF_ID, buildNotification())
        }
    }

    private fun actionPending(action: String, code: Int): PendingIntent =
        PendingIntent.getService(
            this,
            code,
            Intent(this, PodcastMediaService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val toggleIcon = if (lastPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val toggleLabel = if (lastPlaying) "Pause" else "Play"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(lastTitle.ifBlank { "Koanoto" })
            .setContentText(lastShow)
            .setLargeIcon(lastArt)
            .setContentIntent(openIntent)
            .setOngoing(lastPlaying)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_rew, "Back", actionPending(ACTION_SKIP_BACK, 1))
            .addAction(toggleIcon, toggleLabel, actionPending(ACTION_TOGGLE, 2))
            .addAction(android.R.drawable.ic_media_ff, "Forward", actionPending(ACTION_SKIP_FWD, 3))
            .setStyle(MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Koanoto Playback", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                }
            )
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        session.isActive = false
        session.release()
        super.onDestroy()
    }
}
