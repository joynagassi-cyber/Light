package com.example.data.preferences

import com.example.BuildConfig

/**
 * Clés API fournies par Light au moment du build.
 *
 * Les valeurs sont injectées depuis les variables d'environnement définies dans la CI
 * (GitHub Secrets, voir `.github/workflows/android.yml` et `release.yml` et
 * `docs/AUDIT_CLES_API.md`). Chaîne vide = secret absent : dans ce cas Light retombe sur
 * la saisie utilisateur (chiffrement Android Keystore) — utile en développement local.
 *
 * NB sécurité : ces clés sont compilées dans le binaire. Elles doivent être des clés
 * destinées à être embarquées (quotas bornés côté fournisseur) — jamais la seule
 * protection d'un compte de production. La voie « serveur » reste le proxy
 * (non implémenté) : voir docs/AUDIT_CLES_API.md.
 */
internal object BuildSecrets {
    private fun v(value: String?): String = value.orEmpty().trim()

    val composioApiKey: String get() = v(BuildConfig.LIGHT_COMPOSIO_API_KEY)
    val doclingToken: String get() = v(BuildConfig.LIGHT_DOCLING_TOKEN)

    fun agentKey(providerId: String?): String = v(when (providerId) {
        "agnes_ai" -> BuildConfig.LIGHT_AGENT_KEY_AGNES
        "openai" -> BuildConfig.LIGHT_AGENT_KEY_OPENAI
        "anthropic" -> BuildConfig.LIGHT_AGENT_KEY_ANTHROPIC
        "openrouter" -> BuildConfig.LIGHT_AGENT_KEY_OPENROUTER
        "groq" -> BuildConfig.LIGHT_AGENT_KEY_GROQ
        else -> ""
    })

    fun searchKey(providerId: String?): String = v(when (providerId?.lowercase()) {
        "tavily" -> BuildConfig.LIGHT_SEARCH_KEY_TAVILY
        "exa" -> BuildConfig.LIGHT_SEARCH_KEY_EXA
        else -> ""
    })

    fun imageKey(providerId: String?): String = v(when (providerId?.lowercase()) {
        "openai" -> BuildConfig.LIGHT_IMAGE_KEY_OPENAI
        "openrouter" -> BuildConfig.LIGHT_IMAGE_KEY_OPENROUTER
        else -> ""
    })
}
