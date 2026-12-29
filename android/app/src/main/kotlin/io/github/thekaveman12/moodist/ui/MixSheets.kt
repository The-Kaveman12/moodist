package io.github.thekaveman12.moodist.ui

import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thekaveman12.moodist.AppContainer
import io.github.thekaveman12.moodist.R
import io.github.thekaveman12.moodist.data.Preset
import io.github.thekaveman12.moodist.data.ShareLink
import io.github.thekaveman12.moodist.data.Sound
import io.github.thekaveman12.moodist.data.SoundCatalog
import io.github.thekaveman12.moodist.data.starterMixes
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchSheet(app: AppContainer, ui: UiState) {
    var query by rememberSaveable { mutableStateOf("") }
    val mix by app.mix.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    val results = remember(query) { search(query) }

    fun choose(sound: Sound) {
        app.mix.add(sound.id)
        ui.close()
    }

    Sheet("Search sounds", ui::close, scrollable = false) {
        MoodTextField(
            query,
            { query = it },
            "Search sounds or categories…",
            Modifier.fillMaxWidth().focusRequester(focus),
            onDone = { results.firstOrNull()?.second?.firstOrNull()?.let(::choose) },
            leading = { MoodIcon(R.drawable.ic_search, null, Modifier.padding(end = 10.dp), 18.dp, Mood.colors.subtle) },
        )
        LazyColumn(Modifier.fillMaxWidth().heightIn(min = 320.dp).padding(top = 8.dp)) {
            if (results.isEmpty()) {
                item { Text("No sounds found.", Modifier.padding(vertical = 24.dp), color = Mood.colors.subtle, style = Mood.body) }
            }
            results.forEach { (category, sounds) ->
                item(category) {
                    Text(category, Modifier.padding(top = 14.dp, bottom = 4.dp), color = Mood.colors.subtle, style = Mood.small)
                }
                items(sounds, { it.id }) { sound ->
                    Row(
                        Modifier.fillMaxWidth().clickable { choose(sound) }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        MoodIcon(sound.icon, null, tint = Mood.colors.subtle)
                        Text(sound.label, Modifier.weight(1f), style = Mood.body)
                        if (mix[sound.id].selected) {
                            Text("Added", color = Mood.colors.subtle, style = Mood.small)
                            MoodIcon(R.drawable.ic_check, null, tint = Mood.colors.subtle)
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        // The field exists only once the sheet has been laid out.
        delay(100)
        runCatching { focus.requestFocus() }
    }
}

/** Matches every word of the query against the sound's name and category. */
fun search(query: String): List<Pair<String, List<Sound>>> {
    val words = query.trim().split(' ').filter { it.isNotEmpty() }
    return SoundCatalog.categories.mapNotNull { category ->
        val matches = category.sounds.filter { sound ->
            val text = "${sound.label} ${category.title}"
            words.all { text.contains(it, ignoreCase = true) }
        }
        if (matches.isEmpty()) null else category.title to matches
    }
}

@Composable
fun MixesSheet(app: AppContainer, ui: UiState) {
    val presets by app.presets.state.collectAsStateWithLifecycle()

    fun play(sounds: Map<String, Float>) {
        app.mix.replaceWith(sounds, undoable = true, play = true)
        ui.close()
    }

    Sheet("Play a mix", ui::close, "Choose a mix, then adjust the sounds.") {
        starterMixes.forEach { MixRow(it.name, it.description) { play(it.sounds) } }
        if (presets.isNotEmpty()) {
            Divider(Modifier.padding(vertical = 10.dp))
            Text("Your mixes", style = Mood.label)
            presets.forEach { preset ->
                MixRow(preset.label.ifBlank { "Untitled mix" }, describe(preset.sounds)) { play(preset.sounds) }
            }
        }
    }
}

private fun describe(sounds: Map<String, Float>) =
    sounds.keys.mapNotNull { SoundCatalog.byId[it]?.label }.joinToString(" · ").ifEmpty { "Saved mix" }

@Composable
private fun MixRow(name: String, description: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = Mood.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(description, color = Mood.colors.subtle, style = Mood.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        MoodIcon(R.drawable.ic_play, null, size = 24.dp)
    }
}

private const val MAX_NAME = 60

@Composable
fun PresetsSheet(app: AppContainer, ui: UiState) {
    val presets by app.presets.state.collectAsStateWithLifecycle()
    val mix by app.mix.state.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }

    fun save() {
        val label = name.trim()
        if (label.isEmpty() || !mix.hasSelection) return
        app.presets.update { listOf(Preset(UUID.randomUUID().toString(), label, mix.mix)) + it }
        ui.say("Mix saved.")
        ui.close()
    }

    Sheet("Your mixes", ui::close) {
        Text("Save current mix", Modifier.padding(bottom = 8.dp), style = Mood.label)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoodTextField(
                name,
                { name = it.take(MAX_NAME) },
                "Name this mix",
                Modifier.weight(1f),
                enabled = mix.hasSelection,
                onDone = ::save,
            )
            TextButton("Save", ::save, primary = true, enabled = mix.hasSelection && name.isNotBlank())
        }
        if (!mix.hasSelection) {
            Text("Select some sounds to save a mix.", Modifier.padding(top = 8.dp), color = Mood.colors.subtle, style = Mood.small)
        }
        Divider(Modifier.padding(vertical = 20.dp))
        Text(if (presets.isEmpty()) "Saved mixes" else "Saved mixes (${presets.size})", style = Mood.label)
        if (presets.isEmpty()) {
            Text("You don't have any saved mixes yet.", Modifier.padding(top = 8.dp), color = Mood.colors.subtle, style = Mood.body)
        }
        presets.forEach { preset ->
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                StoredTextField(
                    preset.id,
                    { preset.label },
                    { text -> app.presets.update { all -> all.map { if (it.id == preset.id) it.copy(label = text) else it } } },
                    "Untitled",
                    Modifier.weight(1f),
                    description = "Mix name",
                    maxLength = MAX_NAME,
                )
                SmallIconButton(R.drawable.ic_trash, "Delete ${preset.label}", {
                    app.presets.update { all -> all.filter { it.id != preset.id } }
                })
                SmallIconButton(R.drawable.ic_play, "Play ${preset.label}", {
                    app.mix.replaceWith(preset.sounds, undoable = true, play = true)
                    ui.close()
                })
            }
        }
    }
}

@Composable
fun ShareSheet(app: AppContainer, ui: UiState) {
    val mix by app.mix.state.collectAsStateWithLifecycle()
    val link = remember(mix.sounds) { ShareLink.create(mix.mix) }
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    Sheet("Share your sound selection", ui::close, "The link opens this mix on the Moodist website, or in this app through its share sheet.") {
        Text(
            link,
            Modifier.fillMaxWidth().background(Mood.colors.background).border(1.dp, Mood.colors.border).padding(12.dp),
            color = Mood.colors.subtle,
            style = Mood.small,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Actions {
            TextButton("Copy", {
                scope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Moodist mix", link)))
                    ui.say("Link copied.")
                }
            })
            TextButton("Share", {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
                context.startActivity(Intent.createChooser(send, null))
            }, primary = true)
        }
    }
}

@Composable
fun SharedMixSheet(app: AppContainer, ui: UiState) {
    Sheet(
        "New sound mix detected!",
        ui::close,
        "Someone has shared this mix with you. Do you want to replace your current selection?",
    ) {
        ui.sharedMix.keys.forEach { id ->
            val sound = SoundCatalog.byId[id] ?: return@forEach
            Row(
                Modifier.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MoodIcon(sound.icon, null, tint = Mood.colors.subtle)
                Text(sound.label, style = Mood.body)
            }
        }
        Box(Modifier.fillMaxWidth()) {
            Actions {
                TextButton("Cancel", ui::close)
                TextButton("Replace", {
                    app.mix.replaceWith(ui.sharedMix, undoable = true)
                    ui.close()
                    ui.say("Done! You can now play the new selection.")
                }, primary = true)
            }
        }
    }
}
