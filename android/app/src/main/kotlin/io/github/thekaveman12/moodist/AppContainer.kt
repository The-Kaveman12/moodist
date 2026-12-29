package io.github.thekaveman12.moodist

import android.content.Context
import android.os.SystemClock
import android.provider.Settings.Global
import io.github.thekaveman12.moodist.audio.AudioEngine
import io.github.thekaveman12.moodist.data.MixStore
import io.github.thekaveman12.moodist.data.Note
import io.github.thekaveman12.moodist.data.PersistentState
import io.github.thekaveman12.moodist.data.PreferencesStorage
import io.github.thekaveman12.moodist.data.Preset
import io.github.thekaveman12.moodist.data.Settings
import io.github.thekaveman12.moodist.data.SoundCatalog
import io.github.thekaveman12.moodist.data.SoundSetting
import io.github.thekaveman12.moodist.data.Todo
import io.github.thekaveman12.moodist.playback.PlaybackController
import io.github.thekaveman12.moodist.radio.RadioPlayer
import io.github.thekaveman12.moodist.timers.SystemAlarmScheduler
import io.github.thekaveman12.moodist.timers.Timers
import io.github.thekaveman12.moodist.timers.TimersState
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

val Context.container: AppContainer get() = (applicationContext as MoodistApp).container

/** Holds the app's state for as long as the process lives. */
class AppContainer(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val storage = PreferencesStorage(context)

    val settings = PersistentState(storage, "settings", Settings.serializer(), Settings()).saveChangesIn(background)

    val presets = PersistentState(storage, "presets", ListSerializer(Preset.serializer()), emptyList()) { saved ->
        saved.distinctBy { it.id }
    }.saveChangesIn(background)

    val todos = PersistentState(storage, "todos", ListSerializer(Todo.serializer()), emptyList()) { saved ->
        saved.distinctBy { it.id }
    }.saveChangesIn(background)

    val note = PersistentState(storage, "note", Note.serializer(), Note()).saveChangesIn(background)

    private val sounds = PersistentState(
        storage,
        "sounds",
        MapSerializer(String.serializer(), SoundSetting.serializer()),
        emptyMap(),
    ).saveChangesIn(background)

    val mix = MixStore(SoundCatalog.sounds.map { it.id }, sounds.value)

    private val bootCount = Global.getInt(context.contentResolver, Global.BOOT_COUNT, 0)

    val timers = Timers(
        storage = PersistentState(storage, "timers", TimersState.serializer(), TimersState(bootCount = bootCount)) {
            Timers.restore(it, bootCount)
        },
        scheduler = SystemAlarmScheduler(context),
        now = SystemClock::elapsedRealtime,
        today = { LocalDate.now().toEpochDay() },
    )

    private val engine = AudioEngine(context.assets)
    val loadingSounds = engine.loadingSounds
    val radio = RadioPlayer(context, scope)
    val playback = PlaybackController(context, mix, settings.state, engine, radio, scope)

    init {
        scope.launch {
            mix.state.map { it.sounds }.collect { all ->
                sounds.update { all.filterValues { it != SoundSetting() } }
            }
        }
    }

    fun setVisible(visible: Boolean) = engine.setVisible(visible)

    /** Called when the app is hidden, after which Android may end the process at any time. */
    fun save() = listOf(settings, presets, todos, note, sounds).forEach { it.save() }
}
