package com.example.auth

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.R
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.LightThemeProvider
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class GoogleSignInConfigTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun firebaseConfigAndWebClientId_arePresentWhenGoogleServicesConfigured() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbId = context.getString(R.string.firestore_database_id)
        assertFalse(dbId.isBlank())

        val webClientResId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (webClientResId != 0) {
            val resolved = resolveGoogleWebClientId(context)
            assertNotNull(resolved)
            assertTrue(resolved!!.endsWith(".apps.googleusercontent.com"))
            val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
            assertNotNull(app)
        }
    }

    @Test
    fun authScreen_rendersGoogleSignInButton() {
        composeRule.setContent {
            LightThemeProvider {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
    }
}
