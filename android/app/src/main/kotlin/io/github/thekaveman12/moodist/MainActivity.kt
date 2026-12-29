package io.github.thekaveman12.moodist

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.thekaveman12.moodist.data.ShareLink
import io.github.thekaveman12.moodist.data.SoundCatalog
import io.github.thekaveman12.moodist.data.ThemeMode
import io.github.thekaveman12.moodist.ui.HomeScreen
import io.github.thekaveman12.moodist.ui.MoodistTheme
import io.github.thekaveman12.moodist.ui.UiState
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val ui: UiState by viewModels()
    private val notificationRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Opening the app from Recents delivers the original link again.
        val fromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromRecents) openSharedMix(intent)
        container.timers.reconcile()
        askForNotificationsWhenNeeded()

        setContent {
            val theme by remember { container.settings.state.map { it.theme }.distinctUntilChanged() }
                .collectAsStateWithLifecycle(remember { container.settings.value.theme })
            val dark = when (theme) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            // The hero image behind the status bar is dark in both themes, but the page below it isn't.
            val darkTop = dark || ui.heroVisible
            LaunchedEffect(dark, darkTop) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTop },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
            }
            MoodistTheme(dark) { HomeScreen(remember { container }, ui) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openSharedMix(intent)
    }

    override fun onStart() {
        super.onStart()
        container.setVisible(true)
    }

    override fun onStop() {
        super.onStop()
        container.setVisible(false)
        container.save()
    }

    private fun openSharedMix(intent: Intent) {
        val text = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        } ?: return
        val mix = ShareLink.parse(text, SoundCatalog.byId.keys)
        if (mix != null) ui.offer(mix) else if (intent.action == Intent.ACTION_SEND) ui.say("There's no Moodist mix in that text.")
    }

    /** Asks once, the first time that something plays or a timer starts: that's when notifications become useful. */
    private fun askForNotificationsWhenNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (container.settings.value.askedForNotifications) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        lifecycleScope.launch {
            combine(container.playback.nowPlaying, container.timers.state) { playing, timers ->
                playing.active || timers.countdown.clock.running || timers.pomodoro.clock.running || timers.flow.rest.running
            }.first { it }
            container.settings.update { it.copy(askedForNotifications = true) }
            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
