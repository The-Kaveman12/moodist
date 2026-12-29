package io.github.thekaveman12.moodist.timers

import androidx.compose.runtime.Immutable
import io.github.thekaveman12.moodist.data.PersistentState
import kotlin.math.max
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/**
 * A stopwatch or countdown that stores when it started instead of counting ticks.
 * It needs no work while it runs, and stays right while the phone sleeps.
 */
@Immutable
@Serializable
data class Clock(val valueMs: Long = 0, val runningSince: Long? = null, val countsDown: Boolean = true) {
    val running: Boolean get() = runningSince != null

    fun read(now: Long): Long {
        val elapsed = max(0, now - (runningSince ?: return valueMs))
        return if (countsDown) max(0, valueMs - elapsed) else valueMs + elapsed
    }

    fun start(now: Long) = if (running) this else copy(runningSince = now)

    fun stop(now: Long) = copy(valueMs = read(now), runningSince = null)

    /** When a running countdown ends. */
    val endsAt: Long? get() = if (countsDown) runningSince?.plus(valueMs) else null
}

@Immutable
@Serializable
data class CountdownState(
    val totalMs: Long = 0,
    val clock: Clock = Clock(),
    /** True while the duration is being chosen. */
    val editing: Boolean = true,
)

enum class PomodoroTab { Pomodoro, Break, LongBreak }

@Immutable
@Serializable
data class PomodoroState(
    val tab: PomodoroTab = PomodoroTab.Pomodoro,
    val minutes: Map<PomodoroTab, Int> = defaultMinutes,
    val clock: Clock = Clock(defaultMinutes.getValue(PomodoroTab.Pomodoro) * MINUTE_MS),
    val completed: Map<PomodoroTab, Int> = emptyMap(),
) {
    fun durationMs(of: PomodoroTab = tab): Long =
        (minutes[of] ?: defaultMinutes.getValue(of)).coerceIn(1, 120) * MINUTE_MS

    companion object {
        val defaultMinutes = mapOf(PomodoroTab.Pomodoro to 25, PomodoroTab.Break to 5, PomodoroTab.LongBreak to 15)
    }
}

enum class FlowTab { Flowmodoro, Break }

@Immutable
@Serializable
data class FlowState(
    val tab: FlowTab = FlowTab.Flowmodoro,
    val breakPercent: Int = 20,
    val focus: Clock = Clock(countsDown = false),
    val rest: Clock = Clock(),
    val restTotalMs: Long = 0,
    val completed: Map<FlowTab, Int> = emptyMap(),
) {
    val clock: Clock get() = if (tab == FlowTab.Break) rest else focus
}

@Immutable
@Serializable
data class TimersState(
    val countdown: CountdownState = CountdownState(),
    val pomodoro: PomodoroState = PomodoroState(),
    val flow: FlowState = FlowState(),
    /** The clocks count from the last boot, so they mean nothing after a restart. */
    val bootCount: Int = 0,
    /** The day that the completed counts belong to. */
    val day: Long = 0,
)

enum class TimerKind { Countdown, Pomodoro, Break, FlowBreak }

interface AlarmScheduler {
    fun schedule(timer: TimerSlot, atElapsedMs: Long)
    fun cancel(timer: TimerSlot)
}

/** Each slot has one alarm at most. */
enum class TimerSlot { Countdown, Pomodoro, Flow }

const val MINUTE_MS = 60_000L

class Timers(
    private val storage: PersistentState<TimersState>,
    private val scheduler: AlarmScheduler,
    private val now: () -> Long,
    private val today: () -> Long,
) {
    val state: StateFlow<TimersState> = storage.state

    // Countdown

    fun startCountdown(durationMs: Long) {
        if (durationMs <= 0) return
        change { it.copy(countdown = CountdownState(durationMs, Clock(durationMs).start(now()), editing = false)) }
    }

    fun toggleCountdown() = change { state ->
        val clock = state.countdown.clock
        state.copy(countdown = state.countdown.copy(clock = clock.toggle()))
    }

    fun editCountdown() = change { it.copy(countdown = CountdownState()) }

    // Pomodoro

    fun selectPomodoroTab(tab: PomodoroTab) = change { state ->
        val pomodoro = state.pomodoro
        if (tab == pomodoro.tab) return@change state
        state.copy(pomodoro = pomodoro.copy(tab = tab, clock = Clock(pomodoro.durationMs(tab))))
    }

    fun setPomodoroMinutes(minutes: Map<PomodoroTab, Int>) = change { state ->
        val pomodoro = state.pomodoro.copy(minutes = minutes.mapValues { it.value.coerceIn(1, 120) })
        state.copy(pomodoro = pomodoro.copy(clock = Clock(pomodoro.durationMs())))
    }

    fun togglePomodoro() = change { state ->
        val pomodoro = state.pomodoro
        val clock = if (pomodoro.clock.read(now()) == 0L) Clock(pomodoro.durationMs()) else pomodoro.clock
        state.copy(pomodoro = pomodoro.copy(clock = clock.toggle()))
    }

    fun restartPomodoro() = change { state ->
        state.copy(pomodoro = state.pomodoro.copy(clock = Clock(state.pomodoro.durationMs())))
    }

    // Flowmodoro

    fun selectFlowTab(tab: FlowTab) = change { state ->
        val flow = state.flow
        if (tab == flow.tab) return@change state
        state.copy(flow = flow.copy(tab = tab, focus = flow.focus.stop(now()), rest = flow.rest.stop(now())))
    }

    fun setBreakPercent(percent: Int) = change { state ->
        state.copy(flow = state.flow.copy(breakPercent = percent.coerceIn(10, 100)))
    }

    fun toggleFlow() = change { state ->
        val flow = state.flow
        state.copy(
            flow = when {
                flow.tab == FlowTab.Flowmodoro -> flow.copy(focus = flow.focus.toggle())
                flow.rest.read(now()) > 0 -> flow.copy(rest = flow.rest.toggle())
                else -> flow
            },
        )
    }

    fun restartFlow() = change { state ->
        val flow = state.flow
        state.copy(
            flow = if (flow.tab == FlowTab.Break) flow.copy(rest = Clock(flow.restTotalMs))
            else flow.copy(focus = Clock(countsDown = false)),
        )
    }

    /** Ends the focus session and prepares a break in proportion to it. */
    fun finishFocus() = change { state ->
        val flow = state.flow
        val focused = flow.focus.read(now())
        if (focused < 1000) return@change state
        val rest = max(1000, (focused * flow.breakPercent / 100.0 / 1000).roundToLong() * 1000)
        state.copy(
            flow = flow.copy(
                tab = FlowTab.Break,
                focus = Clock(countsDown = false),
                rest = Clock(rest),
                restTotalMs = rest,
                completed = flow.completed.increment(FlowTab.Flowmodoro),
            ),
        )
    }

    /**
     * Ends the timer in [slot] if its time is up, and returns what ended.
     * Returns null if it was paused, changed or already handled.
     */
    fun finish(slot: TimerSlot): TimerKind? {
        var ended: TimerKind? = null
        change { state ->
            ended = null
            val clock = state.clockOf(slot)
            val endsAt = clock.endsAt ?: return@change state
            if (now() < endsAt) return@change state
            when (slot) {
                TimerSlot.Countdown -> {
                    ended = TimerKind.Countdown
                    state.copy(countdown = CountdownState())
                }
                TimerSlot.Pomodoro -> {
                    val pomodoro = state.pomodoro
                    ended = if (pomodoro.tab == PomodoroTab.Pomodoro) TimerKind.Pomodoro else TimerKind.Break
                    state.copy(
                        pomodoro = pomodoro.copy(clock = Clock(0), completed = pomodoro.completed.increment(pomodoro.tab)),
                    )
                }
                TimerSlot.Flow -> {
                    ended = TimerKind.FlowBreak
                    val flow = state.flow
                    state.copy(flow = flow.copy(rest = Clock(0), completed = flow.completed.increment(FlowTab.Break)))
                }
            }
        }
        // The process may be about to go away again.
        storage.save()
        return ended
    }

    /**
     * Called when the app opens. Sets the alarms again, since Android drops them when the app is
     * updated or force-stopped, and quietly ends timers that ran out long ago.
     */
    fun reconcile() {
        if (state.value.day != today()) {
            change {
                it.copy(
                    day = today(),
                    pomodoro = it.pomodoro.copy(completed = emptyMap()),
                    flow = it.flow.copy(completed = emptyMap()),
                )
            }
        }
        for (slot in TimerSlot.entries) {
            val endsAt = state.value.clockOf(slot).endsAt ?: continue
            if (now() - endsAt > MISSED_AFTER_MS) finish(slot) else scheduler.schedule(slot, endsAt)
        }
    }

    private fun Clock.toggle() = if (running) stop(now()) else start(now())

    private fun change(transform: (TimersState) -> TimersState) {
        val before = state.value
        storage.update(transform)
        val after = state.value
        for (slot in TimerSlot.entries) {
            val endsAt = after.clockOf(slot).endsAt
            if (endsAt == before.clockOf(slot).endsAt) continue
            if (endsAt != null) scheduler.schedule(slot, endsAt) else scheduler.cancel(slot)
        }
        storage.save()
    }

    private fun TimersState.clockOf(slot: TimerSlot) = when (slot) {
        TimerSlot.Countdown -> countdown.clock
        TimerSlot.Pomodoro -> pomodoro.clock
        TimerSlot.Flow -> flow.rest
    }

    private fun <K> Map<K, Int>.increment(key: K) = this + (key to (this[key] ?: 0) + 1)

    companion object {
        private const val MISSED_AFTER_MS = 10_000L

        /** Pauses clocks that were running before the phone restarted. */
        fun restore(state: TimersState, bootCount: Int): TimersState {
            if (state.bootCount == bootCount) return state
            fun Clock.halt() = copy(runningSince = null)
            return state.copy(
                bootCount = bootCount,
                countdown = state.countdown.copy(clock = state.countdown.clock.halt()),
                pomodoro = state.pomodoro.copy(clock = state.pomodoro.clock.halt()),
                flow = state.flow.copy(focus = state.flow.focus.halt(), rest = state.flow.rest.halt()),
            )
        }
    }
}
