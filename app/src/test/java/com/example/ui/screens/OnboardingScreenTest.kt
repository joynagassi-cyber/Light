package com.example.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.UserProfession
import com.example.data.preferences.StudyAppSettings
import com.example.ui.theme.LightThemeProvider
import com.example.ui.theme.LightTouchTarget
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class OnboardingScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun onboardingScreen_rendersStepZero_andAccessibleControls() {
        compose.setContent {
            LightThemeProvider(wrapWithGradientSurface = true) {
                OnboardingScreen(
                    initialProfile = null,
                    appSettings = StudyAppSettings(),
                    selectedGradientId = "aurore_lavande",
                    canSkipOrDismiss = false,
                    onPreviewGradient = {},
                    onFinishOnboarding = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onSkip = {}
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag("onboarding_name_input").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_age_input").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_next_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(LightTouchTarget.minimum)
            .assertHeightIsAtLeast(LightTouchTarget.minimum)
    }

    @Test
    fun onboardingScreen_navigatesAllSteps_andSubmitsProfile() {
        var finished = false
        var capturedName = ""
        var capturedProfession: UserProfession? = null

        compose.setContent {
            LightThemeProvider(wrapWithGradientSurface = true) {
                OnboardingScreen(
                    initialProfile = null,
                    appSettings = StudyAppSettings(),
                    selectedGradientId = "aurore_lavande",
                    canSkipOrDismiss = true,
                    onPreviewGradient = {},
                    onFinishOnboarding = { displayName, _, _, _, profession, _, _, _, _, _, _, _, _, _, _ ->
                        finished = true
                        capturedName = displayName
                        capturedProfession = profession
                    },
                    onSkip = {}
                )
            }
        }
        compose.waitForIdle()

        // Step 0: enter name and advance
        compose.onNodeWithTag("onboarding_name_input").performTextReplacement("Lina")
        compose.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
        compose.waitForIdle()

        // Step 1: profession picker rendered; default is STUDENT and can advance
        compose.onNodeWithTag("onboarding_profession_student").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
        compose.waitForIdle()

        // Step 2: design studio step advances with default gradient
        compose.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
        compose.waitForIdle()

        // Step 3: habits step advances with defaults
        compose.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
        compose.waitForIdle()

        // Step 4: notifications step — the finish CTA is the tagged finish button
        compose.onNodeWithTag("onboarding_finish_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(LightTouchTarget.minimum)
            .assertHeightIsAtLeast(LightTouchTarget.minimum)
            .performClick()
        compose.waitForIdle()

        assertEquals(true, finished)
        assertEquals("Lina", capturedName)
        assertEquals(UserProfession.STUDENT, capturedProfession)
    }
}
