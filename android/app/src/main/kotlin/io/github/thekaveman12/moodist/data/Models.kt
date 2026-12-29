package io.github.thekaveman12.moodist.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class Preset(val id: String, val label: String, val sounds: Map<String, Float>)

@Immutable
@Serializable
data class Todo(val id: String, val text: String, val done: Boolean = false, val createdAt: Long = 0)

@Immutable
@Serializable
data class Note(val text: String = "", val cleared: String? = null) {
    val words: Int get() = text.split(whitespace).count { it.isNotEmpty() }
    val characters: Int get() = text.count { !it.isWhitespace() }

    private companion object {
        val whitespace = Regex("\\s+")
    }
}

enum class ThemeMode { System, Light, Dark }

@Immutable
@Serializable
data class Settings(
    val soundVolume: Float = 1f,
    val alarmVolume: Float = 1f,
    val theme: ThemeMode = ThemeMode.System,
    /** Categories whose "Show more" is open. */
    val expandedCategories: Set<String> = emptySet(),
    val radioVolume: Float = 0.6f,
    val askedForNotifications: Boolean = false,
)

data class StarterMix(val name: String, val description: String, val sounds: Map<String, Float>)

val starterMixes = listOf(
    StarterMix("Deep focus", "Brown noise · Light rain", mapOf("brown-noise" to 0.5f, "light-rain" to 0.35f)),
    StarterMix("Rainy café", "Café · Rain on window", mapOf("cafe" to 0.75f, "rain-on-window" to 0.15f)),
    StarterMix("Slow evening", "Waves · Campfire", mapOf("waves" to 0.5f, "campfire" to 0.35f)),
)
