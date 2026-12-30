package io.github.thekaveman12.moodist.ui

import android.content.ClipData
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thekaveman12.moodist.AppContainer
import io.github.thekaveman12.moodist.R
import io.github.thekaveman12.moodist.audio.ToneKind
import io.github.thekaveman12.moodist.audio.ToneSpec
import io.github.thekaveman12.moodist.data.Todo
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun NotepadSheet(app: AppContainer, ui: UiState) {
    val note by app.note.state.collectAsStateWithLifecycle()
    // Goes up when the text is replaced from outside the field.
    var revision by remember { mutableIntStateOf(0) }
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = app.note.value.text
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
            }
            ui.say(if (saved) "Note saved." else "The note couldn't be saved.")
        }
    }

    Sheet(
        "Your note",
        ui::close,
        actions = {
            SmallIconButton(R.drawable.ic_copy, "Copy note", {
                scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Note", note.text))) }
            })
            SmallIconButton(R.drawable.ic_download, "Save note to a file", {
                runCatching { export.launch("Moodist Note.txt") }
            })
            if (note.cleared != null) {
                SmallIconButton(R.drawable.ic_undo, "Restore note", {
                    app.note.update { it.copy(text = it.cleared.orEmpty(), cleared = null) }
                    revision++
                })
            } else {
                SmallIconButton(R.drawable.ic_trash, "Clear note", {
                    app.note.update { if (it.text.isEmpty()) it else it.copy(text = "", cleared = it.text) }
                    revision++
                })
            }
        },
    ) {
        StoredTextField(
            revision,
            { app.note.value.text },
            { text -> app.note.update { it.copy(text = text, cleared = null) } },
            "What is on your mind?",
            Modifier.fillMaxWidth().border(1.dp, Mood.colors.border).heightIn(min = 240.dp),
            singleLine = false,
            bordered = false,
        )
        val characters = note.characters
        val words = note.words
        Text(
            "$characters character${if (characters == 1) "" else "s"} • $words word${if (words == 1) "" else "s"}",
            Modifier.padding(top = 10.dp),
            color = Mood.colors.subtle,
            style = Mood.small,
        )
    }
}

@Composable
fun TodoSheet(app: AppContainer, ui: UiState) {
    val todos by app.todos.state.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    var celebrations by remember { mutableIntStateOf(0) }

    fun add() {
        if (text.isBlank()) return
        val todo = Todo(UUID.randomUUID().toString(), text.trim(), createdAt = System.currentTimeMillis())
        app.todos.update { listOf(todo) + it }
        text = ""
    }

    fun toggle(id: String) {
        val wasDone = app.todos.value.all { it.done }
        app.todos.update { all -> all.map { if (it.id == id) it.copy(done = !it.done) else it } }
        if (!wasDone && app.todos.value.all { it.done }) celebrations++
    }

    Sheet("Todo checklist", ui::close, "Super simple todo list.") {
        Box {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoodTextField(text, { text = it }, "I have to…", Modifier.weight(1f), onDone = ::add)
                    TextButton("Add", ::add, primary = true)
                }
                Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 4.dp), Arrangement.SpaceBetween) {
                    Text("Your todos", style = Mood.label)
                    Text("${todos.count { it.done }} / ${todos.size}", color = Mood.colors.subtle, style = Mood.small)
                }
                if (todos.isEmpty()) {
                    Text("You don't have any todos.", color = Mood.colors.subtle, style = Mood.body)
                }
                todos.forEach { todo ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            todo.done,
                            { toggle(todo.id) },
                            Modifier.semantics { contentDescription = todo.text },
                            colors = CheckboxDefaults.colors(uncheckedColor = Mood.colors.subtle),
                        )
                        StoredTextField(
                            todo.id,
                            { todo.text },
                            { next -> app.todos.update { all -> all.map { if (it.id == todo.id) it.copy(text = next) else it } } },
                            "",
                            Modifier.weight(1f).alpha(if (todo.done) 0.5f else 1f),
                            description = "Todo",
                            bordered = false,
                        )
                        SmallIconButton(R.drawable.ic_trash, "Delete ${todo.text}", {
                            app.todos.update { all -> all.filter { it.id != todo.id } }
                        }, tint = Mood.colors.subtle)
                    }
                }
            }
            if (celebrations > 0) Confetti(celebrations, Modifier.matchParentSize())
        }
    }
}

private val confettiColors = listOf(
    0xFF6366F1, 0xFF8B5CF6, 0xFFA855F7, 0xFFEC4899, 0xFFF43F5E, 0xFFFB923C, 0xFFEAB308, 0xFF22C55E,
).map(::Color)

private class Piece(random: Random) {
    val x = random.nextFloat()
    val drift = random.nextFloat() - 0.5f
    val speed = 0.7f + random.nextFloat() * 0.8f
    val spin = random.nextFloat() * 720 - 360
    val color = confettiColors.random(random)
}

/** Runs once for each new [key], then stops drawing. */
@Composable
private fun Confetti(key: Int, modifier: Modifier) {
    val pieces = remember(key) { List(70) { Piece(Random) } }
    var progress by remember(key) { mutableFloatStateOf(0f) }
    LaunchedEffect(key) {
        val start = withFrameMillis { it }
        while (progress < 1f) progress = withFrameMillis { (it - start) / 2200f }.coerceAtMost(1f)
    }
    if (progress >= 1f) return
    Canvas(modifier) {
        val piece = Size(6.dp.toPx(), 11.dp.toPx())
        for (it in pieces) {
            val y = (it.speed * progress * 1.5f - 0.1f) * size.height
            val x = (it.x + it.drift * progress * 0.4f) * size.width
            rotate(it.spin * progress, Offset(x, y)) {
                drawRect(it.color, Offset(x, y), piece, alpha = 1 - progress * progress)
            }
        }
    }
}

private data class TonePreset(val name: String, val baseHz: Float?, val beatHz: Float?)

private val tonePresets = listOf(
    TonePreset("Delta (Deep Sleep) 2 Hz", 100f, 2f),
    TonePreset("Theta (Meditation) 5 Hz", 100f, 5f),
    TonePreset("Alpha (Relaxation) 10 Hz", 100f, 10f),
    TonePreset("Beta (Focus) 20 Hz", 100f, 20f),
    TonePreset("Gamma (Cognition) 40 Hz", 100f, 40f),
    TonePreset("Custom", null, null),
)

private fun Float.text() = if (this % 1f == 0f) toInt().toString() else toString()

@Composable
fun ToneSheet(kind: ToneKind, app: AppContainer, ui: UiState) {
    val tones by app.playback.tones.collectAsStateWithLifecycle()
    val playing = tones[kind]
    // Start from what is playing, so reopening the sheet doesn't show something else.
    val initial = remember { app.playback.tones.value[kind] ?: ToneSpec(440f, 10f, 0.5f) }
    var preset by remember {
        mutableStateOf(tonePresets.find { it.baseHz == initial.baseHz && it.beatHz == initial.beatHz } ?: tonePresets.last())
    }
    var base by remember { mutableStateOf(initial.baseHz.text()) }
    var beat by remember { mutableStateOf(initial.beatHz.text()) }
    var volume by remember { mutableFloatStateOf(initial.volume) }
    val maxBase = if (kind == ToneKind.Binaural) 1500f else 2000f

    val spec = ToneSpec(
        baseHz = (preset.baseHz ?: base.toFloatOrNull() ?: 440f).coerceIn(20f, maxBase),
        beatHz = (preset.beatHz ?: beat.toFloatOrNull() ?: 10f).coerceIn(0.1f, 40f),
        volume = volume,
    )
    LaunchedEffect(spec) { if (app.playback.tones.value[kind] != null) app.playback.setTone(kind, spec) }

    Sheet(
        if (kind == ToneKind.Binaural) "Binaural beat" else "Isochronic tone",
        ui::close,
        if (kind == ToneKind.Binaural) "A slightly different tone in each ear. Use headphones." else "One tone that pulses on and off.",
        help = if (kind == ToneKind.Binaural) Help.Binaural else Help.Isochronic,
    ) {
        Picker(tonePresets, preset, { it.name }, { preset = it }, "Choose a preset")
        if (preset.baseHz == null) {
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField("Base (20–${maxBase.toInt()} Hz)", base, { base = it }, Modifier.weight(1f), decimal = true)
                NumberField(
                    if (kind == ToneKind.Binaural) "Beat (0.1–40 Hz)" else "Pulse (0.1–40 Hz)",
                    beat,
                    { beat = it },
                    Modifier.weight(1f),
                    decimal = true,
                )
            }
        }
        VolumeRow("Volume", volume, { volume = it }, Modifier.padding(top = 18.dp))
        Actions {
            TextButton("Stop", { app.playback.setTone(kind, null) }, enabled = playing != null)
            TextButton("Start", { app.playback.setTone(kind, spec) }, primary = true, enabled = playing == null)
        }
    }
}

@Composable
fun VolumeRow(label: String, volume: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, description: String? = null) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = Mood.label)
                if (description != null) Text(description, color = Mood.colors.subtle, style = Mood.small)
            }
            Text("${(volume * 100).toInt()}%", color = Mood.colors.subtle, style = Mood.small)
        }
        ThinSlider(volume, onChange, label, Modifier.fillMaxWidth())
    }
}
