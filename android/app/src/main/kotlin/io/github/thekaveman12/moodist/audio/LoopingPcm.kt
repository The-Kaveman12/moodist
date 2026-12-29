package io.github.thekaveman12.moodist.audio

import java.io.Closeable
import java.io.IOException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Decodes a file to interleaved 16-bit samples, from start to end. */
interface PcmDecoder : Closeable {
    val sampleRate: Int
    val channels: Int

    /** Writes at most [maxFrames] frames to [out] and returns how many, or -1 at the end of the file. */
    fun decode(out: ShortArray, maxFrames: Int): Int

    /** Goes back to the start. */
    fun rewind()
}

/** Endless interleaved 16-bit samples. */
interface PcmLoop : Closeable {
    val sampleRate: Int
    val channels: Int

    /** Fills [frames] frames of [out], from [offsetFrames]. */
    fun read(out: ShortArray, offsetFrames: Int, frames: Int)
}

/**
 * Loops a file without a gap.
 *
 * MP3 encoders pad both ends with silence, and Android versions differ in how much of it they remove.
 * This drops near-silence at the ends and crossfades the end into the start, so the seam is inaudible
 * either way. With [seamless], the file is already a perfect loop and is repeated untouched.
 */
class StreamedLoop(private val decoder: PcmDecoder, seamless: Boolean) : PcmLoop {
    override val sampleRate = decoder.sampleRate
    override val channels = decoder.channels

    private val maxTrim = if (seamless) 0 else sampleRate * MAX_TRIM_MS / 1000
    private val fade = if (seamless) 0 else sampleRate * FADE_MS / 1000

    private val chunk = ShortArray(CHUNK_FRAMES * channels)
    private var queue = ShortArray((maxTrim + fade + 4 * CHUNK_FRAMES) * channels)
    private var queueStart = 0
    private var queued = 0

    /** Frames that can be handed out: later ones may still be trimmed or faded. */
    private var ready = 0

    private var tail = ShortArray(fade * channels)
    private var tailFrames = 0
    private var faded = 0
    private var trimmed = 0
    private var trimming = true
    private var framesInPass = 0L

    override fun read(out: ShortArray, offsetFrames: Int, frames: Int) {
        var written = 0
        while (written < frames) {
            if (ready == 0) {
                refill()
                continue
            }
            val count = min(ready, frames - written)
            System.arraycopy(queue, queueStart * channels, out, (offsetFrames + written) * channels, count * channels)
            queueStart += count
            queued -= count
            ready -= count
            written += count
        }
    }

    private fun refill() {
        val decoded = decoder.decode(chunk, CHUNK_FRAMES)
        if (decoded < 0) {
            endPass()
            return
        }
        framesInPass += decoded
        var from = 0
        while (trimming && from < decoded) {
            if (trimmed < maxTrim && isQuiet(chunk, from)) {
                from++
                trimmed++
            } else {
                trimming = false
            }
        }
        if (faded < tailFrames) {
            for (frame in from until min(decoded, from + tailFrames - faded)) blend(frame)
        }
        append(from, decoded - from)
        ready = max(ready, queued - maxTrim - fade)
    }

    private fun blend(frame: Int) {
        val angle = (faded + 0.5) / tailFrames * PI / 2
        val rising = sin(angle)
        val falling = cos(angle)
        for (channel in 0 until channels) {
            val index = frame * channels + channel
            val mixed = chunk[index] * rising + tail[faded * channels + channel] * falling
            chunk[index] = mixed.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        faded++
    }

    private fun append(from: Int, frames: Int) {
        if ((queueStart + queued + frames) * channels > queue.size) {
            val needed = (queued + frames) * channels
            val target = if (needed > queue.size) ShortArray(needed * 2) else queue
            System.arraycopy(queue, queueStart * channels, target, 0, queued * channels)
            queue = target
            queueStart = 0
        }
        System.arraycopy(chunk, from * channels, queue, (queueStart + queued) * channels, frames * channels)
        queued += frames
    }

    private fun endPass() {
        if (framesInPass == 0L) throw IOException("No audio in file")
        var removable = maxTrim
        while (removable > 0 && queued > 0 && isQuiet(queue, queueStart + queued - 1)) {
            queued--
            removable--
        }
        tailFrames = min(fade, queued)
        queued -= tailFrames
        System.arraycopy(queue, (queueStart + queued) * channels, tail, 0, tailFrames * channels)
        ready = queued
        faded = 0
        trimmed = 0
        trimming = true
        framesInPass = 0
        decoder.rewind()
    }

    private fun isQuiet(samples: ShortArray, frame: Int): Boolean {
        for (channel in 0 until channels) {
            if (abs(samples[frame * channels + channel].toInt()) > QUIET) return false
        }
        return true
    }

    override fun close() = decoder.close()

    private companion object {
        const val CHUNK_FRAMES = 1152
        const val MAX_TRIM_MS = 60
        const val FADE_MS = 20
        const val QUIET = 16
    }
}
