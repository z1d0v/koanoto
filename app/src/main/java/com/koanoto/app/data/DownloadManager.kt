package com.koanoto.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.koanoto.app.model.Episode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

class DownloadManager(
    context: Context,
    private val http: OkHttpClient,
) {
    private val appCtx = context.applicationContext
    private val episodesDir = File(appCtx.filesDir, "episodes").apply { mkdirs() }
    private val activeCalls = ConcurrentHashMap<Long, Call>()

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

    suspend fun downloadEpisode(episode: Episode): Pair<String, Long> = withContext(Dispatchers.IO) {
        val target = File(episodesDir, "ep_${episode.id}.audio")
        val tmp = File(episodesDir, "ep_${episode.id}.part")
        val existingBytes = if (tmp.isFile) tmp.length().coerceAtLeast(0L) else 0L
        setProgress(episode.id, 0.02f)
        try {
            val reqBuilder = Request.Builder()
                .url(episode.audioUrl)
                .header("User-Agent", "Koanoto/0.8 (Android)")
            if (existingBytes > 0L) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
            }
            val call = http.newCall(reqBuilder.build())
            activeCalls[episode.id] = call
            call.execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) error("Download HTTP ${resp.code}")
                val body = resp.body ?: error("Empty download response")
                val isResume = resp.code == 206 && existingBytes > 0L
                val total = if (isResume) {
                    existingBytes + body.contentLength().coerceAtLeast(0L)
                } else {
                    body.contentLength().coerceAtLeast(episode.fileSizeBytes)
                }
                var copied = if (isResume) existingBytes else 0L
                body.byteStream().use { input ->
                    FileOutputStream(tmp, isResume).use { out ->
                        val buf = ByteArray(16 * 1024)
                        var lastEmit = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read < 0) break
                            out.write(buf, 0, read)
                            copied += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L) {
                                lastEmit = now
                                val frac = if (total > 0L) (copied.toFloat() / total.toFloat()).coerceIn(0.02f, 0.99f) else 0.5f
                                setProgress(episode.id, frac)
                            }
                        }
                    }
                }
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                AppLog.i("Download", "Saved ep=${episode.id} (${target.length()} bytes)")
                target.absolutePath to target.length()
            }
        } catch (t: Throwable) {
            if (!activeCalls.containsKey(episode.id)) {
                throw java.util.concurrent.CancellationException("Download cancelled")
            }
            AppLog.e("Download", "Failed ep=${episode.id}", t)
            throw t
        } finally {
            activeCalls.remove(episode.id)
            clearProgress(episode.id)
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
