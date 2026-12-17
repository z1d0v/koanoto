package com.koanoto.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import com.koanoto.app.data.DirectoryClient
import com.koanoto.app.data.DownloadManager
import com.koanoto.app.data.PodcastDatabase
import com.koanoto.app.data.PodcastRepository
import com.koanoto.app.data.SettingsStore
import com.koanoto.app.playback.FeedSyncJobService
import com.koanoto.app.playback.PodcastPlayer
import okhttp3.OkHttpClient

class PodcastApplication : Application(), ImageLoaderFactory {

    lateinit var settingsStore: SettingsStore
        private set
    lateinit var database: PodcastDatabase
        private set
    lateinit var directoryClient: DirectoryClient
        private set
    lateinit var downloadManager: DownloadManager
        private set
    lateinit var repository: PodcastRepository
        private set
    lateinit var player: PodcastPlayer
        private set

    override fun onCreate() {
        super.onCreate()
        settingsStore = SettingsStore(this)
        database = PodcastDatabase(this)
        directoryClient = DirectoryClient()
        downloadManager = DownloadManager(this, directoryClient.http)
        repository = PodcastRepository(database, directoryClient, downloadManager)
        player = PodcastPlayer(this)
        FeedSyncJobService.syncSchedule(this, settingsStore.settings.value.backgroundRefresh)
    }

    override fun newImageLoader(): ImageLoader {
        val imageHttp: OkHttpClient = directoryClient.http.newBuilder()
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) Koanoto/${BuildConfig.VERSION_NAME}")
                    .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                    .build()
                chain.proceed(req)
            }
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(imageHttp)
            .components { add(SvgDecoder.Factory()) }
            .crossfade(200)
            .build()
    }
}
