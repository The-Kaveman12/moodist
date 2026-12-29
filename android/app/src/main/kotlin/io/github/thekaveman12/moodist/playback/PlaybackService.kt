package io.github.thekaveman12.moodist.playback

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.thekaveman12.moodist.MainActivity
import io.github.thekaveman12.moodist.R
import io.github.thekaveman12.moodist.container
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

const val PLAYBACK_CHANNEL = "playback"

/** Keeps playback alive in the background, and shows its controls. */
class PlaybackService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val playback by lazy { container.playback }
    private lateinit var session: MediaSession
    private var foreground = false

    override fun onCreate() {
        super.onCreate()
        session = MediaSession(this, "Moodist").apply {
            setCallback(object : MediaSession.Callback() {
                // Going through a foreground start: Android 15 grants audio focus only to the app on screen or
                // to a foreground service, and this one is in the background while paused.
                override fun onPlay() = start(this@PlaybackService, ACTION_PLAY)
                override fun onPause() = playback.pauseAll()
                override fun onStop() = playback.pauseAll()
            })
            isActive = true
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> playback.pauseAll()
            ACTION_DISMISS -> {
                // Android 13 and later let people swipe the notification away during playback.
                if (!playback.active) stopSelf()
                return START_NOT_STICKY
            }
        }
        // Android requires this after every foreground start, even if playback has stopped again meanwhile.
        if (intent?.action != ACTION_PAUSE) enterForeground()
        if (intent?.action == ACTION_PLAY) playback.resumeAll()
        if (!observing) observe()
        return START_NOT_STICKY
    }

    private var observing = false

    private fun observe() {
        observing = true
        scope.launch { playback.nowPlaying.collect(::show) }
    }

    private fun show(playing: NowPlaying) {
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, playing.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, getString(R.string.app_name))
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork)
                .build(),
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP,
                )
                .setState(
                    if (playing.active) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    if (playing.active) 1f else 0f,
                )
                .build(),
        )
        if (playing.active) {
            if (foreground) notificationManager.notify(NOTIFICATION_ID, notification(playing)) else enterForeground()
        } else {
            notificationManager.notify(NOTIFICATION_ID, notification(playing))
            // The notification stays so playback can be resumed, but nothing keeps the process alive.
            if (foreground) {
                foreground = false
                stopForeground(STOP_FOREGROUND_DETACH)
            }
        }
    }

    private fun enterForeground() {
        val notification = notification(playback.nowPlaying.value)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            foreground = true
        } catch (error: IllegalStateException) {
            // Android refused because the app is in the background.
            Log.w("Moodist", "Couldn't enter the foreground", error)
            playback.pauseAll()
        }
    }

    private fun notification(playing: NowPlaying): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val toggle = if (playing.active) {
            action(R.drawable.ic_pause, R.string.action_pause, service(ACTION_PAUSE))
        } else {
            action(R.drawable.ic_play, R.string.action_play, foregroundService(ACTION_PLAY))
        }
        return Notification.Builder(this, PLAYBACK_CHANNEL)
            .setSmallIcon(R.drawable.ic_logo)
            .setLargeIcon(artwork)
            .setContentTitle(playing.title)
            .setContentText(getString(R.string.app_name))
            .setContentIntent(open)
            .setDeleteIntent(service(ACTION_DISMISS))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setOngoing(playing.active)
            .addAction(toggle)
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0))
            .build()
    }

    private val artwork by lazy { BitmapFactory.decodeResource(resources, R.drawable.artwork) }
    private val notificationManager by lazy { getSystemService(NotificationManager::class.java) }

    private fun action(icon: Int, title: Int, intent: PendingIntent) =
        Notification.Action.Builder(Icon.createWithResource(this, icon), getString(title), intent).build()

    private fun intent(action: String) = Intent(this, PlaybackService::class.java).setAction(action)

    private fun service(action: String) = PendingIntent.getService(this, 0, intent(action), PendingIntent.FLAG_IMMUTABLE)

    private fun foregroundService(action: String) =
        PendingIntent.getForegroundService(this, 0, intent(action), PendingIntent.FLAG_IMMUTABLE)

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!playback.active) stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        session.release()
        if (!playback.active) notificationManager.cancel(NOTIFICATION_ID)
    }

    companion object {
        private const val NOTIFICATION_ID = 1
        const val ACTION_PLAY = "io.github.thekaveman12.moodist.PLAY"
        private const val ACTION_PAUSE = "io.github.thekaveman12.moodist.PAUSE"
        private const val ACTION_DISMISS = "io.github.thekaveman12.moodist.DISMISS"

        fun start(context: Context, action: String? = null) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, PlaybackService::class.java).setAction(action))
            } catch (error: IllegalStateException) {
                Log.w("Moodist", "Couldn't start playback in the background", error)
                context.container.playback.pauseAll()
            }
        }
    }
}
