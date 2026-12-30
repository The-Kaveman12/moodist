package io.github.thekaveman12.moodist

import io.github.thekaveman12.moodist.data.Note
import io.github.thekaveman12.moodist.data.ShareLink
import io.github.thekaveman12.moodist.data.SoundCatalog
import io.github.thekaveman12.moodist.radio.RadioStations
import io.github.thekaveman12.moodist.ui.formatTime
import io.github.thekaveman12.moodist.ui.search
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DataTest {
    private val ids = SoundCatalog.byId.keys

    @Test
    fun `the catalog has 84 distinct sounds that exist`() {
        assertEquals(84, SoundCatalog.sounds.size)
        assertEquals(84, ids.size)
        for (sound in SoundCatalog.sounds) {
            assertTrue(sound.asset, File("../../public/${sound.asset}").isFile || File("../${sound.asset}").isFile)
        }
    }

    @Test
    fun `share links survive a round trip`() {
        val mix = mapOf("river" to 0.5f, "light-rain" to 1f, "owl" to 0.35f, "cafe" to 0f)
        assertEquals(mix, ShareLink.parse(ShareLink.create(mix), ids))
        assertEquals(mix, ShareLink.parse("Try this! ${ShareLink.create(mix)} :)", ids))
    }

    @Test
    fun `links from the web app open`() {
        val link = "https://moodist.app/?share=%7B%22river%22%3A0.5%2C%22nope%22%3A1%2C%22owl%22%3A9%7D"
        assertEquals(mapOf("river" to 0.5f, "owl" to 1f), ShareLink.parse(link, ids))
    }

    @Test
    fun `broken links are ignored`() {
        for (share in listOf("", "%7B", "%", "[]", "%7B%22river%22%3Anull%7D", "%7B%22river%22%3A%7B%7D%7D", "%7B%22x%22%3A1%7D")) {
            assertNull(share, ShareLink.parse("https://moodist.app/?share=$share", ids))
        }
        assertNull(ShareLink.parse("https://moodist.app/", ids))
    }

    @Test
    fun `notes are counted like the web app does`() {
        val note = Note("  two words\n\nand  three more\t")
        assertEquals(5, note.words)
        assertEquals(20, note.characters)
        assertEquals(0, Note("  \n").words)
    }

    @Test
    fun `search matches names and categories`() {
        assertEquals(listOf("Rain"), search("window").map { it.first }.filter { it == "Rain" })
        assertTrue(search("animals").single().second.size == 16)
        assertEquals("river", search("nat RIV").single().second.single().id)
        assertTrue(search("zzz").isEmpty())
        assertEquals(8, search(" ").size)
    }

    @Test
    fun `countdowns round up and stopwatches round down`() {
        assertEquals("00:00:01", formatTime(1, countsDown = true))
        assertEquals("00:00:00", formatTime(0, countsDown = true))
        assertEquals("00:00:00", formatTime(999, countsDown = false))
        assertEquals("01:01:01", formatTime(3_661_000, countsDown = true))
    }

    @Test
    fun `radio stations are filtered`() {
        fun station(vararg changes: Pair<String, String>): String {
            val fields = mapOf(
                "stationuuid" to "\"id\"", "name" to "\" Calm FM \"", "url_resolved" to "\"https://a.example/s\"",
                "homepage" to "\"http://a.example\"", "favicon" to "\"https://a.example/i.png\"", "codec" to "\"MP3\"",
                "lastcheckok" to "1", "tags" to "\"ambient\"",
            ) + changes
            return fields.entries.joinToString(",", "[{", "}]") { "\"${it.key}\":${it.value}" }
        }
        val good = RadioStations.parse(station()).single()
        assertEquals("Calm FM", good.name)
        assertNull("Only https links are offered", good.website)
        val rejected = listOf(
            "url_resolved" to "\"http://a.example/s\"", "codec" to "\"AAC\"", "lastcheckok" to "0", "name" to "\" \"",
            "tags" to "\"jazz,news\"", "homepage" to "\"https://somafm.com\"", "stationuuid" to "null", "url_resolved" to "\"\"",
        )
        for (change in rejected) assertTrue("$change", RadioStations.parse(station(change)).isEmpty())
        assertTrue(RadioStations.parse("{}").isEmpty())
    }
}
