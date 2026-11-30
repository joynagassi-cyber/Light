# Audit — fonctionnalités nécessitant une clé API (2026-11-30)

Demande : **Light doit fournir ses propres clés API** ; l'utilisateur ne doit rien configurer.
Solution retenue : injection **au build** via les variables d'environnement alimentées par
**GitHub Secrets** (CI) ; fallback = saisie utilisateur chiffrée (Keystore) si le secret est
absent — utile en développement local uniquement.

> **Avertissement honnête (à lire avant de déployer) :** une clé injectée au build est
> embarquée dans l'APK/AAB et **extractible** par quiconque désassemble le binaire. C'est le
> choix explicite de ce cycle (« soit GitHub Secrets au build »), la voie « la clé ne quitte
> jamais nos serveurs » exigeant un proxy (backend/serverless) qui n'existe pas dans ce dépôt.
> Pour limiter l'impact : utilisez des clés avec **quotas/plafonds bornés** chez chaque
> fournisseur, des clés dédiées à Light (rotatives), et surveillez la consommation (Agent usage
> intégré à l'écran d'utilisation). Firebase reste protégé par App Check côté client.

## Secrets GitHub à créer

Réglages → Secrets and variables → Actions (repo `joynagassi-cyber/Light`) — ou dans
l'environnement `android-release` pour la release signée :

| Secret | Injecté dans | Utilisé par |
| --- | --- | --- |
| `LIGHT_AGENT_KEY_AGNES` | `BuildConfig.LIGHT_AGENT_KEY_AGNES` | Light Agent (fournisseur par défaut « Agnes AI ») + catalogue de modèles |
| `LIGHT_AGENT_KEY_OPENAI` | `BuildConfig.LIGHT_AGENT_KEY_OPENAI` | Agent si OpenAI sélectionné ; plan IA si OpenAI ; catalogue |
| `LIGHT_AGENT_KEY_ANTHROPIC` | `BuildConfig.LIGHT_AGENT_KEY_ANTHROPIC` | Agent si Anthropic sélectionné ; catalogue |
| `LIGHT_AGENT_KEY_OPENROUTER` | `BuildConfig.LIGHT_AGENT_KEY_OPENROUTER` | Agent si OpenRouter sélectionné ; catalogue |
| `LIGHT_AGENT_KEY_GROQ` | `BuildConfig.LIGHT_AGENT_KEY_GROQ` | Agent si Groq sélectionné ; catalogue |
| `LIGHT_SEARCH_KEY_TAVILY` | `BuildConfig.LIGHT_SEARCH_KEY_TAVILY` | Outil `web_search` de l'agent (Tavily) |
| `LIGHT_SEARCH_KEY_EXA` | `BuildConfig.LIGHT_SEARCH_KEY_EXA` | Outil `web_search` de l'agent (Exa) |
| `LIGHT_IMAGE_KEY_OPENAI` | `BuildConfig.LIGHT_IMAGE_KEY_OPENAI` | Génération d'images (OpenAI) |
| `LIGHT_IMAGE_KEY_OPENROUTER` | `BuildConfig.LIGHT_IMAGE_KEY_OPENROUTER` | Génération d'images (OpenRouter) |
| `LIGHT_DOCLING_TOKEN` | `BuildConfig.LIGHT_DOCLING_TOKEN` | Token Docling (extraction PDF avancée — optionnel, **aucun consommateur dans l'UI actuellement** ; le token restait déjà inutilisé dans le code) |
| `LIGHT_COMPOSIO_API_KEY` | `BuildConfig.LIGHT_COMPOSIO_API_KEY` | Connecteurs Composio (Google Super / Notion) — agent + OAuth |

Si un secret est absent, la variable vaut `""` et **l'intégralité de l'existant continue de
fonctionner comme avant** (l'utilisateur saisit sa clé dans Réglages, chiffrée via Android
Keystore). Rien ne casse tant que les secrets ne sont pas créés.

## Inventaire complet des fonctionnalités à clé API

### 1. Light Agent — fournisseurs LLM (`AgentSettingsDialog`, `KoogAgentEngine`, `AiAgentRepository`, `AgentModelCatalogRepository`)
- **Agnes AI** (`agnes_ai`, défaut), **OpenAI**, **Anthropic**, **OpenRouter**, **Groq**, **Custom** : clé par fournisseur, lue (ordre) via `BuildSecrets.agentKey(provider)` puis `readAgentApiKey(provider)`.
- **Firebase · Gemini** (`FIREBASE`) : **aucune clé utilisateur** — passe par Firebase AI Logic (`google-services.json`, déjà injecté en release via `GOOGLE_SERVICES_JSON`) + App Check.
- **Outils** : le même provider configuré (pipeline Firebase ou pipeline HTTP OpenAI-compatible via Koog).
- Clé « Custom / Autre API compatible » : pas de secret fourni volontairement (endpoint de l'utilisateur).
- Grounding Google (agent) : utilise Firebase AI Logic — pas de clé séparée.

### 2. Recherche web de l'agent (`SearchRepository`, outil `web_search`)
- Tavily (`https://api.tavily.com/search`) ou Exa (`https://api.exa.ai/search`) — `BuildSecrets.searchKey(provider)` puis `readSearchApiKey(provider)`.
- Désactivée par défaut (opt-in + provider sélectionné dans Réglages → Recherche & Images).

### 3. Génération d'images (`ImageGenerationRepository`)
- OpenAI (`/v1/images/generations`) ou OpenRouter — `BuildSecrets.imageKey(provider)` puis `readImageApiKey(provider)`.
- Désactivée par défaut.

### 4. Connecteurs Composio (`ComposioClient`, agent + réglages)
- Clé `LIGHT_COMPOSIO_API_KEY` (notre compte Composio) — l'utilisateur n'a **rien à créer**.
- **OAuth pour lier Google Super / Notion** : boutons dans Réglages → Connecteurs (Composio).
  - Le flux utilise les **Connect Links** Composio : `GET /auth_configs?toolkit_slug=…` pour trouver
    l'auth config, puis `POST /connected_accounts/link` → URL de redirection ouverte dans le
    navigateur ; Composio redirige vers **`light://composio/oauth-return`** ; MainActivity
    intercepte ce deep link (intent-filter dédié), rouvre les Réglages et appelle
    « Rafraîchir les connexions » automatiquement.
  - **Le toolkit doit avoir une auth config dans le projet Composio** (mode « managed auth »
    Composio ou identifiants OAuth Google/Notion fournis et enregistrés dans le dashboard). Si
    aucune auth config n'existe, l'app affiche un message explicite (pas de crash) ; créer la
    config côté dashboard Composio → Auth Configs → googlesuper / notion.
  - **Non vérifié de bout en bout** (aucune exécution réelle avec un compte Composio/Google/Notion).
- `user_id` envoyé à Composio : UUID généré localement (`composio_user_id`, DataStore), affiché
  et copiable dans Réglages → Connecteurs (nécessaire uniquement côté dashboard).

### 5. Firebase (`google-services.json`)
- Injecté au build via `GOOGLE_SERVICES_JSON` (release signée uniquement ; la CI compile en mode
  local sans Firebase). Non listé comme secret agent — voir `docs/CI_CD_SECRETS_GUIDE_FR.md`.

### 6. Docling (extraction avancée)
- `LIGHT_DOCLING_TOKEN` exposé pour complétude ; **aucun consommateur actuel** dans l'app.

## Où les clés sont utilisées dans le code

- `BuildSecrets.kt` — lecture `BuildConfig` (source de vérité « build »).
- `app/build.gradle.kts` — `buildConfigField(...)` depuis l'environnement.
- `StudyViewModel.kt` — `resolveAgentKey / resolveSearchKey / resolveImageKey / resolveDoclingToken / resolveComposioApiKey` ; bascule automatiquement build → utilisateur.
- UI (`SearchAndImageSettings.kt`, `AgentSettingsDialog.kt`) : affiche « Clé fournie par Light (intégrée au build). Aucune saisie nécessaire. » et masque le champ quand la clé build est présente (testTags `search_apikey_provided`, `image_apikey_provided`, `composio_apikey_provided`, `agent_apikey_provided`).

## Vérifier / faire tourner la CI avec les clés

1. Créer les secrets ci-dessus.
2. Pousser / ouvrir une PR : la CI (`.github/workflows/android.yml`) injecte les valeurs dans
   `BuildConfig` pendant `./gradlew :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest`.
   Les tests Robolectric n'appellent aucun réseau — les clés ne sont utilisées que dans le code
   livré.
3. Release signée : `docs/CI_CD_SECRETS_GUIDE_FR.md` (environnement `android-release`).

## Reste à faire (hors de ce PR)

- Proxy serveur (serverless Vercel/Supabase Edge Function) pour que la clé Composio ne soit jamais
  dans le binaire — le dépôt Vercel est connectable à cette conversation si souhaité.
- Vérifier le flux OAuth de bout en bout avec un vrai compte Composio + auth configs.
- Supprimer le code Docling ou lui donner un vrai consommateur.
