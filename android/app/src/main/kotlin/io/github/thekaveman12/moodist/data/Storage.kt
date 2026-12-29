package io.github.thekaveman12.moodist.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

interface Storage {
    fun read(key: String): String?
    fun write(key: String, value: String)
}

class PreferencesStorage(context: Context) : Storage {
    private val preferences = context.getSharedPreferences("moodist", Context.MODE_PRIVATE)

    override fun read(key: String): String? = preferences.getString(key, null)

    override fun write(key: String, value: String) = preferences.edit().putString(key, value).apply()
}

val AppJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

/** Observable state that is saved shortly after it changes, so that dragging or typing doesn't write every step. */
class PersistentState<T>(
    private val storage: Storage,
    private val key: String,
    private val serializer: KSerializer<T>,
    default: T,
    restore: (T) -> T = { it },
) {
    private val mutableState: MutableStateFlow<T>

    @Volatile
    private var saved: T

    init {
        val stored = storage.read(key)?.let { text ->
            runCatching { AppJson.decodeFromString(serializer, text) }.getOrNull()
        }
        val initial = stored?.let(restore) ?: default
        mutableState = MutableStateFlow(initial)
        saved = initial
    }

    val state: StateFlow<T> = mutableState.asStateFlow()
    val value: T get() = mutableState.value

    fun update(transform: (T) -> T) = mutableState.update(transform)

    fun saveChangesIn(scope: CoroutineScope): PersistentState<T> {
        scope.launch {
            mutableState.collectLatest {
                if (it == saved) return@collectLatest
                delay(SAVE_DELAY_MS)
                save()
            }
        }
        return this
    }

    @Synchronized
    fun save() {
        val current = mutableState.value
        if (current == saved) return
        storage.write(key, AppJson.encodeToString(serializer, current))
        saved = current
    }

    private companion object {
        const val SAVE_DELAY_MS = 400L
    }
}
