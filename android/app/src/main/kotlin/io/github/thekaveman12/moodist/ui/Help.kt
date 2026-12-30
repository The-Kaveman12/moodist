package io.github.thekaveman12.moodist.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.github.thekaveman12.moodist.R

/** Short explanations of the features whose names don't explain themselves. */
enum class Help(val title: String, val text: String) {
    Pomodoro(
        "Pomodoro",
        "Work in focused blocks with short breaks in between. The classic version is 25 minutes of work, then a " +
            "5-minute break, with a longer break after every four blocks.",
    ),
    Flowmodoro(
        "Flowmodoro",
        "Focus for as long as you like, with no alarm to interrupt you. When you stop, you get a break that matches " +
            "how long you worked: 20% of that time, unless you change it.",
    ),
    Binaural(
        "Binaural beats",
        "Each ear hears a slightly different tone, and your brain turns the difference into a slow pulse. It only works " +
            "with headphones. Some people use it to relax or focus, but the evidence is mixed.",
    ),
    Isochronic(
        "Isochronic tones",
        "A single tone that switches on and off at a steady pace. The pulse is in the sound itself, so you don't need " +
            "headphones. Some people use it to relax or focus, but there is little research on it.",
    ),
}

/** A small question mark that opens an explanation next to it. */
@Composable
fun HelpButton(help: Help) {
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button) { open = true },
            contentAlignment = Alignment.Center,
        ) { MoodIcon(R.drawable.ic_help, "What is ${help.title}?", size = 16.dp, tint = Mood.colors.subtle) }
        if (open) {
            val density = LocalDensity.current
            Popup(remember(density) { BesideAnchor(with(density) { 12.dp.roundToPx() }) }, { open = false }, PopupProperties(focusable = true)) {
                Column(
                    Modifier
                        .widthIn(max = 280.dp)
                        .shadow(6.dp)
                        .background(Mood.colors.surface)
                        .border(1.dp, Mood.colors.borderStrong)
                        .padding(16.dp),
                ) {
                    Text(help.title, color = Mood.colors.foreground, style = Mood.label)
                    Text(help.text, Modifier.padding(top = 6.dp), color = Mood.colors.subtle, style = Mood.small)
                }
            }
        }
    }
}

/** Below the anchor, or above it where there's no room, and never closer to a screen edge than [margin]. */
private class BesideAnchor(private val margin: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val left = anchorBounds.center.x - popupContentSize.width / 2
        val fitsBelow = anchorBounds.bottom + popupContentSize.height + margin <= windowSize.height
        val top = if (fitsBelow) anchorBounds.bottom else anchorBounds.top - popupContentSize.height
        return IntOffset(
            left.coerceAtMost(windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin),
            top.coerceAtLeast(margin),
        )
    }
}
