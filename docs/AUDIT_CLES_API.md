# Audit — fonctionnalités nécessitant une clé API (mis à jour 2026-11-30)

Demande : **Light doit fournir ses propres clés API** ; l'utilisateur ne doit rien configurer.
Solution retenue : injection **au build** via les variables d'environnement alimentées par
**GitHub Secrets** (CI) pour les clés LLM/recherche/image ; la **clé Composio est côté
serveur** dans une **Supabase Edge Function** (`composio-proxy`, déployée sur le projet
« Lumina-project ») — elle n'existe nulle part dans l'APK. Fallback saisie utilisateur
chiffrée (Keystore) pour les autres clés si le secret est absent — utile en dev local.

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

**Clés côté serveur (Supabase, projet Lumina-project — PAS dans GitHub) :**

| Secret Supabase | Usage |
| --- | --- |
| `COMPOSIO_API_KEY` | Clé Composio détenue par la passerelle `composio-proxy` — **jamais dans l'app** |
| `FIREBASE_PROJECT_ID` | `gen-lang-client-0206081112` — vérifié dans le JWT Firebase de chaque appel |

L'URL publique de la fonction (`https://hhgovvrnalibhgpakswi.supabase.co/functions/v1/composio-proxy`)
n'est pas un secret ; l'autorisation vient du jeton Firebase de l'utilisateur.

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

### 4. Connecteurs Composio (`ComposioClient` → passerelle Supabase, agent + réglages)
- Aucun secret Composio ne vit dans l'app : toutes les requêtes passent par l'**Edge Function
  `composio-proxy`** (code versionné dans `supabase/functions/composio-proxy/index.ts`,
  déployée avec `verify_jwt = false`). La passerelle vérifie le **jeton Firebase ID** de
  l'appelant (signature via JWKS Google, `aud` = `gen-lang-client-0206081112`, `iss` =
  `https://securetoken.google.com/<project>`) puis dérive le **`user_id` Composio du `sub`** —
  un appelant ne peut agir que sur ses propres connexions.
- **OAuth pour lier Google Super / Notion** : boutons dans Réglages → Connecteurs (Composio).
  - L'app appelle la passerelle (`action: "connectLink"`), qui cherche l'auth config
    (`GET /auth_configs?toolkit_slug=…`) puis crée le **Connect Link** (`POST
    /connected_accounts/link`) et renvoie l'URL de redirection, ouverte dans le navigateur ;
    Composio redirige vers **`light://composio/oauth-return`** ; MainActivity intercepte ce
    deep link (intent-filter dédié), rouvre les Réglages et appelle « Rafraîchir les connexions »
    automatiquement.
  - Le `callbackUrl` est validé côté serveur (schéma `light://` obligatoire).
  - **Le toolkit doit avoir une auth config dans le projet Composio** (managed auth Composio ou
    identifiants OAuth Google/Notion enregistrés dans le dashboard). Sinon, message explicite.
  - **Non vérifié de bout en bout** (aucune exécution réelle avec un compte Composio/Google/Notion).
- Exécution d'outil restreinte côté serveur à `NOTION_*` et `GOOGLESUPER_*` (+ `COMPOSIO_SEARCH_TOOLS`
  pour la découverte) ; les identifiants de compte (`connectedAccountId`) sont mémorisés localement
  (DataStore) comme avant.
- Ancien flux « saisie utilisateur » supprimé : plus de champ clé Composio dans les réglages,
  plus de clé dans BuildConfig.

### 5. Firebase (`google-services.json`)
- Injecté au build via `GOOGLE_SERVICES_JSON` (release signée uniquement ; la CI compile en mode
  local sans Firebase). Non listé comme secret agent — voir `docs/CI_CD_SECRETS_GUIDE_FR.md`.

### 6. Docling (extraction avancée)
- `LIGHT_DOCLING_TOKEN` exposé pour complétude ; **aucun consommateur actuel** dans l'app.

## Où les clés sont utilisées dans le code

- `BuildSecrets.kt` — lecture `BuildConfig` (source de vérité « build »).
- `app/build.gradle.kts` — `buildConfigField(...)` depuis l'environnement.
- `StudyViewModel.kt` — `resolveAgentKey / resolveSearchKey / resolveImageKey / resolveDoclingToken` ; bascule automatiquement build → utilisateur. Les appels Composio passent par `composioIdTokenProvider` (jeton Firebase fourni par MainActivity).
- UI (`SearchAndImageSettings.kt`, `AgentSettingsDialog.kt`) : affiche « Clé fournie par Light (intégrée au build). Aucune saisie nécessaire. » et masque le champ quand la clé build est présente (testTags `search_apikey_provided`, `image_apikey_provided`, `agent_apikey_provided`). La section Composio n'a plus de champ clé (`composio_server_managed`).

## Vérifier / faire tourner la CI avec les clés

1. Créer les secrets ci-dessus.
2. Pousser / ouvrir une PR : la CI (`.github/workflows/android.yml`) injecte les valeurs dans
   `BuildConfig` pendant `./gradlew :app:assembleDebug :app:assembleRelease :app:testDebugUnitTest`.
   Les tests Robolectric n'appellent aucun réseau — les clés ne sont utilisées que dans le code
   livré.
3. Release signée : `docs/CI_CD_SECRETS_GUIDE_FR.md` (environnement `android-release`).

## Reste à faire

- Définir le secret Supabase `COMPOSIO_API_KEY` (dashboard → Edge Functions → Secrets, ou support
  Arena) : sans lui, la passerelle répond `500 COMPOSIO_API_KEY n'est pas configuré`.
- Vérifier le flux OAuth de bout en bout avec un vrai compte Composio + auth configs
  (`googlesuper`, `notion`) et un jeton Firebase réel.
- Supprimer le code Docling ou lui donner un vrai consommateur.
