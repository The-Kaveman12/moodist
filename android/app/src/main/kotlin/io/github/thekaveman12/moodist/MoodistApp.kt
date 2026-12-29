package io.github.thekaveman12.moodist

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import io.github.thekaveman12.moodist.playback.PLAYBACK_CHANNEL
import io.github.thekaveman12.moodist.timers.TIMER_CHANNEL

class MoodistApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        val playback = NotificationChannel(
            PLAYBACK_CHANNEL,
            getString(R.string.channel_playback),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.channel_playback_description)
            setShowBadge(false)
        }
        val timers = NotificationChannel(
            TIMER_CHANNEL,
            getString(R.string.channel_timers),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = getString(R.string.channel_timers_description)
            // The app plays its own alarm, at the volume chosen in its settings.
            setSound(null, null)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(playback, timers))
    }
}
