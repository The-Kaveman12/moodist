package io.github.thekaveman12.moodist.audio

import java.io.Closeable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Something that can be mixed into the output. */
interface Voice : Closeable {
    /** Adds [frames] stereo frames to [out], with the gain moving evenly from [startGain] to [endGain]. */
    fun mix(out: FloatArray, offsetFrames: Int, frames: Int, startGain: Float, endGain: Float)
}

class LoopVoice(private val loop: PcmLoop, outputRate: Int) : Voice {
    private val channels = loop.channels
    private val table = if (loop.sampleRate == outputRate) null else ResamplerTable.get(loop.sampleRate, outputRate)
    private var input = ShortArray(0)

    /** The same samples as floats, for the filter. Converting them once is cheaper than once per tap. */
    private var history = FloatArray(0)

    /** Input frames kept from the previous call: the filter looks back that far. */
    private var kept = 0
    private var phase = 0

    override fun mix(out: FloatArray, offsetFrames: Int, frames: Int, startGain: Float, endGain: Float) {
        val table = table
        if (table == null) mixDirect(out, offsetFrames, frames, startGain, endGain)
        else mixResampled(table, out, offsetFrames, frames, startGain, endGain)
    }

    private fun mixDirect(out: FloatArray, offsetFrames: Int, frames: Int, startGain: Float, endGain: Float) {
        reserve(frames)
        loop.read(input, 0, frames)
        val input = input
        val slope = (endGain - startGain) / frames
        var gain = startGain
        var index = offsetFrames * 2
        if (channels == 1) {
            for (frame in 0 until frames) {
                val sample = input[frame] * gain
                out[index++] += sample
                out[index++] += sample
                gain += slope
            }
        } else {
            for (frame in 0 until frames) {
                out[index++] += input[frame * channels] * gain
                out[index++] += input[frame * channels + 1] * gain
                gain += slope
            }
        }
    }

    private fun mixResampled(
        table: ResamplerTable,
        out: FloatArray,
        offsetFrames: Int,
        frames: Int,
        startGain: Float,
        endGain: Float,
    ) {
        val taps = ResamplerTable.TAPS
        val advanced = phase + frames.toLong() * table.step
        val consumed = (advanced / table.phases).toInt()
        val needed = consumed + taps
        if (history.size < needed * channels) history = history.copyOf(needed * channels)
        val input = history
        if (needed > kept) {
            val added = needed - kept
            reserve(added)
            loop.read(this.input, 0, added)
            val samples = this.input
            val base = kept * channels
            for (index in 0 until added * channels) input[base + index] = samples[index].toFloat()
            kept = needed
        }
        val coefficients = table.coefficients
        val slope = (endGain - startGain) / frames
        var gain = startGain
        var index = offsetFrames * 2
        var position = 0
        var phase = phase
        if (channels == 1) {
            repeat(frames) {
                var sum = 0f
                val base = phase * taps
                for (tap in 0 until taps) sum += input[position + tap] * coefficients[base + tap]
                sum *= gain
                out[index++] += sum
                out[index++] += sum
                gain += slope
                phase += table.step
                while (phase >= table.phases) {
                    phase -= table.phases
                    position++
                }
            }
        } else {
            repeat(frames) {
                var left = 0f
                var right = 0f
                val base = phase * taps
                var at = position * channels
                for (tap in 0 until taps) {
                    val coefficient = coefficients[base + tap]
                    left += input[at] * coefficient
                    right += input[at + 1] * coefficient
                    at += channels
                }
                out[index++] += left * gain
                out[index++] += right * gain
                gain += slope
                phase += table.step
                while (phase >= table.phases) {
                    phase -= table.phases
                    position++
                }
            }
        }
        this.phase = phase
        kept -= consumed
        System.arraycopy(input, consumed * channels, input, 0, kept * channels)
    }

    private fun reserve(frames: Int) {
        if (input.size < frames * channels) input = input.copyOf(frames * channels)
    }

    override fun close() = loop.close()
}

/** A sine wave made by rotating a point, which avoids calling sin() for every sample. */
private class Sine(private val outputRate: Int) {
    private var x = 0.0
    private var y = 1.0
    private var stepSin = 0.0
    private var stepCos = 1.0

    fun setFrequency(hertz: Double) {
        val angle = 2 * PI * hertz / outputRate
        stepSin = sin(angle)
        stepCos = cos(angle)
    }

    fun next(): Float {
        val value = x
        x = value * stepCos + y * stepSin
        y = y * stepCos - value * stepSin
        return value.toFloat()
    }

    /** Undoes the rounding that would slowly change the volume. */
    fun normalize() {
        val scale = (3 - (x * x + y * y)) / 2
        x *= scale
        y *= scale
    }
}

enum class ToneKind { Binaural, Isochronic }

data class ToneSpec(val baseHz: Float, val beatHz: Float, val volume: Float)

/** A voice whose frequencies can change while it plays. */
interface ToneVoice : Voice {
    fun tune(spec: ToneSpec)
}

/** Plays a slightly different tone in each ear. */
class BinauralVoice(outputRate: Int) : ToneVoice {
    private val left = Sine(outputRate)
    private val right = Sine(outputRate)

    override fun tune(spec: ToneSpec) {
        left.setFrequency(spec.baseHz - spec.beatHz / 2.0)
        right.setFrequency(spec.baseHz + spec.beatHz / 2.0)
    }

    override fun mix(out: FloatArray, offsetFrames: Int, frames: Int, startGain: Float, endGain: Float) {
        val slope = (endGain - startGain) / frames
        var gain = startGain
        var index = offsetFrames * 2
        repeat(frames) {
            out[index++] += left.next() * gain * FULL_SCALE
            out[index++] += right.next() * gain * FULL_SCALE
            gain += slope
        }
        left.normalize()
        right.normalize()
    }

    override fun close() = Unit
}

/** Switches one tone on and off at the beat frequency. */
class IsochronicVoice(private val outputRate: Int) : ToneVoice {
    private val tone = Sine(outputRate)
    private var beat = 0.0
    private var beatStep = 0.0
    private var pulse = 0f
    private val pulseStep = 1000f / (EDGE_MS * outputRate)

    override fun tune(spec: ToneSpec) {
        tone.setFrequency(spec.baseHz.toDouble())
        beatStep = spec.beatHz.toDouble() / outputRate
    }

    override fun mix(out: FloatArray, offsetFrames: Int, frames: Int, startGain: Float, endGain: Float) {
        val slope = (endGain - startGain) / frames
        var gain = startGain
        var index = offsetFrames * 2
        repeat(frames) {
            // Short ramps instead of hard edges, which would click.
            pulse = if (beat < 0.5) minOf(1f, pulse + pulseStep) else maxOf(0f, pulse - pulseStep)
            val sample = tone.next() * pulse * gain * FULL_SCALE
            out[index++] += sample
            out[index++] += sample
            gain += slope
            beat += beatStep
            if (beat >= 1) beat -= 1
        }
        tone.normalize()
    }

    override fun close() = Unit

    private companion object {
        const val EDGE_MS = 4f
    }
}

private const val FULL_SCALE = 32767f
