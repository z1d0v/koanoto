package com.koanoto.app.playback

import android.content.Context
import android.media.audiofx.DynamicsProcessing
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.koanoto.app.model.Episode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil

enum class SleepTimerMode {
    OFF,
    DURATION,
    END_OF_EPISODE,
}

data class SleepTimerState(
    val mode: SleepTimerMode = SleepTimerMode.OFF,
    val remainingSec: Int = 0,
) {
    val active: Boolean get() = mode != SleepTimerMode.OFF
}

data class PlaybackState(
    val episode: Episode? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val positionSec: Double = 0.0,
    val durationSec: Double = 0.0,
    val speed: Float = 1.0f,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val error: String = "",
) {
    val active: Boolean get() = episode != null
}

/**
 * Clean-room Media3 ExoPlayer wrapper for spoken-word podcast playback:
 * pitch-preserved variable speed, smart pause rewind, intro/outro skip, and fade-out sleep timer.
 */
class PodcastPlayer(context: Context) {
    private val appCtx = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    var onEpisodeCompleted: ((Episode) -> Unit)? = null
    var onProgressPersist: ((episodeId: Long, positionSec: Double, durationSec: Double) -> Unit)? = null
    var onPeriodicSync: ((PlaybackState) -> Unit)? = null

    private var player: ExoPlayer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var dynamicsSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var volumeLevelingEnabled: Boolean = false
    private var desiredSpeed: Float = 1.0f
    private var pausedAtMs: Long = 0L
    private var activeSkipOutroSec: Int = 0
    private var sleepEndAtMs: Long = 0L
    private var completedGuardEpisodeId: Long = -1L
    private var lastPersistElapsedMs: Long = 0L
    private var lastMediaSyncElapsedMs: Long = 0L

    private val tickRunnable = Runnable {
        tickInternal()
        rescheduleTicker()
    }

    private fun runMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block()
        else mainHandler.post(block)
    }

    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()
        // Spoken-word low-latency buffer tuning: start playback after ~600ms buffered instead of ExoPlayer's 2.5s video default
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // minBufferMs
                60_000, // maxBufferMs
                600,    // bufferForPlaybackMs (fast start)
                1_500,  // bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 16) Koanoto/0.9")
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)
        val mediaSourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(appCtx, httpFactory))
        return ExoPlayer.Builder(appCtx)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { p ->
                p.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying) {
                            enforceDesiredSpeed(p)
                            lastPersistElapsedMs = SystemClock.elapsedRealtime()
                        } else if (p.playbackState != Player.STATE_ENDED) {
                            pausedAtMs = System.currentTimeMillis()
                            persistNow(p)
                        }
                        syncFromPlayer(p)
                        onPeriodicSync?.invoke(_state.value)
                        lastMediaSyncElapsedMs = SystemClock.elapsedRealtime()
                        rescheduleTicker()
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            enforceDesiredSpeed(p)
                            applyVolumeLeveling(p, volumeLevelingEnabled)
                        }
                        if (playbackState == Player.STATE_ENDED) {
                            handleCompletion()
                        }
                        syncFromPlayer(p)
                        rescheduleTicker()
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        _state.value = _state.value.copy(
                            playing = false,
                            buffering = false,
                            error = error.message ?: "Playback failed",
                        )
                    }
                })
                player = p
            }
    }

    private fun enforceDesiredSpeed(p: ExoPlayer) {
        if (abs(p.playbackParameters.speed - desiredSpeed) > 0.001f) {
            p.setPlaybackParameters(PlaybackParameters(desiredSpeed, 1.0f))
        }
    }

    fun playEpisode(
        episode: Episode,
        speed: Float,
        skipIntroSec: Int = 0,
        skipOutroSec: Int = 0,
        autoPlay: Boolean = true,
        volumeLeveling: Boolean = volumeLevelingEnabled,
    ) {
        runMain {
            val p = ensurePlayer()
            val clampedSpeed = (Math.round(speed.coerceIn(0.5f, 3.0f) * 20f) / 20f)
            desiredSpeed = clampedSpeed
            volumeLevelingEnabled = volumeLeveling
            completedGuardEpisodeId = -1L
            activeSkipOutroSec = skipOutroSec.coerceAtLeast(0)
            pausedAtMs = 0L

            val local = episode.localFilePath?.let { File(it) }?.takeIf { it.isFile && it.length() > 0L }
            val uri = if (local != null) Uri.fromFile(local) else Uri.parse(episode.audioUrl)

            val startSec = when {
                episode.positionSec > 2.0 && (episode.durationSec <= 0.0 || episode.positionSec < episode.durationSec - 10.0) ->
                    episode.positionSec
                skipIntroSec > 0 -> skipIntroSec.toDouble()
                else -> 0.0
            }

            // Update state BEFORE prepare/play so synchronous STATE_READY callbacks read the new speed
            _state.value = _state.value.copy(
                episode = episode,
                playing = autoPlay,
                buffering = autoPlay && local == null,
                positionSec = startSec,
                durationSec = episode.durationSec,
                speed = clampedSpeed,
                error = "",
            )

            p.stop()
            p.clearMediaItems()
            p.volume = 1.0f
            p.setMediaItem(MediaItem.fromUri(uri))
            p.setPlaybackParameters(PlaybackParameters(clampedSpeed, 1.0f))
            p.prepare()
            if (startSec > 0.0) {
                p.seekTo((startSec * 1000.0).toLong())
            }
            if (autoPlay) p.play() else p.pause()
            p.setPlaybackParameters(PlaybackParameters(clampedSpeed, 1.0f))
            applyVolumeLeveling(p, volumeLevelingEnabled)
            lastPersistElapsedMs = SystemClock.elapsedRealtime()
            lastMediaSyncElapsedMs = lastPersistElapsedMs
            rescheduleTicker()
        }
    }

    fun updateEpisodeMetadata(episode: Episode) {
        val cur = _state.value
        if (cur.episode?.id == episode.id) {
            _state.value = cur.copy(episode = episode)
        }
    }

    fun togglePlayPause(smartRewindEnabled: Boolean) {
        runMain {
            val p = player ?: return@runMain
            if (p.isPlaying) {
                p.pause()
                pausedAtMs = System.currentTimeMillis()
                persistNow(p)
            } else {
                p.volume = 1.0f
                if (smartRewindEnabled && pausedAtMs > 0L) {
                    val pausedMs = System.currentTimeMillis() - pausedAtMs
                    val rewindMs = computeSmartRewindMs(pausedMs)
                    if (rewindMs > 0L) {
                        p.seekTo((p.currentPosition - rewindMs).coerceAtLeast(0L))
                    }
                }
                pausedAtMs = 0L
                p.play()
            }
            syncFromPlayer(p)
            rescheduleTicker()
        }
    }

    fun pause() {
        runMain {
            val p = player ?: return@runMain
            if (p.isPlaying) {
                p.pause()
                pausedAtMs = System.currentTimeMillis()
                persistNow(p)
                syncFromPlayer(p)
                rescheduleTicker()
            }
        }
    }

    fun seekTo(seconds: Double) {
        runMain {
            val p = player ?: return@runMain
            val durSec = (p.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.div(1000.0)) ?: _state.value.durationSec
            val clamped = if (durSec > 0.0) seconds.coerceIn(0.0, durSec) else seconds.coerceAtLeast(0.0)
            p.seekTo((clamped * 1000.0).toLong())
            _state.value = _state.value.copy(positionSec = clamped)
            persistNow(p)
            rescheduleTicker()
        }
    }

    fun skipBy(deltaSeconds: Int) {
        seekRelative(deltaSeconds.toDouble())
    }

    fun seekRelative(deltaSeconds: Double) {
        runMain {
            val p = player ?: return@runMain
            val targetSec = (p.currentPosition / 1000.0) + deltaSeconds
            seekTo(targetSec)
        }
    }

    fun setSpeed(speed: Float) {
        val clamped = (Math.round(speed.coerceIn(0.5f, 3.0f) * 20f) / 20f)
        runMain {
            desiredSpeed = clamped
            player?.setPlaybackParameters(PlaybackParameters(clamped, 1.0f))
            _state.value = _state.value.copy(speed = clamped)
            rescheduleTicker()
        }
    }

    fun setVolumeLeveling(enabled: Boolean) {
        runMain {
            volumeLevelingEnabled = enabled
            player?.let { applyVolumeLeveling(it, enabled) }
        }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        runMain {
            if (minutes <= 0) {
                cancelSleepTimer()
            } else {
                sleepEndAtMs = System.currentTimeMillis() + minutes * 60_000L
                _state.value = _state.value.copy(
                    sleepTimer = SleepTimerState(SleepTimerMode.DURATION, minutes * 60)
                )
                rescheduleTicker()
            }
        }
    }

    fun setSleepEndOfEpisode() {
        runMain {
            sleepEndAtMs = 0L
            _state.value = _state.value.copy(sleepTimer = SleepTimerState(SleepTimerMode.END_OF_EPISODE, 0))
            rescheduleTicker()
        }
    }

    fun cancelSleepTimer() {
        runMain {
            sleepEndAtMs = 0L
            player?.volume = 1.0f
            _state.value = _state.value.copy(sleepTimer = SleepTimerState())
            rescheduleTicker()
        }
    }

    private fun rescheduleTicker() {
        mainHandler.removeCallbacks(tickRunnable)
        val p = player ?: return
        val cur = _state.value
        if (!cur.active) return

        val sleepActive = cur.sleepTimer.mode == SleepTimerMode.DURATION && sleepEndAtMs > 0L
        if (!p.isPlaying && !sleepActive) return

        var delayMs = if (p.isPlaying) {
            computeNextTickDelayMs(p.currentPosition, desiredSpeed)
        } else {
            1_000L
        }
        if (sleepActive) {
            val remMs = (sleepEndAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
            if (remMs <= 12_000L) {
                delayMs = minOf(delayMs, 200L)
            }
        }
        mainHandler.postDelayed(tickRunnable, delayMs)
    }

    private fun tickInternal() {
        val p = player ?: return
        val cur = _state.value
        if (!cur.active) return

        val posSec = p.currentPosition.coerceAtLeast(0L) / 1000.0
        val durMs = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        val durSec = if (durMs > 0L) durMs / 1000.0 else cur.durationSec

        val updated = cur.copy(
            positionSec = posSec,
            durationSec = durSec,
            playing = p.isPlaying,
            buffering = p.playbackState == Player.STATE_BUFFERING,
        )
        _state.value = updated

        val nowElapsed = SystemClock.elapsedRealtime()
        if (p.isPlaying && nowElapsed - lastPersistElapsedMs >= 5_000L) {
            persistNow(p)
            lastPersistElapsedMs = nowElapsed
        }
        if (nowElapsed - lastMediaSyncElapsedMs >= 4_000L) {
            onPeriodicSync?.invoke(updated)
            lastMediaSyncElapsedMs = nowElapsed
        }

        // Outro auto-skip check
        if (p.isPlaying && activeSkipOutroSec > 0 && durSec > activeSkipOutroSec + 15.0) {
            if (posSec >= durSec - activeSkipOutroSec) {
                handleCompletion()
                return
            }
        }

        // Sleep timer check
        when (updated.sleepTimer.mode) {
            SleepTimerMode.DURATION -> {
                val remMs = (sleepEndAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
                val remSec = ((remMs + 999L) / 1000L).toInt()
                if (remMs <= 0L) {
                    p.pause()
                    p.volume = 1.0f
                    cancelSleepTimer()
                } else {
                    // Smooth 10-second fade-out
                    if (remMs <= 10_000L && p.isPlaying) {
                        p.volume = (remMs / 10_000f).coerceIn(0.05f, 1.0f)
                    }
                    _state.value = _state.value.copy(
                        sleepTimer = SleepTimerState(SleepTimerMode.DURATION, remSec)
                    )
                }
            }
            else -> Unit
        }
    }

    fun clear() {
        runMain {
            mainHandler.removeCallbacks(tickRunnable)
            sleepEndAtMs = 0L
            pausedAtMs = 0L
            player?.let { p ->
                p.pause()
                p.stop()
                p.clearMediaItems()
                p.volume = 1.0f
            }
            _state.value = PlaybackState(speed = desiredSpeed)
        }
    }

    fun persistProgress() {
        runMain {
            player?.let { persistNow(it) }
        }
    }

    fun release() {
        runMain {
            mainHandler.removeCallbacks(tickRunnable)
            releaseDynamics()
            player?.release()
            player = null
        }
    }

    private fun releaseDynamics() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { dynamicsProcessing?.release() }
        }
        dynamicsProcessing = null
        dynamicsSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    /**
     * Spoken-word loudness normalization via Android's native DynamicsProcessing (API 28+):
     * soft-knee multiband compressor + brick-wall limiter that lifts quiet whispers and tames
     * sudden shouts/ads without pumping background noise during silence.
     */
    private fun applyVolumeLeveling(p: ExoPlayer, enabled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        runCatching {
            val sessionId = p.audioSessionId
            if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return
            if (!enabled) {
                dynamicsProcessing?.enabled = false
                return
            }
            if (dynamicsProcessing == null || dynamicsSessionId != sessionId) {
                releaseDynamics()
                val cfg = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,     // stereo
                    false, // preEq
                    0,
                    true,  // multiband compressor
                    1,     // single full-range vocal band
                    false, // postEq
                    0,
                    true,  // brick-wall limiter
                ).build()
                val dp = DynamicsProcessing(0, sessionId, cfg)
                val band = DynamicsProcessing.MbcBand(
                    true,   // enabled
                    20000f, // cutoffHz (full band)
                    8f,     // attackTime ms — catches sudden laughs/peaks smoothly
                    180f,   // releaseTime ms — natural vocal decay without pumping
                    3.2f,   // ratio — levels whisper-vs-shout swings cleanly
                    -22f,   // threshold dB
                    6f,     // kneeWidth dB — soft transparent transition
                    -58f,   // noiseGateThreshold dB — keeps silence clean
                    1.2f,   // expanderRatio
                    4.0f,   // preGain dB — brings up quiet speech
                    3.5f,   // postGain dB — makeup gain
                )
                val limiter = DynamicsProcessing.Limiter(
                    true,   // inUse
                    true,   // enabled
                    0,      // linkGroup
                    1f,     // attackTime ms
                    60f,    // releaseTime ms
                    10f,    // ratio
                    -1.5f,  // threshold dB — prevents clipping/harsh peaks
                    0f,     // postGain dB
                )
                for (ch in 0 until 2) {
                    dp.setMbcBandByChannelIndex(ch, 0, band)
                    dp.setLimiterByChannelIndex(ch, limiter)
                }
                dynamicsProcessing = dp
                dynamicsSessionId = sessionId
            }
            dynamicsProcessing?.enabled = true
        }
    }

    private fun handleCompletion() {
        val cur = _state.value
        val ep = cur.episode ?: return
        if (completedGuardEpisodeId == ep.id) return
        completedGuardEpisodeId = ep.id
        mainHandler.removeCallbacks(tickRunnable)
        val p = player
        val playerDurSec = p?.duration?.takeIf { it != C.TIME_UNSET && it > 0 }?.div(1000.0) ?: 0.0
        val finalDurSec = maxOf(cur.durationSec, ep.durationSec, playerDurSec)
        p?.pause()
        if (cur.sleepTimer.mode == SleepTimerMode.END_OF_EPISODE) {
            cancelSleepTimer()
        }
        onEpisodeCompleted?.invoke(ep.copy(durationSec = finalDurSec))
    }

    private fun syncFromPlayer(p: ExoPlayer) {
        val cur = _state.value
        val durMs = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        val posSec = p.currentPosition.coerceAtLeast(0L) / 1000.0
        _state.value = cur.copy(
            playing = p.isPlaying,
            buffering = p.playbackState == Player.STATE_BUFFERING,
            positionSec = posSec,
            durationSec = if (durMs > 0) durMs / 1000.0 else cur.durationSec,
            error = if (p.isPlaying) "" else cur.error,
        )
    }

    private fun persistNow(p: ExoPlayer) {
        val ep = _state.value.episode ?: return
        val posSec = p.currentPosition.coerceAtLeast(0L) / 1000.0
        val durMs = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        val durSec = if (durMs > 0L) durMs / 1000.0 else ep.durationSec
        onProgressPersist?.invoke(ep.id, posSec, durSec)
    }

    companion object {
        fun computeSmartRewindMs(pausedDurationMs: Long): Long = when {
            pausedDurationMs >= 3_600_000L -> 10_000L
            pausedDurationMs >= 600_000L -> 5_000L
            pausedDurationMs >= 60_000L -> 2_000L
            else -> 0L
        }

        /**
         * Phase-locks UI clock ticks to the next whole media second at any playback speed so
         * 1x (1000ms), 1.25x (800ms), and 1.5x (667ms) advance with a steady metronomic cadence.
         */
        fun computeNextTickDelayMs(
            positionMs: Long,
            speed: Float,
            cushionMs: Long = 24L,
        ): Long {
            val safeSpeed = speed.coerceIn(0.5f, 3.0f)
            val remainderMs = positionMs.coerceAtLeast(0L) % 1000L
            val mediaMsToNextSecond = 1000L - remainderMs
            val wallMs = ceil(mediaMsToNextSecond / safeSpeed.toDouble()).toLong() + cushionMs
            return wallMs.coerceIn(20L, 1_050L)
        }
    }
}
