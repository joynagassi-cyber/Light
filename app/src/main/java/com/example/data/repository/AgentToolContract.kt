package com.example.data.repository

import com.example.data.model.AgentCapabilities
import com.example.data.model.CountdownCategory
import com.example.data.model.HabitCategory
import com.example.data.model.NavigationOptions
import com.example.data.model.TaskCategory
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.LocalTime

internal val AGENT_GRADIENT_IDS = listOf("aurore_lavande", "lagon_boreal", "menthe_emeraude", "peche_solaire", "rose_quartz", "nebuleuse_douce", "matcha_azur", "sakura_velours")

private enum class TextFormat { ANY, DATE, TIME, SLUG }

internal sealed interface ToolValue {
    fun accepts(value: JsonElement): Boolean
    fun firebase(description: String): Schema
    fun json(description: String): JsonObject
}

private class ToolText(
    private val max: Int, private val choices: List<String> = emptyList(),
    private val blank: Boolean = false, private val format: TextFormat = TextFormat.ANY,
) : ToolValue {
    override fun accepts(value: JsonElement): Boolean {
        val str = (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return false
        if (str.length > max) return false
        if (str.isBlank()) return blank
        if (choices.isNotEmpty() && str !in choices) return false
        return when (format) {
            TextFormat.DATE -> DATE.matches(str) && str.take(4) != "0000" && runCatching { LocalDate.parse(str) }.isSuccess
            TextFormat.TIME -> TIME.matches(str) && runCatching { LocalTime.parse(str) }.isSuccess
            TextFormat.SLUG -> SLUG.matches(str)
            TextFormat.ANY -> true
        }
    }
    override fun firebase(description: String): Schema = if (choices.isEmpty()) Schema.string(description = description)
        else Schema.enumeration(values = choices, description = description)

    override fun json(description: String) = buildJsonObject {
        put("type", "string"); put("description", description)
        put("maxLength", max)
        if (!blank) put("minLength", 1)
        if (choices.isNotEmpty()) put("enum", JsonArray(choices.map(::JsonPrimitive)))
    }

    private companion object {
        val DATE = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
        val TIME = Regex("[0-9]{2}:[0-9]{2}")
        val SLUG = Regex("[A-Z0-9_]{3,80}")
    }
}

private class ToolInt(private val range: IntRange) : ToolValue {
    override fun accepts(value: JsonElement): Boolean {
        val number = (value as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull ?: return false
        return number in range
    }
    override fun firebase(description: String) = Schema.integer(description = description)
    override fun json(description: String) = buildJsonObject {
        put("type", "integer"); put("description", description); put("minimum", range.first); put("maximum", range.last)
    }
}

internal data class ToolField(val type: ToolValue, val description: String, val optional: Boolean = false)

private class ToolRows(private val columns: Map<String, ToolField>, private val range: IntRange) : ToolValue {
    override fun accepts(value: JsonElement): Boolean = (value as? JsonArray)?.let { rows ->
        rows.size in range && rows.all { it is JsonObject && invalidToolField(columns, it) == null }
    } ?: false
    override fun firebase(description: String) = Schema.array(items = Schema.obj(
        properties = columns.mapValues { (_, field) -> field.type.firebase(field.description) },
        optionalProperties = columns.filterValues { it.optional }.keys.toList(),
    ), description = description)
    override fun json(description: String) = buildJsonObject {
        put("type", "array"); put("description", description); put("minItems", range.first); put("maxItems", range.last)
        put("items", objectSchema(columns))
    }
}

private fun objectSchema(fields: Map<String, ToolField>) = buildJsonObject {
    put("type", "object")
    put("properties", JsonObject(fields.mapValues { (_, field) -> field.type.json(field.description) }))
    put("required", JsonArray(fields.filterValues { !it.optional }.keys.map(::JsonPrimitive)))
    put("additionalProperties", false)
}

/** Returns a trusted field name, never an untrusted value or unknown key. */
private fun invalidToolField(fields: Map<String, ToolField>, args: Map<String, JsonElement>): String? {
    if (args.keys.any { it !in fields }) return "champs non autorisés"
    for ((name, field) in fields) {
        val value = args[name]
        if (value == null && !field.optional || value != null && !field.type.accepts(value)) return name
    }
    return null
}

internal data class AgentToolSpec(
    val name: String, val capability: String, val description: String,
    val requiresApproval: Boolean, val fields: Map<String, ToolField> = emptyMap(),
) {
    fun invalidArguments(args: Map<String, JsonElement>): String? {
        invalidToolField(fields, args)?.let { return it }
        // Both strings are strict, calendar-validated ISO dates by this point.
        if (name == "create_project" && (args.getValue("startDateIso") as JsonPrimitive).content >
            (args.getValue("dueDateIso") as JsonPrimitive).content) return "dueDateIso"
        if (name == "update_project") {
            val start = (args["startDateIso"] as? JsonPrimitive)?.content
            val due = (args["dueDateIso"] as? JsonPrimitive)?.content
            if (start != null && due != null && start > due) return "dueDateIso"
        }
        if (name == "update_task") {
            val changes = listOf("dueDateIso", "priority", "notes", "scheduledTime", "estimatedMinutes")
            if (changes.none { it in args }) return "dueDateIso"
        }
        if (name == "update_user_profile") {
            val changes = listOf("displayName", "major", "dailyGoalTasks", "gender", "profession", "customProfession", "birthYear", "age")
            if (changes.none { it in args }) return "displayName"
        }
        if (name == "update_library_item") {
            val changes = listOf("title", "category", "folderName")
            if (changes.none { it in args }) return "title"
        }
        if (name == "update_course_grade") {
            val raw = (args["grade"] as? JsonPrimitive)?.content?.trim().orEmpty()
            val parsed = raw.replace(',', '.').toDoubleOrNull()
            if (parsed == null || parsed !in 0.0..20.0) return "grade"
        }
        if (name == "composio_execute") {
            val raw = (args["argumentsJson"] as? JsonPrimitive)?.content?.trim().orEmpty()
            if (raw.isNotEmpty()) {
                val parsed = runCatching { Json.parseToJsonElement(raw) }.getOrNull()
                if (parsed !is JsonObject) return "argumentsJson"
            }
        }
        return null
    }

    fun firebaseDeclaration() = FunctionDeclaration(name = name, description = description,
        parameters = fields.mapValues { (_, field) -> field.type.firebase(field.description) },
        optionalParameters = fields.filterValues { it.optional }.keys.toList())

    fun httpDeclaration() = buildJsonObject {
        put("type", "function")
        put("function", buildJsonObject {
            put("name", name); put("description", description); put("parameters", objectSchema(fields))
        })
    }
}

internal object AgentToolContract {
    private val priorities = listOf("high", "medium", "low")
    private val projectStatuses = listOf("active", "on_hold", "completed")
    private fun text(label: String, max: Int, optional: Boolean = false, blank: Boolean = optional) = ToolField(ToolText(max, blank = blank), label, optional)
    private fun date(label: String, optional: Boolean = false, blank: Boolean = false) = ToolField(ToolText(10, blank = blank, format = TextFormat.DATE), "$label (AAAA-MM-JJ)", optional)
    private fun choices(label: String, values: List<String>, optional: Boolean = false) = ToolField(ToolText(values.maxOf { it.length }, values), label, optional)
    private fun priority() = choices("Priorité", priorities)
    private fun int(label: String, range: IntRange, optional: Boolean = false) = ToolField(ToolInt(range), "$label (${range.first} à ${range.last})", optional)
    private fun mutation(name: String, capability: String, desc: String, vararg fields: Pair<String, ToolField>) =
        AgentToolSpec(name, capability, "$desc Demander confirmation avant exécution.", true, mapOf(*fields))

    val tools = listOf(
        AgentToolSpec("list_tasks", AgentCapabilities.READ_TASKS, "Consulter le planning.", false, mapOf(
            "filter" to choices("Statut", listOf("all", "pending", "completed", "high")), "dateIso" to date("Date", optional = true))),
        AgentToolSpec("list_study_data", AgentCapabilities.READ_STUDY_DATA, "Consulter les matières, projets, habitudes et échéances.", false),
        AgentToolSpec("list_progress", AgentCapabilities.READ_STUDY_DATA, "Résumer la progression : tâches terminées vs totales, minutes Focus par matière sur 30 jours, séries d'habitudes. Sans écriture.", false),
        AgentToolSpec("list_library", AgentCapabilities.READ_STUDY_DATA, "Lister les dossiers et documents de la bibliothèque. Sans écriture.", false),
        mutation("delete_library_item", AgentCapabilities.DELETE_LIBRARY, "Supprimer définitivement un document de la bibliothèque (titre exact).",
            "itemQuery" to text("Titre exact du document", 140)),
        mutation("update_library_item", AgentCapabilities.MANAGE_LIBRARY, "Modifier un document de la bibliothèque (titre, catégorie ou dossier). Au moins un champ modifiable requis.",
            "itemQuery" to text("Titre exact ou mots-clés du document", 140), "title" to text("Nouveau titre", 120, optional = true),
            "category" to choices("Catégorie", listOf("course", "reading", "research", "project", "other"), optional = true),
            "folderName" to text("Dossier cible : associé s'il existe, créé sinon", 80, optional = true)),
        mutation("add_library_item", AgentCapabilities.MANAGE_LIBRARY, "Ajouter un document texte à la bibliothèque (source : agent).",
            "title" to text("Titre du document", 120), "textContent" to text("Contenu texte du document (20 000 caractères max)", 20000),
            "category" to choices("Catégorie", listOf("course", "reading", "research", "project", "other"), optional = true),
            "folderName" to text("Nom du dossier (créé si absent)", 80, true)),
        mutation("generate_image", AgentCapabilities.GENERATE_IMAGES, "Générer une image à partir d'un prompt et l'enregistrer dans la bibliothèque. Consomme des crédits fournisseur.",
            "prompt" to text("Description de l'image (1 000 caractères max)", 1000)),
        AgentToolSpec("present_study_plan", AgentCapabilities.SHOW_STUDY_PLAN, "Afficher un aperçu Compose sans écriture.", false, mapOf(
            "title" to text("Titre du plan", 100), "summary" to text("Résumé", 500),
            "items" to ToolField(ToolRows(mapOf("title" to text("Étape", 100), "detail" to text("Détail", 240, blank = true),
                "dateIso" to date("Date ou chaîne vide", blank = true), "estimatedMinutes" to int("Durée en minutes", 0..480),
                "priority" to priority()), 1..8), "De une à huit étapes"))),
        mutation("create_task", AgentCapabilities.CREATE_TASKS, "Créer une tâche.", "title" to text("Titre", 140),
            "courseCode" to text("Code du cours, ou chaîne vide si aucun cours", 100, blank = true),
            "category" to choices("Catégorie", TaskCategory.entries.map { it.key }), "priority" to priority(),
            "dueDateIso" to date("Échéance"), "estimatedMinutes" to int("Durée en minutes", 5..480),
            "scheduledTime" to ToolField(ToolText(5, format = TextFormat.TIME), "Heure HH:mm", optional = true), "notes" to text("Notes", 500, true)),
        mutation("complete_task", AgentCapabilities.COMPLETE_TASKS, "Marquer une tâche comme terminée.", "taskQuery" to text("Titre ou mots-clés", 140)),
        mutation("delete_task", AgentCapabilities.DELETE_TASKS, "Supprimer une tâche dont le titre est exact.", "taskQuery" to text("Titre exact", 140)),
        mutation("add_course", AgentCapabilities.MANAGE_COURSES, "Ajouter une matière.", "code" to text("Code", 20), "title" to text("Intitulé", 100),
            "professor" to text("Enseignant", 80, true), "targetHours" to int("Volume horaire", 1..200, true)),
        mutation("update_course_grade", AgentCapabilities.MANAGE_COURSES, "Mettre à jour la moyenne (/20) d'une matière.",
            "courseQuery" to text("Code, intitulé ou mots-clés de la matière", 100), "grade" to text("Nouvelle moyenne entre 0 et 20, ex : 14.5", 5)),
        mutation("delete_course", AgentCapabilities.DELETE_COURSES, "Supprimer une matière dont le code ou l'intitulé est exact (les tâches sont conservées).",
            "courseQuery" to text("Code ou intitulé exact", 100)),
        mutation("set_task_quadrant", AgentCapabilities.UPDATE_TASKS, "Classer une tâche dans la matrice Eisenhower (1 = urgent et important, 2 = important non urgent, 3 = urgent non important, 4 = ni urgent ni important).",
            "taskQuery" to text("Titre ou mots-clés", 140), "quadrant" to int("Quadrant", 1..4)),
        mutation("update_task", AgentCapabilities.UPDATE_TASKS, "Modifier une tâche existante (échéance, priorité, notes, heure ou durée).",
            "taskQuery" to text("Titre ou mots-clés", 140), "dueDateIso" to date("Nouvelle échéance", optional = true),
            "priority" to choices("Priorité", priorities, optional = true), "notes" to text("Notes (remplace les notes existantes)", 500, optional = true),
            "scheduledTime" to ToolField(ToolText(5, format = TextFormat.TIME), "Nouvelle heure HH:mm", optional = true),
            "estimatedMinutes" to int("Nouvelle durée en minutes", 5..480, optional = true)),
        mutation("update_project", AgentCapabilities.MANAGE_PROJECTS, "Modifier un projet (description, dates ou statut active/on_hold/completed).",
            "projectQuery" to text("Titre ou mots-clés du projet", 140), "description" to text("Description (remplace l'existante)", 500, optional = true, blank = true),
            "startDateIso" to date("Nouveau début", optional = true), "dueDateIso" to date("Nouvelle échéance", optional = true),
            "status" to choices("Statut", projectStatuses, optional = true)),
        mutation("complete_project", AgentCapabilities.MANAGE_PROJECTS, "Marquer un projet comme terminé.", "projectQuery" to text("Titre ou mots-clés du projet", 140)),
        mutation("delete_project", AgentCapabilities.DELETE_PROJECTS, "Supprimer un projet dont le titre est exact (les tâches liées sont conservées, sans projet).",
            "projectQuery" to text("Titre exact", 140)),
        mutation("create_project", AgentCapabilities.MANAGE_PROJECTS, "Créer un projet.", "title" to text("Titre", 120),
            "description" to text("Description", 500, true), "startDateIso" to date("Début"), "dueDateIso" to date("Échéance")),
        mutation("set_gradient_theme", AgentCapabilities.CHANGE_THEME, "Changer le dégradé Light.", "gradientId" to choices("Dégradé", AGENT_GRADIENT_IDS)),
        mutation("start_focus_timer", AgentCapabilities.START_FOCUS, "Démarrer Focus.",
            "mode" to choices("Mode", listOf("pomodoro", "deep_code", "short_break", "stopwatch")), "taskTitle" to text("Intitulé de session", 120, true)),
        mutation("create_habit", AgentCapabilities.MANAGE_HABITS, "Ajouter une habitude.", "title" to text("Nom", 80),
            "subtitle" to text("Description", 140, true), "category" to choices("Catégorie", HabitCategory.entries.map { it.key }, true)),
        mutation("toggle_habit", AgentCapabilities.MANAGE_HABITS, "Cocher ou décocher une habitude pour une date (aujourd'hui par défaut).",
            "habitQuery" to text("Nom ou mots-clés de l'habitude", 140), "dateIso" to date("Date", optional = true)),
        mutation("delete_habit", AgentCapabilities.DELETE_HABITS, "Supprimer une habitude dont le nom est exact.", "habitQuery" to text("Nom exact", 140)),
        mutation("create_countdown", AgentCapabilities.MANAGE_COUNTDOWNS, "Ajouter une échéance.", "title" to text("Nom", 100),
            "notes" to text("Notes", 300, true), "targetDateIso" to date("Date cible"), "category" to choices("Catégorie", CountdownCategory.entries.map { it.key }, true)),
        mutation("delete_countdown", AgentCapabilities.DELETE_COUNTDOWNS, "Supprimer définitivement une échéance dont le nom est exact.",
            "countdownQuery" to text("Nom exact de l'échéance", 140)),
        AgentToolSpec("web_search", AgentCapabilities.WEB_SEARCH, "Rechercher sur le web (Tavily/Exa, opt-in). Renvoie titre, url et extrait avec attribution.", false, mapOf(
            "query" to text("Requête (2 à 300 caractères)", 300), "maxResults" to int("Nombre de résultats", 1..8, optional = true))),
        AgentToolSpec("fetch_page", AgentCapabilities.WEB_SEARCH, "Lire le texte d'une page web publique en https (extrait borné à 3500 caractères).", false, mapOf(
            "url" to text("URL https:// de la page", 500))),
        AgentToolSpec("academic_search", AgentCapabilities.ACADEMIC_SEARCH, "Rechercher des publications sur arXiv (titre, auteurs, année, lien). Sans clé.", false, mapOf(
            "query" to text("Requête (2 à 300 caractères)", 300), "maxResults" to int("Nombre de résultats", 1..8, optional = true))),
        AgentToolSpec("composio_search_tools", AgentCapabilities.USE_COMPOSIO, "Découvrir les outils Composio disponibles (Google Super, Notion) et leurs schémas d'arguments. Sans effet de bord.", false, mapOf(
            "query" to text("Ce que vous voulez faire (ex. 'lire une page Notion')", 300),
            "toolkit" to choices("Sous-ensemble", listOf("all", "googlesuper", "notion"), optional = true))),
        mutation("composio_execute", AgentCapabilities.USE_COMPOSIO, "Exécuter un outil Composio (Google Super, Notion).",
            "toolSlug" to ToolField(ToolText(80, format = TextFormat.SLUG), "Slug de l'outil (ex. NOTION_SEARCH_NOTION_PAGE)"),
            "argumentsJson" to text("Arguments de l'outil, objet JSON sérialisé", 4000, blank = true)),
        AgentToolSpec("list_focus_profiles", AgentCapabilities.READ_STUDY_DATA, "Lister les profils Focus (titre, sujet, icône, couleur, durée par défaut, minutes accumulées). Sans écriture.", false),
        mutation("create_focus_profile", AgentCapabilities.MANAGE_FOCUS_PROFILES, "Créer un profil Focus (titre et sujet d'apprentissage).",
            "title" to text("Nom du profil (100 caractères max)", 100),
            "learningTopic" to text("Sujet ou matière travaillée (220 caractères max)", 220),
            "iconKey" to text("Clé d'icône du catalogue (ex. 'brain', 'book', 'code'), ou chaîne vide pour l'icône par défaut", 40, optional = true),
            "colorIndex" to int("Couleur", 0..15, optional = true),
            "defaultMinutes" to int("Durée par défaut d'une session", 5..180, optional = true)),
        mutation("delete_focus_profile", AgentCapabilities.DELETE_FOCUS_PROFILES, "Supprimer définitivement un profil Focus dont le titre est exact (les tâches liées sont conservées, sans profil).",
            "profileQuery" to text("Titre exact du profil", 140)),
        mutation("update_user_profile", AgentCapabilities.UPDATE_PROFILE, "Modifier le profil utilisateur. Au moins un champ modifiable requis ; les champs non fournis restent inchangés.",
            "displayName" to text("Nom affiché (80 caractères max)", 80, optional = true),
            "major" to text("Filière ou domaine (80 caractères max)", 80, optional = true),
            "dailyGoalTasks" to int("Objectif de tâches par jour", 1..50, optional = true),
            "gender" to choices("Genre", listOf("feminine", "masculine"), optional = true),
            "profession" to choices("Métier", listOf("student", "entrepreneur", "self_taught", "individual", "other"), optional = true),
            "customProfession" to text("Métier personnalisé quand profession vaut 'other' (80 caractères max)", 80, optional = true),
            "birthYear" to int("Année de naissance", 1930..2020, optional = true),
            "age" to int("Âge", 6..100, optional = true)),
        AgentToolSpec("list_navigation_layout", AgentCapabilities.MANAGE_NAVIGATION, "Lire la barre de navigation : ordre des onglets, onglets masqués, icônes et onglets visibles. Sans écriture.", false),
        mutation("set_navigation_item_visibility", AgentCapabilities.MANAGE_NAVIGATION, "Masquer ou afficher un onglet de la navigation ('home' ne peut pas être masqué ; 8 onglets masqués au maximum).",
            "route" to choices("Onglet", NavigationOptions.optionalFeatures),
            "action" to choices("Action", listOf("show", "hide"))),
        mutation("move_navigation_item", AgentCapabilities.MANAGE_NAVIGATION, "Déplacer un onglet de la navigation d'un cran vers la gauche ou la droite.",
            "route" to choices("Onglet", NavigationOptions.features),
            "direction" to choices("Direction", listOf("left", "right"))),
        mutation("set_navigation_item_icon", AgentCapabilities.MANAGE_NAVIGATION, "Changer l'icône d'un onglet de la navigation.",
            "route" to choices("Onglet", NavigationOptions.features),
            "icon" to choices("Icône", NavigationOptions.icons)),
    )
    private val byName = tools.associateBy { it.name }
    operator fun get(name: String) = byName[name]
    fun enabled(capabilities: Set<String>) = tools.filter { it.capability in capabilities }
}
