package io.github.thekaveman12.moodist.radio

import androidx.compose.runtime.Immutable
import io.github.thekaveman12.moodist.BuildConfig
import io.github.thekaveman12.moodist.data.AppJson
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

@Immutable
data class Station(val id: String, val name: String, val stream: String, val website: String?, val image: String?)

val USER_AGENT = "Moodist-Android/${BuildConfig.VERSION_NAME}"

/** Finds calm music stations in the Radio Browser directory, with the web app's filters. */
object RadioStations {
    private const val ENDPOINT = "https://all.api.radio-browser.info/json/stations/search"
    private const val MAX_STATIONS = 60
    private val genres = listOf("ambient", "chillout", "lofi", "jazz", "classical")
    private val excludedTags = Regex("\\b(news|talk|podcast|sports|religion)\\b", RegexOption.IGNORE_CASE)
    private val somaFm = Regex("(^|[/.])somafm\\.com\\b|\\bsomafm\\b", RegexOption.IGNORE_CASE)

    /** Throws [IOException] if no genre could be loaded. */
    suspend fun load(): List<Station> = coroutineScope {
        val results = genres.map { genre -> async(Dispatchers.IO) { runCatching { parse(fetch(genre)) } } }.awaitAll()
        val stations = results.mapNotNull { it.getOrNull() }.flatten().distinctBy { it.id }.take(MAX_STATIONS)
        if (stations.isEmpty()) throw IOException("No stations")
        stations
    }

    private fun fetch(genre: String): String {
        val query = "tag=${URLEncoder.encode(genre, "UTF-8")}&hidebroken=true&order=clickcount&reverse=true&limit=40"
        val connection = URL("$ENDPOINT?$query").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    fun parse(json: String): List<Station> =
        (AppJson.parseToJsonElement(json) as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.toStation() }

    private fun JsonObject.toStation(): Station? {
        val id = text("stationuuid") ?: return null
        val name = text("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val stream = text("url_resolved")?.takeIf(::isHttps) ?: return null
        val homepage = text("homepage")
        val image = text("favicon")
        if ((get("lastcheckok") as? JsonPrimitive)?.intOrNull != 1) return null
        if (!text("codec").equals("mp3", ignoreCase = true)) return null
        if (excludedTags.containsMatchIn(name) || excludedTags.containsMatchIn(text("tags").orEmpty())) return null
        if (listOfNotNull(name, stream, homepage).any(somaFm::containsMatchIn)) return null
        return Station(
            id = id,
            name = name,
            stream = stream,
            website = homepage?.takeIf(::isHttps),
            image = image?.takeIf { isHttps(it) && !somaFm.containsMatchIn(it) },
        )
    }

    private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull

    private fun isHttps(value: String) =
        runCatching { URI(value).let { it.scheme.equals("https", ignoreCase = true) && it.host != null } }.getOrDefault(false)
}
