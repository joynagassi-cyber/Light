package com.example.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Client pour la passerelle Composio de Light — une Supabase Edge Function
 * (`composio-proxy`, projet Lumina). La clé API Composio vit uniquement dans les
 * secrets Supabase ; l'app n'en détient aucune copie.
 *
 * Authentification : chaque requête présente un jeton Firebase ID de l'utilisateur
 * connecté (`Authorization: Bearer …`). La fonction vérifie la signature (JWKS
 * Google), l'émetteur et l'audience, puis dérive l'identifiant Composio (`user_id`)
 * du `sub` du jeton — jamais d'une valeur envoyée par le client.
 *
 * Le parsing est volontairement défensif : les réponses Composio restent du JSON
 * opaque relayé par la passerelle, et les formes exactes peuvent varier.
 * L'identifiant d'outil est validé côté fonction comme côté client (défense en profondeur).
 */
class ComposioClient {

    data class ConnectedAccount(
        val id: String,
        val toolkit: String,
        val status: String,
    )

    data class ConnectLink(
        val authConfigId: String,
        val redirectUrl: String,
    )

    private val json = Json { ignoreUnknownKeys = true }

    /** GET des comptes ACTIVE de l'utilisateur — via la passerelle (jeton requis). */
    suspend fun listConnectedAccounts(idToken: String): List<ConnectedAccount> = withContext(Dispatchers.IO) {
        val (code, body) = request(idToken, buildJsonObject { put("action", JsonPrimitive("listConnectedAccounts")) }.toString())
        val root = parseOrNull(body)
        if (code !in 200..299) {
            val detail = (root?.get("error") as? JsonPrimitive)?.contentOrNull ?: "HTTP $code"
            throw IllegalStateException("La passerelle n'a pas pu lister les comptes : $detail")
        }
        val accounts = root?.get("accounts") as? JsonArray ?: JsonArray(emptyList())
        accounts.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val toolkit = obj["toolkit"]?.jsonPrimitive?.contentOrNull ?: ""
            val status = obj["status"]?.jsonPrimitive?.contentOrNull ?: "UNKNOWN"
            ConnectedAccount(id = id, toolkit = toolkit.lowercase(), status = status.uppercase())
        }
    }

    /**
     * OAuth Connect Link pour [toolkit] via la passerelle.
     * La redirection finale (light://composio/oauth-return) est contrôlée par la fonction
     * (schéma light:// obligatoire côté serveur).
     */
    suspend fun createConnectLink(idToken: String, toolkit: String, callbackUrl: String): ConnectLink =
        withContext(Dispatchers.IO) {
            val slug = toolkit.lowercase().trim()
            require(slug == "googlesuper" || slug == "notion") { "Connecteur non pris en charge : $slug" }
            val payload = buildJsonObject {
                put("action", JsonPrimitive("connectLink"))
                put("toolkit", JsonPrimitive(slug))
                put("callbackUrl", JsonPrimitive(callbackUrl))
            }
            val (code, body) = request(idToken, payload.toString())
            val parsed = parseOrNull(body)
            if (code !in 200..299) {
                val detail = (parsed?.get("error") as? JsonPrimitive)?.contentOrNull ?: "HTTP $code"
                throw IllegalStateException("La passerelle a refusé de créer le lien de connexion : $detail")
            }
            val url = (parsed?.get("redirectUrl") as? JsonPrimitive)?.contentOrNull
                ?: throw IllegalStateException("Réponse de la passerelle sans URL de redirection : ${body.take(200)}")
            val authConfigId = (parsed["authConfigId"] as? JsonPrimitive)?.contentOrNull ?: ""
            ConnectLink(authConfigId = authConfigId, redirectUrl = url)
        }

    /** Exécute un outil Composio pour l'utilisateur (via la passerelle). */
    suspend fun executeTool(
        idToken: String,
        toolSlug: String,
        arguments: JsonObject,
        connectedAccountId: String?,
    ): JsonObject = withContext(Dispatchers.IO) {
        val slug = toolSlug.trim().uppercase()
        require(TOOL_SLUG_REGEX.matches(slug)) { "Slug d'outil invalide : $toolSlug" }
        val payload = buildJsonObject {
            put("action", JsonPrimitive("executeTool"))
            put("toolSlug", JsonPrimitive(slug))
            put("arguments", arguments)
            connectedAccountId?.takeIf { it.isNotBlank() }?.let { put("connectedAccountId", JsonPrimitive(it)) }
        }
        val (code, body) = request(idToken, payload.toString())
        val parsed = parseOrNull(body) ?: JsonObject(emptyMap())
        if (code !in 200..299) {
            return@withContext buildJsonObject {
                put("success", JsonPrimitive(false))
                put("httpStatus", JsonPrimitive(code))
                put("error", JsonPrimitive(extractError(parsed) ?: "HTTP $code. ${body.take(200)}"))
            }
        }
        // Envelope déjà normalisée par la passerelle ({success, tool, error?, result?}).
        parsed
    }

    /** Découverte d'outils via COMPOSIO_SEARCH_TOOLS. */
    suspend fun searchTools(idToken: String, query: String): JsonObject =
        executeTool(
            idToken = idToken,
            toolSlug = "COMPOSIO_SEARCH_TOOLS",
            arguments = buildJsonObject { put("query", JsonPrimitive(query.trim().take(300))) },
            connectedAccountId = null,
        )

    private fun parseOrNull(body: String): JsonObject? =
        runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject

    private fun extractError(parsed: JsonObject?): String? {
        if (parsed == null) return null
        val error = parsed["error"] ?: return null
        return when (error) {
            JsonNull -> null
            is JsonPrimitive -> error.contentOrNull?.takeIf { it.isNotBlank() }
            else -> error.toString().take(500)
        }
    }

    private fun request(idToken: String, body: String): Pair<Int, String> {
        val connection = (URL(DEFAULT_PROXY_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer ${idToken.trim()}")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            doOutput = true
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val output = ByteArrayOutputStream()
            stream?.use { input ->
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (total < MAX_BODY_BYTES) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    total += read
                }
            }
            return code to String(output.toByteArray(), Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        // Passerelle Supabase publique du projet Lumina (pas un secret — l'URL est
        // publique par conception). L'autorisation vient du jeton Firebase de l'utilisateur.
        const val DEFAULT_PROXY_URL = "https://hhgovvrnalibhgpakswi.supabase.co/functions/v1/composio-proxy"
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 35_000
        const val MAX_BODY_BYTES = 1024 * 1024
        val TOOL_SLUG_REGEX = Regex("^[A-Z0-9_]{3,80}$")
    }
}
