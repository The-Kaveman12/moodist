package io.github.thekaveman12.moodist.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thekaveman12.moodist.AppContainer
import io.github.thekaveman12.moodist.BuildConfig
import io.github.thekaveman12.moodist.R
import io.github.thekaveman12.moodist.radio.USER_AGENT
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun RadioSheet(app: AppContainer, ui: UiState) {
    val radio by app.radio.state.collectAsStateWithLifecycle()
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { app.radio.loadStations() }

    Sheet("Music radio", ui::close, "Live stations for focus and calm.") {
        val station = radio.selected
        when {
            radio.loading -> Row(
                Modifier.fillMaxWidth().padding(vertical = 40.dp),
                Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(20.dp), Mood.colors.subtle, 2.dp)
                Text("Finding music stations…", color = Mood.colors.subtle, style = Mood.body)
            }
            station == null -> Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                MoodIcon(R.drawable.ic_radio_tower, null, size = 28.dp, tint = Mood.colors.subtle)
                Text("Stations are unavailable right now.", style = Mood.body)
                TextButton("Try again", app.radio::loadStations)
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    StationArt(station.image)
                    Column(Modifier.weight(1f)) {
                        Text("Live radio", color = Mood.colors.subtle, style = Mood.small)
                        Text(station.name, style = Mood.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (station.website != null) {
                            Text(
                                "Visit station",
                                Modifier.clickable { context.openLink(station.website) }.padding(vertical = 8.dp),
                                color = Mood.colors.subtle,
                                style = Mood.small.copy(textDecoration = TextDecoration.Underline),
                            )
                        }
                    }
                }
                Picker(radio.stations, station, { it.name }, app.radio::select, "Choose a station", Modifier.padding(top = 16.dp))
                Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    RoundButton(
                        if (radio.wanted) R.drawable.ic_pause else R.drawable.ic_play,
                        if (radio.wanted) "Pause radio" else "Play radio",
                    ) { if (radio.wanted) app.radio.pause() else app.radio.play() }
                    VolumeRow(
                        "Volume",
                        settings.radioVolume,
                        { volume -> app.settings.update { it.copy(radioVolume = volume) } },
                        Modifier.weight(1f),
                    )
                }
                Text(
                    when {
                        radio.playFailed -> "This stream could not play. Try another station."
                        radio.connecting -> "Connecting to station…"
                        radio.wanted -> "Playing live radio"
                        else -> "Ready to play"
                    },
                    Modifier.padding(top = 12.dp),
                    color = Mood.colors.subtle,
                    style = Mood.small,
                )
            }
        }
        Text(
            "Stations from Radio Browser. Playback continues when this panel is closed.",
            Modifier.padding(top = 16.dp).clickable { context.openLink("https://www.radio-browser.info/") }.padding(vertical = 6.dp),
            color = Mood.colors.subtler,
            style = Mood.small,
        )
    }
}

@Composable
private fun StationArt(url: String?) {
    val image by produceState<Bitmap?>(null, url) {
        value = null
        if (url != null) value = withContext(Dispatchers.IO) { runCatching { loadImage(url) }.getOrNull() }
    }
    Box(
        Modifier.size(72.dp).background(Mood.colors.background).border(1.dp, Mood.colors.border),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = image
        if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        else MoodIcon(R.drawable.ic_radio, null, size = 26.dp, tint = Mood.colors.subtle)
    }
}

private const val MAX_IMAGE_BYTES = 1_000_000
private const val IMAGE_PIXELS = 256

private fun loadImage(url: String): Bitmap? {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        connection.setRequestProperty("User-Agent", USER_AGENT)
        val bytes = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                bytes.write(buffer, 0, count)
                if (bytes.size() > MAX_IMAGE_BYTES) return null
            }
        }
        val data = bytes.toByteArray()
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, options)
        var sample = 1
        while (minOf(options.outWidth, options.outHeight) / (sample * 2) >= IMAGE_PIXELS) sample *= 2
        return BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })
    } finally {
        connection.disconnect()
    }
}

private val lofiStreams = listOf(
    "lofi hip hop radio" to "X4VbdwhkE10",
    "synthwave radio" to "4xDzrJKXOOY",
    "sad lofi radio" to "CwPCy1GLS38",
    "dark ambient radio" to "S_MOd40zlYU",
    "relaxing piano radio" to "N0snMcR6aaA",
)

@Composable
fun LofiSheet(ui: UiState) {
    val context = LocalContext.current
    Sheet("Lofi music", ui::close, "These streams open in YouTube, which may collect data under its own privacy policy.") {
        lofiStreams.forEach { (title, id) ->
            Row(
                Modifier.fillMaxWidth().clickable { context.openLink("https://www.youtube.com/watch?v=$id") }.heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = Mood.label)
                    Text("Lofi Girl", color = Mood.colors.subtle, style = Mood.small)
                }
                MoodIcon(R.drawable.ic_external, "Opens YouTube", size = 18.dp, tint = Mood.colors.subtle)
            }
        }
    }
}

@Composable
fun SettingsSheet(app: AppContainer, ui: UiState) {
    val settings by app.settings.state.collectAsStateWithLifecycle()
    Sheet("Settings", ui::close, "Adjust sound and alarm volume.") {
        VolumeRow(
            "Sound volume",
            settings.soundVolume,
            { volume -> app.settings.update { it.copy(soundVolume = volume) } },
            description = "Controls the overall level of your sound mix.",
        )
        VolumeRow(
            "Alarm volume",
            settings.alarmVolume,
            { volume -> app.settings.update { it.copy(alarmVolume = volume) } },
            Modifier.padding(top = 18.dp),
            description = "Controls timer and countdown alerts, on top of your phone's alarm volume.",
        )
    }
}

private val shortcuts = listOf(
    "Search sounds" to "Ctrl + K",
    "Toggle play" to "Shift + Space",
    "Unselect or restore sounds" to "Shift + R",
    "Your mixes" to "Shift + Alt + P",
    "Share sounds" to "Shift + S",
    "Sleep timer" to "Shift + Alt + T",
    "Countdown timer" to "Shift + C",
    "Pomodoro" to "Shift + P",
    "Flowmodoro" to "Shift + F",
    "Notepad" to "Shift + N",
    "Todo checklist" to "Shift + T",
    "Breathing exercise" to "Shift + B",
    "Settings" to "Shift + G",
    "Toggle theme" to "Shift + D",
    "Shortcuts list" to "Shift + H",
)

@Composable
fun ShortcutsSheet(ui: UiState) {
    Sheet("Keyboard shortcuts", ui::close, "For phones and tablets with a keyboard.") {
        shortcuts.forEach { (label, keys) ->
            Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = Mood.body)
                Text(keys, color = Mood.colors.subtle, style = Mood.small)
            }
        }
    }
}

@Composable
fun AboutSheet(ui: UiState) {
    val context = LocalContext.current
    Sheet("About Moodist", ui::close, "Ambient sounds for focus and calm. Version ${BuildConfig.VERSION_NAME}.") {
        about.forEach { (title, text, link) ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (link != null) Modifier.clickable { context.openLink(link) } else Modifier)
                    .padding(vertical = 10.dp),
            ) {
                Text(title, style = Mood.label)
                Text(text, Modifier.padding(top = 4.dp), color = Mood.colors.subtle, style = Mood.small)
            }
        }
    }
}

private val about = listOf(
    Triple("Native Android port", "Based on Moodist by MAZE.", "https://github.com/remvze/moodist"),
    Triple("Sounds", "Licensed under the Pixabay Content License and CC0.", "https://pixabay.com/service/license-summary/"),
    Triple(
        "Icons",
        "From Game-icons.net (CC BY 3.0), Font Awesome Free (CC BY 4.0), Boxicons, Bootstrap Icons, Material Design Icons, " +
            "Phosphor, Remix Icon, Tabler Icons, Ionicons, Heroicons, Lucide, Ant Design Icons and Simple Icons.",
        "https://game-icons.net/",
    ),
    Triple(
        "MIT License",
        "Copyright (c) 2023 MAZE\n\nPermission is hereby granted, free of charge, to any person obtaining a copy of this software and " +
            "associated documentation files (the \"Software\"), to deal in the Software without restriction, including without " +
            "limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the " +
            "Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:\n\n" +
            "The above copyright notice and this permission notice shall be included in all copies or substantial portions of " +
            "the Software.\n\nTHE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT " +
            "LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT " +
            "SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF " +
            "CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS " +
            "IN THE SOFTWARE.",
        null,
    ),
)
