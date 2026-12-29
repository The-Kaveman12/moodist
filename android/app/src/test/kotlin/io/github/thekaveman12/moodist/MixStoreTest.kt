package io.github.thekaveman12.moodist

import io.github.thekaveman12.moodist.data.DEFAULT_VOLUME
import io.github.thekaveman12.moodist.data.MixStore
import io.github.thekaveman12.moodist.data.SoundSetting
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MixStoreTest {
    private val store = MixStore(listOf("a", "b", "c", "d", "e", "f"), random = Random(1))
    private val state get() = store.state.value

    @Test
    fun `selecting a sound starts playback and unselecting the last one stops it`() {
        store.toggle("a")
        assertTrue(state.playing)
        store.setVolume("a", 0.9f)
        store.toggle("a")
        assertFalse(state.playing)
        assertEquals(DEFAULT_VOLUME, state["a"].volume)
    }

    @Test
    fun `nothing plays without a selection`() {
        assertFalse(store.play())
        assertFalse(state.playing)
    }

    @Test
    fun `volume is limited and only changes for selected sounds`() {
        store.setVolume("a", 1f)
        assertEquals(DEFAULT_VOLUME, state["a"].volume)
        store.toggle("a")
        store.setVolume("a", 3f)
        assertEquals(1f, state["a"].volume)
    }

    @Test
    fun `clearing can be undone, along with playback`() {
        store.toggle("a")
        store.setVolume("a", 0.8f)
        store.clear()
        assertFalse(state.hasSelection)
        assertFalse(state.playing)
        store.toggleFavorite("b")
        store.restore()
        assertTrue(state.playing)
        assertEquals(mapOf("a" to 0.8f), state.mix)
        assertTrue("Undo must keep newer favorites", state["b"].favorite)
        assertNull(state.undo)
    }

    @Test
    fun `replacing keeps an undo only when asked and when something was selected`() {
        store.replaceWith(mapOf("a" to 0.3f, "unknown" to 1f), undoable = true, play = true)
        assertNull(state.undo)
        assertEquals(mapOf("a" to 0.3f), state.mix)
        store.replaceWith(mapOf("b" to 0.4f), undoable = true)
        assertNotNull(state.undo)
    }

    @Test
    fun `shuffle picks four audible sounds`() {
        repeat(50) {
            store.shuffle()
            assertEquals(4, state.mix.size)
            assertTrue(state.mix.values.all { it in 0.2f..1f })
        }
    }

    @Test
    fun `nothing changes while the sleep timer fades out`() {
        store.toggle("a")
        store.setLocked(true)
        store.toggle("b")
        store.clear()
        assertEquals(setOf("a"), state.mix.keys)
        store.pause()
        store.setLocked(false)
        assertFalse(state.playing)
    }

    @Test
    fun `broken saved volumes are repaired`() {
        val restored = MixStore(listOf("a"), mapOf("a" to SoundSetting(true, Float.NaN), "gone" to SoundSetting(true)))
        assertEquals(mapOf("a" to DEFAULT_VOLUME), restored.state.value.mix)
        assertFalse(restored.state.value.playing)
    }
}
