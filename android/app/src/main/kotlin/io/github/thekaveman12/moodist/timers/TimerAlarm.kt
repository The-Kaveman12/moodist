package io.github.thekaveman12.moodist.timers

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import io.github.thekaveman12.moodist.MainActivity
import io.github.thekaveman12.moodist.R
import io.github.thekaveman12.moodist.container

const val TIMER_CHANNEL = "timers"

class SystemAlarmScheduler(private val context: Context) : AlarmScheduler {
    private val manager = context.getSystemService(AlarmManager::class.java)

    override fun schedule(timer: TimerSlot, atElapsedMs: Long) {
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        if (exact) {
            manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, atElapsedMs, intent(timer))
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, atElapsedMs, intent(timer))
        }
    }

    override fun cancel(timer: TimerSlot) = manager.cancel(intent(timer))

    private fun intent(timer: TimerSlot) = PendingIntent.getBroadcast(
        context,
        timer.ordinal,
        Intent(context, TimerReceiver::class.java).setAction(timer.name),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Runs when a timer ends, even if the app isn't running. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val slot = TimerSlot.entries.find { it.name == intent.action } ?: return
        val container = context.container
        val kind = container.timers.finish(slot) ?: return
        notify(context, kind)
        val volume = container.settings.value.alarmVolume
        if (volume <= 0f) return
        val pending = goAsync()
        AlarmSound.play(context.applicationContext, volume) { pending.finish() }
    }

    private fun notify(context: Context, kind: TimerKind) {
        val (title, text) = when (kind) {
            TimerKind.Countdown -> "Time's up" to "Your countdown has ended."
            TimerKind.Pomodoro -> "Pomodoro complete" to "Time for a break."
            TimerKind.Break, TimerKind.FlowBreak -> "Break's over" to "Ready to focus again?"
        }
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, TIMER_CHANNEL)
            .setSmallIcon(R.drawable.ic_logo)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_BASE + kind.ordinal, notification)
    }

    private companion object {
        const val NOTIFICATION_BASE = 100
    }
}

private object AlarmSound {
    // Android doesn't keep a player alive while it plays: without this it could be garbage-collected mid-ring.
    private val playing = HashSet<MediaPlayer>()
    private val handler = Handler(Looper.getMainLooper())

    fun play(context: Context, volume: Float, onDone: () -> Unit) {
        val player = MediaPlayer()
        playing += player
        var finished = false
        fun finish() {
            if (finished) return
            finished = true
            playing -= player
            player.release()
            onDone()
        }
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            player.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
            context.assets.openFd("sounds/alarm.mp3").use { player.setDataSource(it) }
            player.setVolume(volume, volume)
            player.setOnCompletionListener { finish() }
            player.setOnErrorListener { _, _, _ -> finish(); true }
            player.prepare()
            player.start()
            handler.postDelayed(::finish, TIMEOUT_MS)
        } catch (_: Exception) {
            finish()
        }
    }

    // Android gives a broadcast ten seconds, and the sound lasts four.
    private const val TIMEOUT_MS = 8_000L
}
