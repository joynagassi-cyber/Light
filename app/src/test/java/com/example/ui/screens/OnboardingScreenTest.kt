package com.example.ui.screens

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.UserProfession
import com.example.data.preferences.StudyAppSettings
import com.example.ui.theme.LightThemeProvider
import com.example.ui.theme.LightTouchTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    fun onboardingScreen_rendersWavyStepZero_andAccessibleControls() {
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

        compose.onNodeWithText("BIENVENUE").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_name_input").assertIsDisplayed()

        for (i in 0 until 5) {
            compose.onNodeWithTag("onboarding_dot_$i")
                .assertIsDisplayed()
                .assertHeightIsAtLeast(LightTouchTarget.minimum)
        }

        compose.onNodeWithTag("onboarding_next_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(LightTouchTarget.minimum)
            .assertHeightIsAtLeast(LightTouchTarget.minimum)

        compose.onNodeWithTag("onboarding_wavy_artwork_0")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun onboardingScreen_navigatesAllFiveWavySteps_andSubmitsProfile() {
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

        // Step 0: Enter name and advance
        compose.onNodeWithTag("onboarding_name_input").performTextReplacement("Lina")
        compose.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
        compose.waitForIdle()

        // Step 1 (odd -> top wavy hero artwork immediately displayed)
        compose.onNodeWithTag("onboarding_wavy_artwork_1").assertIsDisplayed()
        compose.onNodeWithText("VOS OBJECTIFS").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_profession_${UserProfession.ENTREPRENEUR.key}")
            .performScrollTo()
            .performClick()
        compose.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
        compose.waitForIdle()

        // Step 2 (even -> bottom wavy artwork)
        compose.onNodeWithText("ATMOSPHÈRE").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_wavy_artwork_2").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
        compose.waitForIdle()

        // Step 3 (odd -> top wavy hero artwork)
        compose.onNodeWithTag("onboarding_wavy_artwork_3").assertIsDisplayed()
        compose.onNodeWithText("HABITUDES").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
        compose.waitForIdle()

        // Step 4 (even -> final summary + wavy roadmap artwork)
        compose.onNodeWithText("PRÊT À ÉTUDIER").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_wavy_artwork_4").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("onboarding_finish_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(LightTouchTarget.minimum)
            .performClick()
        compose.waitForIdle()

        assertTrue(finished)
        assertEquals("Lina", capturedName)
        assertEquals(UserProfession.ENTREPRENEUR, capturedProfession)
    }

    @Test
    fun onboardingScreen_rendersCleanlyInOledMode() {
        compose.setContent {
            LightThemeProvider(appearanceModeKey = "oled", wrapWithGradientSurface = true) {
                OnboardingScreen(
                    initialProfile = null,
                    appSettings = StudyAppSettings(appearanceMode = "oled"),
                    selectedGradientId = "aurore_lavande",
                    canSkipOrDismiss = false,
                    onPreviewGradient = {},
                    onFinishOnboarding = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onSkip = {}
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("BIENVENUE").assertIsDisplayed()
        compose.onNodeWithTag("onboarding_next_button")
            .performScrollTo()
            .assertIsDisplayed()
    }
}
