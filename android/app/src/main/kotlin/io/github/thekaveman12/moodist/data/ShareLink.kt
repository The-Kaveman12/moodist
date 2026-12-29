package io.github.thekaveman12.moodist.data

import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.floatOrNull

/** Reads and writes the web app's share links, so mixes can move between the two. */
object ShareLink {
    private const val BASE = "https://moodist.mvze.net/?share="
    private val shareParameter = Regex("[?&]share=([^&#\\s]+)")

    fun create(mix: Map<String, Float>): String {
        val json = mix.entries.joinToString(",", "{", "}") { (id, volume) ->
            "\"$id\":${String.format(Locale.ROOT, "%.2f", volume).trimEnd('0').trimEnd('.')}"
        }
        return BASE + URLEncoder.encode(json, "UTF-8")
    }

    /** Finds a mix in a link, or in text that contains one. Unknown sounds are dropped. */
    fun parse(text: String, knownIds: Set<String>): Map<String, Float>? {
        val encoded = shareParameter.find(text)?.groupValues?.get(1) ?: return null
        val mix = runCatching {
            val json = AppJson.parseToJsonElement(URLDecoder.decode(encoded, "UTF-8")) as JsonObject
            json.entries.mapNotNull { (id, value) ->
                val volume = (value as? JsonPrimitive)?.floatOrNull?.takeIf { it.isFinite() }
                if (id in knownIds && volume != null) id to volume.coerceIn(0f, 1f) else null
            }.toMap()
        }.getOrNull()
        return mix?.takeIf { it.isNotEmpty() }
    }
}
