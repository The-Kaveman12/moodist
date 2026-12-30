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

    /** About how long the file is, or 0 if that isn't known. */
    val estimatedFrames: Long get() = 0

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
 * MP3 and Opus encoders pad the ends with silence, by up to a whole packet, and Android versions differ in how much of it they remove.
 * This drops near-silence at the ends and crossfades the end into the start, so the seam is inaudible
 * either way. With [seamless], the file is already a perfect loop and is repeated untouched.
 *
 * If [memory] has room, the first pass is kept, and the decoder is never needed again. For a short
 * file that replaces decoding the same few seconds all night.
 */
class StreamedLoop(private val decoder: PcmDecoder, seamless: Boolean, private val memory: LoopMemory? = null) : PcmLoop {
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

    /** The first pass as it is being decoded, and after that the finished loop. */
    private var kept: ShortArray? = null
    private var keptFrames = 0
    private var reservedBytes = 0L
    private var complete = false
    private var position = 0
    private var closed = false

    init {
        val bytes = decoder.estimatedFrames * channels * 2
        if (memory != null && bytes > 0 && memory.reserve(bytes)) {
            reservedBytes = bytes
            kept = ShortArray((decoder.estimatedFrames.toInt() + CHUNK_FRAMES) * channels)
        }
    }

    override fun read(out: ShortArray, offsetFrames: Int, frames: Int) {
        var written = 0
        while (written < frames) {
            if (ready == 0) {
                if (complete) written += readKept(out, offsetFrames + written, frames - written) else refill()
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

    private fun readKept(out: ShortArray, offsetFrames: Int, frames: Int): Int {
        val count = min(frames, keptFrames - position)
        System.arraycopy(kept!!, position * channels, out, offsetFrames * channels, count * channels)
        position += count
        if (position == keptFrames) position = 0
        return count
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
            for (frame in from until min(decoded, from + tailFrames - faded)) blend(chunk, frame)
        }
        append(from, decoded - from)
        ready = max(ready, queued - maxTrim - fade)
    }

    /** Fades one frame of the start of a pass over the end of the previous one. */
    private fun blend(samples: ShortArray, frame: Int) {
        val angle = (faded + 0.5) / tailFrames * PI / 2
        val rising = sin(angle)
        val falling = cos(angle)
        for (channel in 0 until channels) {
            val index = frame * channels + channel
            val mixed = samples[index] * rising + tail[faded * channels + channel] * falling
            samples[index] = mixed.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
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
        keep(from, frames)
    }

    private fun keep(from: Int, frames: Int) {
        var samples = kept ?: return
        val size = (keptFrames + frames) * channels
        if (size > samples.size) {
            // Estimates can be a little short, but a very wrong one would use more memory than was reserved.
            if (size * 2L > reservedBytes * 5 / 4) return stopKeeping()
            samples = samples.copyOf(size + chunk.size * 8)
            kept = samples
        }
        System.arraycopy(chunk, from * channels, samples, keptFrames * channels, frames * channels)
        keptFrames += frames
    }

    private fun stopKeeping() {
        kept = null
        memory?.release(reservedBytes)
        reservedBytes = 0
    }

    private fun endPass() {
        if (framesInPass == 0L) throw IOException("No audio in file")
        val before = queued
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
        if (kept != null) finishKeeping(removed = before - queued)
        if (!complete) decoder.rewind()
    }

    /** Turns the first pass into a loop: its start gets the same blend that a second pass would have had. */
    private fun finishKeeping(removed: Int) {
        val frames = keptFrames - removed
        if (frames <= tailFrames) return stopKeeping()
        for (frame in 0 until tailFrames) blend(kept!!, frame)
        keptFrames = frames
        complete = true
        decoder.close()
    }

    private fun isQuiet(samples: ShortArray, frame: Int): Boolean {
        for (channel in 0 until channels) {
            if (abs(samples[frame * channels + channel].toInt()) > QUIET) return false
        }
        return true
    }

    override fun close() {
        if (closed) return
        closed = true
        if (kept != null) stopKeeping()
        if (!complete) decoder.close()
    }

    private companion object {
        const val CHUNK_FRAMES = 1152
        const val MAX_TRIM_MS = 200
        const val FADE_MS = 20
        const val QUIET = 16
    }
}

/** Limits how much decoded sound is held in memory, for one sound and in total. */
class LoopMemory(private val perSound: Long, private val total: Long) {
    private var used = 0L

    @Synchronized
    fun reserve(bytes: Long): Boolean {
        if (bytes > perSound || used + bytes > total) return false
        used += bytes
        return true
    }

    @Synchronized
    fun release(bytes: Long) {
        used -= bytes
    }
}
