package com.example.audio

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.StudyAppSettings
import com.example.data.preferences.ThemePreferencesStore
import com.example.ui.FocusAudioUiState
import com.example.ui.FocusMode
import com.example.ui.FocusTimerState
import com.example.ui.components.FocusAudioCard
import com.example.ui.screens.FocusScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LightThemeProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class AdaptiveSoundscapesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun calculator_manualModePreservesBaseVolumeAndSkipsAmbientBinauralOverlay() {
        val lofiProfile = AdaptiveSoundscapeCalculator.compute(
            modeId = "deep_code",
            isRunning = true,
            totalSeconds = 3000,
            remainingSeconds = 1500,
            elapsedSeconds = 1500,
            baseVolume = 0.60f,
            adaptiveEnabled = false,
            selectedTrackId = "lofi_chill"
        )
        assertEquals(0.60f, lofiProfile.effectiveVolume, 0.001f)
        assertEquals(0f, lofiProfile.binauralMixLevel, 0.001f)

        val gammaTrackProfile = AdaptiveSoundscapeCalculator.compute(
            modeId = "deep_code",
            isRunning = true,
            totalSeconds = 3000,
            remainingSeconds = 1500,
            elapsedSeconds = 1500,
            baseVolume = 0.60f,
            adaptiveEnabled = false,
            selectedTrackId = "binaural_deep_40hz"
        )
        assertEquals(0.60f, gammaTrackProfile.effectiveVolume, 0.001f)
        assertEquals(BinauralBand.GAMMA, gammaTrackProfile.binauralBand)
        assertEquals(40f, gammaTrackProfile.binauralHz, 0.01f)
        assertEquals(1f, gammaTrackProfile.binauralMixLevel, 0.001f)
    }

    @Test
    fun calculator_deepCodeScalesVolumeAndRampsBinauralBeatsToGamma40Hz() {
        val startProfile = AdaptiveSoundscapeCalculator.compute(
            modeId = "deep_code",
            isRunning = true,
            totalSeconds = 3000,
            remainingSeconds = 3000,
            elapsedSeconds = 0,
            baseVolume = 0.60f,
            adaptiveEnabled = true,
            selectedTrackId = "lofi_chill"
        )
        assertTrue(startProfile.isDeepWorkPhase)
        assertTrue(startProfile.intensity >= 0.72f)
        assertEquals(BinauralBand.BETA, startProfile.binauralBand)
        assertEquals(18f, startProfile.binauralHz, 0.01f)
        assertTrue(startProfile.effectiveVolume > 0.60f)
        assertTrue(startProfile.binauralMixLevel > 0.2f)

        val peakProfile = AdaptiveSoundscapeCalculator.compute(
            modeId = "deep_code",
            isRunning = true,
            totalSeconds = 3000,
            remainingSeconds = 1500,
            elapsedSeconds = 1500,
            baseVolume = 0.60f,
            adaptiveEnabled = true,
            selectedTrackId = "lofi_chill"
        )
        assertTrue(peakProfile.isDeepWorkPhase)
        assertTrue(peakProfile.intensity >= 0.94f)
        assertEquals(BinauralBand.GAMMA, peakProfile.binauralBand)
        assertEquals(40f, peakProfile.binauralHz, 0.01f)
        assertTrue(peakProfile.effectiveVolume > startProfile.effectiveVolume)
    }

    @Test
    fun calculator_shortBreakDucksVolumeAndSwitchesToTheta6Hz() {
        val breakProfile = AdaptiveSoundscapeCalculator.compute(
            modeId = "short_break",
            isRunning = true,
            totalSeconds = 300,
            remainingSeconds = 180,
            elapsedSeconds = 120,
            baseVolume = 0.65f,
            adaptiveEnabled = true,
            selectedTrackId = "rain_ambient"
        )
        assertFalse(breakProfile.isDeepWorkPhase)
        assertEquals(BinauralBand.THETA, breakProfile.binauralBand)
        assertEquals(6f, breakProfile.binauralHz, 0.01f)
        assertTrue(breakProfile.effectiveVolume < 0.65f)
        assertEquals(0.65f * 0.58f, breakProfile.effectiveVolume, 0.01f)
    }

    @Test
    fun calculator_stopwatchTransitionsFromAlphaToBetaToGamma() {
        val early = AdaptiveSoundscapeCalculator.compute(
            modeId = "stopwatch",
            isRunning = true,
            totalSeconds = 1,
            remainingSeconds = 0,
            elapsedSeconds = 300,
            baseVolume = 0.65f,
            adaptiveEnabled = true,
            selectedTrackId = "lofi_synth"
        )
        assertEquals(BinauralBand.ALPHA, early.binauralBand)
        assertEquals(10f, early.binauralHz, 0.01f)
        assertFalse(early.isDeepWorkPhase)

        val mid = AdaptiveSoundscapeCalculator.compute(
            modeId = "stopwatch",
            isRunning = true,
            totalSeconds = 1,
            remainingSeconds = 0,
            elapsedSeconds = 1200,
            baseVolume = 0.65f,
            adaptiveEnabled = true,
            selectedTrackId = "lofi_synth"
        )
        assertEquals(BinauralBand.BETA, mid.binauralBand)
        assertEquals(16f, mid.binauralHz, 0.01f)
        assertTrue(mid.isDeepWorkPhase)

        val deep = AdaptiveSoundscapeCalculator.compute(
            modeId = "stopwatch",
            isRunning = true,
            totalSeconds = 1,
            remainingSeconds = 0,
            elapsedSeconds = 1900,
            baseVolume = 0.65f,
            adaptiveEnabled = true,
            selectedTrackId = "lofi_synth"
        )
        assertEquals(BinauralBand.GAMMA, deep.binauralBand)
        assertEquals(40f, deep.binauralHz, 0.01f)
        assertTrue(deep.effectiveVolume > early.effectiveVolume)
    }

    @Test
    fun preferencesStore_persistsAdaptiveSoundscapesToggle() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ThemePreferencesStore(context)

        assertTrue(store.appSettings.first().adaptiveSoundscapesEnabled)
        store.updateAdaptiveSoundscapesEnabled(false)
        assertFalse(store.appSettings.first().adaptiveSoundscapesEnabled)
        store.updateAdaptiveSoundscapesEnabled(true)
        assertTrue(store.appSettings.first().adaptiveSoundscapesEnabled)
    }

    @Test
    fun focusAudioCard_displaysTelemetryBinauralTracksAndTogglesAdaptive() {
        var adaptiveEnabled = true
        var selectedTrackId = "lofi_chill"

        composeRule.setContent {
            LightThemeProvider {
                FocusAudioCard(
                    audioState = FocusAudioUiState(
                        isPlaying = true,
                        selectedTrack = FocusAudioCatalog.byId(selectedTrackId),
                        volume = 0.65f,
                        adaptiveEnabled = adaptiveEnabled,
                        adaptiveIntensity = 0.96f,
                        effectiveVolume = 0.78f,
                        binauralBand = BinauralBand.GAMMA,
                        binauralHz = 40f,
                        binauralMixLevel = 0.28f,
                        isDeepWorkPhase = true,
                        phaseLabel = "Deep Work intense · Gamma 40 Hz"
                    ),
                    onSelectTrack = { selectedTrackId = it.id },
                    onTogglePlayPause = {},
                    onVolumeChange = {},
                    onToggleAutoPlay = {},
                    onToggleAdaptiveSoundscapes = { adaptiveEnabled = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("adaptive_soundscapes_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("adaptive_soundscapes_telemetry").assertIsDisplayed()

        // Filter by Binaural category and select Deep Gamma 40 Hz track
        composeRule.onNodeWithTag("audio_category_binaural").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_track_binaural_deep_40hz").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("binaural_deep_40hz", selectedTrackId)

        // Toggle Adaptive Soundscapes off
        composeRule.onNodeWithTag("audio_adaptive_soundscapes_switch").performClick()
        assertFalse(adaptiveEnabled)
    }

    @Test
    fun focusScreen_quickPillShowsActiveBinauralFrequency() {
        composeRule.setContent {
            LightThemeProvider {
                FocusScreen(
                    focusState = FocusTimerState(mode = FocusMode.DEEP_CODE, isRunning = true),
                    audioState = FocusAudioUiState(
                        isPlaying = true,
                        selectedTrack = FocusAudioCatalog.byId("lofi_chill"),
                        adaptiveEnabled = true,
                        binauralBand = BinauralBand.GAMMA,
                        binauralHz = 40f,
                        binauralMixLevel = 0.28f,
                        isDeepWorkPhase = true,
                        phaseLabel = "Deep Work intense · Gamma 40 Hz"
                    ),
                    appSettings = StudyAppSettings(adaptiveSoundscapesEnabled = true),
                    courses = emptyList(),
                    sessions = emptyList(),
                    onSelectKind = {},
                    onSelectMode = {},
                    onSelectCourse = {},
                    onTogglePlayPause = {},
                    onRecordLap = {},
                    onReset = {},
                    onFinishAndLog = {},
                    onSelectAudioTrack = {},
                    onToggleAudioPlayPause = {},
                    onAudioVolumeChange = {},
                    onToggleAutoPlayAudio = {},
                    onToggleAdaptiveSoundscapes = {},
                    onSelectFocusIllustration = {},
                    onSelectFocusTheme = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("focus_audio_quick_pill")
            .assertIsDisplayed()
            .assertTextContains("40 Hz", substring = true)
    }

    @Test
    fun settingsScreen_togglesAdaptiveSoundscapesPreference() {
        var adaptiveEnabled = true
        composeRule.setContent {
            LightThemeProvider {
                SettingsScreen(
                    profile = null,
                    photoUrl = null,
                    selectedGradientId = "aurore_lavande",
                    appSettings = StudyAppSettings(adaptiveSoundscapesEnabled = adaptiveEnabled),
                    courses = emptyList(),
                    onSelectGradient = {},
                    onUpdateProfile = { _, _, _, _, _, _, _, _ -> },
                    onUpdateTimerDurations = { _, _, _ -> },
                    onUpdateDefaultCalendarView = {},
                    onUpdateHapticsEnabled = {},
                    onUpdateAutoLogStopwatch = {},
                    onUpdateAutoPlayAudioWithFocus = {},
                    onUpdateAdaptiveSoundscapes = { adaptiveEnabled = it },
                    onCreateCourse = { _, _, _, _, _, _, _ -> },
                    onDeleteCourse = {},
                    onSignOut = {},
                    onClose = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_adaptive_soundscapes_switch"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_adaptive_soundscapes_switch").assertIsDisplayed().performClick()
        assertFalse(adaptiveEnabled)
    }
}
