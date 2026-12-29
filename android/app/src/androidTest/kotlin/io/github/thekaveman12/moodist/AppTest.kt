package io.github.thekaveman12.moodist

import android.app.NotificationManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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

    private fun waitUntil(what: String, condition: () -> Boolean) {
        try {
            compose.waitUntil(10_000, condition)
        } catch (error: Throwable) {
            throw AssertionError("Timed out: $what", error)
        }
    }

    private fun openMenu(item: String) {
        compose.onNodeWithContentDescription("Menu").performClick()
        compose.onNodeWithText(item).performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test
    fun tappingASoundPlaysItUntilPaused() {
        screenshot("home")
        compose.onNodeWithTag("sounds").performScrollToNode(hasTestTag("sound-river"))
        compose.onNodeWithTag("sound-river").performClick()
        waitUntil("sound output") { audio.isMusicActive }
        waitUntil("notification") {
            compose.activity.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == 1 }
        }
        compose.onNodeWithTag("sounds").performScrollToNode(hasTestTag("sound-campfire"))
        compose.onNodeWithTag("sound-campfire").performClick()
        waitUntil("both sounds loaded") { app.loadingSounds.value.isEmpty() }
        screenshot("playing")
        assertEquals("River, Campfire", app.playback.nowPlaying.value.title)
        instrumentation.runOnMainSync { app.playback.pauseAll() }
        waitUntil("silence") { !audio.isMusicActive }
        instrumentation.runOnMainSync { app.playback.resumeAll() }
        waitUntil("sound after resuming") { audio.isMusicActive }
    }

    @Test
    fun manySoundsPlayTogether() {
        instrumentation.runOnMainSync {
            app.mix.replaceWith(io.github.thekaveman12.moodist.data.SoundCatalog.sounds.associate { it.id to 0.3f }, undoable = false, play = true)
        }
        waitUntil("all sounds loaded") { app.loadingSounds.value.isEmpty() && audio.isMusicActive }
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
            "Keyboard shortcuts", "About",
        )
        for (panel in panels) {
            openMenu(panel)
            screenshot("panel-" + panel.lowercase().replace(' ', '-'))
            instrumentation.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            waitUntil("$panel to close") {
                compose.onAllNodes(hasTestTag("sheet")).fetchSemanticsNodes().isEmpty()
            }
        }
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
