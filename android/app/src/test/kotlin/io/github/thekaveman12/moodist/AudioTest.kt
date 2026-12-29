package io.github.thekaveman12.moodist

import io.github.thekaveman12.moodist.audio.BinauralVoice
import io.github.thekaveman12.moodist.audio.IsochronicVoice
import io.github.thekaveman12.moodist.audio.LoopMemory
import io.github.thekaveman12.moodist.audio.LoopVoice
import io.github.thekaveman12.moodist.audio.Mixer
import io.github.thekaveman12.moodist.audio.PcmDecoder
import io.github.thekaveman12.moodist.audio.PcmLoop
import io.github.thekaveman12.moodist.audio.StreamedLoop
import io.github.thekaveman12.moodist.audio.ToneSpec
import io.github.thekaveman12.moodist.audio.VoiceSpec
import java.io.IOException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val RATE = 48_000

private class FakeDecoder(
    private val samples: ShortArray,
    override val sampleRate: Int,
    override val channels: Int = 1,
    override val estimatedFrames: Long = samples.size.toLong() / channels,
) : PcmDecoder {
    private var position = 0
    var passes = 0
    var closed = false

    override fun decode(out: ShortArray, maxFrames: Int): Int {
        // Uneven sizes, like a real decoder.
        val frames = min(min(maxFrames, 700 + position % 300), (samples.size - position) / channels)
        if (frames == 0) return -1
        samples.copyInto(out, 0, position, position + frames * channels)
        position += frames * channels
        return frames
    }

    override fun rewind() {
        position = 0
        passes++
    }

    override fun close() {
        closed = true
    }
}

private fun sine(hertz: Double, rate: Int, frames: Int, amplitude: Double = 10_000.0) =
    ShortArray(frames) { (sin(2 * PI * hertz * it / rate) * amplitude).toInt().toShort() }

class AudioTest {
    @Test
    fun `seamless files repeat exactly`() {
        val samples = ShortArray(10_001) { (it % 3000).toShort() }
        val loop = StreamedLoop(FakeDecoder(samples, RATE), seamless = true)
        val out = ShortArray(25_000)
        loop.read(out, 0, 11_111)
        loop.read(out, 11_111, 25_000 - 11_111)
        assertArrayEquals(ShortArray(25_000) { samples[it % samples.size] }, out)
    }

    @Test
    fun `encoder padding leaves no gap at the seam`() {
        for (rate in listOf(8_000, 24_000, 44_100)) {
            val tone = sine(440.0, rate, rate)
            val padded = ShortArray(rate / 40) + tone + ShortArray(rate / 25)
            val out = ShortArray(rate * 4)
            StreamedLoop(FakeDecoder(padded, rate), seamless = false).read(out, 0, out.size)
            val window = rate / 100
            for (start in rate / 10 until out.size - window step window) {
                val peak = (start until start + window).maxOf { abs(out[it].toInt()) }
                assertTrue("$rate Hz is quiet at $start: $peak", peak > 4_000)
            }
        }
    }

    @Test
    fun `stereo channels stay in place across the seam`() {
        val frames = 30_000
        val samples = ShortArray(frames * 2) { if (it % 2 == 0) 5_000 else -9_000 }
        val out = ShortArray(100_000 * 2)
        StreamedLoop(FakeDecoder(samples, 44_100, 2), seamless = false).read(out, 0, 100_000)
        for (frame in 0 until 100_000) {
            assertTrue(out[frame * 2] >= 4_999)
            assertTrue(out[frame * 2 + 1] <= -8_999)
        }
    }

    @Test
    fun `a loop kept in memory sounds the same as a decoded one`() {
        val random = kotlin.random.Random(2)
        for (channels in 1..2) {
            val body = ShortArray(24_000 * channels) { (random.nextInt(20_000) - 10_000).toShort() }
            val samples = ShortArray(700 * channels) + body + ShortArray(900 * channels)
            val streamed = StreamedLoop(FakeDecoder(samples, 24_000, channels), seamless = false)
            val decoder = FakeDecoder(samples, 24_000, channels, estimatedFrames = samples.size.toLong() / channels - 500)
            val memory = LoopMemory(1_000_000, 1_000_000)
            val kept = StreamedLoop(decoder, seamless = false, memory)
            repeat(200) {
                val frames = 1 + random.nextInt(900)
                val expected = ShortArray(frames * channels).also { streamed.read(it, 0, frames) }
                val actual = ShortArray(frames * channels).also { kept.read(it, 0, frames) }
                assertArrayEquals(expected, actual)
            }
            assertTrue("The decoder should be gone", decoder.closed)
            assertEquals(0, decoder.passes)
            assertFalse(memory.reserve(1_000_000))
            kept.close()
            kept.close()
            assertTrue("Memory should be returned once", memory.reserve(1_000_000) && !memory.reserve(1))
        }
    }

    @Test
    fun `long sounds are not kept`() {
        val decoder = FakeDecoder(ShortArray(50_000) { 1_000 }, RATE)
        StreamedLoop(decoder, seamless = false, LoopMemory(60_000, 1_000_000)).read(ShortArray(120_000), 0, 120_000)
        assertFalse(decoder.closed)
        assertTrue(decoder.passes >= 2)
    }

    @Test(expected = IOException::class)
    fun `an empty file fails instead of looping forever`() {
        StreamedLoop(FakeDecoder(ShortArray(0), RATE), seamless = false).read(ShortArray(10), 0, 10)
    }

    @Test
    fun `resampling keeps pitch, level and continuity`() {
        for (rate in listOf(8_000, 16_000, 24_000, 44_100, 48_000)) {
            var position = 0
            val source = object : PcmLoop {
                override val sampleRate = rate
                override val channels = 1
                override fun read(out: ShortArray, offsetFrames: Int, frames: Int) {
                    for (index in 0 until frames) {
                        out[offsetFrames + index] = (sin(2 * PI * 1000 * position++ / rate) * 10_000).toInt().toShort()
                    }
                }

                override fun close() = Unit
            }
            val voice = LoopVoice(source, RATE)
            val out = FloatArray(RATE * 2)
            var done = 0
            while (done < RATE) {
                val frames = min(480 + done % 7, RATE - done)
                voice.mix(out, done, frames, 1f, 1f)
                done += frames
            }
            val left = FloatArray(RATE) { out[it * 2] }
            val crossings = (4_800 until RATE - 1).count { left[it] <= 0 && left[it + 1] > 0 }
            assertEquals("$rate Hz pitch", 900.0, crossings.toDouble(), 1.0)
            assertEquals("$rate Hz level", 10_000f, left.drop(1_000).max(), 250f)
            val largestStep = (1_000 until RATE - 1).maxOf { abs(left[it + 1] - left[it]) }
            assertTrue("$rate Hz has a click: $largestStep", largestStep < 1_450)
        }
    }

    @Test
    fun `mixing fades in, fades out and closes voices`() {
        val decoder = FakeDecoder(ShortArray(9_600) { 10_000 }, RATE)
        val mixer = Mixer(RATE)
        mixer.add("a", LoopVoice(StreamedLoop(decoder, seamless = true), RATE))
        mixer.apply(mapOf("a" to VoiceSpec(0.5f)))
        val out = ShortArray(RATE)
        mixer.render(out, RATE / 2)
        assertTrue(abs(out[0].toInt()) < 100)
        assertEquals(5_000, out[out.size - 1].toInt())
        assertTrue((2 until out.size).all { abs(out[it] - out[it - 2]) < 10 })
        mixer.apply(emptyMap())
        mixer.render(out, RATE / 2)
        assertEquals(0, out[out.size - 1].toInt())
        assertTrue(mixer.isEmpty)
        assertTrue(decoder.closed)
    }

    @Test
    fun `swell moves between 40 and 100 percent`() {
        val mixer = Mixer(RATE)
        mixer.add("a", LoopVoice(StreamedLoop(FakeDecoder(ShortArray(9_600) { 10_000 }, RATE), true), RATE))
        mixer.apply(mapOf("a" to VoiceSpec(1f, swelling = true)))
        val out = ShortArray(RATE * 2)
        val levels = (0 until 12).flatMap {
            mixer.render(out, RATE)
            listOf(out.minOf { it.toInt() }, out.maxOf { it.toInt() })
        }.drop(2)
        assertEquals(4_000.0, levels.min().toDouble(), 60.0)
        assertEquals(10_000.0, levels.max().toDouble(), 60.0)
    }

    @Test
    fun `a failing voice is dropped and the rest keep playing`() {
        val mixer = Mixer(RATE)
        mixer.add("bad", LoopVoice(StreamedLoop(FakeDecoder(ShortArray(0), RATE), true), RATE))
        mixer.add("good", LoopVoice(StreamedLoop(FakeDecoder(ShortArray(9_600) { 10_000 }, RATE), true), RATE))
        mixer.apply(mapOf("bad" to VoiceSpec(1f), "good" to VoiceSpec(1f)))
        val out = ShortArray(RATE * 2)
        assertEquals(listOf("bad"), mixer.render(out, RATE))
        assertEquals(10_000, out.last().toInt())
    }

    @Test
    fun `loud mixes are rounded off without wrapping`() {
        var previous = Short.MIN_VALUE
        for (level in -200_000..200_000 step 500) {
            val limited = Mixer.limit(level.toFloat())
            assertTrue(limited >= previous)
            previous = limited
        }
        assertEquals(1_000, Mixer.limit(1_000f).toInt())
        assertTrue(Mixer.limit(1e9f) > 32_000)
    }

    @Test
    fun `binaural tones differ by the beat`() {
        val voice = BinauralVoice(RATE).apply { tune(ToneSpec(200f, 10f, 1f)) }
        val out = FloatArray(RATE * 2)
        for (block in 0 until 100) voice.mix(out, block * 480, 480, 1f, 1f)
        fun cycles(channel: Int) = (0 until RATE - 1).count { out[it * 2 + channel] <= 0 && out[it * 2 + 2 + channel] > 0 }
        assertEquals(195.0, cycles(0).toDouble(), 1.0)
        assertEquals(205.0, cycles(1).toDouble(), 1.0)
        assertEquals(32_767f, out.max(), 5f)
    }

    @Test
    fun `isochronic tones are silent for half of each beat`() {
        val voice = IsochronicVoice(RATE).apply { tune(ToneSpec(440f, 5f, 1f)) }
        val out = FloatArray(RATE * 2)
        for (block in 0 until 100) voice.mix(out, block * 480, 480, 1f, 1f)
        val silent = (0 until RATE).count { out[it * 2] == 0f } / RATE.toDouble()
        assertEquals(0.5, silent, 0.03)
        assertFalse(max(out.max(), -out.min()) < 32_000)
    }
}
