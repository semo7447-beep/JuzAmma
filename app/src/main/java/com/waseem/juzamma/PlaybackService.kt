package com.waseem.juzamma

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

// مشغّل واحد للتطبيق كله: الشاشة والخدمة اللي تشغّل في الخلفية يستخدمونه مع بعض
object PlayerHolder {
    @Volatile private var player: ExoPlayer? = null

    fun get(context: Context): ExoPlayer = player ?: synchronized(this) {
        player ?: ExoPlayer.Builder(context.applicationContext)
            // يطلب الصوت من الجوال (يوقف لو جاتك مكالمة)، ويوقف لو فصلت السماعة
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            // يخلي الجوال صاحي والإنترنت شغّال وهو يقرأ والشاشة مقفلة
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .also { player = it }
    }

    fun release() {
        synchronized(this) {
            player?.release()
            player = null
        }
    }
}

// معلومات المقطع اللي تظهر في الإشعار وشاشة القفل والسيارة (السورة والقارئ)
fun MediaItem.Builder.quranInfo(title: String, reciter: String): MediaItem.Builder =
    setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setDisplayTitle(title)
            .setArtist(reciter)
            .setAlbumTitle("جزء عمّ")
            .setArtworkUri(Uri.parse("android.resource://com.waseem.juzamma/" + R.mipmap.ic_launcher))
            .build()
    )

// خدمة التشغيل في الخلفية: تخلي القراءة شغّالة مع قفل الشاشة، وتعرض إشعار فيه أزرار التحكم
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, PlayerHolder.get(this)).setSessionActivity(open).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    // سكّرت التطبيق من قائمة التطبيقات: إذا ما فيه شي يقرأ نوقف الخدمة
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.release()
        session = null
        PlayerHolder.release()
        super.onDestroy()
    }
}
