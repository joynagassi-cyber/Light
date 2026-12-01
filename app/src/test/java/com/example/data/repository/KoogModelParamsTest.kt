package com.example.data.repository

import ai.koog.http.client.ktor.KtorKoogHttpClient
import ai.koog.prompt.executor.clients.openai.OpenAIChatParams
import ai.koog.prompt.executor.clients.openai.OpenAIClientSettings
import ai.koog.prompt.executor.clients.openai.OpenAILLMClient
import ai.koog.prompt.llm.LLModel
import ai.koog.prompt.params.LLMParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KoogModelParamsTest {

    @Test
    fun buildOpenAiCompatibleModelResolvesChatParamsForAgnes30FlashAndCustomModels() {
        val client = OpenAILLMClient(
            apiKey = "test-key",
            settings = OpenAIClientSettings(
                baseUrl = "https://apihub.agnes-ai.com/v1",
                chatCompletionsPath = "chat/completions",
            ),
            httpClientFactory = KtorKoogHttpClient.Factory(),
        )
        val determineParams = OpenAILLMClient::class.java.getMethod(
            "determineParams\$prompt_executor_openai_client_release",
            LLMParams::class.java,
            LLModel::class.java,
        )

        listOf("agnes-3.0-flash", "agnes-2.5-flash", "deepseek/deepseek-r1", "custom-model-v1").forEach { modelId ->
            val model = buildOpenAiCompatibleModel(modelId)
            val resolved = determineParams.invoke(client, LLMParams(), model)
            assertTrue("Expected OpenAIChatParams for $modelId", resolved is OpenAIChatParams)
        }
    }

    @Test
    fun extractAgentReasoningSeparatesClosedAndStreamingThinkBlocks() {
        val (streamThink, streamVisible) = extractAgentReasoning("<think>Analyse en cours\nÉtape 1")
        assertEquals("Analyse en cours\nÉtape 1", streamThink)
        assertEquals("", streamVisible)

        val (finalThink, finalVisible) = extractAgentReasoning("<THINK>Raisonnement privé</THINK>\n\nVoici votre **plan**.")
        assertEquals("Raisonnement privé", finalThink)
        assertEquals("Voici votre **plan**.", finalVisible)

        val (noThink, plain) = extractAgentReasoning("Réponse directe sans balise.")
        assertNull(noThink)
        assertEquals("Réponse directe sans balise.", plain)
    }
}
