package io.github.thekaveman12.moodist.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import io.github.thekaveman12.moodist.data.MixStore
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

enum class SheetKind {
    Search, Mixes, Presets, Share, SharedMix, SleepTimer, Countdown, Pomodoro, PomodoroTimes, Flowmodoro, FlowBreak,
    Notepad, Todo, Breathing, Binaural, Isochronic, Lofi, Radio, Settings, Shortcuts, About,
}

/** What the screen is showing. Survives rotation. */
class UiState : ViewModel() {
    var sheet by mutableStateOf<SheetKind?>(null)
        private set

    /** True while the hero image is behind the status bar. */
    var heroVisible by mutableStateOf(true)

    /** A mix from a link, waiting for the user's decision. */
    var sharedMix by mutableStateOf<Map<String, Float>>(emptyMap())
        private set

    private val messageChannel = Channel<String>(Channel.CONFLATED)
    val messages = messageChannel.receiveAsFlow()

    fun open(kind: SheetKind) {
        sheet = kind
    }

    fun close() {
        sheet = null
    }

    fun offer(mix: Map<String, Float>) {
        sharedMix = mix
        sheet = SheetKind.SharedMix
    }

    fun say(message: String) {
        messageChannel.trySend(message)
    }

    fun togglePlay(mix: MixStore) {
        val state = mix.state.value
        when {
            state.locked -> Unit
            state.playing -> mix.pause()
            !mix.play() -> say("Please first select a sound to play.")
        }
    }
}
