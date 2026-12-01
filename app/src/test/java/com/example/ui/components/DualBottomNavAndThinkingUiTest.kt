package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.model.NavigationLayout
import com.example.data.model.NavigationOptions
import com.example.data.repository.AgentActivity
import com.example.data.repository.AgentChatMessage
import com.example.data.repository.AgentTurnPhase
import com.example.data.repository.AgentTurnProgress
import com.example.ui.theme.LightThemeProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class DualBottomNavAndThinkingUiTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun messageFeedDisplaysLiveThinkingPanelWithReasoningAndCleanResponse() {
        val liveProgress = AgentTurnProgress(
            messageId = "a1",
            startedAtMillis = 1_000L,
            activity = AgentActivity(
                phase = AgentTurnPhase.REQUESTING,
                reasoningText = "Vérification des tâches prioritaires avant de planifier.",
            ),
            reasoningText = "Vérification des tâches prioritaires avant de planifier.",
        )
        val messages = listOf(
            AgentChatMessage(id = "u1", isUser = true, text = "Organise ma journée"),
            AgentChatMessage(id = "a1", isUser = false, text = "<think>Interne</think>Voici votre planning."),
        )

        compose.setContent {
            LightThemeProvider {
                AgentMessageFeed(
                    messages = messages,
                    approval = null,
                    progress = liveProgress,
                    isBusy = true,
                    onResolveApproval = { _, _ -> },
                    onOpenDocument = {},
                    onSaveToLibrary = null,
                    onRetry = null,
                )
            }
        }

        compose.onNodeWithTag("agent_thinking_panel").assertIsDisplayed()
        compose.onNodeWithTag("agent_activity_details").assertIsDisplayed()
        compose.onNodeWithText("Vérification des tâches prioritaires avant de planifier.").assertIsDisplayed()
        compose.onNodeWithText("Voici votre planning.").assertIsDisplayed()
    }

    @Test
    fun dualBottomNavShowsUpperBarOnDotsClickAndSelectsExcessTab() {
        var selectedExcess: String? = null
        var manageOpened = false
        val lowerTabs = listOf(
            BottomNavTabUi("home", "Accueil", Icons.Rounded.Home, Icons.Rounded.Home),
            BottomNavTabUi("planner", "Calendrier", Icons.Rounded.CalendarMonth, Icons.Rounded.CalendarMonth),
            BottomNavTabUi("focus", "Focus", Icons.Rounded.Timer, Icons.Rounded.Timer),
            BottomNavTabUi("more", "Explorer", Icons.Rounded.Explore, Icons.Rounded.Explore, isExplorer = true),
        )
        val excessTabs = listOf(
            BottomNavTabUi("agent", "Agent", Icons.Rounded.AutoAwesome, Icons.Rounded.AutoAwesome),
            BottomNavTabUi("search", "Recherche", Icons.Rounded.Search, Icons.Rounded.Search),
        )

        compose.setContent {
            var upperExpanded by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            LightThemeProvider {
                DualBottomNavigationBar(
                    lowerTabs = lowerTabs,
                    excessTabs = excessTabs,
                    activeRoute = "home",
                    upperExpanded = upperExpanded,
                    onSelectLowerTab = {},
                    onSelectExcessTab = { selectedExcess = it },
                    onToggleUpperNav = { upperExpanded = !upperExpanded },
                    onOpenNavigationEditor = { manageOpened = true },
                    explorerDropdownContent = {},
                )
            }
        }

        compose.onNodeWithTag("upper_bottom_nav").assertDoesNotExist()
        compose.onNodeWithTag("bottom_nav_more_dots").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("upper_bottom_nav").assertIsDisplayed()
        compose.onNodeWithTag("upper_nav_tab_agent").performClick()
        compose.runOnIdle { assertEquals("agent", selectedExcess) }
        compose.onNodeWithTag("upper_nav_manage_button").performClick()
        compose.runOnIdle { assertTrue(manageOpened) }
    }

    @Test
    fun navigationLayoutSupportsFreeActivationAndMoveToReordering() {
        var layout = NavigationLayout()
        // Disable 10 optional features freely (only home + planner + focus remain active)
        val toHide = NavigationOptions.optionalFeatures.filterNot { it == "planner" || it == "focus" }
        toHide.forEach { layout = layout.setVisible(it, false) }
        val normalized = layout.normalized()
        assertEquals(listOf("home", "planner", "focus"), normalized.visible)
        assertEquals(emptyList<String>(), normalized.excess)

        val reordered = NavigationLayout().moveTo("agent", 1)
        assertEquals("agent", reordered.order[1])
    }
}
