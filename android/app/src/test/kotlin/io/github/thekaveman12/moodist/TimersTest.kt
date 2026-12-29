package io.github.thekaveman12.moodist

import io.github.thekaveman12.moodist.data.PersistentState
import io.github.thekaveman12.moodist.data.Storage
import io.github.thekaveman12.moodist.timers.AlarmScheduler
import io.github.thekaveman12.moodist.timers.FlowTab
import io.github.thekaveman12.moodist.timers.MINUTE_MS
import io.github.thekaveman12.moodist.timers.PomodoroTab
import io.github.thekaveman12.moodist.timers.TimerKind
import io.github.thekaveman12.moodist.timers.TimerSlot
import io.github.thekaveman12.moodist.timers.Timers
import io.github.thekaveman12.moodist.timers.TimersState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimersTest {
    private val saved = HashMap<String, String>()
    private val alarms = HashMap<TimerSlot, Long>()
    private var now = 1_000_000L
    private var day = 1L

    private val storage = object : Storage {
        override fun read(key: String) = saved[key]
        override fun write(key: String, value: String) {
            saved[key] = value
        }
    }
    private val scheduler = object : AlarmScheduler {
        override fun schedule(timer: TimerSlot, atElapsedMs: Long) {
            alarms[timer] = atElapsedMs
        }

        override fun cancel(timer: TimerSlot) {
            alarms.remove(timer)
        }
    }

    private fun open(bootCount: Int = 1) = Timers(
        PersistentState(storage, "timers", TimersState.serializer(), TimersState(bootCount = bootCount)) { Timers.restore(it, bootCount) },
        scheduler,
        { now },
        { day },
    )

    private val timers = open()
    private val state get() = timers.state.value

    @Test
    fun `a countdown pauses, resumes and ends once`() {
        timers.startCountdown(10_000)
        assertEquals(now + 10_000, alarms[TimerSlot.Countdown])
        now += 4_000
        timers.toggleCountdown()
        assertTrue(alarms.isEmpty())
        now += 60_000
        assertEquals(6_000, state.countdown.clock.read(now))
        timers.toggleCountdown()
        now += 5_999
        assertNull("Too early", timers.finish(TimerSlot.Countdown))
        now += 1
        assertEquals(TimerKind.Countdown, timers.finish(TimerSlot.Countdown))
        assertNull("Already handled", timers.finish(TimerSlot.Countdown))
        assertTrue(state.countdown.editing)
        assertTrue(alarms.isEmpty())
    }

    @Test
    fun `pomodoro counts sessions and restarts after the end`() {
        timers.togglePomodoro()
        now += 25 * MINUTE_MS
        assertEquals(TimerKind.Pomodoro, timers.finish(TimerSlot.Pomodoro))
        assertEquals(1, state.pomodoro.completed[PomodoroTab.Pomodoro])
        timers.togglePomodoro()
        assertEquals(25 * MINUTE_MS, state.pomodoro.clock.read(now))
        timers.selectPomodoroTab(PomodoroTab.Break)
        assertFalse(state.pomodoro.clock.running)
        assertTrue(alarms.isEmpty())
        timers.togglePomodoro()
        now += 5 * MINUTE_MS
        assertEquals(TimerKind.Break, timers.finish(TimerSlot.Pomodoro))
    }

    @Test
    fun `pomodoro times are limited`() {
        timers.setPomodoroMinutes(mapOf(PomodoroTab.Pomodoro to 0, PomodoroTab.Break to 500))
        assertEquals(MINUTE_MS, state.pomodoro.clock.read(now))
        assertEquals(120 * MINUTE_MS, state.pomodoro.durationMs(PomodoroTab.Break))
        assertEquals(15 * MINUTE_MS, state.pomodoro.durationMs(PomodoroTab.LongBreak))
    }

    @Test
    fun `flowmodoro sizes the break by the focus time`() {
        timers.finishFocus()
        assertEquals("Nothing to finish yet", FlowTab.Flowmodoro, state.flow.tab)
        timers.toggleFlow()
        assertTrue("Counting up needs no alarm", alarms.isEmpty())
        now += 50 * MINUTE_MS
        timers.finishFocus()
        assertEquals(10 * MINUTE_MS, state.flow.rest.read(now))
        timers.toggleFlow()
        now += 10 * MINUTE_MS
        assertEquals(TimerKind.FlowBreak, timers.finish(TimerSlot.Flow))
        assertEquals(1, state.flow.completed[FlowTab.Break])
        timers.restartFlow()
        assertEquals(10 * MINUTE_MS, state.flow.rest.read(now))
    }

    @Test
    fun `timers keep going when the process ends, and pause when the phone restarts`() {
        timers.startCountdown(60_000)
        now += 20_000
        alarms.clear()
        val reopened = open()
        reopened.reconcile()
        assertEquals(40_000, reopened.state.value.countdown.clock.read(now))
        assertEquals(now + 40_000, alarms[TimerSlot.Countdown])
        val afterRestart = open(bootCount = 2).state.value.countdown.clock
        assertFalse(afterRestart.running)
    }

    @Test
    fun `a timer missed long ago ends quietly when the app opens`() {
        timers.startCountdown(60_000)
        now += 600_000
        timers.reconcile()
        assertTrue(state.countdown.editing)
    }

    @Test
    fun `completed counts start over each day`() {
        timers.reconcile()
        timers.togglePomodoro()
        now += 25 * MINUTE_MS
        timers.finish(TimerSlot.Pomodoro)
        timers.reconcile()
        assertEquals(1, state.pomodoro.completed[PomodoroTab.Pomodoro])
        day++
        timers.reconcile()
        assertTrue(state.pomodoro.completed.isEmpty())
    }
}
