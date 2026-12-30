package io.github.thekaveman12.moodist.ui

import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.thekaveman12.moodist.R
import kotlinx.coroutines.delay

/** A panel that slides up from the bottom, used where the web app has a dialog. */
@Composable
fun Sheet(
    title: String,
    onClose: () -> Unit,
    description: String? = null,
    scrollable: Boolean = true,
    help: Help? = null,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Mood.colors.surface,
        contentColor = Mood.colors.foreground,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
    ) {
        Column(
            Modifier
                .testTag("sheet")
                .fillMaxWidth()
                .imePadding()
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f, fill = false).semantics { heading() }, style = Mood.sheetTitle)
                    if (help != null) HelpButton(help)
                }
                actions()
            }
            if (description != null) {
                Text(description, Modifier.padding(top = 6.dp), color = Mood.colors.subtle, style = Mood.body)
            }
            Box(Modifier.height(18.dp))
            content()
        }
    }
}

@Composable
fun MoodIcon(@DrawableRes icon: Int, description: String?, modifier: Modifier = Modifier, size: Dp = 20.dp, tint: Color = Mood.colors.foreground) {
    Icon(painterResource(icon), description, modifier.size(size), tint)
}

@Composable
fun SmallIconButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Mood.colors.foreground,
) {
    IconButton(onClick, modifier, enabled) {
        MoodIcon(icon, description, tint = if (enabled) tint else tint.copy(alpha = 0.4f))
    }
}

@Composable
fun TextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val container = if (primary) Mood.colors.inverted else Mood.colors.surfaceHover
    val content = if (primary) Mood.colors.onInverted else Mood.colors.foreground
    Button(
        onClick,
        modifier.height(48.dp),
        enabled = enabled,
        shape = RectangleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = container.copy(alpha = 0.5f),
            disabledContentColor = content.copy(alpha = 0.5f),
        ),
    ) { Text(text, style = Mood.label) }
}

/** The buttons at the end of a sheet. */
@Composable
fun Actions(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) { content() }
}

@Composable
fun ThinSlider(
    value: Float,
    onChange: (Float) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val active = if (enabled) Mood.colors.foreground else Mood.colors.borderStrong
    val inactive = if (enabled) Mood.colors.surfaceActive else Mood.colors.border
    Slider(
        value = value,
        onValueChange = onChange,
        modifier = modifier.semantics { contentDescription = description },
        enabled = enabled,
        colors = SliderDefaults.colors(),
        thumb = { Box(Modifier.size(14.dp).background(active, CircleShape)) },
        track = { state ->
            Box(Modifier.fillMaxWidth().height(3.dp).background(inactive, CircleShape)) {
                Box(Modifier.fillMaxWidth(state.value.coerceIn(0f, 1f)).fillMaxHeight().background(active, CircleShape))
            }
        },
    )
}

@Composable
fun MoodTextField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    description: String = placeholder,
    singleLine: Boolean = true,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    enabled: Boolean = true,
    bordered: Boolean = true,
    onDone: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = Mood.colors
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.semantics { contentDescription = description },
        enabled = enabled,
        textStyle = Mood.body.copy(color = colors.foreground),
        cursorBrush = SolidColor(colors.foreground),
        singleLine = singleLine,
        keyboardOptions = if (onDone != null) keyboard.copy(imeAction = ImeAction.Done) else keyboard,
        keyboardActions = KeyboardActions(onDone = onDone?.let { { it() } }),
        decorationBox = { field ->
            Row(
                (if (bordered) Modifier.background(colors.background).border(1.dp, colors.border) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 13.dp)
                    .alpha(if (enabled) 1f else 0.5f),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
            ) {
                leading?.invoke()
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(placeholder, color = colors.subtler, style = Mood.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    field()
                }
            }
        },
    )
}

/**
 * A text field for text that lives in a store. The store reports changes a moment late, which would
 * undo fast typing, so the field keeps its own copy and reads the store again only when [key] changes.
 */
@Composable
fun StoredTextField(
    key: Any?,
    stored: () -> String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    description: String = placeholder,
    singleLine: Boolean = true,
    bordered: Boolean = true,
    maxLength: Int = Int.MAX_VALUE,
) {
    var text by remember(key) { mutableStateOf(stored()) }
    MoodTextField(
        text,
        {
            text = it.take(maxLength)
            onChange(text)
        },
        placeholder,
        modifier,
        description,
        singleLine,
        bordered = bordered,
    )
}

/** A labelled box for a number. It keeps the text as typed, so it can be empty while editing. */
@Composable
fun NumberField(label: String, text: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, decimal: Boolean = false) {
    Column(modifier) {
        Text(label, Modifier.padding(bottom = 8.dp), color = Mood.colors.subtle, style = Mood.small)
        MoodTextField(
            value = text,
            onChange = { next -> if (next.length <= 7 && next.all { it.isDigit() || (decimal && it == '.') }) onChange(next) },
            placeholder = "0",
            description = label,
            modifier = Modifier.fillMaxWidth(),
            keyboard = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        )
    }
}

@Composable
fun <T> Picker(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, description: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(Mood.colors.background)
                .border(1.dp, Mood.colors.border)
                .clickable(onClickLabel = description) { open = true }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label(selected), Modifier.weight(1f), style = Mood.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MoodIcon(R.drawable.ic_chevron_down, null, size = 16.dp, tint = Mood.colors.subtle)
        }
        DropdownMenu(open, { open = false }, shape = RectangleShape, border = BorderStroke(1.dp, Mood.colors.borderStrong)) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option), style = Mood.body) },
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                    trailingIcon = { if (option == selected) MoodIcon(R.drawable.ic_check, "Selected") },
                )
            }
        }
    }
}

@Composable
fun <T> Tabs(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().border(1.dp, Mood.colors.border).background(Mood.colors.background).padding(4.dp)) {
        options.forEach { (option, label) ->
            val active = option == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .background(if (active) Mood.colors.surfaceHover else Color.Transparent)
                    .clickable { onSelect(option) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (active) Mood.colors.foreground else Mood.colors.subtle, style = Mood.small)
            }
        }
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Mood.colors.border))

@Composable
fun BigTime(milliseconds: Long, countsDown: Boolean, modifier: Modifier = Modifier) {
    Text(
        formatTime(milliseconds, countsDown),
        modifier.fillMaxWidth().padding(vertical = 24.dp),
        style = Mood.timer,
        textAlign = TextAlign.Center,
    )
}

/** Countdowns round up, so they show 0 only when they're over. */
fun formatTime(milliseconds: Long, countsDown: Boolean): String {
    val seconds = if (countsDown) (milliseconds + 999) / 1000 else milliseconds / 1000
    return listOf(seconds / 3600, seconds % 3600 / 60, seconds % 60).joinToString(":") { it.toString().padStart(2, '0') }
}

/**
 * The current elapsed-realtime clock, updated once a second and only while [running] and on screen.
 * [reference] is when the clock being shown started, so that updates land just as its seconds change.
 */
@Composable
fun rememberNow(running: Boolean, reference: Long = 0): Long {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(running, reference, lifecycle) {
        now = SystemClock.elapsedRealtime()
        if (!running) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = SystemClock.elapsedRealtime()
                delay(1000 - (now - reference).mod(1000L) + 2)
            }
        }
    }
    return now
}
