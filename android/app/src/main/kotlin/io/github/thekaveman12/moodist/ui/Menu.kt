package io.github.thekaveman12.moodist.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thekaveman12.moodist.AppContainer
import io.github.thekaveman12.moodist.R
import io.github.thekaveman12.moodist.audio.ToneKind
import io.github.thekaveman12.moodist.data.ThemeMode

@Composable
fun AppMenu(app: AppContainer, ui: UiState) {
    var open by remember { mutableStateOf(false) }
    Box {
        RoundButton(if (open) R.drawable.ic_close else R.drawable.ic_menu, "Menu") { open = !open }
        DropdownMenu(open, { open = false }, shape = RectangleShape, border = BorderStroke(1.dp, Mood.colors.borderStrong)) {
            MenuItems(app, ui) { open = false }
        }
    }
}

@Composable
private fun MenuItems(app: AppContainer, ui: UiState, close: () -> Unit) {
    val context = LocalContext.current
    val mix by app.mix.state.collectAsStateWithLifecycle()
    val timers by app.timers.state.collectAsStateWithLifecycle()
    val note by app.note.state.collectAsStateWithLifecycle()
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val sleepTimer by app.playback.sleepTimer.collectAsStateWithLifecycle()
    val tones by app.playback.tones.collectAsStateWithLifecycle()
    val radio by app.radio.state.collectAsStateWithLifecycle()

    @Composable
    fun item(
        icon: Int,
        label: String,
        active: Boolean = false,
        enabled: Boolean = true,
        help: Help? = null,
        onClick: () -> Unit,
    ) = DropdownMenuItem(
        text = { Text(label, style = Mood.small, color = if (enabled) Mood.colors.foreground else Mood.colors.subtler) },
        onClick = {
            close()
            onClick()
        },
        modifier = Modifier.heightIn(min = 44.dp),
        leadingIcon = { MoodIcon(icon, null, size = 17.dp, tint = if (enabled) Mood.colors.foreground else Mood.colors.subtler) },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (active) Box(Modifier.size(6.dp).background(Mood.colors.inverted, CircleShape).semantics { contentDescription = "On" })
                if (help != null) HelpButton(help)
            }
        },
        enabled = enabled,
    )

    @Composable
    fun sheet(icon: Int, label: String, kind: SheetKind, active: Boolean = false, enabled: Boolean = true, help: Help? = null) =
        item(icon, label, active, enabled, help) { ui.open(kind) }

    @Composable
    fun divider() = HorizontalDivider(color = Mood.colors.border)

    sheet(R.drawable.ic_playlist, "Your mixes", SheetKind.Presets)
    sheet(R.drawable.ic_share, "Share sounds", SheetKind.Share, enabled = mix.hasSelection)
    item(R.drawable.ic_shuffle, "Shuffle sounds", enabled = !mix.locked, onClick = app.mix::shuffle)
    sheet(R.drawable.ic_moon, "Sleep timer", SheetKind.SleepTimer, active = sleepTimer != null)
    divider()
    sheet(R.drawable.ic_timer, "Countdown timer", SheetKind.Countdown, active = timers.countdown.clock.running)
    sheet(R.drawable.ic_pomodoro, "Pomodoro", SheetKind.Pomodoro, active = timers.pomodoro.clock.running, help = Help.Pomodoro)
    sheet(R.drawable.ic_clock_up, "Flowmodoro", SheetKind.Flowmodoro, active = timers.flow.clock.running, help = Help.Flowmodoro)
    sheet(R.drawable.ic_notes, "Notepad", SheetKind.Notepad, active = note.text.isNotEmpty())
    sheet(R.drawable.ic_task, "Todo checklist", SheetKind.Todo)
    sheet(R.drawable.ic_flower, "Breathing exercise", SheetKind.Breathing)
    divider()
    sheet(R.drawable.ic_headphones, "Binaural beats", SheetKind.Binaural, active = ToneKind.Binaural in tones, help = Help.Binaural)
    sheet(R.drawable.ic_swell, "Isochronic tones", SheetKind.Isochronic, active = ToneKind.Isochronic in tones, help = Help.Isochronic)
    sheet(R.drawable.ic_music, "Lofi music", SheetKind.Lofi)
    sheet(R.drawable.ic_radio_tower, "Music radio", SheetKind.Radio, active = radio.wanted)
    divider()
    sheet(R.drawable.ic_settings, "Settings", SheetKind.Settings)
    for ((mode, icon) in themeIcons) {
        item(icon, "${mode.name} theme", active = settings.theme == mode) { app.settings.update { it.copy(theme = mode) } }
    }
    divider()
    item(R.drawable.ic_coffee_cup, "Buy me a coffee") { context.openLink("https://buymeacoffee.com/remvze") }
    item(R.drawable.ic_code, "Source code") { context.openLink("https://github.com/remvze/moodist") }
    sheet(R.drawable.ic_info, "About", SheetKind.About)
}

private val themeIcons = listOf(
    ThemeMode.System to R.drawable.ic_theme_system,
    ThemeMode.Light to R.drawable.ic_sun,
    ThemeMode.Dark to R.drawable.ic_theme_dark,
)

fun Context.openLink(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
}
