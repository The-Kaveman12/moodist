package io.github.thekaveman12.moodist

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.thekaveman12.moodist.audio.openLoop
import io.github.thekaveman12.moodist.data.SoundCatalog
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SoundsTest {
    private val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets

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
