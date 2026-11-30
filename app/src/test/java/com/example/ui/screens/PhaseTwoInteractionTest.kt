package com.example.ui.screens

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.ui.FocusTimerState
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.LightThemeProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class PhaseTwoInteractionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun exitingImmersiveFocusRestoresScreenFlagButDoesNotStopTimer() {
        var visible by mutableStateOf(true)
        val state = FocusTimerState(isRunning = true, remainingSeconds = 321)
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            LightThemeProvider(appearanceModeKey = AppearanceMode.OLED.key) {
                if (visible) ImmersiveFocusSession(state) { visible = false }
            }
        }
        compose.onNodeWithTag("immersive_focus_clock").assertIsDisplayed()
        compose.runOnIdle { assertTrue(view.keepScreenOn) }
        compose.onNodeWithTag("exit_immersive_focus").performClick()
        compose.onNodeWithTag("immersive_focus_clock").assertDoesNotExist()
        compose.runOnIdle { assertFalse(view.keepScreenOn); assertTrue(state.isRunning) }
    }
}
