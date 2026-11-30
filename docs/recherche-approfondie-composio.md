# Recherche approfondie & connecteurs (Light Agent)

Statut : **implémenté, non vérifié sur appareil**. État au 2026-11-28 (branche `arena/90fa31ef-light`).

## Recherche approfondie (skill + outils)

Le skill intégré **« Recherche approfondie »** (`light:deep_research`, chat agent → sélecteur de méthodes) mène le modèle à travers : reformulation de l'objectif → plan de 3 à 6 sous-questions → recherche outillée → croisement des sources → synthèse avec URLs et limites explicites.

Outils déclarés dans `AgentToolContract` (communs aux deux chemins, Firebase AI et compatible OpenAI) :

| Outil | Capacité | Confirmation | Description |
| --- | --- | --- | --- |
| `web_search` | `web_search` (opt-in) | Non | Recherche bornée via le fournisseur activé (Tavily ou Exa) dans Réglages → Recherche & Images. Requiert la recherche activée + clé locale. Renvoie titre, URL, extrait. |
| `fetch_page` | `web_search` (opt-in) | Non | Lecture https de pages publiques. Garde-fous : https uniquement, hôte non privé (y compris après redirection), 512 Ko max lus, extrait 3 500 caractères, HTML→texte, aucune authentification. |
| `academic_search` | `academic_search` (opt-in) | Non | arXiv (API ouverte, sans compte) : titre, auteurs, année, lien `arxiv.org/abs/…`. Parseur Atom anti-XXE, 512 Ko max. |

Nouveautés de réglage (Réglages → Recherche & Images), **expérimental et off par défaut** :

- **Grounding Google (Firebase)** — `agent_grounding_enabled`. Le modèle Gemini reçoit `Tool.googleSearch()` en plus des déclarations de fonctions. Nécessite l'activation du grounding côté projet Firebase ; selon le modèle, l'API peut refuser la combinaison (l'erreur remonte dans le chat). Non vérifié.
- **Moteur Koog (recherche approfondie)** — `agent_koog_research_enabled`. Pour les fournisseurs compatibles OpenAI uniquement : exécute la boucle d'outils via Koog avec compression d'historique (`FromLastNMessages(12)`, déclenchement > 20 messages, via `nodeLLMCompressHistory`, inspiré de `singleRunStrategyWithHistoryCompression` d'agents-core 1.3.0) et 24 itérations max. Non vérifié avec le fournisseur de l'utilisateur.
- Timeout dédié **240 s** pour les tours `light:deep_research` (60 s sinon).

Le moteur par défaut (`sendOpenAiCompatible`/`sendFirebase`) n'est pas compressé ; la compression n'existe que sur le chemin Koog expérimental.

## Connecteurs Composio (Google Super, Notion)

**Expérimental, off par défaut.** Light peut découvrir puis exécuter des outils [Composio](https://composio.dev) v3.1 (`https://backend.composio.dev/api/v3.1`), limités à deux toolkits (préfixes de slug autorisés) :

- **Google Super** (`googlesuper`, slugs `GOOGLESUPER_*`)
- **Notion** (`notion`, slugs `NOTION_*`)

Outils agent (capacité **`use_composio`**, off par défaut) :

| Outil | Confirmation | Description |
| --- | --- | --- |
| `composio_search_tools` | Non | Découverte via le méta-outil `COMPOSIO_SEARCH_TOOLS` (même endpoint d'exécution). Aucun effet de bord. |
| `composio_execute` | **Oui, toujours** | `toolSlug` (validé `^[A-Z0-9_]{3,80}$`) + `argumentsJson` (objet JSON validé côté contrat et exécuteur). Carte de validation ; marquée **destructive** si le slug contient `DELETE/REMOVE/ARCHIVE/TRASH/SEND/REVOKE`. Tout autre préfixe de slug est refusé. Requiert le toolkit correspondant activé. |

Réglages (onglet **« Connecteurs (Composio) »**) : aucune clé saisie par l'utilisateur — la clé Composio vit dans l'Edge Function Supabase `composio-proxy` (projet Lumina-project) ; l'app envoie le jeton Firebase ID, la passerelle dérive le `user_id` Composio du `sub`. Master switch, un toggle par toolkit, boutons OAuth Connect Links, « Rafraîchir les connexions » (via la passerelle, `statuses=ACTIVE`), bouton vers `app.composio.dev`.

## Limites connues / non vérifié

- Composio : **forme exacte des réponses non vérifiée** avec un compte réel (enveloppe d'exécution, liste des comptes) — parsing défensif + charges brutes bornées pour diagnostic. Les slugs cités sont ceux documentés publiquement (2026-11-28). Le bouton « Rafraîchir » valide la clé + la liste des comptes ; le premier `composio_execute` réel est à faire par l'utilisateur.
- Grounding Google : disponibilité/quota Firebase non confirmés ; combinaison avec les outils de fonction dépend du modèle.
- arXiv via `academic_search` est un appel Sortie→Entrée : la pertinence dépend de l'API arXiv (`all:` + tri par pertinence). Pas de clé requise.
- `fetch_page` n'exécute pas JavaScript et ne lit pas les PDF (type de contenu restreint textuel).
- `compactPlainTextMessages` (chemin Koog) n'élimine pas les blocs ```` ```a2ui ```` ; les tours de recherche évitent naturellement l'A2UI.
- Aucune fusion sur `main` sans instruction explicite ; la CI (`Light Android CI`) est le seul canal de vérification compilable.
