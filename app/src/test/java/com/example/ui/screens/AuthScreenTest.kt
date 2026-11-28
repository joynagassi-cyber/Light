package com.example.ui.screens

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.ui.theme.LightThemeProvider
import com.example.ui.theme.LightTouchTarget
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class AuthScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun authScreen_rendersMinimalistWelcomingHeaderAndActions() {
        compose.setContent {
            LightThemeProvider(wrapWithGradientSurface = true) {
                AuthScreen(
                    onAuthSuccess = {},
                    onContinueAsGuest = {}
                )
            }
        }

        // Verify branding and calm welcoming text
        compose.onNodeWithText("Light").assertIsDisplayed()
        compose.onNodeWithText("Votre espace d'étude clair et serein").assertIsDisplayed()
        compose.onNodeWithText("Planifiez avec clarté. Concentrez-vous sans distraction. Progressez à votre rythme.")
            .assertIsDisplayed()

        // Verify buttons with accessible touch targets
        compose.onNodeWithTag("google_sign_in_button")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(LightTouchTarget.minimum)
            .assertHeightIsAtLeast(LightTouchTarget.minimum)

        compose.onNodeWithTag("guest_mode_button")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(LightTouchTarget.minimum)
            .assertHeightIsAtLeast(LightTouchTarget.minimum)
    }

    @Test
    fun authScreen_guestButton_triggersCallback() {
        var guestClicked = false
        compose.setContent {
            LightThemeProvider(wrapWithGradientSurface = true) {
                AuthScreen(
                    onAuthSuccess = {},
                    onContinueAsGuest = { guestClicked = true }
                )
            }
        }

        compose.onNodeWithTag("guest_mode_button").performClick()
        assertTrue(guestClicked)
    }
}
