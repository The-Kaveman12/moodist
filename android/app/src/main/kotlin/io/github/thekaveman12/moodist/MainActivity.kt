package io.github.thekaveman12.moodist

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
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
import io.github.thekaveman12.moodist.ui.SheetKind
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

    /** Hardware keyboard shortcuts, for keys that no text field has used. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount == 0 && handleShortcut(keyCode, event)) return true
        return super.onKeyDown(keyCode, event)
    }

    private fun handleShortcut(keyCode: Int, event: KeyEvent): Boolean {
        val mix = container.mix
        if ((event.isCtrlPressed || event.isMetaPressed) && keyCode == KeyEvent.KEYCODE_K) {
            ui.open(SheetKind.Search)
            return true
        }
        if (!event.isShiftPressed || event.isCtrlPressed || event.isMetaPressed) return false
        when (keyCode) {
            KeyEvent.KEYCODE_SPACE -> ui.togglePlay(mix)
            KeyEvent.KEYCODE_R -> if (mix.state.value.undo != null) mix.restore() else mix.clear()
            KeyEvent.KEYCODE_D -> container.settings.update {
                val dark = when (it.theme) {
                    ThemeMode.Dark -> true
                    ThemeMode.Light -> false
                    ThemeMode.System -> resources.configuration.isNightModeActiveCompat()
                }
                it.copy(theme = if (dark) ThemeMode.Light else ThemeMode.Dark)
            }
            KeyEvent.KEYCODE_S -> if (mix.state.value.hasSelection) ui.open(SheetKind.Share)
            KeyEvent.KEYCODE_P -> ui.open(if (event.isAltPressed) SheetKind.Presets else SheetKind.Pomodoro)
            KeyEvent.KEYCODE_T -> ui.open(if (event.isAltPressed) SheetKind.SleepTimer else SheetKind.Todo)
            KeyEvent.KEYCODE_H -> ui.open(SheetKind.Shortcuts)
            KeyEvent.KEYCODE_B -> ui.open(SheetKind.Breathing)
            KeyEvent.KEYCODE_N -> ui.open(SheetKind.Notepad)
            KeyEvent.KEYCODE_F -> ui.open(SheetKind.Flowmodoro)
            KeyEvent.KEYCODE_C -> ui.open(SheetKind.Countdown)
            KeyEvent.KEYCODE_G -> ui.open(SheetKind.Settings)
            else -> return false
        }
        return true
    }

    private fun android.content.res.Configuration.isNightModeActiveCompat() =
        uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
}
