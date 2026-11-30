package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.preferences.StudyAppSettings
import com.example.data.preferences.BuildSecrets
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

@Composable
fun SearchSettingsSection(
    settings: StudyAppSettings,
    onUpdateSearch: (provider: String, enabled: Boolean, apiKey: String?, clearKey: Boolean) -> Unit
) {
    var provider by remember(settings.searchProvider, settings.searchEnabled) { mutableStateOf(settings.searchProvider) }
    var enabled by remember(settings.searchEnabled) { mutableStateOf(settings.searchEnabled) }
    var apiKey by remember { mutableStateOf("") }
    var clearKey by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
        Text("Recherche web (Tavily / Exa)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Désactivée par défaut. Activez explicitement un fournisseur et ajoutez sa clé locale (chiffrée sur l'appareil). Aucune requête n'est effectuée sans votre action. Les résultats affichent toujours leurs sources.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = provider == "none", onClick = { provider = "none" }, label = { Text("Désactivée") }, modifier = Modifier.testTag("search_provider_none"))
            FilterChip(selected = provider == "tavily", onClick = { provider = "tavily" }, label = { Text("Tavily") }, modifier = Modifier.testTag("search_provider_tavily"))
            FilterChip(selected = provider == "exa", onClick = { provider = "exa" }, label = { Text("Exa") }, modifier = Modifier.testTag("search_provider_exa"))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Activer la recherche", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(checked = enabled, onCheckedChange = { enabled = it }, modifier = Modifier.testTag("search_enabled_switch"))
        }
        if (provider != "none") {
            val buildKeyPresent = BuildSecrets.searchKey(provider).isNotBlank()
            if (buildKeyPresent) {
                Text(
                    "Clé fournie par Light (intégrée au build). Aucune saisie nécessaire.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("search_apikey_provided")
                )
            } else {
                OutlinedTextField(
                    value = apiKey, onValueChange = { apiKey = it; if (it.isNotBlank()) clearKey = false },
                    label = { Text(if (provider == settings.searchProvider) "Nouvelle clé API (optionnel)" else "Clé API $provider") },
                    placeholder = { Text("Saisir la clé API") },
                    supportingText = { Text("Chiffrée via Android Keystore. Jamais journalisée.") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true, modifier = Modifier.fillMaxWidth().testTag("search_apikey_input")
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = clearKey, onClick = { clearKey = !clearKey; if (clearKey) apiKey = "" }, label = { Text("Effacer la clé enregistrée") })
                }
            }
            Text(
                "Tavily: https://docs.tavily.com — Exa: https://docs.exa.ai — Vérifiez quotas et confidentialité avant usage.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(
            onClick = { onUpdateSearch(provider, enabled, apiKey.takeIf { it.isNotBlank() }, clearKey) },
            modifier = Modifier.testTag("search_save_button")
        ) { Text("Enregistrer la recherche") }
    }
}

@Composable
fun ComposioSettingsSection(
    settings: StudyAppSettings,
    status: String?,
    onUpdateComposio: (enabled: Boolean, googleSuperEnabled: Boolean, notionEnabled: Boolean, apiKey: String?, clearKey: Boolean) -> Unit,
    onRefreshComposio: () -> Unit,
    composioUserId: String = "",
    onConnectComposio: suspend (toolkit: String) -> String = { error("Connexion Composio indisponible dans cet aperçu.") },
) {
    var enabled by remember(settings.composioEnabled) { mutableStateOf(settings.composioEnabled) }
    var googleSuper by remember(settings.composioGoogleSuperEnabled) { mutableStateOf(settings.composioGoogleSuperEnabled) }
    var notion by remember(settings.composioNotionEnabled) { mutableStateOf(settings.composioNotionEnabled) }
    var apiKey by remember { mutableStateOf("") }
    var clearKey by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var connectStatus by remember { mutableStateOf<String?>(null) }
    val buildKeyPresent = BuildSecrets.composioApiKey.isNotBlank()

    fun accountHint(account: String): String =
        if (account.isBlank()) "Aucun compte détecté — touchez « Rafraîchir » après connexion." else "Compte : ${account.take(16)}…"

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
        Text("Connecteurs (Composio)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Expérimental, désactivé par défaut. Light peut découvrir puis exécuter des outils Composio pour deux connecteurs : Google Super (Calendar, Drive, Gmail, Docs…) et Notion. La clé Composio est fournie par Light (intégrée au build) ; sinon elle est chiffrée sur l'appareil, jamais journalisée. Connectez vos comptes via les boutons OAuth ci-dessous (redirection), puis touchez « Rafraîchir les connexions ». Chaque exécution d'outil par l'assistant exige votre confirmation explicite.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Identifiant de connexion (user_id)", style = MaterialTheme.typography.labelLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Text(
                    text = composioUserId.ifBlank { "Généré à la première connexion…" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("composio_userid_text")
                )
                Text(
                    "Dans le dashboard Composio, créez vos connexions avec cet identifiant comme entity id, sinon « Rafraîchir les connexions » ne renverra rien.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { if (composioUserId.isNotBlank()) clipboard.setText(AnnotatedString(composioUserId)) },
                enabled = composioUserId.isNotBlank(),
                modifier = Modifier.testTag("composio_userid_copy")
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copier l'identifiant")
            }
        }
        if (buildKeyPresent) {
            Text(
                "Clé fournie par Light (intégrée au build). Aucune saisie nécessaire.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("composio_apikey_provided")
            )
        } else {
            OutlinedTextField(
                value = apiKey, onValueChange = { apiKey = it; if (it.isNotBlank()) clearKey = false },
                label = { Text("Clé API Composio") },
                placeholder = { Text("collez votre clé Composio") },
                supportingText = { Text("Chiffrée via Android Keystore. Jamais journalisée.") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true, modifier = Modifier.fillMaxWidth().testTag("composio_apikey_input")
            )
            FilterChip(selected = clearKey, onClick = { clearKey = !clearKey; if (clearKey) apiKey = "" }, label = { Text("Effacer la clé enregistrée") }, modifier = Modifier.testTag("composio_clear_key"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    scope.launch {
                        connectStatus = "Ouverture de Composio…"
                        runCatching { onConnectComposio("googlesuper") }
                            .onSuccess { url ->
                                runCatching { uriHandler.openUri(url) }
                                connectStatus = "Autorisez l'accès dans le navigateur, puis revenez et touchez « Rafraîchir les connexions »."
                            }
                            .onFailure { e -> connectStatus = e.message ?: "Connexion Google impossible." }
                    }
                },
                modifier = Modifier.testTag("composio_connect_googlesuper")
            ) { Text("Connecter Google (OAuth)") }
            TextButton(
                onClick = {
                    scope.launch {
                        connectStatus = "Ouverture de Composio…"
                        runCatching { onConnectComposio("notion") }
                            .onSuccess { url ->
                                runCatching { uriHandler.openUri(url) }
                                connectStatus = "Autorisez l'accès dans le navigateur, puis revenez et touchez « Rafraîchir les connexions »."
                            }
                            .onFailure { e -> connectStatus = e.message ?: "Connexion Notion impossible." }
                    }
                },
                modifier = Modifier.testTag("composio_connect_notion")
            ) { Text("Connecter Notion (OAuth)") }
        }
        connectStatus?.let { hint ->
            Text(hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("composio_connect_status"))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Activer les connecteurs Composio", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(checked = enabled, onCheckedChange = { enabled = it }, modifier = Modifier.testTag("composio_enabled_switch"))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Google Super", style = MaterialTheme.typography.bodyMedium)
                Text(accountHint(settings.composioGoogleSuperAccount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = googleSuper, onCheckedChange = { googleSuper = it }, modifier = Modifier.testTag("composio_googlesuper_switch"))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Notion", style = MaterialTheme.typography.bodyMedium)
                Text(accountHint(settings.composioNotionAccount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = notion, onCheckedChange = { notion = it }, modifier = Modifier.testTag("composio_notion_switch"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onRefreshComposio, modifier = Modifier.testTag("composio_refresh_button")) { Text("Rafraîchir les connexions") }
            TextButton(onClick = { runCatching { uriHandler.openUri("https://app.composio.dev") } }) { Text("Tableau de bord") }
        }
        if (!status.isNullOrBlank()) {
            Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("composio_status"))
        }
        Text(
            "Les identifiants de compte sont stockés localement (DataStore). Light n'appelle Composio qu'après votre action ; aucune requête n'est faite sans votre confirmation dans l'agent.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(
            onClick = { onUpdateComposio(enabled, googleSuper, notion, apiKey.takeIf { it.isNotBlank() }, clearKey) },
            modifier = Modifier.testTag("composio_save_button")
        ) { Text("Enregistrer les connecteurs") }
    }
}

@Composable
fun GroundingSettingsSection(
    settings: StudyAppSettings,
    onUpdateGrounding: (Boolean) -> Unit
) {
    var enabled by remember(settings.agentGroundingEnabled) { mutableStateOf(settings.agentGroundingEnabled) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
        Text("Grounding Google (Firebase)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Expérimental, désactivé par défaut. Le modèle Gemini appuie ses réponses sur Google Search, côté fournisseur. Nécessite que le grounding soit disponible pour votre projet Firebase (quota et conditions Gemini). Selon le modèle, la combinaison avec les outils Light peut être refusée par l'API — auquel cas les messages de l'agent afficheront l'erreur correspondante.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Activer le grounding Google", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(checked = enabled, onCheckedChange = { enabled = it; onUpdateGrounding(it) }, modifier = Modifier.testTag("agent_grounding_switch"))
        }
    }
}

@Composable
fun KoogResearchSettingsSection(
    settings: StudyAppSettings,
    onUpdateKoogResearch: (Boolean) -> Unit
) {
    var enabled by remember(settings.agentKoogResearchEnabled) { mutableStateOf(settings.agentKoogResearchEnabled) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
        Text("Moteur Koog (recherche approfondie)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Expérimental, désactivé par défaut. Pour les tours « Recherche approfondie » sur un fournisseur compatible OpenAI, exécute la boucle d'outils avec Koog et compresse automatiquement l'historique long (résumé TL;DR) pour préserver le contexte. Non vérifié avec votre fournisseur : si les réponses se dégradent, désactivez — le moteur par défaut reste disponible sans ce réglage.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Exécuter la recherche via Koog", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(checked = enabled, onCheckedChange = { enabled = it; onUpdateKoogResearch(it) }, modifier = Modifier.testTag("agent_koog_research_switch"))
        }
    }
}

@Composable
fun ImageSettingsSection(
    settings: StudyAppSettings,
    onUpdateImage: (provider: String, enabled: Boolean, size: String, apiKey: String?, clearKey: Boolean) -> Unit
) {
    var provider by remember(settings.imageProvider, settings.imageEnabled) { mutableStateOf(settings.imageProvider) }
    var enabled by remember(settings.imageEnabled) { mutableStateOf(settings.imageEnabled) }
    var size by remember(settings.imageSize) { mutableStateOf(settings.imageSize) }
    var apiKey by remember { mutableStateOf("") }
    var clearKey by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
        Text("Génération d'images", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Désactivée par défaut. Fournisseurs vérifiables: OpenAI (https://platform.openai.com/docs/guides/images) et OpenRouter. Agnes (apihub.agnes-ai.com) non intégré — identité en attente de source primaire. Les images sont enregistrées dans la bibliothèque, dossier au choix.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = provider == "none", onClick = { provider = "none" }, label = { Text("Désactivée") }, modifier = Modifier.testTag("image_provider_none"))
            FilterChip(selected = provider == "openai", onClick = { provider = "openai" }, label = { Text("OpenAI") }, modifier = Modifier.testTag("image_provider_openai"))
            FilterChip(selected = provider == "openrouter", onClick = { provider = "openrouter" }, label = { Text("OpenRouter") }, modifier = Modifier.testTag("image_provider_openrouter"))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Activer la génération", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(checked = enabled, onCheckedChange = { enabled = it }, modifier = Modifier.testTag("image_enabled_switch"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("512x512", "1024x1024", "1024x1792").forEach { s ->
                FilterChip(selected = size == s, onClick = { size = s }, label = { Text(s) })
            }
        }
        if (provider != "none") {
            val buildKeyPresent = BuildSecrets.imageKey(provider).isNotBlank()
            if (buildKeyPresent) {
                Text(
                    "Clé fournie par Light (intégrée au build). Aucune saisie nécessaire.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("image_apikey_provided")
                )
            } else {
                OutlinedTextField(
                    value = apiKey, onValueChange = { apiKey = it; if (it.isNotBlank()) clearKey = false },
                    label = { Text(if (provider == settings.imageProvider) "Nouvelle clé API (optionnel)" else "Clé API $provider") },
                    placeholder = { Text("Saisir la clé API") },
                    supportingText = { Text("Chiffrée via Android Keystore. Jamais journalisée.") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true, modifier = Modifier.fillMaxWidth().testTag("image_apikey_input")
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = clearKey, onClick = { clearKey = !clearKey; if (clearKey) apiKey = "" }, label = { Text("Effacer la clé enregistrée") })
                }
            }
        }
        TextButton(
            onClick = { onUpdateImage(provider, enabled, size, apiKey.takeIf { it.isNotBlank() }, clearKey) },
            modifier = Modifier.testTag("image_save_button")
        ) { Text("Enregistrer les images") }
    }
}
