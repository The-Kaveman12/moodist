package io.github.thekaveman12.moodist.ui

import androidx.compose.runtime.Composable
import io.github.thekaveman12.moodist.AppContainer
import io.github.thekaveman12.moodist.audio.ToneKind

@Composable
fun Sheets(app: AppContainer, ui: UiState) {
    when (ui.sheet) {
        null -> Unit
        SheetKind.Search -> SearchSheet(app, ui)
        SheetKind.Mixes -> MixesSheet(app, ui)
        SheetKind.Presets -> PresetsSheet(app, ui)
        SheetKind.Share -> ShareSheet(app, ui)
        SheetKind.SharedMix -> SharedMixSheet(app, ui)
        SheetKind.SleepTimer -> SleepTimerSheet(app, ui)
        SheetKind.Countdown -> CountdownSheet(app, ui)
        SheetKind.Pomodoro -> PomodoroSheet(app, ui)
        SheetKind.PomodoroTimes -> PomodoroTimesSheet(app, ui)
        SheetKind.Flowmodoro -> FlowmodoroSheet(app, ui)
        SheetKind.FlowBreak -> FlowBreakSheet(app, ui)
        SheetKind.Notepad -> NotepadSheet(app, ui)
        SheetKind.Todo -> TodoSheet(app, ui)
        SheetKind.Breathing -> BreathingSheet(ui)
        SheetKind.Binaural -> ToneSheet(ToneKind.Binaural, app, ui)
        SheetKind.Isochronic -> ToneSheet(ToneKind.Isochronic, app, ui)
        SheetKind.Lofi -> LofiSheet(ui)
        SheetKind.Radio -> RadioSheet(app, ui)
        SheetKind.Settings -> SettingsSheet(app, ui)
        SheetKind.Shortcuts -> ShortcutsSheet(ui)
        SheetKind.About -> AboutSheet(ui)
    }
}
