package com.example.data.repository

import ai.koog.agents.core.agent.AIAgent
import ai.koog.agents.core.agent.config.AIAgentConfig
import ai.koog.agents.core.dsl.builder.node
import ai.koog.agents.core.dsl.builder.strategy
import ai.koog.agents.core.dsl.extension.HistoryCompressionStrategy
import ai.koog.agents.core.dsl.extension.ReceivedToolResults
import ai.koog.agents.core.dsl.extension.nodeExecuteTools
import ai.koog.agents.core.dsl.extension.nodeLLMCompressHistory
import ai.koog.agents.core.dsl.extension.nodeLLMRequestStreaming
import ai.koog.agents.core.dsl.extension.nodeLLMSendToolResultsStreaming
import ai.koog.agents.core.dsl.extension.onTextMessage
import ai.koog.agents.core.dsl.extension.onToolCalls
import ai.koog.agents.core.tools.ToolRegistry
import ai.koog.agents.core.tools.annotations.LLMDescription
import ai.koog.agents.core.tools.annotations.Tool
import ai.koog.agents.core.tools.reflect.ToolSet
import ai.koog.agents.core.tools.reflect.asTools
import ai.koog.agents.features.eventHandler.feature.handleEvents
import ai.koog.http.client.KoogHttpClient
import ai.koog.http.client.ktor.KtorKoogHttpClient
import ai.koog.prompt.dsl.prompt
import ai.koog.prompt.executor.clients.openai.OpenAIClientSettings
import ai.koog.prompt.executor.clients.openai.OpenAILLMClient
import ai.koog.prompt.executor.llms.MultiLLMPromptExecutor
import ai.koog.prompt.llm.LLMCapability
import ai.koog.prompt.llm.LLMProvider
import ai.koog.prompt.llm.LLModel
import ai.koog.prompt.message.Message
import ai.koog.prompt.streaming.StreamFrame
import ai.koog.prompt.streaming.toMessageResponse
import com.example.data.model.AgentSkillCatalog
import com.example.data.preferences.StudyAppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * One shared Ktor-backed HTTP client per (baseUrl, headers) pair.
 *
 * Koog creates a `KoogHttpClient` through a [KoogHttpClient.Factory] every time an
 * `OpenAILLMClient` is built. Building a fresh Ktor client per chat turn would lose
 * connection pooling and pay a TLS handshake every message, so we cache by the exact
 * configuration that is baked into the client (base URL + default headers, i.e. the API key).
 */
private object SharedKoogHttpClientFactory : KoogHttpClient.Factory {
    private val delegate = KtorKoogHttpClient.Factory()
    private val clients = LinkedHashMap<String, KoogHttpClient>()

    override fun create(
        clientName: String,
        baseUrl: String,
        headers: Map<String, String>,
        queryParameters: Map<String, String>,
        requestTimeoutMillis: Long,
        connectTimeoutMillis: Long,
        socketTimeoutMillis: Long,
        json: Json,
    ): KoogHttpClient {
        val key = buildString {
            append(baseUrl).append('|')
            append(headers.toSortedMap()).append('|')
            append(queryParameters.toSortedMap())
        }
        synchronized(clients) {
            clients[key]?.let { return it }
            val created = delegate.create(
                clientName = clientName,
                baseUrl = baseUrl,
                headers = headers,
                queryParameters = queryParameters,
                requestTimeoutMillis = requestTimeoutMillis,
                connectTimeoutMillis = connectTimeoutMillis,
                socketTimeoutMillis = socketTimeoutMillis,
                json = json,
            )
            // Bound the cache: clearing also drops the reference to any evicted client.
            // In practice the app only ever uses one provider + key pair at a time.
            if (clients.size >= 4) clients.clear()
            clients[key] = created
            return created
        }
    }
}

/**
 * Tools exposed to the Light agent, implemented on top of the existing [AgentToolContract]
 * validation and approval pipeline ([AiAgentRepository.runObservedTool]).
 *
 * Every Light capability — argument validation, confirmation cards for destructive or
 * state-changing actions, capability switches — is enforced exactly as before; Koog only
 * handles the transport, the tool-call loop and the streaming.
 */
internal class LightKoogTools(
    private val repository: AiAgentRepository,
    private val executor: StudyAgentToolExecutor,
    private val capabilities: Set<String>,
    private val onActivity: (AgentActivity) -> Unit,
    private val executedActions: MutableList<AgentActionLog>,
) : ToolSet {

    private fun args(vararg entries: Pair<String, JsonElement?>): JsonObject =
        JsonObject(LinkedHashMap<String, JsonElement>().apply {
            for ((key, value) in entries) value?.let { put(key, it) }
        })

    private fun text(value: String): JsonElement? =
        value.takeIf { it.isNotBlank() }?.let(::JsonPrimitive)

    private suspend fun delegate(name: String, args: JsonObject): String = try {
        val (result, log) = repository.runObservedTool(name, args, executor, capabilities, onActivity)
        executedActions += log
        result.toString()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val message = e.message ?: "Erreur de l'outil $name."
        executedActions += AgentActionLog(name, "Action échouée : $name", succeeded = false)
        JsonObject(
            mapOf(
                "success" to JsonPrimitive(false),
                "error" to JsonPrimitive(message),
            )
        ).toString()
    }

    @Tool
    @LLMDescription("Consulter le planning (les tâches de l'application Light).")
    suspend fun list_tasks(
        @LLMDescription("Statut demandé : 'all', 'pending', 'completed' ou 'high'. Utiliser 'all' par défaut.")
        filter: String = "all",
        @LLMDescription("Date au format AAAA-MM-JJ, ou chaîne vide pour toutes les dates")
        dateIso: String = "",
    ): String = delegate(
        "list_tasks",
        args("filter" to JsonPrimitive(filter.takeIf { it.isNotBlank() } ?: "all"), "dateIso" to text(dateIso)),
    )

    @Tool
    @LLMDescription("Consulter les matières, projets, habitudes et échéances connus de l'application.")
    suspend fun list_study_data(): String = delegate("list_study_data", args())

    @Tool
    @LLMDescription("Afficher une proposition de plan d'étude à l'utilisateur (aucun effet sur les données). Demander ensuite une confirmation avant de créer quoi que ce soit.")
    suspend fun present_study_plan(
        @LLMDescription("Titre du plan (100 caractères maximum)")
        title: String,
        @LLMDescription("Résumé du plan (500 caractères maximum)")
        summary: String,
        @LLMDescription("De une à huit étapes sous forme de tableau JSON encodé en chaîne. Chaque étape est un objet {\"title\", \"detail\", \"dateIso\", \"estimatedMinutes\", \"priority\"} ; title est obligatoire, priority vaut 'high', 'medium' ou 'low'. Exemple : [{\"title\":\"Réviser le chapitre 3\",\"detail\":\"\",\"dateIso\":\"\",\"estimatedMinutes\":45,\"priority\":\"medium\"}]")
        items: String,
    ): String {
        val itemsElement = runCatching { Json.parseToJsonElement(items) }.getOrElse { JsonPrimitive(items) }
        return delegate(
            "present_study_plan",
            args("title" to text(title), "summary" to text(summary), "items" to itemsElement),
        )
    }

    @Tool
    @LLMDescription("Créer une tâche dans le planning. Demande toujours une confirmation avant exécution.")
    suspend fun create_task(
        @LLMDescription("Titre de la tâche (140 caractères maximum)")
        title: String,
        @LLMDescription("Catégorie de la tâche : 'exam', 'project', 'milestone', 'assignment', 'revision' ou 'reading'")
        category: String,
        @LLMDescription("Priorité : 'high', 'medium' ou 'low'")
        priority: String,
        @LLMDescription("Échéance au format AAAA-MM-JJ")
        dueDateIso: String,
        @LLMDescription("Durée estimée en minutes (5 à 480)")
        estimatedMinutes: Int,
        @LLMDescription("Code du cours (ex. 'GL-307'), ou chaîne vide si aucun")
        courseCode: String = "",
        @LLMDescription("Heure planifiée au format HH:mm, ou chaîne vide")
        scheduledTime: String = "",
        @LLMDescription("Notes libres, ou chaîne vide")
        notes: String = "",
    ): String = delegate(
        "create_task",
        args(
            "title" to text(title), "category" to text(category), "priority" to text(priority),
            "dueDateIso" to text(dueDateIso), "estimatedMinutes" to JsonPrimitive(estimatedMinutes),
            "courseCode" to text(courseCode), "scheduledTime" to text(scheduledTime), "notes" to text(notes),
        ),
    )

    @Tool
    @LLMDescription("Marquer une tâche existante comme terminée. Demande toujours une confirmation avant exécution.")
    suspend fun complete_task(
        @LLMDescription("Titre exact ou mots-clés identifiant la tâche")
        taskQuery: String,
    ): String = delegate("complete_task", args("taskQuery" to text(taskQuery)))

    @Tool
    @LLMDescription("Supprimer définitivement une tâche dont le titre est exact. Demande toujours une confirmation avant exécution.")
    suspend fun delete_task(
        @LLMDescription("Titre exact de la tâche à supprimer")
        taskQuery: String,
    ): String = delegate("delete_task", args("taskQuery" to text(taskQuery)))

    @Tool
    @LLMDescription("Ajouter une matière (cours) au parcours. Demande toujours une confirmation avant exécution.")
    suspend fun add_course(
        @LLMDescription("Code du cours (20 caractères maximum)")
        code: String,
        @LLMDescription("Intitulé de la matière (100 caractères maximum)")
        title: String,
        @LLMDescription("Nom de l'enseignant, ou chaîne vide")
        professor: String = "",
        @LLMDescription("Volume horaire cible (1 à 200 heures), ou -1 si inconnu")
        targetHours: Int = -1,
    ): String = delegate(
        "add_course",
        args(
            "code" to text(code), "title" to text(title), "professor" to text(professor),
            "targetHours" to targetHours.takeIf { it in 1..200 }?.let(::JsonPrimitive),
        ),
    )

    @Tool
    @LLMDescription("Créer un projet dans l'application. Demande toujours une confirmation avant exécution.")
    suspend fun create_project(
        @LLMDescription("Titre du projet (120 caractères maximum)")
        title: String,
        @LLMDescription("Date de début au format AAAA-MM-JJ")
        startDateIso: String,
        @LLMDescription("Date d'échéance au format AAAA-MM-JJ (doit être postérieure au début)")
        dueDateIso: String,
        @LLMDescription("Description du projet, ou chaîne vide")
        description: String = "",
    ): String = delegate(
        "create_project",
        args(
            "title" to text(title), "description" to text(description),
            "startDateIso" to text(startDateIso), "dueDateIso" to text(dueDateIso),
        ),
    )

    @Tool
    @LLMDescription("Changer le dégradé d'arrière-plan de l'application Light. Demande toujours une confirmation avant exécution.")
    suspend fun set_gradient_theme(
        @LLMDescription("Identifiant du dégradé : 'aurore_lavande', 'lagon_boreal', 'menthe_emeraude', 'peche_solaire', 'rose_quartz', 'nebuleuse_douce', 'matcha_azur' ou 'sakura_velours'")
        gradientId: String,
    ): String = delegate("set_gradient_theme", args("gradientId" to text(gradientId)))

    @Tool
    @LLMDescription("Démarrer une session Focus (minuteur de concentration). Demande toujours une confirmation avant exécution.")
    suspend fun start_focus_timer(
        @LLMDescription("Mode : 'pomodoro', 'deep_code', 'short_break' ou 'stopwatch'")
        mode: String,
        @LLMDescription("Intitulé de la session, ou chaîne vide")
        taskTitle: String = "",
    ): String = delegate(
        "start_focus_timer",
        args("mode" to text(mode), "taskTitle" to text(taskTitle)),
    )

    @Tool
    @LLMDescription("Ajouter une habitude à suivre. Demande toujours une confirmation avant exécution.")
    suspend fun create_habit(
        @LLMDescription("Nom de l'habitude (80 caractères maximum)")
        title: String,
        @LLMDescription("Description courte, ou chaîne vide")
        subtitle: String = "",
        @LLMDescription("Catégorie : 'study', 'life', 'health', 'sports' ou 'mindset'")
        category: String = "",
    ): String = delegate(
        "create_habit",
        args("title" to text(title), "subtitle" to text(subtitle), "category" to text(category)),
    )

    @Tool
    @LLMDescription("Rechercher des publications scientifiques sur arXiv (titre, auteurs, année, lien). Sans clé.")
    suspend fun academic_search(
        @LLMDescription("Requête (sujet, mots-clés ou titre)")
        query: String,
        @LLMDescription("Nombre de résultats (1 à 8)")
        maxResults: Int = 5,
    ): String = delegate("academic_search", args("query" to text(query), "maxResults" to JsonPrimitive(maxResults.coerceIn(1, 8))))

    @Tool
    @LLMDescription("Rechercher sur le web via Tavily/Exa (nécessite l'activation dans Réglages et une clé locale). Retourne titre, url et extrait. La réponse cite toujours les sources.")
    suspend fun web_search(
        @LLMDescription("Requête de recherche")
        query: String,
        @LLMDescription("Nombre de résultats (1 à 8)")
        maxResults: Int = 5,
    ): String = delegate("web_search", args("query" to text(query), "maxResults" to JsonPrimitive(maxResults.coerceIn(1, 8))))

    @Tool
    @LLMDescription("Lire le texte d'une page web publique en https (extrait borné à 3500 caractères).")
    suspend fun fetch_page(
        @LLMDescription("URL https:// de la page à lire")
        url: String,
    ): String = delegate("fetch_page", args("url" to text(url)))

    @Tool
    @LLMDescription("Découvrir les outils Composio disponibles (Google Super, Notion) et leurs schémas. Sans effet de bord.")
    suspend fun composio_search_tools(
        @LLMDescription("Ce que vous voulez faire (ex. 'lire une page Notion')")
        query: String,
        @LLMDescription("Sous-ensemble : 'all', 'googlesuper' ou 'notion'")
        toolkit: String = "all",
    ): String = delegate("composio_search_tools", args("query" to text(query), "toolkit" to text(toolkit)))

    @Tool
    @LLMDescription("Exécuter un outil Composio (Google Super, Notion). Demande toujours une confirmation avant exécution.")
    suspend fun composio_execute(
        @LLMDescription("Slug de l'outil (ex. NOTION_SEARCH_NOTION_PAGE)")
        toolSlug: String,
        @LLMDescription("Arguments de l'outil, objet JSON sérialisé")
        argumentsJson: String = "{}",
    ): String = delegate("composio_execute", args(
        "toolSlug" to JsonPrimitive(toolSlug.trim().uppercase().take(80)),
        "argumentsJson" to JsonPrimitive(argumentsJson.ifBlank { "{}" }.take(4000)),
    ))

    @Tool
    @LLMDescription("Ajouter une échéance à la liste. Demande toujours une confirmation avant exécution.")
    suspend fun create_countdown(
        @LLMDescription("Nom de l'échéance (100 caractères maximum)")
        title: String,
        @LLMDescription("Date cible au format AAAA-MM-JJ")
        targetDateIso: String,
        @LLMDescription("Notes libres, ou chaîne vide")
        notes: String = "",
        @LLMDescription("Catégorie : 'exam', 'project', 'milestone' ou 'personal'")
        category: String = "",
    ): String = delegate(
        "create_countdown",
        args("title" to text(title), "notes" to text(notes), "targetDateIso" to text(targetDateIso), "category" to text(category)),
    )

    @Tool
    @LLMDescription("Résumer la progression : tâches terminées vs totales, minutes Focus par matière sur 30 jours, séries d'habitudes. Sans écriture.")
    suspend fun list_progress(): String = delegate("list_progress", args())

    @Tool
    @LLMDescription("Lister les dossiers et documents de la bibliothèque. Sans écriture.")
    suspend fun list_library(): String = delegate("list_library", args())

    @Tool
    @LLMDescription("Ajouter un document texte à la bibliothèque (source : agent). Demande toujours une confirmation avant exécution.")
    suspend fun add_library_item(
        @LLMDescription("Titre du document (120 caractères maximum)")
        title: String,
        @LLMDescription("Contenu texte du document (20 000 caractères maximum)")
        textContent: String,
        @LLMDescription("Catégorie : 'course', 'reading', 'research', 'project' ou 'other', ou chaîne vide")
        category: String = "",
        @LLMDescription("Nom du dossier : associé s'il existe, créé sinon ; racine si chaîne vide")
        folderName: String = "",
    ): String = delegate(
        "add_library_item",
        args("title" to text(title), "textContent" to text(textContent), "category" to text(category), "folderName" to text(folderName)),
    )

    @Tool
    @LLMDescription("Générer une image à partir d'un prompt et l'enregistrer dans la bibliothèque. Consomme des crédits fournisseur. Demande toujours une confirmation avant exécution.")
    suspend fun generate_image(
        @LLMDescription("Description de l'image (1 000 caractères maximum)")
        prompt: String,
    ): String = delegate("generate_image", args("prompt" to text(prompt)))

    @Tool
    @LLMDescription("Classer une tâche dans la matrice Eisenhower (1 = urgent et important, 2 = important non urgent, 3 = urgent non important, 4 = ni urgent ni important). Demande toujours une confirmation avant exécution.")
    suspend fun set_task_quadrant(
        @LLMDescription("Titre exact ou mots-clés identifiant la tâche")
        taskQuery: String,
        @LLMDescription("Quadrant : 1, 2, 3 ou 4")
        quadrant: Int,
    ): String = delegate("set_task_quadrant", args("taskQuery" to text(taskQuery), "quadrant" to JsonPrimitive(quadrant)))

    @Tool
    @LLMDescription("Modifier une tâche existante. Au moins un champ modifiable est requis. Demande toujours une confirmation avant exécution.")
    suspend fun update_task(
        @LLMDescription("Titre exact ou mots-clés identifiant la tâche")
        taskQuery: String,
        @LLMDescription("Nouvelle échéance au format AAAA-MM-JJ, ou chaîne vide pour ne pas changer")
        dueDateIso: String = "",
        @LLMDescription("Nouvelle priorité : 'high', 'medium' ou 'low', ou chaîne vide pour ne pas changer")
        priority: String = "",
        @LLMDescription("Nouvelles notes (remplace les existantes), ou chaîne vide pour ne pas changer")
        notes: String = "",
        @LLMDescription("Nouvelle heure au format HH:mm, ou chaîne vide pour ne pas changer")
        scheduledTime: String = "",
        @LLMDescription("Nouvelle durée en minutes (5 à 480), ou -1 pour ne pas changer")
        estimatedMinutes: Int = -1,
    ): String = delegate(
        "update_task",
        args(
            "taskQuery" to text(taskQuery),
            "dueDateIso" to text(dueDateIso),
            "priority" to text(priority),
            "notes" to if (notes.isEmpty()) null else JsonPrimitive(notes),
            "scheduledTime" to text(scheduledTime),
            "estimatedMinutes" to estimatedMinutes.takeIf { it in 5..480 }?.let(::JsonPrimitive),
        ),
    )

    @Tool
    @LLMDescription("Modifier un projet : description, dates ou statut. Au moins un champ modifiable est requis. Demande toujours une confirmation avant exécution.")
    suspend fun update_project(
        @LLMDescription("Titre exact ou mots-clés identifiant le projet")
        projectQuery: String,
        @LLMDescription("Nouvelle description (remplace l'existante), ou chaîne vide pour ne pas changer")
        description: String = "",
        @LLMDescription("Nouvelle date de début au format AAAA-MM-JJ, ou chaîne vide pour ne pas changer")
        startDateIso: String = "",
        @LLMDescription("Nouvelle échéance au format AAAA-MM-JJ, ou chaîne vide pour ne pas changer")
        dueDateIso: String = "",
        @LLMDescription("Nouveau statut : 'active', 'on_hold' ou 'completed', ou chaîne vide pour ne pas changer")
        status: String = "",
    ): String = delegate(
        "update_project",
        args(
            "projectQuery" to text(projectQuery),
            "description" to if (description.isEmpty()) null else JsonPrimitive(description),
            "startDateIso" to text(startDateIso),
            "dueDateIso" to text(dueDateIso),
            "status" to text(status),
        ),
    )

    @Tool
    @LLMDescription("Marquer un projet comme terminé. Demande toujours une confirmation avant exécution.")
    suspend fun complete_project(
        @LLMDescription("Titre exact ou mots-clés identifiant le projet")
        projectQuery: String,
    ): String = delegate("complete_project", args("projectQuery" to text(projectQuery)))

    @Tool
    @LLMDescription("Supprimer définitivement un projet dont le titre est exact (les tâches liées sont conservées, sans projet). Demande toujours une confirmation avant exécution.")
    suspend fun delete_project(
        @LLMDescription("Titre exact du projet à supprimer")
        projectQuery: String,
    ): String = delegate("delete_project", args("projectQuery" to text(projectQuery)))

    @Tool
    @LLMDescription("Cocher ou décocher une habitude pour une date (aujourd'hui par défaut). Demande toujours une confirmation avant exécution.")
    suspend fun toggle_habit(
        @LLMDescription("Nom exact ou mots-clés identifiant l'habitude")
        habitQuery: String,
        @LLMDescription("Date au format AAAA-MM-JJ, ou chaîne vide pour aujourd'hui")
        dateIso: String = "",
    ): String = delegate("toggle_habit", args("habitQuery" to text(habitQuery), "dateIso" to text(dateIso)))

    @Tool
    @LLMDescription("Supprimer définitivement une habitude dont le nom est exact. Demande toujours une confirmation avant exécution.")
    suspend fun delete_habit(
        @LLMDescription("Nom exact de l'habitude à supprimer")
        habitQuery: String,
    ): String = delegate("delete_habit", args("habitQuery" to text(habitQuery)))

    @Tool
    @LLMDescription("Mettre à jour la moyenne (/20) d'une matière. Demande toujours une confirmation avant exécution.")
    suspend fun update_course_grade(
        @LLMDescription("Code, intitulé ou mots-clés de la matière")
        courseQuery: String,
        @LLMDescription("Nouvelle moyenne entre 0 et 20 (ex. 14.5)")
        grade: String,
    ): String = delegate("update_course_grade", args("courseQuery" to text(courseQuery), "grade" to text(grade)))

    @Tool
    @LLMDescription("Supprimer définitivement une matière dont le code ou l'intitulé est exact (les tâches sont conservées). Demande toujours une confirmation avant exécution.")
    suspend fun delete_course(
        @LLMDescription("Code ou intitulé exact de la matière")
        courseQuery: String,
    ): String = delegate("delete_course", args("courseQuery" to text(courseQuery)))

    @Tool
    @LLMDescription("Supprimer définitivement une échéance dont le nom est exact. Demande toujours une confirmation avant exécution.")
    suspend fun delete_countdown(
        @LLMDescription("Nom exact de l'échéance")
        countdownQuery: String,
    ): String = delegate("delete_countdown", args("countdownQuery" to text(countdownQuery)))

    @Tool
    @LLMDescription("Modifier un document de la bibliothèque (titre, catégorie ou dossier). Au moins un champ modifiable est requis. Demande toujours une confirmation avant exécution.")
    suspend fun update_library_item(
        @LLMDescription("Titre exact ou mots-clés du document")
        itemQuery: String,
        @LLMDescription("Nouveau titre, ou chaîne vide pour ne pas changer")
        title: String = "",
        @LLMDescription("Nouvelle catégorie : 'course', 'reading', 'research', 'project' ou 'other', ou chaîne vide pour ne pas changer")
        category: String = "",
        @LLMDescription("Dossier cible : associé s'il existe, créé sinon ; chaîne vide pour ne pas changer")
        folderName: String = "",
    ): String = delegate(
        "update_library_item",
        args("itemQuery" to text(itemQuery), "title" to text(title), "category" to text(category), "folderName" to text(folderName)),
    )

    @Tool
    @LLMDescription("Supprimer définitivement un document de la bibliothèque (titre exact). Demande toujours une confirmation avant exécution.")
    suspend fun delete_library_item(
        @LLMDescription("Titre exact du document à supprimer")
        itemQuery: String,
    ): String = delegate("delete_library_item", args("itemQuery" to text(itemQuery)))

    @Tool
    @LLMDescription("Lister les profils Focus (titre, sujet, icône, couleur, durée par défaut, minutes accumulées). Sans écriture.")
    suspend fun list_focus_profiles(): String = delegate("list_focus_profiles", args())

    @Tool
    @LLMDescription("Créer un profil Focus (titre et sujet d'apprentissage). Demande toujours une confirmation avant exécution.")
    suspend fun create_focus_profile(
        @LLMDescription("Nom du profil (100 caractères maximum)")
        title: String,
        @LLMDescription("Sujet ou matière travaillée (220 caractères maximum)")
        learningTopic: String,
        @LLMDescription("Clé d'icône du catalogue (ex. 'brain', 'book', 'code'), ou chaîne vide pour l'icône par défaut")
        iconKey: String = "",
        @LLMDescription("Couleur (0 à 15), ou -1 pour la couleur par défaut")
        colorIndex: Int = -1,
        @LLMDescription("Durée par défaut d'une session en minutes (5 à 180), ou -1 pour la durée par défaut")
        defaultMinutes: Int = -1,
    ): String = delegate(
        "create_focus_profile",
        args(
            "title" to text(title), "learningTopic" to text(learningTopic), "iconKey" to text(iconKey),
            "colorIndex" to colorIndex.takeIf { it in 0..15 }?.let(::JsonPrimitive),
            "defaultMinutes" to defaultMinutes.takeIf { it in 5..180 }?.let(::JsonPrimitive),
        ),
    )

    @Tool
    @LLMDescription("Supprimer définitivement un profil Focus dont le titre est exact (les tâches liées sont conservées, sans profil). Demande toujours une confirmation avant exécution.")
    suspend fun delete_focus_profile(
        @LLMDescription("Titre exact du profil à supprimer")
        profileQuery: String,
    ): String = delegate("delete_focus_profile", args("profileQuery" to text(profileQuery)))

    @Tool
    @LLMDescription("Modifier le profil utilisateur. Au moins un champ modifiable est requis ; les champs non fournis restent inchangés. Demande toujours une confirmation avant exécution.")
    suspend fun update_user_profile(
        @LLMDescription("Nom affiché (80 caractères maximum), ou chaîne vide pour ne pas changer")
        displayName: String = "",
        @LLMDescription("Filière ou domaine (80 caractères maximum), ou chaîne vide pour ne pas changer")
        major: String = "",
        @LLMDescription("Objectif de tâches par jour (1 à 50), ou -1 pour ne pas changer")
        dailyGoalTasks: Int = -1,
        @LLMDescription("Genre : 'feminine' ou 'masculine', ou chaîne vide pour ne pas changer")
        gender: String = "",
        @LLMDescription("Métier : 'student', 'entrepreneur', 'self_taught', 'individual' ou 'other', ou chaîne vide pour ne pas changer")
        profession: String = "",
        @LLMDescription("Métier personnalisé quand profession vaut 'other', ou chaîne vide")
        customProfession: String = "",
        @LLMDescription("Année de naissance (1930 à 2020), ou -1 pour ne pas changer")
        birthYear: Int = -1,
        @LLMDescription("Âge (6 à 100), ou -1 pour ne pas changer")
        age: Int = -1,
    ): String = delegate(
        "update_user_profile",
        args(
            "displayName" to text(displayName), "major" to text(major),
            "dailyGoalTasks" to dailyGoalTasks.takeIf { it in 1..50 }?.let(::JsonPrimitive),
            "gender" to text(gender), "profession" to text(profession), "customProfession" to text(customProfession),
            "birthYear" to birthYear.takeIf { it in 1930..2020 }?.let(::JsonPrimitive),
            "age" to age.takeIf { it in 6..100 }?.let(::JsonPrimitive),
        ),
    )

    @Tool
    @LLMDescription("Lire la barre de navigation : ordre des onglets, onglets masqués, icônes et onglets visibles. Sans écriture.")
    suspend fun list_navigation_layout(): String = delegate("list_navigation_layout", args())

    @Tool
    @LLMDescription("Masquer ou afficher un onglet de la navigation ('home' ne peut pas être masqué ; 8 onglets masqués au maximum). Demande toujours une confirmation avant exécution.")
    suspend fun set_navigation_item_visibility(
        @LLMDescription("Onglet : 'planner', 'focus', 'matrix', 'library', 'agent', 'search', 'progress', 'habits', 'countdown', 'projects', 'focus_profiles' ou 'focus_analytics'")
        route: String,
        @LLMDescription("Action : 'show' pour afficher, 'hide' pour masquer")
        action: String,
    ): String = delegate(
        "set_navigation_item_visibility",
        args("route" to text(route), "action" to text(action)),
    )

    @Tool
    @LLMDescription("Déplacer un onglet de la navigation d'un cran vers la gauche ou la droite. Demande toujours une confirmation avant exécution.")
    suspend fun move_navigation_item(
        @LLMDescription("Onglet : 'home', 'planner', 'focus', 'matrix', 'library', 'agent', 'search', 'progress', 'habits', 'countdown', 'projects', 'focus_profiles' ou 'focus_analytics'")
        route: String,
        @LLMDescription("Direction : 'left' ou 'right'")
        direction: String,
    ): String = delegate(
        "move_navigation_item",
        args("route" to text(route), "direction" to text(direction)),
    )

    @Tool
    @LLMDescription("Changer l'icône d'un onglet de la navigation. Demande toujours une confirmation avant exécution.")
    suspend fun set_navigation_item_icon(
        @LLMDescription("Onglet : 'home', 'planner', 'focus', 'matrix', 'library', 'agent', 'search', 'progress', 'habits', 'countdown', 'projects', 'focus_profiles' ou 'focus_analytics'")
        route: String,
        @LLMDescription("Icône : 'bookmark', 'star', 'circle', 'bolt', 'home', 'calendar', 'timer', 'grid', 'book', 'auto_awesome', 'search', 'bar_chart', 'self_improvement', 'event', 'date_range', 'school' ou 'insights'")
        icon: String,
    ): String = delegate(
        "set_navigation_item_icon",
        args("route" to text(route), "icon" to text(icon)),
    )
}


/** Streaming tool-calling loop: each LLM call streams frames to the UI; tool calls are executed sequentially. */
private fun lightStreamingWithToolsStrategy() = strategy<String, String>("light_streaming_loop") {
    val nodeCallLLM by nodeLLMRequestStreaming().transform { it.toList().toMessageResponse() }
    val nodeSendToolResults by nodeLLMSendToolResultsStreaming().transform { it.toList().toMessageResponse() }
    val executeTools by nodeExecuteTools(parallel = false)

    edge(nodeStart forwardTo nodeCallLLM)
    edge(nodeCallLLM forwardTo executeTools onToolCalls { true })
    edge(executeTools forwardTo nodeSendToolResults)
    edge(nodeSendToolResults forwardTo executeTools onToolCalls { true })
    edge(nodeSendToolResults forwardTo nodeFinish onTextMessage { true })
    edge(nodeCallLLM forwardTo nodeFinish onTextMessage { true })
}

/**
 * Variante « recherche approfondie » : mêmes nœuds de streaming, mais l'historique est
 * compressé (TL;DR des messages anciens, jusqu'aux [COMPRESSION_KEEP_LAST] derniers conservés)
 * dès qu'il dépasse [COMPRESSION_TRIGGER_MESSAGES]. Modélisée sur
 * singleRunStrategyWithHistoryCompression (agents-core 1.3.0), en conservant le streaming.
 * La compression ajoute un appel LLM supplémentaire lorsqu'elle se déclenche.
 */
private fun lightStreamingWithCompressionStrategy() = strategy<String, String>("light_streaming_loop_compressed") {
    val nodeCallLLM by nodeLLMRequestStreaming().transform { it.toList().toMessageResponse() }
    val nodeSendToolResults by nodeLLMSendToolResultsStreaming().transform { it.toList().toMessageResponse() }
    val executeTools by nodeExecuteTools(parallel = false)
    val compressHistory by nodeLLMCompressHistory<ReceivedToolResults>(
        strategy = HistoryCompressionStrategy.FromLastNMessages(COMPRESSION_KEEP_LAST),
    )
    val nodeSendCompressedHistory by node<ReceivedToolResults, Message.Assistant> {
        llm.writeSession { requestLLM() }
    }

    edge(nodeStart forwardTo nodeCallLLM)
    edge(nodeCallLLM forwardTo executeTools onToolCalls { true })
    edge(nodeCallLLM forwardTo nodeFinish onTextMessage { true })
    edge(executeTools forwardTo compressHistory onCondition { llm.readSession { prompt.messages.size > COMPRESSION_TRIGGER_MESSAGES } })
    edge(executeTools forwardTo nodeSendToolResults onCondition { llm.readSession { prompt.messages.size <= COMPRESSION_TRIGGER_MESSAGES } })
    edge(compressHistory forwardTo nodeSendCompressedHistory)
    edge(nodeSendCompressedHistory forwardTo nodeFinish onTextMessage { true })
    edge(nodeSendCompressedHistory forwardTo executeTools onToolCalls { true })
    edge(nodeSendToolResults forwardTo nodeFinish onTextMessage { true })
    edge(nodeSendToolResults forwardTo executeTools onToolCalls { true })
}

private const val COMPRESSION_TRIGGER_MESSAGES = 20
private const val COMPRESSION_KEEP_LAST = 12

internal data class KoogTurnUsage(
    val inputTokens: Long?,
    val outputTokens: Long?,
    val reasoningText: String = "",
)

/**
 * Builds an [LLModel] for OpenAI-compatible providers (Agnes AI, OpenAI, OpenRouter, Groq,
 * Anthropic-compatible, Custom) including [LLMCapability.OpenAIEndpoint.Completions] so
 * Koog's `OpenAILLMClient.determineParams` resolves Chat Completions params for any custom model ID.
 */
internal fun buildOpenAiCompatibleModel(modelId: String): LLModel = LLModel(
    provider = LLMProvider.OpenAI,
    id = modelId.trim(),
    capabilities = listOf(
        LLMCapability.Completion,
        LLMCapability.OpenAIEndpoint.Completions,
        LLMCapability.Tools,
        LLMCapability.ToolChoice,
        LLMCapability.Temperature,
        LLMCapability.Schema.JSON.Basic,
        LLMCapability.Thinking,
    ),
    contextLength = 128_000,
)

/**
 * Runs one OpenAI-compatible turn (agnes and any compatible provider) through Koog.
 * The caller keeps ownership of [AiAgentRepository.openAiHistory]; this function only
 * normalizes it into a plain user/assistant seed for the Koog prompt.
 */
internal suspend fun AiAgentRepository.runKoogOpenAiTurn(
    userPrompt: String,
    instructions: String,
    executor: StudyAgentToolExecutor,
    settings: StudyAppSettings,
    apiKey: String,
    executedActions: MutableList<AgentActionLog>,
    onActivity: (AgentActivity) -> Unit,
    onTextUpdate: suspend (String) -> Unit,
    skillKey: String? = null,
): Pair<String, KoogTurnUsage> {
    val root = settings.agentBaseUrl.trim().trimEnd('/')
    require(root.startsWith("https://", ignoreCase = true)) {
        "L'URL du fournisseur doit commencer par https:// pour protéger votre clé API."
    }
    val lowerRoot = root.lowercase()
    val (koogBaseUrl, chatCompletionsPath) = when {
        lowerRoot.endsWith("/chat/completions") ->
            root.dropLast("/chat/completions".length).trimEnd('/') to "chat/completions"
        lowerRoot.endsWith("/v1") -> root to "chat/completions"
        else -> root to "v1/chat/completions"
    }
    val endpointUrl = java.net.URL("$koogBaseUrl/$chatCompletionsPath")
    require(endpointUrl.host.isNotBlank() && endpointUrl.userInfo == null) {
        "L'URL du fournisseur n'est pas valide."
    }

    // History: plain user/assistant text only. Provider-specific artefacts (tool_calls, tool
    // messages) are deliberately dropped instead of replayed with stale call ids.
    val seed = compactPlainTextMessages(openAiHistory).let { compacted ->
        if (compacted.isNotEmpty()) compacted
        else restoredHistoryPairs
            .takeLast(MAX_HISTORY_MESSAGES)
            .map { (isUser, text) ->
                JsonObject(mapOf("role" to JsonPrimitive(if (isUser) "user" else "assistant"), "content" to JsonPrimitive(text)))
            }
    }.takeLast(MAX_HISTORY_MESSAGES)

    val seededPrompt = prompt("light-agent") {
        system(instructions)
        seed.forEach { message ->
            val role = (message["role"] as? JsonPrimitive)?.contentOrNull
            val content = (message["content"] as? JsonPrimitive)?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?.take(MAX_MESSAGE_CHARS)
                ?: return@forEach
            if (role == "user") user(content) else assistant(content)
        }
    }

    val model = buildOpenAiCompatibleModel(settings.agentModel)

    val client = OpenAILLMClient(
        apiKey = apiKey.trim(),
        settings = OpenAIClientSettings(baseUrl = koogBaseUrl, chatCompletionsPath = chatCompletionsPath),
        httpClientFactory = SharedKoogHttpClientFactory,
    )
    val promptExecutor = MultiLLMPromptExecutor(client)

    val toolset = LightKoogTools(this, executor, settings.agentCapabilities, onActivity, executedActions)
    val enabledToolNames = AgentToolContract.enabled(settings.agentCapabilities).map { it.name }.toSet()
    val toolRegistry = if (enabledToolNames.isEmpty()) {
        ToolRegistry.EMPTY
    } else {
        ToolRegistry { tools(toolset.asTools().filter { it.name in enabledToolNames }) }
    }

    val streamingBuffer = StringBuilder()
    val reasoningBuffer = StringBuilder()
    var streamingPhaseEmitted = false
    var inputTokens = 0L
    var outputTokens = 0L
    var sawUsage = false

    fun currentCombinedReasoning(inlineThink: String?): String = buildList {
        val streamReasoning = reasoningBuffer.toString().trim()
        if (streamReasoning.isNotEmpty()) add(streamReasoning)
        if (!inlineThink.isNullOrBlank() && inlineThink.trim() != streamReasoning) add(inlineThink.trim())
    }.joinToString("\n\n")

    val isResearchTurn = skillKey == AgentSkillCatalog.DEEP_RESEARCH_SKILL_KEY
    val agent = AIAgent(
        promptExecutor = promptExecutor,
        agentConfig = AIAgentConfig(
            prompt = seededPrompt,
            model = model,
            maxAgentIterations = if (isResearchTurn) RESEARCH_TOOL_SEQUENCES else MAX_TOOL_SEQUENCES,
        ),
        strategy = if (isResearchTurn) lightStreamingWithCompressionStrategy() else lightStreamingWithToolsStrategy(),
        toolRegistry = toolRegistry,
    ) {
        handleEvents {
            onLLMStreamingStarting {
                streamingBuffer.setLength(0)
                streamingPhaseEmitted = false
            }
            onLLMStreamingFrameReceived { ctx ->
                when (val frame = ctx.streamFrame) {
                    is StreamFrame.ReasoningDelta -> {
                        val delta = (frame.text ?: "").ifEmpty { frame.summary ?: "" }
                        if (delta.isNotEmpty()) {
                            reasoningBuffer.append(delta)
                            onActivity(
                                AgentActivity(
                                    phase = AgentTurnPhase.REQUESTING,
                                    reasoningText = reasoningBuffer.toString().trim(),
                                )
                            )
                        }
                    }
                    is StreamFrame.ReasoningComplete -> {
                        val text = frame.content.orEmpty().joinToString("\n")
                            .ifBlank { frame.summary.orEmpty().joinToString("\n") }
                        if (text.isNotBlank() && reasoningBuffer.isEmpty()) {
                            reasoningBuffer.append(text)
                            onActivity(
                                AgentActivity(
                                    phase = AgentTurnPhase.REQUESTING,
                                    reasoningText = reasoningBuffer.toString().trim(),
                                )
                            )
                        }
                    }
                    is StreamFrame.TextDelta -> {
                        streamingBuffer.append(frame.text)
                        val (inlineThink, cleanVisible) = extractAgentReasoning(streamingBuffer.toString())
                        if (!inlineThink.isNullOrBlank() && cleanVisible.isBlank()) {
                            onActivity(
                                AgentActivity(
                                    phase = AgentTurnPhase.REQUESTING,
                                    reasoningText = currentCombinedReasoning(inlineThink),
                                )
                            )
                        } else {
                            if (!streamingPhaseEmitted && cleanVisible.isNotBlank()) {
                                streamingPhaseEmitted = true
                                onActivity(
                                    AgentActivity(
                                        phase = AgentTurnPhase.STREAMING,
                                        reasoningText = currentCombinedReasoning(inlineThink),
                                    )
                                )
                            } else if (!inlineThink.isNullOrBlank()) {
                                onActivity(
                                    AgentActivity(
                                        phase = AgentTurnPhase.STREAMING,
                                        reasoningText = currentCombinedReasoning(inlineThink),
                                    )
                                )
                            }
                            onTextUpdate(cleanVisible)
                        }
                    }
                    is StreamFrame.End -> {
                        frame.metaInfo.inputTokensCount?.toLong()?.let { inputTokens += it; sawUsage = true }
                        frame.metaInfo.outputTokensCount?.toLong()?.let { outputTokens += it; sawUsage = true }
                    }
                    else -> Unit
                }
            }
            onAgentExecutionFailed { ctx ->
                android.util.Log.w(TAG, "Koog agent execution failed", ctx.error)
            }
        }
    }

    val rawReply = try {
        agent.run(userPrompt, null).trim()
    } finally {
        // GraphAIAgent.close() is currently a no-op; the shared HTTP client outlives the turn on purpose.
        try {
            agent.close()
        } catch (_: Exception) {
            // Never mask the turn result because of cleanup.
        }
    }

    val (inlineThink, cleanedReply) = extractAgentReasoning(rawReply)
    val finalReasoning = currentCombinedReasoning(inlineThink)

    // Plain user/assistant pair only — keeps the next turn's seed compact and provider-agnostic.
    val finalAnswer = cleanedReply.trim().ifBlank {
        if (executedActions.isEmpty()) "Je n'ai pas reçu de réponse exploitable." else summarizeActions(executedActions)
    }
    openAiHistory.clear()
    openAiHistory.addAll(seed)
    openAiHistory += JsonObject(mapOf("role" to JsonPrimitive("user"), "content" to JsonPrimitive(userPrompt.take(MAX_MESSAGE_CHARS))))
    openAiHistory += JsonObject(mapOf("role" to JsonPrimitive("assistant"), "content" to JsonPrimitive(finalAnswer.take(MAX_MESSAGE_CHARS))))
    if (openAiHistory.size > MAX_HISTORY_MESSAGES) {
        val trimmed = openAiHistory.takeLast(MAX_HISTORY_MESSAGES)
        openAiHistory.clear()
        openAiHistory.addAll(trimmed)
    }
    restoredHistoryPairs.clear()

    return finalAnswer to KoogTurnUsage(
        inputTokens = inputTokens.takeIf { sawUsage },
        outputTokens = outputTokens.takeIf { sawUsage },
        reasoningText = finalReasoning,
    )
}

private val A2UI_FENCE = Regex("```a2ui[\\s\\S]*?(```|$)", RegexOption.IGNORE_CASE)

/**
 * Retire les blocs a2ui clôturés ou non de [text] avant de semer l'historique Koog.
 * Sans cela, l'agent reverrait ses propres surfaces en bruit à chaque tour.
 */
internal fun stripA2uiFences(text: String): String =
    text.replace(A2UI_FENCE, "\n")
        .replace(Regex("[ \t]+"), " ")
        .replace(Regex(" *\n *"), "\n")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()

/** Keeps only plain-text user/assistant messages from provider history. */
private fun compactPlainTextMessages(messages: List<JsonObject>): List<JsonObject> =
    messages.mapNotNull { message ->
        if (message["tool_calls"] != null) return@mapNotNull null
        val role = (message["role"] as? JsonPrimitive)?.contentOrNull
        if (role != "user" && role != "assistant") return@mapNotNull null
        val content = (message["content"] as? JsonPrimitive)?.contentOrNull
            ?.let { stripA2uiFences(it) }
            ?.takeIf { it.isNotBlank() }
            ?.take(MAX_MESSAGE_CHARS)
            ?: return@mapNotNull null
        JsonObject(mapOf("role" to JsonPrimitive(role), "content" to JsonPrimitive(content)))
    }

private const val MAX_HISTORY_MESSAGES = 40
private const val MAX_MESSAGE_CHARS = 8_000
private const val MAX_TOOL_SEQUENCES = 20
private const val RESEARCH_TOOL_SEQUENCES = 24
private const val TAG = "KoogAgentEngine"
