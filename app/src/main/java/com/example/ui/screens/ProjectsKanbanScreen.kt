package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Course
import com.example.data.model.StudyProject
import com.example.data.model.StudyTask
import com.example.data.model.TaskCategory
import com.example.ui.components.AppleCard
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleEmerald
import com.example.ui.theme.AppleRose
import com.example.ui.theme.LocalLightGradient
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Tableau Kanban des projets et tâches. Remplace l'ancien diagramme Gantt :
 * deux colonnes (À faire / Terminées), filtrage par projet et par matière,
 * gestion complète des projets (créer / modifier / supprimer) et des tâches.
 */
@Composable
fun ProjectsKanbanScreen(
    tasks: List<StudyTask>,
    courses: List<Course>,
    projects: List<StudyProject>,
    onCreateProject: (String, String, String, String) -> Unit,
    onUpdateProject: (StudyProject) -> Unit,
    onDeleteProject: (String) -> Unit,
    onCreateTask: (String) -> Unit,
    onToggleTask: (StudyTask) -> Unit,
    onDeleteTask: (String) -> Unit,
    externalCreateTrigger: Int = 0,
    modifier: Modifier = Modifier,
) {
    val gradient = LocalLightGradient.current
    var selectedProjectId by rememberSaveable { mutableStateOf("all") }
    var selectedCourseId by rememberSaveable { mutableStateOf("all") }
    var pageMenuExpanded by remember { mutableStateOf(false) }
    var showCreateChooser by remember { mutableStateOf(false) }
    var showProjectDialog by remember { mutableStateOf(false) }
    var projectBeingEdited by remember { mutableStateOf<StudyProject?>(null) }
    var projectPendingDeletion by remember { mutableStateOf<StudyProject?>(null) }
    var taskPendingDeletion by remember { mutableStateOf<StudyTask?>(null) }
    LaunchedEffect(externalCreateTrigger) {
        if (externalCreateTrigger > 0) showCreateChooser = true
    }

    val today = remember { LocalDate.now().toString() }
    val validTasks = remember(tasks, projects) {
        val projectIds = projects.mapTo(mutableSetOf()) { it.id }
        tasks.map { task ->
            // A deleted/unavailable project must not hide its tasks from the board.
            if (task.projectId.isNotBlank() && task.projectId !in projectIds) task.copy(projectId = "") else task
        }
    }
    val filteredTasks = remember(validTasks, selectedProjectId, selectedCourseId) {
        validTasks.filter { task ->
            val projectMatches = selectedProjectId == "all" || task.projectId == selectedProjectId
            val courseMatches = selectedCourseId == "all" || task.courseId == selectedCourseId
            projectMatches && courseMatches
        }
    }
    val sortOpen = remember(filteredTasks) { filteredTasks.filter { !it.completed }.sortedBy { it.dueDateIso.ifBlank { "9999-12-31" } } }
    val sortDone = remember(filteredTasks) { filteredTasks.filter { it.completed }.sortedBy { it.dueDateIso.ifBlank { "9999-12-31" } } }
    val overdueCount = filteredTasks.count { !it.completed && it.dueDateIso.isNotBlank() && it.dueDateIso < today }
    val completedCount = filteredTasks.count { it.completed }
    val completion = if (filteredTasks.isEmpty()) 0f else completedCount.toFloat() / filteredTasks.size
    val projectsById = remember(projects) { projects.associateBy { it.id } }
    val selectedProject = remember(projects, selectedProjectId) { projects.find { it.id == selectedProjectId } }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Projets", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                Text("Tableau Kanban : « À faire » puis « Terminées », par projet ou par matière", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { pageMenuExpanded = true }, modifier = Modifier.testTag("kanban_more_menu")) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options des projets", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = pageMenuExpanded, onDismissRequest = { pageMenuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Créer un projet") },
                        leadingIcon = { Icon(Icons.Rounded.Add, null) },
                        onClick = { pageMenuExpanded = false; projectBeingEdited = null; showProjectDialog = true },
                        modifier = Modifier.testTag("kanban_create_project")
                    )
                    DropdownMenuItem(
                        text = { Text("Ajouter une tâche ou un jalon") },
                        leadingIcon = { Icon(Icons.Rounded.Add, null) },
                        onClick = { pageMenuExpanded = false; onCreateTask(selectedProjectId.takeUnless { it == "all" }.orEmpty()) },
                        modifier = Modifier.testTag("kanban_add_item_menu")
                    )
                }
            }
        }

        AppleCard(contentPadding = PaddingValues(16.dp), cornerRadius = 20.dp) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KanbanSummaryMetric("${filteredTasks.size}", "éléments visibles", gradient.accentColor, Modifier.weight(1f))
                KanbanSummaryMetric("$completedCount", "terminées", AppleEmerald, Modifier.weight(1f))
                KanbanSummaryMetric("$overdueCount", "en retard", if (overdueCount > 0) AppleRose else MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                Box(Modifier.fillMaxWidth(completion).fillMaxHeight().background(gradient.accentColor))
            }
            Text("${(completion * 100).toInt()} % des tâches terminées", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }

        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = selectedProjectId == "all", onClick = { selectedProjectId = "all" }, label = { Text("Tous les projets") }, modifier = Modifier.testTag("kanban_project_all"))
            projects.forEach { project ->
                FilterChip(selected = selectedProjectId == project.id, onClick = { selectedProjectId = project.id }, label = { Text(project.title, maxLines = 1) }, modifier = Modifier.testTag("kanban_project_${project.id}"))
            }
        }
        if (selectedProject != null) {
            val project = selectedProject
            val statusLabel = when (project.status) {
                "completed" -> "Terminé"
                "on_hold" -> "En pause"
                else -> "En cours"
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth().testTag("kanban_project_details")
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(project.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "$statusLabel · ${shortKanbanDate(project.startDateIso)} → ${shortKanbanDate(project.dueDateIso)}" +
                                if (project.description.isNotBlank()) " · ${project.description.take(80)}" else "",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { projectBeingEdited = project; showProjectDialog = true }, modifier = Modifier.testTag("kanban_edit_selected_project")) {
                        Icon(Icons.Rounded.EditNote, contentDescription = "Modifier le projet", tint = gradient.accentColor)
                    }
                    IconButton(onClick = { projectPendingDeletion = project }, modifier = Modifier.testTag("kanban_delete_selected_project")) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Supprimer le projet", tint = AppleRose)
                    }
                }
            }
        }
        if (courses.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedCourseId == "all", onClick = { selectedCourseId = "all" }, label = { Text("Toutes les matières") }, modifier = Modifier.testTag("kanban_course_all"))
                courses.forEach { course ->
                    FilterChip(selected = selectedCourseId == course.id, onClick = { selectedCourseId = course.id }, label = { Text(course.code.ifBlank { course.title }, maxLines = 1) }, modifier = Modifier.testTag("kanban_course_${course.id}"))
                }
            }
        }

        if (filteredTasks.isEmpty() && selectedProject == null) {
            AppleCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(24.dp)) {
                Text("Aucun élément à afficher", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "Créez un projet ou ajoutez une tâche depuis le menu ⋮. Les tâches apparaîtront ici, regroupées par colonne.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KanbanColumn(
                    title = "À faire",
                    tasks = sortOpen,
                    projectsById = projectsById,
                    today = today,
                    tag = "kanban_column_todo",
                    onToggleTask = onToggleTask,
                    onDeleteTask = { taskPendingDeletion = it },
                )
                KanbanColumn(
                    title = "Terminées",
                    tasks = sortDone,
                    projectsById = projectsById,
                    today = today,
                    tag = "kanban_column_done",
                    onToggleTask = onToggleTask,
                    onDeleteTask = { taskPendingDeletion = it },
                )
            }
        }
    }

    taskPendingDeletion?.let { task ->
        AlertDialog(
            onDismissRequest = { taskPendingDeletion = null },
            title = { Text("Supprimer cet élément ?") },
            text = { Text("« ${task.title} » sera retiré du planning. Cette action est irréversible.") },
            confirmButton = {
                TextButton(onClick = { onDeleteTask(task.id); taskPendingDeletion = null }) {
                    Text("Supprimer", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { taskPendingDeletion = null }) { Text("Annuler") } }
        )
    }
    projectPendingDeletion?.let { project ->
        AlertDialog(
            onDismissRequest = { projectPendingDeletion = null },
            title = { Text("Supprimer le projet ?") },
            text = { Text("« ${project.title} » sera supprimé. Les tâches resteront dans le tableau sans être rattachées à ce projet.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteProject(project.id)
                    if (selectedProjectId == project.id) selectedProjectId = "all"
                    projectPendingDeletion = null
                }) { Text("Supprimer", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { projectPendingDeletion = null }) { Text("Annuler") } }
        )
    }
    if (showCreateChooser) {
        AlertDialog(
            onDismissRequest = { showCreateChooser = false },
            title = { Text("Ajouter au tableau") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        onClick = {
                            showCreateChooser = false
                            onCreateTask(selectedProjectId.takeUnless { it == "all" }.orEmpty())
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = gradient.softContainer,
                        modifier = Modifier.fillMaxWidth().testTag("kanban_fab_choose_task")
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Nouvelle tâche ou jalon", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = gradient.accentColor)
                            Text("Planifier une tâche avec date, priorité et catégorie", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Surface(
                        onClick = {
                            showCreateChooser = false
                            projectBeingEdited = null
                            showProjectDialog = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth().testTag("kanban_fab_choose_project")
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Nouveau projet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            Text("Regrouper plusieurs tâches sur une période donnée", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showCreateChooser = false }) { Text("Annuler") } }
        )
    }
    if (showProjectDialog) {
        ProjectEditorDialog(
            project = projectBeingEdited,
            onDismiss = { showProjectDialog = false },
            onCreate = onCreateProject,
            onUpdate = onUpdateProject
        )
    }
}

@Composable
private fun KanbanSummaryMetric(value: String, label: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun KanbanColumn(
    title: String,
    tasks: List<StudyTask>,
    projectsById: Map<String, StudyProject>,
    today: String,
    tag: String,
    onToggleTask: (StudyTask) -> Unit,
    onDeleteTask: (StudyTask) -> Unit,
) {
    val gradient = LocalLightGradient.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.width(280.dp).testTag(tag)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Surface(shape = CircleShape, color = gradient.softContainer) {
                    Text(
                        "${tasks.size}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = gradient.accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
            if (tasks.isEmpty()) {
                Text(
                    "Aucune tâche.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 18.dp, horizontal = 4.dp)
                )
            } else {
                tasks.forEach { task ->
                    KanbanTaskCard(
                        task = task,
                        project = task.projectId.takeIf { it.isNotBlank() }?.let(projectsById::get),
                        isOverdue = !task.completed && task.dueDateIso.isNotBlank() && task.dueDateIso < today,
                        onToggleTask = onToggleTask,
                        onDeleteTask = onDeleteTask,
                    )
                }
            }
        }
    }
}

@Composable
private fun KanbanTaskCard(
    task: StudyTask,
    project: StudyProject?,
    isOverdue: Boolean,
    onToggleTask: (StudyTask) -> Unit,
    onDeleteTask: (StudyTask) -> Unit,
) {
    val gradient = LocalLightGradient.current
    val priorityColor = when (task.priority) {
        "high" -> AppleRose
        "low" -> MaterialTheme.colorScheme.outline
        else -> AppleAmber
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().testTag("kanban_card_${task.id}")
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onToggleTask(task) }, modifier = Modifier.size(36.dp).testTag("kanban_toggle_${task.id}")) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = if (task.completed) "Réouvrir ${task.title}" else "Terminer ${task.title}",
                    tint = if (task.completed) AppleEmerald else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (task.category == "milestone") {
                        Icon(Icons.Rounded.Star, contentDescription = "Jalon", tint = AppleAmber, modifier = Modifier.size(14.dp).padding(end = 2.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        task.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val course = task.courseTitle.ifBlank { "Sans matière" }
                val date = task.dueDateIso.takeIf { it.isNotBlank() }?.let(::shortKanbanDate)
                Text(
                    listOfNotNull(course, date?.let { if (isOverdue) "en retard · $it" else it }).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOverdue) AppleRose else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier.size(8.dp).clip(CircleShape).background(priorityColor)
                    )
                    Text(
                        when (task.priority) { "high" -> "Haute"; "low" -> "Basse"; else -> "Moyenne" } + " · " + TaskCategory.fromKey(task.category).label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (project != null) {
                        Text("· ${project.title}", style = MaterialTheme.typography.labelSmall, color = gradient.accentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            IconButton(onClick = { onDeleteTask(task) }, modifier = Modifier.size(32.dp).testTag("kanban_delete_${task.id}")) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Supprimer ${task.title}", tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun shortKanbanDate(iso: String): String = runCatching {
    LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH))
}.getOrDefault(iso)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProjectEditorDialog(
    project: StudyProject?,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String) -> Unit,
    onUpdate: (StudyProject) -> Unit
) {
    var title by remember(project?.id) { mutableStateOf(project?.title.orEmpty()) }
    var description by remember(project?.id) { mutableStateOf(project?.description.orEmpty()) }
    var startDate by remember(project?.id) { mutableStateOf(project?.startDateIso ?: LocalDate.now().toString()) }
    var dueDate by remember(project?.id) { mutableStateOf(project?.dueDateIso ?: LocalDate.now().plusDays(30).toString()) }
    var status by remember(project?.id) { mutableStateOf(project?.status ?: "active") }
    var datePickerTarget by remember(project?.id) { mutableStateOf<String?>(null) }
    val datesValid = runCatching { !LocalDate.parse(dueDate).isBefore(LocalDate.parse(startDate)) }.getOrDefault(false)
    fun readableDate(value: String): String = runCatching {
        LocalDate.parse(value).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRENCH))
    }.getOrDefault(value)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (project == null) "Nouveau projet" else "Modifier le projet") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(title, { title = it }, label = { Text("Nom du projet") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it }, label = { Text("Description (facultative)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = readableDate(startDate),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Début") },
                        trailingIcon = { IconButton(onClick = { datePickerTarget = "start" }) { Icon(Icons.Rounded.CalendarMonth, contentDescription = "Choisir la date de début") } },
                        modifier = Modifier.weight(1f).clickable { datePickerTarget = "start" },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = readableDate(dueDate),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Échéance") },
                        trailingIcon = { IconButton(onClick = { datePickerTarget = "due" }) { Icon(Icons.Rounded.CalendarMonth, contentDescription = "Choisir l'échéance") } },
                        modifier = Modifier.weight(1f).clickable { datePickerTarget = "due" },
                        singleLine = true
                    )
                }
                if (!datesValid) Text("Vérifiez les dates : l'échéance doit suivre le début.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                if (project != null) {
                    Text("État du projet", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("active" to "En cours", "on_hold" to "En pause", "completed" to "Terminé").forEach { (key, label) ->
                            FilterChip(selected = status == key, onClick = { status = key }, label = { Text(label) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() && datesValid,
                onClick = {
                    if (project == null) onCreate(title.trim(), description.trim(), startDate, dueDate)
                    else onUpdate(project.copy(title = title.trim(), description = description.trim(), startDateIso = startDate, dueDateIso = dueDate, status = status))
                    onDismiss()
                }
            ) { Text(if (project == null) "Créer" else "Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
    datePickerTarget?.let { target ->
        val currentDate = if (target == "start") startDate else dueDate
        val initialMillis = runCatching {
            LocalDate.parse(currentDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { datePickerTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        if (target == "start") startDate = picked else dueDate = picked
                    }
                    datePickerTarget = null
                }) { Text("Choisir") }
            },
            dismissButton = { TextButton(onClick = { datePickerTarget = null }) { Text("Annuler") } }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
