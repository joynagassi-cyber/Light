package com.example.ui.components

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.repository.AgentActionApproval
import com.example.data.repository.AgentActionLog
import com.example.data.repository.AgentChatMessage
import com.example.ui.theme.LightThemeProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class AgentCardsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun assistantWithApproval(): Pair<AgentChatMessage, AgentActionApproval> {
        val message = AgentChatMessage(id = "m1", isUser = false, text = "Voici ma proposition.")
        val approval = AgentActionApproval(
            toolName = "delete_project",
            title = "Supprimer définitivement un projet",
            details = listOf(
                "Titre exact" to "Rapport de stage",
                "Tâches liées" to "Conservées, sans projet associé"
            ),
            destructive = true,
        )
        return message to approval
    }

    @Test
    fun destructiveApproval_showsWarningNote_andAllowFiresCallback() {
        var resolved: Pair<String, Boolean>? = null
        val (message, approval) = assistantWithApproval()

        composeRule.setContent {
            LightThemeProvider {
                AgentMessageFeed(
                    messages = listOf(message),
                    approval = approval,
                    progress = null,
                    isBusy = false,
                    onResolveApproval = { id, approved -> resolved = id to approved },
                    onOpenDocument = {},
                    onSaveToLibrary = null,
                    onRetry = null,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("agent_approval_card").assertIsDisplayed()
        composeRule.onNodeWithTag("agent_approval_destructive_note").assertIsDisplayed()
        composeRule.onNodeWithText("Supprimer définitivement un projet").assertIsDisplayed()
        composeRule.onNodeWithText("Rapport de stage").assertIsDisplayed()
        composeRule.onNodeWithTag("agent_approval_allow").performClick()
        composeRule.waitForIdle()
        assertEquals(approval.id to true, resolved)
    }

    @Test
    fun normalApproval_hasNoDestructiveNote_andDeclineFiresCallback() {
        var resolved: Pair<String, Boolean>? = null
        val message = AgentChatMessage(id = "m1", isUser = false, text = "Je vais créer la tâche.")
        val approval = AgentActionApproval(
            toolName = "create_task",
            title = "Créer une tâche",
            details = listOf("Titre" to "Lire le chapitre 4", "Échéance" to "2026-11-19"),
        )

        composeRule.setContent {
            LightThemeProvider {
                AgentMessageFeed(
                    messages = listOf(message),
                    approval = approval,
                    progress = null,
                    isBusy = false,
                    onResolveApproval = { id, approved -> resolved = id to approved },
                    onOpenDocument = {},
                    onSaveToLibrary = null,
                    onRetry = null,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("agent_approval_card").assertIsDisplayed()
        composeRule.onAllNodesWithTag("agent_approval_destructive_note").assertCountEquals(0)
        composeRule.onNodeWithTag("agent_approval_decline").performClick()
        composeRule.waitForIdle()
        assertEquals(approval.id to false, resolved)
    }

    @Test
    fun completedToolLog_showsLabelAndDuration() {
        val message = AgentChatMessage(
            id = "m1",
            isUser = false,
            text = "C'est fait.",
            actions = listOf(
                AgentActionLog(toolName = "create_task", label = "Tâche créée : Lire le chapitre 4", succeeded = true, elapsedMillis = 1500),
            ),
        )

        composeRule.setContent {
            LightThemeProvider {
                AgentMessageFeed(
                    messages = listOf(message),
                    approval = null,
                    progress = null,
                    isBusy = false,
                    onResolveApproval = { _, _ -> },
                    onOpenDocument = {},
                    onSaveToLibrary = null,
                    onRetry = null,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Tâche créée : Lire le chapitre 4 · 1.5 s").assertIsDisplayed()
    }
}
