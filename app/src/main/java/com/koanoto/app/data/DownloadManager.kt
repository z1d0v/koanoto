package com.koanoto.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.koanoto.app.BuildConfig
import com.koanoto.app.model.Episode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class DownloadManager(
    context: Context,
    baseHttp: OkHttpClient,
) {
    private val appCtx = context.applicationContext
    private val episodesDir = File(appCtx.filesDir, "episodes").apply { mkdirs() }
    private val activeCalls = ConcurrentHashMap<Long, Call>()

    private val http: OkHttpClient = baseHttp.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _progress = MutableStateFlow<Map<Long, Float>>(emptyMap())
    val progress: StateFlow<Map<Long, Float>> = _progress.asStateFlow()

    fun isDownloading(episodeId: Long): Boolean = activeCalls.containsKey(episodeId)

    fun cancelDownload(episodeId: Long): Boolean {
        val call = activeCalls.remove(episodeId)
        call?.cancel()
        runCatching { File(episodesDir, "ep_${episodeId}.part").delete() }
        clearProgress(episodeId)
        if (call != null) AppLog.i("Download", "Cancelled ep=$episodeId")
        return call != null
    }

    fun isOnUnmeteredWifi(): Boolean {
        val cm = appCtx.getSystemService(ConnectivityManager::class.java) ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun downloadEpisode(
        episode: Episode,
        authUsername: String = "",
        authPassword: String = "",
    ): Pair<String, Long> = withContext(Dispatchers.IO) {
        val url = episode.audioUrl.trim()
        if (url.isBlank() || url.startsWith("file://")) error("Invalid download URL")

        val target = File(episodesDir, "ep_${episode.id}.audio")
        val tmp = File(episodesDir, "ep_${episode.id}.part")
        setProgress(episode.id, 0.01f)

        try {
            val existingBytes = if (tmp.isFile) tmp.length().coerceAtLeast(0L) else 0L
            val result = runCatching {
                executeDownload(episode, url, tmp, target, existingBytes, authUsername, authPassword)
            }.recoverCatching { err ->
                // If a resumed Range request failed (e.g. HTTP 416 / CDN rejects Range / stale .part), wipe .part and retry cleanly from 0
                if (existingBytes > 0L && activeCalls.containsKey(episode.id)) {
                    AppLog.w("Download", "Resume failed for ep=${episode.id} (${err.message}); retrying from byte 0")
                    runCatching { tmp.delete() }
                    executeDownload(episode, url, tmp, target, 0L, authUsername, authPassword)
                } else {
                    throw err
                }
            }.getOrThrow()

            AppLog.i("Download", "Saved ep=${episode.id} (${result.second} bytes)")
            result
        } catch (t: Throwable) {
            if (!activeCalls.containsKey(episode.id)) {
                throw java.util.concurrent.CancellationException("Download cancelled")
            }
            AppLog.e("Download", "Failed ep=${episode.id}: ${t.message}", t)
            throw t
        } finally {
            activeCalls.remove(episode.id)
            clearProgress(episode.id)
        }
    }

    private fun executeDownload(
        episode: Episode,
        url: String,
        tmp: File,
        target: File,
        existingBytes: Long,
        authUsername: String,
        authPassword: String,
    ): Pair<String, Long> {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 16) Koanoto/${BuildConfig.VERSION_NAME}")
            .header("Accept", "*/*")
            // Prevent OkHttp auto-gzip from stripping Content-Length or breaking Range requests on audio CDNs
            .header("Accept-Encoding", "identity")
        if (authUsername.isNotBlank() || authPassword.isNotBlank()) {
            reqBuilder.header("Authorization", Credentials.basic(authUsername, authPassword))
        }
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        val call = http.newCall(reqBuilder.build())
        activeCalls[episode.id] = call

        call.execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
                if (resp.code in 400..499) runCatching { tmp.delete() }
                error("HTTP ${resp.code}")
            }
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            if (contentType.startsWith("text/html")) {
                runCatching { tmp.delete() }
                error("Server returned web page instead of audio")
            }
            val body = resp.body ?: error("Empty download response")
            val isResume = resp.code == 206 && existingBytes > 0L
            val serverLen = body.contentLength()
            val total = when {
                isResume && serverLen > 0L -> existingBytes + serverLen
                !isResume && serverLen > 0L -> serverLen
                episode.fileSizeBytes > 0L -> episode.fileSizeBytes
                else -> -1L
            }
            var copied = if (isResume) existingBytes else 0L
            setProgress(
                episode.id,
                if (total > 0L) (copied.toFloat() / total.toFloat()).coerceIn(0.02f, 0.99f) else 0.05f,
            )

            body.byteStream().use { input ->
                FileOutputStream(tmp, isResume).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var lastEmit = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        out.write(buf, 0, read)
                        copied += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 100L) {
                            lastEmit = now
                            val frac = if (total > 0L) {
                                (copied.toFloat() / total.toFloat()).coerceIn(0.02f, 0.99f)
                            } else {
                                // Smooth asymptotic progress when CDN omits Content-Length
                                (1f - 1f / (1f + copied / (12f * 1024f * 1024f))).coerceIn(0.05f, 0.95f)
                            }
                            setProgress(episode.id, frac)
                        }
                    }
                    out.flush()
                }
            }

            if (tmp.length() <= 0L) {
                runCatching { tmp.delete() }
                error("Downloaded file was empty")
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            return target.absolutePath to target.length()
        }
    }

    fun deleteFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    private fun setProgress(episodeId: Long, value: Float) {
        _progress.value = _progress.value + (episodeId to value)
    }

    private fun clearProgress(episodeId: Long) {
        _progress.value = _progress.value - episodeId
    }
}
