package io.github.thekaveman12.moodist

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.thekaveman12.moodist.audio.CodecDecoder
import io.github.thekaveman12.moodist.audio.openLoop
import io.github.thekaveman12.moodist.data.SoundCatalog
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SoundsTest {
    private val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets

    /** A decoder that skipped or repeated frames would make a pass shorter or longer than the file says. */
    @Test
    fun decodersKeepEveryFrame() {
        val problems = SoundCatalog.sounds.filter { !it.asset.endsWith(".wav") }.mapNotNull { sound ->
            CodecDecoder(assets.openFd(sound.asset)).use { decoder ->
                val out = ShortArray(4096 * decoder.channels)
                fun countPass(): Long {
                    var frames = 0L
                    while (true) {
                        val count = decoder.decode(out, 4096)
                        if (count < 0) return frames
                        frames += count
                    }
                }
                val first = countPass()
                decoder.rewind()
                val second = countPass()
                val expected = decoder.estimatedFrames
                val slack = 8 * 1152L
                // An Opus decoder may drop its 80 ms warm-up again after a rewind.
                val rewindSlack = if (sound.asset.endsWith(".opus")) 3_840 else 1_152
                if (abs(first - expected) > slack || abs(second - first) > rewindSlack) "${sound.id}: $first then $second, expected $expected" else null
            }
        }
        problems.forEach { Log.e("MoodistTest", it) }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** Decodes every sound for long enough to pass the loop point of the short ones. */
    @Test
    fun everySoundDecodesAndIsAudible() {
        val problems = SoundCatalog.sounds.mapNotNull { sound ->
            runCatching {
                openLoop(assets, sound.asset).use { loop ->
                    val out = ShortArray(loop.sampleRate * loop.channels)
                    var peak = 0
                    repeat(25) {
                        loop.read(out, 0, loop.sampleRate)
                        peak = maxOf(peak, out.maxOf { abs(it.toInt()) })
                    }
                    check(peak > 200) { "peak is $peak" }
                    check(loop.sampleRate <= 48_000)
                }
            }.exceptionOrNull()?.let { "${sound.id}: $it" }
        }
        problems.forEach { Log.e("MoodistTest", it) }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
