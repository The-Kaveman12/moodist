package io.github.thekaveman12.moodist.data

import androidx.compose.runtime.Immutable
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

const val DEFAULT_VOLUME = 0.5f
private const val SHUFFLE_COUNT = 4

@Immutable
@Serializable
data class SoundSetting(
    val selected: Boolean = false,
    val volume: Float = DEFAULT_VOLUME,
    val swelling: Boolean = false,
    val favorite: Boolean = false,
)

data class MixState(
    val sounds: Map<String, SoundSetting>,
    val playing: Boolean = false,
    /** True while the sleep timer fades the sounds out. */
    val locked: Boolean = false,
    val undo: Undo? = null,
) {
    data class Undo(val playing: Boolean, val sounds: Map<String, SoundSetting>)

    val hasSelection: Boolean = sounds.values.any { it.selected }

    /** Selected sounds and their volumes. */
    val mix: Map<String, Float>
        get() = sounds.filterValues { it.selected }.mapValues { it.value.volume }

    val favorites: List<String>
        get() = sounds.filterValues { it.favorite }.keys.toList()

    operator fun get(id: String): SoundSetting = sounds[id] ?: SoundSetting()
}

/** Which sounds are selected, how loud they are, and whether they're playing. */
class MixStore(ids: List<String>, saved: Map<String, SoundSetting> = emptyMap(), private val random: Random = Random) {
    private val mutableState = MutableStateFlow(MixState(ids.associateWith { sanitize(saved[it]) }))
    val state: StateFlow<MixState> = mutableState.asStateFlow()

    fun toggle(id: String) = change { state ->
        val sound = state.sounds[id] ?: return@change state
        if (sound.selected) {
            state.with(id, sound.copy(selected = false, volume = DEFAULT_VOLUME))
        } else {
            state.with(id, sound.copy(selected = true)).copy(playing = true, undo = null)
        }
    }

    /** Adds a sound if needed, and starts playing. */
    fun add(id: String) = change { state ->
        val sound = state.sounds[id] ?: return@change state
        state.with(id, sound.copy(selected = true)).copy(playing = true, undo = null)
    }

    fun setVolume(id: String, volume: Float) = change { state ->
        val sound = state.sounds[id] ?: return@change state
        if (!sound.selected) state else state.with(id, sound.copy(volume = volume.coerceIn(0f, 1f)))
    }

    fun toggleSwell(id: String) = change { state ->
        val sound = state.sounds[id] ?: return@change state
        state.with(id, sound.copy(swelling = !sound.swelling))
    }

    fun toggleFavorite(id: String) = mutableState.update { state ->
        val sound = state.sounds[id] ?: return@update state
        state.with(id, sound.copy(favorite = !sound.favorite))
    }

    /** Replaces the selection. With [undoable], the previous one can be brought back. */
    fun replaceWith(mix: Map<String, Float>, undoable: Boolean, play: Boolean = false) = change { state ->
        state.copy(
            sounds = state.sounds.mapValues { (id, sound) ->
                sound.copy(selected = id in mix, volume = (mix[id] ?: DEFAULT_VOLUME).coerceIn(0f, 1f))
            },
            undo = if (undoable && state.hasSelection) state.snapshot() else null,
            playing = state.playing || play,
        )
    }

    fun clear() = change { state ->
        if (!state.hasSelection) return@change state
        state.copy(
            sounds = state.sounds.mapValues { it.value.copy(selected = false, volume = DEFAULT_VOLUME) },
            undo = state.snapshot(),
        )
    }

    fun restore() = change { state ->
        val undo = state.undo ?: return@change state
        state.copy(
            // Favorites may have changed since, and undoing a mix shouldn't touch them.
            sounds = state.sounds.mapValues { (id, sound) ->
                undo.sounds[id]?.copy(favorite = sound.favorite) ?: sound
            },
            playing = undo.playing,
            undo = null,
        )
    }

    fun shuffle() = change { state ->
        val picked = state.sounds.keys.shuffled(random).take(SHUFFLE_COUNT).toSet()
        state.copy(
            sounds = state.sounds.mapValues { (id, sound) ->
                val selected = id in picked
                sound.copy(selected = selected, volume = if (selected) 0.2f + random.nextFloat() * 0.8f else DEFAULT_VOLUME)
            },
            playing = true,
            undo = null,
        )
    }

    /** Returns false when there is nothing to play. */
    fun play(): Boolean {
        change { it.copy(playing = true) }
        return mutableState.value.playing
    }

    fun pause() = mutableState.update { it.copy(playing = false) }

    fun setLocked(locked: Boolean) = mutableState.update { it.copy(locked = locked) }

    private inline fun change(crossinline transform: (MixState) -> MixState) = mutableState.update { state ->
        if (state.locked) return@update state
        val next = transform(state)
        if (next.playing && !next.hasSelection) next.copy(playing = false) else next
    }

    private fun MixState.with(id: String, sound: SoundSetting) = copy(sounds = sounds + (id to sound))

    private fun MixState.snapshot() = MixState.Undo(playing, sounds)

    private companion object {
        fun sanitize(saved: SoundSetting?): SoundSetting {
            if (saved == null) return SoundSetting()
            val volume = if (saved.volume.isFinite()) saved.volume.coerceIn(0f, 1f) else DEFAULT_VOLUME
            return saved.copy(volume = volume)
        }
    }
}
