package io.github.thekaveman12.moodist.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thekaveman12.moodist.AppContainer
import io.github.thekaveman12.moodist.R
import io.github.thekaveman12.moodist.timers.Clock
import io.github.thekaveman12.moodist.timers.FlowTab
import io.github.thekaveman12.moodist.timers.MINUTE_MS
import io.github.thekaveman12.moodist.timers.PomodoroTab

private fun String.number() = toLongOrNull() ?: 0

/** The clock's reading, kept up to date while it runs. */
@Composable
private fun Clock.reading(): Long {
    val reference = if (countsDown) endsAt else runningSince?.minus(valueMs)
    return read(rememberNow(running, reference ?: 0))
}

@Composable
fun SleepTimerSheet(app: AppContainer, ui: UiState) {
    val timer by app.playback.sleepTimer.collectAsStateWithLifecycle()
    val mix by app.mix.state.collectAsStateWithLifecycle()
    var hours by rememberSaveable { mutableStateOf("0") }
    var minutes by rememberSaveable { mutableStateOf("10") }
    val duration = hours.number() * 60 * MINUTE_MS + minutes.number() * MINUTE_MS

    Sheet("Sleep timer", ui::close, "Fade everything out after a while.") {
        val running = timer
        if (running == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("Hours", hours, { hours = it }, Modifier.weight(1f))
                NumberField("Minutes", minutes, { minutes = it }, Modifier.weight(1f))
            }
            val canStart = mix.hasSelection || app.playback.active
            if (!canStart) {
                Text("Select some sounds first.", Modifier.padding(top = 10.dp), color = Mood.colors.subtle, style = Mood.small)
            }
            Actions {
                TextButton("Start", { app.playback.startSleepTimer(duration) }, primary = true, enabled = duration > 0 && canStart)
            }
        } else {
            val now = rememberNow(true, running.endsAt)
            BigTime((running.endsAt - now).coerceAtLeast(0), countsDown = true)
            Actions { TextButton("Reset", app.playback::cancelSleepTimer) }
        }
    }
}

@Composable
fun CountdownSheet(app: AppContainer, ui: UiState) {
    val state by app.timers.state.collectAsStateWithLifecycle()
    val countdown = state.countdown
    var hours by rememberSaveable { mutableStateOf("0") }
    var minutes by rememberSaveable { mutableStateOf("0") }
    var seconds by rememberSaveable { mutableStateOf("0") }

    Sheet("Countdown timer", ui::close, "Set a duration and get an alert when time is up.") {
        if (countdown.editing) {
            val duration = (hours.number() * 3600 + minutes.number() * 60 + seconds.number()) * 1000
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("Hours", hours, { hours = it }, Modifier.weight(1f))
                NumberField("Minutes", minutes, { minutes = it }, Modifier.weight(1f))
                NumberField("Seconds", seconds, { seconds = it }, Modifier.weight(1f))
            }
            Actions { TextButton("Start", { app.timers.startCountdown(duration) }, primary = true, enabled = duration > 0) }
        } else {
            val left = countdown.clock.reading()
            val elapsed = countdown.totalMs - left
            Text(
                if (countdown.clock.running) "Counting down" else "Paused",
                Modifier.fillMaxWidth(),
                color = Mood.colors.subtle,
                style = Mood.small,
                textAlign = TextAlign.Center,
            )
            BigTime(left, countsDown = true)
            Box(Modifier.fillMaxWidth().height(3.dp).background(Mood.colors.border)) {
                val progress = if (countdown.totalMs > 0) elapsed.toFloat() / countdown.totalMs else 0f
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(Mood.colors.foreground))
            }
            Text(
                "Elapsed ${formatTime(elapsed, false)}",
                Modifier.fillMaxWidth().padding(top = 10.dp),
                color = Mood.colors.subtle,
                style = Mood.small,
                textAlign = TextAlign.Center,
            )
            Actions {
                TextButton("Change time", app.timers::editCountdown)
                TextButton(if (countdown.clock.running) "Pause" else "Resume", app.timers::toggleCountdown, primary = true)
            }
        }
    }
}

private val pomodoroTabs = listOf(
    PomodoroTab.Pomodoro to "Pomodoro",
    PomodoroTab.Break to "Break",
    PomodoroTab.LongBreak to "Long break",
)

@Composable
fun PomodoroSheet(app: AppContainer, ui: UiState) {
    val state by app.timers.state.collectAsStateWithLifecycle()
    val pomodoro = state.pomodoro
    val timers = app.timers
    Sheet(
        "Pomodoro timer",
        ui::close,
        help = Help.Pomodoro,
        actions = { SmallIconButton(R.drawable.ic_settings, "Change times", { ui.open(SheetKind.PomodoroTimes) }) },
    ) {
        Tabs(pomodoroTabs, pomodoro.tab, timers::selectPomodoroTab)
        BigTime(pomodoro.clock.reading(), countsDown = true)
        TimerControls(pomodoro.completed[pomodoro.tab] ?: 0) {
            SmallIconButton(R.drawable.ic_undo, "Restart", timers::restartPomodoro)
            StartPause(pomodoro.clock.running, timers::togglePomodoro)
        }
    }
}

@Composable
private fun TimerControls(completed: Int, buttons: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("$completed completed", Modifier.weight(1f), color = Mood.colors.subtle, style = Mood.small)
        buttons()
    }
}

@Composable
private fun StartPause(running: Boolean, onClick: () -> Unit, enabled: Boolean = true) =
    SmallIconButton(if (running) R.drawable.ic_pause else R.drawable.ic_play, if (running) "Pause" else "Start", onClick, enabled = enabled)

@Composable
fun PomodoroTimesSheet(app: AppContainer, ui: UiState) {
    val saved = remember { app.timers.state.value.pomodoro }
    val texts = remember {
        PomodoroTab.entries.associateWith { mutableStateOf((saved.durationMs(it) / MINUTE_MS).toString()) }
    }
    val back = { ui.open(SheetKind.Pomodoro) }
    Sheet("Change times", back, "From 1 to 120 minutes.") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pomodoroTabs.forEach { (tab, label) ->
                val text = texts.getValue(tab)
                NumberField(label, text.value, { text.value = it }, Modifier.weight(1f))
            }
        }
        Actions {
            TextButton("Cancel", back)
            TextButton("Save", {
                app.timers.setPomodoroMinutes(
                    texts.mapValues { (tab, text) -> text.value.toIntOrNull() ?: (saved.durationMs(tab) / MINUTE_MS).toInt() },
                )
                back()
            }, primary = true)
        }
    }
}

@Composable
fun FlowmodoroSheet(app: AppContainer, ui: UiState) {
    val state by app.timers.state.collectAsStateWithLifecycle()
    val flow = state.flow
    val timers = app.timers
    val reading = flow.clock.reading()
    Sheet(
        "Flowmodoro timer",
        ui::close,
        help = Help.Flowmodoro,
        actions = { SmallIconButton(R.drawable.ic_settings, "Change break length", { ui.open(SheetKind.FlowBreak) }) },
    ) {
        Tabs(listOf(FlowTab.Flowmodoro to "Flowmodoro", FlowTab.Break to "Break"), flow.tab, timers::selectFlowTab)
        BigTime(reading, countsDown = flow.tab == FlowTab.Break)
        TimerControls(flow.completed[flow.tab] ?: 0) {
            SmallIconButton(R.drawable.ic_undo, "Restart", timers::restartFlow)
            StartPause(flow.clock.running, timers::toggleFlow, enabled = flow.tab == FlowTab.Flowmodoro || reading > 0)
            if (flow.tab == FlowTab.Flowmodoro) {
                SmallIconButton(R.drawable.ic_check, "Finish focus and prepare break", timers::finishFocus, enabled = reading >= 1000)
            }
        }
    }
}

@Composable
fun FlowBreakSheet(app: AppContainer, ui: UiState) {
    val saved = remember { app.timers.state.value.flow.breakPercent }
    var percent by remember { mutableStateOf(saved.toString()) }
    val back = { ui.open(SheetKind.Flowmodoro) }
    Sheet("Break length", back, "As a share of the time you focused, from 10 to 100%.") {
        NumberField("Break (%)", percent, { percent = it }, Modifier.fillMaxWidth())
        Actions {
            TextButton("Cancel", back)
            TextButton("Save", {
                app.timers.setBreakPercent(percent.toIntOrNull() ?: saved)
                back()
            }, primary = true)
        }
    }
}

private enum class Exercise(val title: String, val inhale: Int, val holdFull: Int, val exhale: Int, val holdEmpty: Int) {
    FourSevenEight("4-7-8 Breathing", 4, 7, 8, 0),
    Box("Box Breathing", 4, 4, 4, 4),
    Resonant("Resonant Breathing", 5, 0, 5, 0),
}

@Composable
fun BreathingSheet(ui: UiState) {
    var exercise by rememberSaveable { mutableStateOf(Exercise.FourSevenEight) }
    var phase by remember { mutableStateOf("Inhale") }
    val scale = remember { Animatable(1f) }
    val startedAt = remember { android.os.SystemClock.elapsedRealtime() }
    val now = rememberNow(true, startedAt)

    LaunchedEffect(exercise) {
        scale.snapTo(1f)
        suspend fun run(name: String, seconds: Int, target: Float) {
            if (seconds == 0) return
            phase = name
            scale.animateTo(target, tween(seconds * 1000, easing = LinearEasing))
        }
        while (true) {
            run("Inhale", exercise.inhale, 1.5f)
            run("Hold", exercise.holdFull, 1.5f)
            run("Exhale", exercise.exhale, 1f)
            run("Hold", exercise.holdEmpty, 1f)
        }
    }

    Sheet("Breathing exercise", ui::close) {
        Box(
            Modifier.fillMaxWidth().height(260.dp).background(Mood.colors.background).border(1.dp, Mood.colors.border),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(140.dp)
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    }
                    .background(Mood.colors.surfaceHover, CircleShape)
                    .border(1.dp, Mood.colors.borderStrong, CircleShape),
            )
            Text(phase, style = Mood.categoryTitle)
            Text(
                formatTime((now - startedAt).coerceAtLeast(0), false).removePrefix("00:"),
                Modifier.align(Alignment.TopStart).padding(12.dp),
                color = Mood.colors.subtle,
                style = Mood.small,
            )
        }
        Picker(Exercise.entries, exercise, { it.title }, { exercise = it }, "Choose an exercise", Modifier.padding(top = 8.dp))
    }
}
