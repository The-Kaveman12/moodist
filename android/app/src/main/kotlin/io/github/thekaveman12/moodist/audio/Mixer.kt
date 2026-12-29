package io.github.thekaveman12.moodist.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/** How one voice should sound. */
data class VoiceSpec(val volume: Float, val swelling: Boolean = false)

/** Mixes voices into 16-bit stereo. Only the mixer thread uses it. */
class Mixer(private val outputRate: Int) {
    private class Slot(val voice: Voice) {
        var gain = 0f
        var spec = VoiceSpec(0f)
        var leaving = false
        var swell = 1f
        var swellFrames = 0L
    }

    private val slots = LinkedHashMap<String, Slot>()
    private var mixed = FloatArray(0)

    val ids: Set<String> get() = slots.keys
    val isEmpty: Boolean get() = slots.isEmpty()

    fun add(id: String, voice: Voice) {
        slots.put(id, Slot(voice))?.voice?.close()
    }

    /** Moves towards [specs]. Voices that aren't in it fade out and are closed. */
    fun apply(specs: Map<String, VoiceSpec>) {
        for ((id, slot) in slots) {
            val spec = specs[id]
            slot.leaving = spec == null
            if (spec != null) {
                if (spec.swelling && !slot.spec.swelling) slot.swellFrames = 0
                slot.spec = spec
            }
        }
    }

    fun tune(id: String, spec: ToneSpec) {
        (slots[id]?.voice as? ToneVoice)?.tune(spec)
    }

    /** Makes every voice fade in again. */
    fun silence() {
        for (slot in slots.values) slot.gain = 0f
    }

    fun remove(keep: Set<String>) {
        val iterator = slots.entries.iterator()
        while (iterator.hasNext()) {
            val (id, slot) = iterator.next()
            if (id !in keep) {
                slot.voice.close()
                iterator.remove()
            }
        }
    }

    /** Renders [frames] frames. Returns the ids of voices that failed and were dropped. */
    fun render(out: ShortArray, frames: Int): List<String> {
        if (mixed.size < frames * 2) mixed = FloatArray(frames * 2)
        mixed.fill(0f, 0, frames * 2)
        var failed: MutableList<String>? = null
        val iterator = slots.entries.iterator()
        while (iterator.hasNext()) {
            val (id, slot) = iterator.next()
            try {
                mix(slot, frames)
            } catch (_: Exception) {
                failed = (failed ?: mutableListOf()).apply { add(id) }
                slot.voice.close()
                iterator.remove()
                continue
            }
            if (slot.leaving && slot.gain == 0f) {
                slot.voice.close()
                iterator.remove()
            }
        }
        for (index in 0 until frames * 2) out[index] = limit(mixed[index])
        return failed ?: emptyList()
    }

    private fun mix(slot: Slot, frames: Int) {
        var done = 0
        while (done < frames) {
            val count = min(STEP_FRAMES, frames - done)
            // The full range takes FADE_MS, in either direction.
            val reach = count * 1000f / (outputRate * FADE_MS)
            val swell = approach(slot.swell, slot.swellTarget(count), reach)
            val base = approach(slot.baseGain(), if (slot.leaving) 0f else slot.spec.volume, reach)
            val next = base * swell
            slot.voice.mix(mixed, done, count, slot.gain, next)
            slot.swell = swell
            slot.gain = next
            done += count
        }
    }

    private fun Slot.baseGain() = if (swell > 0f) gain / swell else 0f

    /** A slow wave between 40% and 100%, starting from the top. */
    private fun Slot.swellTarget(frames: Int): Float {
        if (!spec.swelling) return 1f
        swellFrames += frames
        val angle = swellFrames.toDouble() / outputRate / SWELL_SECONDS * 2 * PI
        return (SWELL_FLOOR + (1 - SWELL_FLOOR) * (1 + cos(angle)) / 2).toFloat()
    }

    private fun approach(from: Float, to: Float, reach: Float) =
        if (abs(to - from) <= reach) to else if (to > from) min(to, from + reach) else max(to, from - reach)

    companion object {
        const val FADE_MS = 250f
        private const val STEP_FRAMES = 480
        private const val SWELL_SECONDS = 10.0
        private const val SWELL_FLOOR = 0.4
        private const val KNEE = 26000f
        private const val ROOM = 32767f - KNEE

        /** Rounds off peaks when many sounds add up, instead of clipping them. */
        fun limit(sample: Float): Short {
            val size = abs(sample)
            if (size <= KNEE) return sample.toInt().toShort()
            val over = size - KNEE
            val limited = KNEE + over / (1 + over / ROOM)
            return (if (sample < 0) -limited else limited).toInt().toShort()
        }
    }
}
