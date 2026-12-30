package io.github.thekaveman12.moodist

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.thekaveman12.moodist.data.Note
import io.github.thekaveman12.moodist.ui.Help
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.container
    private val audio get() = compose.activity.getSystemService(AudioManager::class.java)

    @Before
    fun reset() {
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(
                compose.activity.packageName,
                android.Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        instrumentation.runOnMainSync {
            app.settings.update { it.copy(askedForNotifications = true) }
            app.playback.pauseAll()
            app.mix.clear()
            app.playback.cancelSleepTimer()
        }
        compose.waitForIdle()
    }

    @After
    fun stop() = instrumentation.runOnMainSync {
        app.playback.pauseAll()
        app.mix.clear()
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        Thread.sleep(400)
        val folder = File(compose.activity.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        val image = instrumentation.uiAutomation.takeScreenshot() ?: return
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Reports text that doesn't fit, and buttons that are too small to hit. */
    private fun layoutProblems(where: String): List<String> {
        val density = compose.activity.resources.displayMetrics.density
        fun describe(node: SemanticsNode) = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
            ?: node.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: "unnamed"
        val nodes = compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap { root ->
            generateSequence(listOf(root)) { level -> level.flatMap { it.children }.ifEmpty { null } }.flatten().toList()
        }
        return nodes.mapNotNull { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val clipped = layouts.any { layout ->
                val text = layout.multiParagraph
                // Wrapped lines end in a space that hangs over the edge, so only single lines are checked for width.
                val widest = if (text.lineCount == 1) text.getLineWidth(0) else 0f
                layout.layoutInput.overflow != TextOverflow.Ellipsis && node.size.width > 0 &&
                    (text.didExceedMaxLines || text.height > node.size.height + 2 || widest > node.size.width + 2)
            }
            val bounds = node.touchBoundsInRoot
            val small = SemanticsActions.OnClick in node.config && SemanticsProperties.Disabled !in node.config &&
                node.size.height > 0 && minOf(bounds.width, bounds.height) < 40 * density - 1 &&
                bounds.bottom < compose.activity.window.decorView.height - 1 && bounds.top > 1
            when {
                clipped -> "$where: text doesn't fit: ${describe(node)}"
                small -> "$where: small target ${(bounds.width / density).toInt()}x${(bounds.height / density).toInt()}: ${describe(node)}"
                else -> null
            }
        }
    }

    private fun waitUntil(what: String, timeoutMs: Long = 10_000, condition: () -> Boolean) {
        try {
            compose.waitUntil(timeoutMs, condition)
        } catch (error: Throwable) {
            throw AssertionError("Timed out: $what. Still loading: ${app.loadingSounds.value.size}, active: ${app.playback.active}", error)
        }
    }

    private fun openMenu(item: String, beforeOpening: () -> Unit = {}) {
        compose.onNodeWithContentDescription("Menu").performClick()
        compose.onNodeWithText(item).performScrollTo()
        beforeOpening()
        compose.onNodeWithText(item).performClick()
        compose.waitForIdle()
    }

    @Test
    fun tappingASoundPlaysItUntilPaused() {
        Log.i("MoodistTest", "step 1")
        screenshot("home")
        Log.i("MoodistTest", "step 2")
        compose.onNodeWithTag("sounds").performScrollToNode(hasTestTag("sound-river"))
        compose.onNodeWithTag("sound-river").performClick()
        Log.i("MoodistTest", "step 3")
        waitUntil("sound output") { audio.isMusicActive }
        Log.i("MoodistTest", "step 4")
        waitUntil("notification") {
            compose.activity.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == 1 }
        }
        Log.i("MoodistTest", "step 5")
        compose.onNodeWithTag("sounds").performScrollToNode(hasTestTag("sound-campfire"))
        compose.onNodeWithTag("sound-campfire").performClick()
        Log.i("MoodistTest", "step 6")
        waitUntil("both sounds loaded") { app.loadingSounds.value.isEmpty() }
        Log.i("MoodistTest", "step 7")
        screenshot("playing")
        assertEquals("River, Campfire", app.playback.nowPlaying.value.title)
        Log.i("MoodistTest", "step 8")
        instrumentation.runOnMainSync { app.playback.pauseAll() }
        waitUntil("silence") { !audio.isMusicActive }
        instrumentation.runOnMainSync { app.playback.resumeAll() }
        waitUntil("sound after resuming") { audio.isMusicActive }
    }

    @Test
    fun theNotificationResumesPlaybackInTheBackground() {
        instrumentation.runOnMainSync { app.mix.add("rain-on-tent") }
        waitUntil("sound output") { audio.isMusicActive }
        val manager = compose.activity.getSystemService(NotificationManager::class.java)
        fun press(title: String) = manager.activeNotifications.firstOrNull { it.id == 1 }?.notification?.actions
            ?.firstOrNull { it.title == title }?.actionIntent?.send()
        instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        Thread.sleep(2_000)
        press("Pause") ?: throw AssertionError("No pause button")
        waitUntil("silence") { !audio.isMusicActive && !app.playback.active }
        Thread.sleep(1_000)
        press("Play") ?: throw AssertionError("No play button")
        waitUntil("sound after resuming") { audio.isMusicActive && app.playback.active }
        Thread.sleep(1_500)
        assertTrue("Playback should last", app.playback.active)
    }

    @Test
    fun typingFastInTheNotepadKeepsEveryLetter() {
        instrumentation.runOnMainSync { app.note.update { Note() } }
        openMenu("Notepad")
        val text = "the quick brown fox jumps over the lazy dog"
        for (letter in text) compose.onNodeWithContentDescription("What is on your mind?").performTextInput(letter.toString())
        compose.waitForIdle()
        assertEquals(text, app.note.value.text)
        compose.onNodeWithContentDescription("Clear note").performClick()
        compose.onNodeWithText("0 characters • 0 words").assertExists()
        compose.onNodeWithContentDescription("Restore note").performClick()
        compose.onNodeWithText(text).assertExists()
    }

    @Test
    fun manySoundsPlayTogether() {
        instrumentation.runOnMainSync {
            app.mix.replaceWith(io.github.thekaveman12.moodist.data.SoundCatalog.sounds.associate { it.id to 0.3f }, undoable = false, play = true)
        }
        // A slow emulator needs a while to open 84 decoders.
        val started = SystemClock.elapsedRealtime()
        waitUntil("all sounds loaded", 60_000) { app.loadingSounds.value.isEmpty() && audio.isMusicActive }
        Log.i("MoodistTest", "84 sounds loaded in ${SystemClock.elapsedRealtime() - started} ms")
        Thread.sleep(3_000)
        assertTrue("Every sound should still be selected", app.mix.state.value.mix.size == 84)
    }

    @Test
    fun theSleepTimerFadesOutAndStops() {
        instrumentation.runOnMainSync {
            app.mix.add("waves")
            app.playback.startSleepTimer(1_500)
        }
        waitUntil("sound output") { audio.isMusicActive }
        waitUntil("sleep timer") { !app.playback.active }
        waitUntil("silence") { !audio.isMusicActive }
        assertFalse(app.mix.state.value.locked)
        assertTrue("The selection stays for next time", app.mix.state.value.hasSelection)
    }

    @Test
    fun aCountdownRingsAndResets() {
        // One may be left from an earlier run.
        compose.activity.getSystemService(NotificationManager::class.java).cancel(100)
        instrumentation.runOnMainSync { app.timers.startCountdown(1_500) }
        waitUntil("alarm notification") {
            compose.activity.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == 100 }
        }
        assertTrue(app.timers.state.value.countdown.editing)
    }

    @Test
    fun aMixCanBeSavedAndDeleted() {
        instrumentation.runOnMainSync {
            app.presets.update { emptyList() }
            app.mix.replaceWith(mapOf("owl" to 0.7f), undoable = false)
        }
        openMenu("Your mixes")
        compose.onNodeWithContentDescription("Name this mix").performTextInput("Night owl")
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        assertEquals("Night owl", app.presets.value.single().label)
        assertEquals(mapOf("owl" to 0.7f), app.presets.value.single().sounds)
        openMenu("Your mixes")
        screenshot("mixes")
        compose.onNodeWithContentDescription("Delete Night owl").performClick()
        compose.waitForIdle()
        assertTrue(app.presets.value.isEmpty())
    }

    @Test
    fun everyPanelOpens() {
        instrumentation.runOnMainSync { app.mix.replaceWith(mapOf("owl" to 0.7f, "wind" to 0.4f), undoable = false) }
        val panels = listOf(
            "Share sounds", "Sleep timer", "Countdown timer", "Pomodoro", "Flowmodoro", "Notepad", "Todo checklist",
            "Breathing exercise", "Binaural beats", "Isochronic tones", "Lofi music", "Music radio", "Settings",
            "About",
        )
        val problems = layoutProblems("home").toMutableList()
        for (panel in panels) {
            // The breathing circle never stops moving, so the test has to step through time itself.
            openMenu(panel) { compose.mainClock.autoAdvance = panel != "Breathing exercise" }
            if (!compose.mainClock.autoAdvance) compose.mainClock.advanceTimeBy(1_500)
            problems += layoutProblems(panel)
            screenshot("panel-" + panel.lowercase().replace(' ', '-'))
            // One press may only close the keyboard.
            val closed = (1..3).any {
                instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                (1..20).any {
                    Thread.sleep(100)
                    if (!compose.mainClock.autoAdvance) compose.mainClock.advanceTimeBy(100)
                    compose.onAllNodes(hasTestTag("sheet")).fetchSemanticsNodes().isEmpty()
                }
            }
            assertTrue("$panel didn't close", closed)
            compose.mainClock.autoAdvance = true
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun questionMarksExplainFeatures() {
        val problems = mutableListOf<String>()
        fun check(help: Help, where: String) {
            compose.onNodeWithContentDescription("What is ${help.title}?").performClick()
            compose.waitForIdle()
            compose.onNodeWithText(help.text).assertIsDisplayed()
            // The menu behind it may be scrolled, with rows cut off at its edge.
            problems += layoutProblems(where).filter { help.title in it || help.text in it }
            screenshot("help-$where-${help.name.lowercase()}")
            instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            waitUntil("${help.title} help closes") { compose.onAllNodes(hasText(help.text)).fetchSemanticsNodes().isEmpty() }
        }
        compose.onNodeWithContentDescription("Menu").performClick()
        for (help in Help.entries) {
            compose.onNodeWithContentDescription("What is ${help.title}?").performScrollTo()
            check(help, "menu")
        }
        // The menu stays open under the explanation.
        compose.onNodeWithText("Pomodoro").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Pomodoro timer").assertIsDisplayed()
        check(Help.Pomodoro, "panel")
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun tonesPlayAndStop() {
        openMenu("Binaural beats")
        compose.onNodeWithText("Start").performClick()
        waitUntil("tone output") { audio.isMusicActive }
        compose.onNodeWithText("Stop").performClick()
        waitUntil("silence") { !audio.isMusicActive }
    }

    @Test
    fun searchAddsASound() {
        compose.onNodeWithTag("sounds").performScrollToNode(hasText("Play"))
        compose.onNodeWithContentDescription("Search sounds").performClick()
        compose.onNodeWithContentDescription("Search sounds or categories…").performTextInput("vinyl")
        compose.onNodeWithText("Vinyl Effect").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(app.mix.state.value["vinyl-effect"].selected)
        assertTrue(app.mix.state.value.playing)
    }
}
