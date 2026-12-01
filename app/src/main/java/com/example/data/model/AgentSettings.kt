package com.example.data.model

data class AgentSkill(
    val id: String,
    val name: String,
    val instructions: String,
    val enabled: Boolean = true
)

object AgentCapabilities {
    const val READ_TASKS = "read_tasks"
    const val CREATE_TASKS = "create_tasks"
    const val COMPLETE_TASKS = "complete_tasks"
    const val DELETE_TASKS = "delete_tasks"
    const val UPDATE_TASKS = "update_tasks"
    const val MANAGE_COURSES = "manage_courses"
    const val DELETE_COURSES = "delete_courses"
    const val MANAGE_PROJECTS = "manage_projects"
    const val DELETE_PROJECTS = "delete_projects"
    const val CHANGE_THEME = "change_theme"
    const val START_FOCUS = "start_focus"
    const val MANAGE_HABITS = "manage_habits"
    const val DELETE_HABITS = "delete_habits"
    const val MANAGE_COUNTDOWNS = "manage_countdowns"
    const val DELETE_COUNTDOWNS = "delete_countdowns"
    const val READ_STUDY_DATA = "read_study_data"
    const val SHOW_STUDY_PLAN = "show_study_plan"
    const val WEB_SEARCH = "web_search"
    const val ACADEMIC_SEARCH = "academic_search"
    const val MANAGE_LIBRARY = "manage_library"
    const val DELETE_LIBRARY = "delete_library"
    const val GENERATE_IMAGES = "generate_images"
    const val USE_COMPOSIO = "use_composio"
    const val MANAGE_FOCUS_PROFILES = "manage_focus_profiles"
    const val DELETE_FOCUS_PROFILES = "delete_focus_profiles"
    const val UPDATE_PROFILE = "update_profile"
    const val MANAGE_NAVIGATION = "manage_navigation"

    val all = listOf(
        READ_TASKS to "Consulter le planning",
        CREATE_TASKS to "Créer des tâches",
        COMPLETE_TASKS to "Valider des tâches",
        DELETE_TASKS to "Supprimer des tâches",
        UPDATE_TASKS to "Modifier des tâches (échéance, priorité, notes)",
        MANAGE_COURSES to "Gérer les matières (ajout, moyenne)",
        DELETE_COURSES to "Supprimer des matières",
        MANAGE_PROJECTS to "Gérer des projets (créer, modifier, terminer)",
        DELETE_PROJECTS to "Supprimer des projets",
        CHANGE_THEME to "Changer le thème",
        START_FOCUS to "Lancer une session Focus",
        MANAGE_HABITS to "Gérer les habitudes (créer, cocher)",
        DELETE_HABITS to "Supprimer des habitudes",
        MANAGE_COUNTDOWNS to "Créer des échéances",
        DELETE_COUNTDOWNS to "Supprimer des échéances",
        READ_STUDY_DATA to "Consulter matières, projets, habitudes, échéances, progression, bibliothèque et profils Focus",
        SHOW_STUDY_PLAN to "Afficher des plans structurés",
        WEB_SEARCH to "Rechercher sur le web (nécessite la recherche activée et une clé)",
        ACADEMIC_SEARCH to "Rechercher des publications arXiv (sans clé)",
        MANAGE_LIBRARY to "Gérer les documents de la bibliothèque",
        DELETE_LIBRARY to "Supprimer des documents de la bibliothèque",
        GENERATE_IMAGES to "Générer des images (crédits fournisseur)",
        USE_COMPOSIO to "Utiliser les connecteurs Composio (Google Super, Notion — passerelle serveur Light)",
        MANAGE_FOCUS_PROFILES to "Gérer les profils Focus (lister, créer)",
        DELETE_FOCUS_PROFILES to "Supprimer des profils Focus",
        UPDATE_PROFILE to "Modifier le profil (nom, filière, objectif quotidien, genre, métier, âge)",
        MANAGE_NAVIGATION to "Gérer la barre de navigation (afficher, réorganiser, icônes)"
    )

    val descriptions = mapOf(
        READ_TASKS to "Voir les tâches et leur état dans votre planning.",
        CREATE_TASKS to "Ajouter des tâches d'étude au calendrier.",
        COMPLETE_TASKS to "Marquer une tâche existante comme terminée.",
        DELETE_TASKS to "Supprimer une tâche. À désactiver si vous ne souhaitez aucune suppression par l'agent.",
        UPDATE_TASKS to "Modifier l'échéance, la priorité, les notes, l'heure ou la durée d'une tâche existante.",
        MANAGE_COURSES to "Ajouter une matière à votre espace et mettre à jour sa moyenne (/20).",
        DELETE_COURSES to "Supprimer une matière. Les tâches de la matière ne sont pas supprimées (elles gardent leur intitulé de matière). À désactiver si vous ne souhaitez aucune suppression par l'agent.",
        MANAGE_PROJECTS to "Créer un projet, modifier ses dates, sa description ou son statut (en cours, en pause, terminé). Suppression : capacité dédiée.",
        DELETE_PROJECTS to "Supprimer un projet (les tâches liées sont conservées, sans projet associé). À désactiver si vous ne souhaitez aucune suppression par l'agent.",
        CHANGE_THEME to "Modifier les couleurs de l'application.",
        START_FOCUS to "Démarrer immédiatement un minuteur Focus.",
        MANAGE_HABITS to "Ajouter une habitude quotidienne et cocher/décocher une date (aujourd'hui par défaut). Suppression : capacité dédiée.",
        DELETE_HABITS to "Supprimer une habitude et son historique. À désactiver si vous ne souhaitez aucune suppression par l'agent.",
        MANAGE_COUNTDOWNS to "Ajouter une échéance ou un jalon. Suppression : capacité dédiée (opt-in).",
        DELETE_COUNTDOWNS to "Supprimer définitivement une échéance. À désactiver si vous ne souhaitez aucune suppression par l'agent.",
        READ_STUDY_DATA to "Consulter les données affichées dans Light (matières, projets, habitudes, échéances, progression Focus, bibliothèque, profils Focus), sans pouvoir les modifier.",
        SHOW_STUDY_PLAN to "Afficher un aperçu en cartes Compose à partir d'un schéma fixe. Aucun élément de ce plan n'est exécuté automatiquement.",
        WEB_SEARCH to "Recherche bornée sur le web via Tavily ou Exa : activez « Recherche & Images » et ajoutez une clé locale. L'assistant cite toujours l'URL des sources. fetch_page lit le texte d'une page https publique.",
        ACADEMIC_SEARCH to "Recherche de publications sur arXiv (API ouverte, sans compte). Les liens pointent vers la page de l'article.",
        MANAGE_LIBRARY to "Ajouter un document texte à la bibliothèque (source : agent) ou modifier un document existant (titre, catégorie, dossier). Lecture : capacité « Consulter ». Suppression : capacité dédiée.",
        DELETE_LIBRARY to "Supprimer définitivement un document de la bibliothèque. À désactiver si vous ne souhaitez aucune suppression par l'agent.",
        GENERATE_IMAGES to "Générer une image via votre fournisseur d'images (OpenAI/OpenRouter) avec votre clé locale ; enregistre les images en bibliothèque. Consomme des crédits fournisseur.",
        USE_COMPOSIO to "Découvrir (composio_search_tools) puis exécuter (composio_execute) des outils des connecteurs autorisés — Google Super et Notion. Toute exécution exige votre confirmation. La clé Composio est gérée par Light côté serveur (passerelle Supabase) ; vos comptes se connectent via les boutons OAuth dans Réglages → Connecteurs.",
        MANAGE_FOCUS_PROFILES to "Lister les profils Focus et en créer de nouveaux (titre, sujet, icône, couleur, durée par défaut). Lecture des profils : cette capacité aussi. Suppression : capacité dédiée (opt-in).",
        DELETE_FOCUS_PROFILES to "Supprimer définitivement un profil Focus. Les tâches liées sont conservées, sans profil associé. À désactiver si vous ne souhaitez aucune suppression par l'agent.",
        UPDATE_PROFILE to "Modifier les informations du profil : nom affiché, filière/domaine, objectif de tâches par jour (1 à 50), genre, métier (et métier personnalisé), année de naissance, âge. Les champs non fournis restent inchangés.",
        MANAGE_NAVIGATION to "Lire la barre de navigation ; masquer ou afficher un onglet (l'accueil ne se masque pas), déplacer un onglet à gauche/droite, changer son icône. L'onglet « home » reste toujours visible."
    )

    // Les capacités de recherche (web / arXiv), les suppressions et la génération d'images sont opt-in : désactivées par défaut.
    val defaults = all.map { it.first }.filterNot {
        it == DELETE_TASKS || it == WEB_SEARCH || it == ACADEMIC_SEARCH || it == USE_COMPOSIO ||
            it == DELETE_PROJECTS || it == DELETE_HABITS || it == DELETE_COUNTDOWNS ||
            it == DELETE_COURSES || it == DELETE_LIBRARY || it == GENERATE_IMAGES ||
            it == DELETE_FOCUS_PROFILES
    }.toSet()
}
