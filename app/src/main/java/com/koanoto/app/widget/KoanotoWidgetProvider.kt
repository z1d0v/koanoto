package com.koanoto.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.koanoto.app.MainActivity
import com.koanoto.app.R
import com.koanoto.app.playback.PodcastMediaService

class KoanotoWidgetProvider : AppWidgetProvider() {

    companion object {
        private const val ACTION_PLAY_PAUSE = "com.koanoto.app.WIDGET_TOGGLE"
        private const val ACTION_SKIP_BACK = "com.koanoto.app.WIDGET_BACK"
        private const val ACTION_SKIP_FWD = "com.koanoto.app.WIDGET_FWD"

        @Volatile private var lastTitle: String = "Ready to listen"
        @Volatile private var lastMeta: String = "KOANOTO"
        @Volatile private var lastPlaying: Boolean = false

        fun updateAll(context: Context, title: String, meta: String, playing: Boolean) {
            lastTitle = title.ifBlank { "Ready to listen" }
            lastMeta = meta.ifBlank { "KOANOTO" }
            lastPlaying = playing
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, KoanotoWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = buildViews(context)
            ids.forEach { mgr.updateAppWidget(it, views) }
        }

        private fun buildViews(context: Context): RemoteViews {
            val openIntent = PendingIntent.getActivity(
                context,
                10,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            fun broadcast(action: String, reqCode: Int): PendingIntent = PendingIntent.getBroadcast(
                context,
                reqCode,
                Intent(context, KoanotoWidgetProvider::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return RemoteViews(context.packageName, R.layout.widget_koanoto).apply {
                setTextViewText(R.id.widget_title, lastTitle)
                setTextViewText(R.id.widget_show, lastMeta)
                setImageViewResource(
                    R.id.widget_play_pause,
                    if (lastPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                )
                setOnClickPendingIntent(R.id.widget_root, openIntent)
                setOnClickPendingIntent(R.id.widget_play_pause, broadcast(ACTION_PLAY_PAUSE, 11))
                setOnClickPendingIntent(R.id.widget_skip_back, broadcast(ACTION_SKIP_BACK, 12))
                setOnClickPendingIntent(R.id.widget_skip_fwd, broadcast(ACTION_SKIP_FWD, 13))
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = buildViews(context)
        appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PLAY_PAUSE -> PodcastMediaService.onPlayPause?.invoke()
            ACTION_SKIP_BACK -> PodcastMediaService.onSkipBack?.invoke()
            ACTION_SKIP_FWD -> PodcastMediaService.onSkipForward?.invoke()
        }
    }
}
