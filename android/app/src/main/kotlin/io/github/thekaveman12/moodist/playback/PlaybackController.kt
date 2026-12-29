package io.github.thekaveman12.moodist.playback

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import io.github.thekaveman12.moodist.audio.AudioEngine
import io.github.thekaveman12.moodist.audio.EngineSpec
import io.github.thekaveman12.moodist.audio.ToneKind
import io.github.thekaveman12.moodist.audio.ToneSpec
import io.github.thekaveman12.moodist.audio.VoiceSpec
import io.github.thekaveman12.moodist.data.MixState
import io.github.thekaveman12.moodist.data.MixStore
import io.github.thekaveman12.moodist.data.Settings
import io.github.thekaveman12.moodist.data.SoundCatalog
import io.github.thekaveman12.moodist.radio.RadioPlayer
import io.github.thekaveman12.moodist.radio.Station
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** When the sleep timer ends, on the elapsed-realtime clock. */
data class SleepTimer(val startedAt: Long, val endsAt: Long)

data class NowPlaying(val active: Boolean, val sounds: List<String>, val tones: List<ToneKind>, val station: Station?) {
    val title: String
        get() {
            val names = buildList {
                station?.let { add(it.name) }
                addAll(sounds)
                tones.forEach { add(if (it == ToneKind.Binaural) "Binaural beat" else "Isochronic tone") }
            }
            return when {
                names.isEmpty() -> "Moodist"
                names.size <= 3 -> names.joinToString(", ")
                else -> names.take(2).joinToString(", ") + " and ${names.size - 2} more"
            }
        }
}

/**
 * Connects what the user picked to what is heard: the sound mix, the tones and the radio.
 * Must be used from the main thread.
 */
class PlaybackController(
    private val context: Context,
    private val mix: MixStore,
    settings: StateFlow<Settings>,
    private val engine: AudioEngine,
    private val radio: RadioPlayer,
    private val scope: CoroutineScope,
) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val wakeLock = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "moodist:mixer")
        .apply { setReferenceCounted(false) }

    private val mutableTones = MutableStateFlow<Map<ToneKind, ToneSpec>>(emptyMap())
    val tones: StateFlow<Map<ToneKind, ToneSpec>> = mutableTones.asStateFlow()

    private val mutableSleepTimer = MutableStateFlow<SleepTimer?>(null)
    val sleepTimer: StateFlow<SleepTimer?> = mutableSleepTimer.asStateFlow()

    /** True while another app has the speaker for a moment, such as during a call. */
    private val interrupted = MutableStateFlow(false)
    private val fadeOutMs = MutableStateFlow(EngineSpec.DEFAULT_FADE_MS)

    private val mutableMessages = MutableSharedFlow<String>(0, 4, BufferOverflow.DROP_OLDEST)
    val messages = mutableMessages.asSharedFlow()

    /** What played last, to bring back when playback is resumed from outside the app. */
    private var lastPlayed: Resumable? = null

    private class Resumable(val mix: Boolean, val tones: Map<ToneKind, ToneSpec>, val radio: Boolean)

    val nowPlaying: StateFlow<NowPlaying> = combine(mix.state, tones, radio.state) { mix, tones, radio ->
        describe(mix, tones, radio.selected.takeIf { radio.wanted })
    }.stateIn(scope, SharingStarted.Eagerly, describe(mix.state.value, emptyMap(), null))

    val active: Boolean
        get() = mix.state.value.playing || tones.value.isNotEmpty() || radio.state.value.wanted

    private var sleepJob: Job? = null

    private fun describe(mix: MixState, tones: Map<ToneKind, ToneSpec>, station: Station?) = NowPlaying(
        active = mix.playing || tones.isNotEmpty() || station != null,
        sounds = if (mix.playing || (tones.isEmpty() && station == null)) {
            SoundCatalog.sounds.filter { mix[it.id].selected }.map { it.label }
        } else {
            emptyList()
        },
        tones = tones.keys.toList(),
        station = station,
    )

    private fun engineSpec(
        mix: MixState,
        tones: Map<ToneKind, ToneSpec>,
        soundVolume: Float,
        interrupted: Boolean,
        fadeOutMs: Long,
    ): EngineSpec {
        val sounds = if (!mix.playing && tones.isNotEmpty()) emptyMap() else {
            SoundCatalog.sounds.filter { mix[it.id].selected }.associate {
                val sound = mix[it.id]
                it.id to EngineSpec.SoundSource(it.asset, VoiceSpec(sound.volume * soundVolume, sound.swelling))
            }
        }
        // Locked means that the sleep timer is fading everything out.
        val playing = (mix.playing || tones.isNotEmpty()) && !interrupted && !mix.locked
        return EngineSpec(playing, sounds, tones, fadeOutMs)
    }

    // Tones

    fun setTone(kind: ToneKind, spec: ToneSpec?) {
        mutableTones.value = if (spec == null) mutableTones.value - kind else mutableTones.value + (kind to spec)
    }

    // Everything at once, for the notification and headset buttons

    fun pauseAll() {
        if (!active) return
        val playing = snapshot()
        mix.pause()
        mutableTones.value = emptyMap()
        radio.pause()
        // Set last, because the steps above also count as changes in what plays.
        lastPlayed = playing
    }

    private fun snapshot() = Resumable(mix.state.value.playing, tones.value, radio.state.value.wanted)

    fun resumeAll() {
        if (active) return
        val last = lastPlayed
        if (last == null || last.mix) mix.play()
        if (last != null) {
            mutableTones.value = last.tones
            if (last.radio) radio.play()
        }
    }

    // Sleep timer

    fun startSleepTimer(durationMs: Long) {
        if (durationMs <= 0) return
        if (!active && !mix.play()) return
        val now = SystemClock.elapsedRealtime()
        val timer = SleepTimer(now, now + durationMs)
        mutableSleepTimer.value = timer
        sleepJob?.cancel()
        sleepJob = scope.launch {
            while (SystemClock.elapsedRealtime() < timer.endsAt) delay(timer.endsAt - SystemClock.elapsedRealtime())
            mutableSleepTimer.value = null
            fadeOut()
        }
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
        mutableSleepTimer.value = null
    }

    private suspend fun fadeOut() {
        fadeOutMs.value = SLEEP_FADE_MS
        mix.setLocked(true)
        for (step in SLEEP_FADE_STEPS - 1 downTo 0) {
            radio.setFade(step / SLEEP_FADE_STEPS.toFloat())
            delay(SLEEP_FADE_MS / SLEEP_FADE_STEPS)
        }
        pauseAll()
        radio.setFade(1f)
        mix.setLocked(false)
        fadeOutMs.value = EngineSpec.DEFAULT_FADE_MS
    }

    // Sharing the speaker with other apps

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        .setOnAudioFocusChangeListener { change ->
            when (change) {
                AudioManager.AUDIOFOCUS_GAIN -> setInterrupted(false)
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> setInterrupted(true)
                AudioManager.AUDIOFOCUS_LOSS -> pauseAll()
            }
        }
        .build()

    /** Headphones were unplugged: don't carry on through the speaker. */
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = pauseAll()
    }

    private fun setInterrupted(value: Boolean) {
        interrupted.value = value
        radio.setSuspended(value)
    }

    private var listening = false

    private fun onActive() {
        if (audioManager.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            pauseAll()
            mutableMessages.tryEmit("Another app is using the audio right now.")
            return
        }
        // The phone may have slept through the end of the timer while playback was paused.
        sleepTimer.value?.let { if (it.endsAt <= SystemClock.elapsedRealtime()) cancelSleepTimer() }
        if (!listening) {
            listening = true
            ContextCompat.registerReceiver(
                context,
                noisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        PlaybackService.start(context)
    }

    private fun onInactive() {
        setInterrupted(false)
        audioManager.abandonAudioFocusRequest(focusRequest)
        if (listening) {
            listening = false
            context.unregisterReceiver(noisyReceiver)
        }
    }

    // Released as soon as playback stops, however long it lasts.
    @SuppressLint("WakelockTimeout")
    private fun holdWakeLock() = wakeLock.acquire()

    // Last, because collecting starts right away and uses everything above.
    init {
        scope.launch {
            combine(mix.state, tones, settings, interrupted, fadeOutMs) { mix, tones, settings, interrupted, fadeOutMs ->
                engineSpec(mix, tones, settings.soundVolume, interrupted, fadeOutMs)
            }.distinctUntilChanged().collect { spec ->
                engine.set(spec)
                if (spec.playing) holdWakeLock() else if (wakeLock.isHeld) wakeLock.release()
            }
        }
        scope.launch {
            settings.map { it.radioVolume }.distinctUntilChanged().collect(radio::setVolume)
        }
        scope.launch {
            nowPlaying.map { it.active }.distinctUntilChanged().collect { if (it) onActive() else onInactive() }
        }
        scope.launch { nowPlaying.collect { if (it.active) lastPlayed = snapshot() } }
        scope.launch {
            engine.failures.collect { id ->
                val sound = SoundCatalog.byId[id]
                if (sound == null) {
                    pauseAll()
                    mutableMessages.tryEmit("Android couldn't start audio playback.")
                } else {
                    if (mix.state.value[id].selected) mix.toggle(id)
                    mutableMessages.tryEmit("${sound.label} couldn't be played.")
                }
            }
        }
    }

    private companion object {
        const val SLEEP_FADE_MS = 1000L
        const val SLEEP_FADE_STEPS = 20
    }
}
