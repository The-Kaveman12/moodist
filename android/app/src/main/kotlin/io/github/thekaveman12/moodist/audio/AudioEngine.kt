package io.github.thekaveman12.moodist.audio

import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Everything the engine should be playing. */
data class EngineSpec(
    val playing: Boolean = false,
    /** Sound id to asset path and level. */
    val sounds: Map<String, SoundSource> = emptyMap(),
    val tones: Map<ToneKind, ToneSpec> = emptyMap(),
    /** How long the fade takes when [playing] turns false. */
    val fadeOutMs: Long = DEFAULT_FADE_MS,
) {
    data class SoundSource(val asset: String, val spec: VoiceSpec)

    companion object {
        const val DEFAULT_FADE_MS = 250L
    }
}

/**
 * Mixes every sound into a single audio track on one thread.
 * The thread exists only while there's something to play, or something to resume soon.
 */
class AudioEngine(private val assets: AssetManager) {
    private val lock = Object()

    // Guarded by lock
    private var spec = EngineSpec()
    private var changed = false
    private var thread: Thread? = null
    private val loaded = ArrayList<Pair<String, Voice>>()
    private val loading = HashSet<String>()

    /** Not tried again until they've been deselected. */
    private val broken = HashSet<String>()

    private val loader = Executors.newSingleThreadExecutor { task -> Thread(task, "moodist-loader") }

    private val mutableLoading = MutableStateFlow<Set<String>>(emptySet())

    /** Sounds that are being opened. */
    val loadingSounds: StateFlow<Set<String>> = mutableLoading.asStateFlow()

    private val mutableFailures = MutableSharedFlow<String>(extraBufferCapacity = 16)

    /** Sounds that couldn't be played. */
    val failures = mutableFailures.asSharedFlow()

    fun set(next: EngineSpec) = synchronized(lock) {
        if (next == spec) return
        spec = next
        changed = true
        if (next.playing && thread == null) {
            thread = Thread(::runSafely, "moodist-mixer").apply { start() }
        }
        lock.notifyAll()
    }

    /** Whether the user can see the app, and so might be moving a slider. */
    @Volatile
    private var visible = false

    /**
     * On screen, a short buffer lets changes be heard quickly. Otherwise a long one lets the
     * processor sleep for more than a second at a time between short bursts of work.
     */
    fun setVisible(visible: Boolean) = synchronized(lock) {
        this.visible = visible
        changed = true
        lock.notifyAll()
    }

    private val memory = LoopMemory(MAX_KEPT_BYTES, min(MAX_KEPT_BYTES_TOTAL, Runtime.getRuntime().maxMemory() / 6))

    // Everything below runs on the mixer thread, unless noted.

    private val mixer = Mixer(OUTPUT_RATE)
    private val block = ShortArray(BLOCK_FRAMES * 2)
    private var track: AudioTrack? = null
    private var started = false
    private var written = 0
    private var requestedSize = 0
    private var minimumFrames = 0
    private var fade: Fade? = null
    private var trackVolume = 1f

    private class Fade(val from: Float, val to: Float, val startMs: Long, val durationMs: Long)

    private fun runSafely() {
        try {
            run()
        } catch (error: Exception) {
            Log.e("Moodist", "The mixer stopped", error)
            synchronized(lock) { releaseEverything() }
            mutableFailures.tryEmit("")
        }
    }

    /** Must be called with the lock held, so that a new thread can't start using these at the same time. */
    private fun releaseEverything() {
        mixer.remove(emptySet())
        loaded.forEach { it.second.close() }
        loaded.clear()
        track?.release()
        track = null
        started = false
        fade = null
        thread = null
    }

    private fun run() {
        var urgent: Boolean? = null
        while (true) {
            if (visible != urgent) {
                urgent = visible
                // With seconds of sound in reserve there's no hurry, and a slower core uses less power.
                Process.setThreadPriority(if (visible) Process.THREAD_PRIORITY_AUDIO else Process.THREAD_PRIORITY_DEFAULT)
            }
            val spec = synchronized(lock) {
                changed = false
                spec
            }
            if (spec.playing) {
                reconcile(spec)
                if (fade?.to == 0f) startFade(1f, EngineSpec.DEFAULT_FADE_MS)
                if (!started && mixer.isEmpty) {
                    if (!awaitChange(0)) return
                    continue
                }
            } else {
                if (!started) {
                    mixer.remove(spec.voiceIds())
                    // Stay ready for a quick resume, then give everything back.
                    if (!awaitChange(RESUME_WINDOW_MS)) return
                    continue
                }
                if (fade?.to != 0f) startFade(0f, spec.fadeOutMs)
            }
            if (!play()) continue
            if (stepFade()) continue
            awaitRefill()
        }
    }

    /** Waits for a new spec. Returns false if the thread should end because none came in [timeoutMs]. */
    private fun awaitChange(timeoutMs: Long): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        synchronized(lock) {
            while (!changed) {
                val left = deadline - SystemClock.uptimeMillis()
                if (timeoutMs > 0 && left <= 0) {
                    releaseEverything()
                    return false
                }
                lock.wait(if (timeoutMs > 0) left else 0)
            }
            return true
        }
    }

    private fun EngineSpec.voiceIds(): Set<String> = sounds.keys + tones.keys.map { it.name }

    private fun reconcile(spec: EngineSpec) {
        val arrived = synchronized(lock) { ArrayList(loaded).also { loaded.clear() } }
        val wanted = spec.voiceIds()
        synchronized(lock) { broken.retainAll(wanted) }
        for ((id, voice) in arrived) if (id in wanted) mixer.add(id, voice) else voice.close()

        for ((id, source) in spec.sounds) if (id !in mixer.ids) load(id, source.asset)
        for ((kind, tone) in spec.tones) {
            if (kind.name !in mixer.ids) {
                mixer.add(kind.name, if (kind == ToneKind.Binaural) BinauralVoice(OUTPUT_RATE) else IsochronicVoice(OUTPUT_RATE))
            }
            mixer.tune(kind.name, tone)
        }
        mixer.apply(spec.sounds.mapValues { it.value.spec } + spec.tones.map { it.key.name to VoiceSpec(it.value.volume) })
    }

    private fun load(id: String, asset: String) {
        synchronized(lock) { if (id in broken || !loading.add(id)) return }
        mutableLoading.update { it + id }
        loader.execute {
            val voice = runCatching { LoopVoice(openLoop(assets, asset, memory), OUTPUT_RATE) }.getOrNull()
            synchronized(lock) {
                loading.remove(id)
                if (voice == null) {
                    broken.add(id)
                } else {
                    if (thread == null) voice.close() else loaded.add(id to voice)
                }
                changed = true
                lock.notifyAll()
            }
            mutableLoading.update { it - id }
            if (voice == null) mutableFailures.tryEmit(id)
        }
    }

    /** Keeps the track supplied. Returns false if there is no working track. */
    private fun play(): Boolean {
        val track = this.track ?: createTrack()?.also { this.track = it }
        if (track == null) {
            mutableFailures.tryEmit("")
            awaitChange(0)
            return false
        }
        if (!started) {
            mixer.silence()
            setTrackVolume(1f)
            fade = null
            written = 0
            track.play()
            started = true
        }
        val size = if (visible) SHORT_BUFFER_FRAMES else LONG_BUFFER_FRAMES
        if (size != requestedSize) {
            requestedSize = size
            track.setBufferSizeInFrames(max(size, minimumFrames * 2))
        }
        var free = track.bufferSizeInFrames - buffered(track)
        while (free > 0) {
            val frames = min(free, BLOCK_FRAMES)
            for (id in mixer.render(block, frames)) {
                synchronized(lock) { broken.add(id) }
                mutableFailures.tryEmit(id)
            }
            val result = track.write(block, 0, frames * 2, AudioTrack.WRITE_BLOCKING)
            if (result < 0) {
                // The audio server restarted or the output went away: start over with a new track.
                track.release()
                this.track = null
                started = false
                return false
            }
            written += result / 2
            free -= frames
        }
        return true
    }

    /** Frames waiting to be played. Both counters wrap around, and so does their difference. */
    private fun buffered(track: AudioTrack): Int = max(0, written - track.playbackHeadPosition)

    private fun awaitRefill() {
        val track = track ?: return
        val reserve = if (visible) track.bufferSizeInFrames / 2 else track.bufferSizeInFrames / 4
        val spare = buffered(track) - reserve
        var wait = max(1L, spare * 1000L / OUTPUT_RATE)
        if (fade != null) wait = min(wait, FADE_STEP_MS)
        synchronized(lock) { if (!changed) lock.wait(wait) }
    }

    /**
     * Whole-mix fades change the track's own volume. Unlike samples, that skips the buffer and is heard at once.
     * Returns true when the output has just been stopped.
     */
    private fun stepFade(): Boolean {
        val fade = fade ?: return false
        val progress = min(1f, (SystemClock.uptimeMillis() - fade.startMs).toFloat() / max(1, fade.durationMs))
        setTrackVolume(fade.from + (fade.to - fade.from) * progress)
        if (progress < 1f) return false
        this.fade = null
        if (fade.to > 0f) return false
        track?.run {
            pause()
            flush()
        }
        started = false
        return true
    }

    private fun startFade(to: Float, durationMs: Long) {
        fade = Fade(trackVolume, to, SystemClock.uptimeMillis(), durationMs)
    }

    private fun setTrackVolume(volume: Float) {
        trackVolume = volume
        track?.setVolume(volume)
    }

    private fun createTrack(): AudioTrack? = runCatching {
        val minimum = AudioTrack.getMinBufferSize(OUTPUT_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(OUTPUT_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_POWER_SAVING)
            .setBufferSizeInBytes(max(minimum * 2, LONG_BUFFER_FRAMES * BYTES_PER_FRAME))
            .build()
        check(track.state == AudioTrack.STATE_INITIALIZED)
        minimumFrames = minimum / BYTES_PER_FRAME
        requestedSize = 0
        track
    }.getOrNull()

    private companion object {
        const val OUTPUT_RATE = 48_000
        const val BLOCK_FRAMES = 1920
        const val BYTES_PER_FRAME = 4
        const val SHORT_BUFFER_FRAMES = OUTPUT_RATE / 4
        const val LONG_BUFFER_FRAMES = OUTPUT_RATE * 2
        const val MAX_KEPT_BYTES = 6_000_000L
        const val MAX_KEPT_BYTES_TOTAL = 32_000_000L
        const val FADE_STEP_MS = 15L
        const val RESUME_WINDOW_MS = 30_000L
    }
}
