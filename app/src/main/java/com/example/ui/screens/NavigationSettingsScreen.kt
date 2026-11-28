package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.data.model.NavigationLayout
import com.example.data.model.NavigationOptions
import com.example.ui.components.AppleCard
import com.example.ui.theme.LightSpacing
import com.example.ui.theme.LightTouchTarget
import com.example.ui.theme.LocalLightGradient

internal fun navigationIcon(id: String?): ImageVector? = when (id) {
    "bookmark" -> Icons.Rounded.Bookmark
    "star" -> Icons.Rounded.Star
    "circle" -> Icons.Rounded.Circle
    "bolt" -> Icons.Rounded.Bolt
    "home" -> Icons.Rounded.Home
    "calendar" -> Icons.Rounded.DateRange
    "timer" -> Icons.Rounded.Timer
    "grid" -> Icons.Rounded.GridView
    "book" -> Icons.Rounded.Description
    "auto_awesome" -> Icons.Rounded.AutoAwesome
    "search" -> Icons.Rounded.Search
    "bar_chart" -> Icons.Rounded.BarChart
    "self_improvement" -> Icons.Rounded.SelfImprovement
    "event" -> Icons.Rounded.Event
    "date_range" -> Icons.Rounded.DateRange
    "school" -> Icons.Rounded.School
    "insights" -> Icons.Rounded.Insights
    else -> null
}

private fun navigationIconLabel(id: String?) = when (id) {
    "bookmark" -> "Marque-page"
    "star" -> "Étoile"
    "circle" -> "Cercle"
    "bolt" -> "Éclair"
    "home" -> "Accueil"
    "calendar" -> "Calendrier"
    "timer" -> "Focus"
    "grid" -> "Matrice"
    "book" -> "Bibliothèque"
    "auto_awesome" -> "Agent IA"
    "search" -> "Recherche"
    "bar_chart" -> "Progrès"
    "self_improvement" -> "Habitudes"
    "event" -> "Échéances"
    "date_range" -> "Projets"
    "school" -> "Profils Focus"
    "insights" -> "Analytics"
    else -> "Par défaut"
}

@Composable
internal fun SettingsPageHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LightSpacing.one)) {
        IconButton(onClick = onBack, modifier = Modifier.testTag("settings_page_back")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour")
        }
        Text(title, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
internal fun NavigationSettingsScreen(
    layout: NavigationLayout,
    labels: Map<String, String>,
    defaultIcons: Map<String, ImageVector>,
    onSave: (NavigationLayout) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gradient = LocalLightGradient.current
    // While the user is editing, don't replace the draft with an incoming sync update.
    var edits by remember { mutableStateOf<NavigationLayout?>(null) }
    val draft = edits ?: layout
    val currentDraftState = rememberUpdatedState(draft)

    var draggedRoute by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val itemHeights = remember { mutableStateMapOf<String, Int>() }

    val visibleList = draft.visible
    val overflowList = draft.overflow

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = draggedRoute == null)
            .padding(LightSpacing.two)
            .testTag("navigation_settings_page"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SettingsPageHeader("Barre de navigation", onBack)
            TextButton(
                onClick = { edits = NavigationLayout() },
                enabled = draft != NavigationLayout(),
                modifier = Modifier
                    .defaultMinSize(minHeight = LightTouchTarget.minimum)
                    .testTag("nav_reset_layout")
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Réinitialiser")
            }
        }

        Text(
            text = "Maintenez et glissez la poignée ≡ pour réordonner en drag & drop, et activez ou désactivez les pages. Les 4 premières pages actives apparaissent dans la barre inférieure ; les suivantes dans la barre supérieure (⋯).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Live two-tier bottom bar preview
        AppleCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("nav_live_preview_card"),
            cornerRadius = 20.dp
        ) {
            Text(
                text = "APERÇU EN DIRECT",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = gradient.accentColor
            )
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Barre supérieure · bouton ⋯ (${overflowList.size} page(s) excédente(s))",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (overflowList.isEmpty()) {
                Text(
                    text = "Aucune page excédente — activez-en plus de 4 pour remplir la barre supérieure.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    overflowList.forEach { route ->
                        val icon = navigationIcon(draft.icons[route]) ?: defaultIcons[route] ?: Icons.Rounded.Circle
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = labels[route] ?: route,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Barre inférieure (${visibleList.size} / ${NavigationOptions.maxVisible} + Explorer + ⋯)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                visibleList.forEach { route ->
                    val icon = navigationIcon(draft.icons[route]) ?: defaultIcons[route] ?: Icons.Rounded.Circle
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = gradient.softContainer,
                        border = BorderStroke(0.8.dp, gradient.accentColor.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp), tint = gradient.accentColor)
                            Text(
                                text = labels[route] ?: route,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = gradient.accentColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Draggable + Toggleable Page List
        draft.order.forEachIndexed { index, route ->
            key(route) {
                val name = labels[route] ?: route
                val visible = route !in draft.hidden
                val visiblePos = visibleList.indexOf(route)
                val isLowerBar = visible && visiblePos in 0 until NavigationOptions.maxVisible
                val isUpperBar = visible && !isLowerBar
                val isDragging = draggedRoute == route
                var showIcons by remember { mutableStateOf(false) }

                val zoneBadgeText = when {
                    !visible -> "Désactivée · Explorer"
                    isLowerBar -> "Barre inférieure #${visiblePos + 1}"
                    else -> "Barre supérieure (⋯)"
                }
                val zoneBadgeBg = when {
                    !visible -> MaterialTheme.colorScheme.surfaceVariant
                    isLowerBar -> gradient.softContainer
                    else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                }
                val zoneBadgeFg = when {
                    !visible -> MaterialTheme.colorScheme.onSurfaceVariant
                    isLowerBar -> gradient.accentColor
                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isDragging) 1.8.dp else 0.8.dp,
                        color = if (isDragging) gradient.accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
                    ),
                    shadowElevation = if (isDragging) 10.dp else 1.5.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 10f else 0f)
                        .onSizeChanged { size ->
                            itemHeights[route] = size.height
                        }
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffsetY else 0f
                            scaleX = if (isDragging) 1.02f else 1f
                            scaleY = if (isDragging) 1.02f else 1f
                        }
                        .testTag("nav_item_card_$route")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Dedicated Drag & Drop handle
                            Box(
                                modifier = Modifier
                                    .size(LightTouchTarget.minimum)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isDragging) gradient.softContainer
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    )
                                    .pointerInput(route) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggedRoute = route
                                                dragOffsetY = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount.y
                                                val liveDraft = currentDraftState.value
                                                val curIdx = liveDraft.order.indexOf(route)
                                                if (curIdx >= 0) {
                                                    val fallbackH = (itemHeights[route] ?: 160).toFloat()
                                                    val nextRoute = liveDraft.order.getOrNull(curIdx + 1)
                                                    val prevRoute = liveDraft.order.getOrNull(curIdx - 1)
                                                    val nextH = (nextRoute?.let { itemHeights[it] }?.toFloat() ?: fallbackH)
                                                    val prevH = (prevRoute?.let { itemHeights[it] }?.toFloat() ?: fallbackH)
                                                    if (nextRoute != null && dragOffsetY > nextH * 0.55f) {
                                                        edits = liveDraft.move(route, +1)
                                                        dragOffsetY -= nextH
                                                    } else if (prevRoute != null && dragOffsetY < -prevH * 0.55f) {
                                                        edits = liveDraft.move(route, -1)
                                                        dragOffsetY += prevH
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                draggedRoute = null
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggedRoute = null
                                                dragOffsetY = 0f
                                            }
                                        )
                                    }
                                    .semantics { contentDescription = "Glisser pour réordonner $name" }
                                    .testTag("nav_drag_handle_$route"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragIndicator,
                                    contentDescription = null,
                                    tint = if (isDragging) gradient.accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (visible) gradient.softContainer
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = navigationIcon(draft.icons[route]) ?: defaultIcons[route] ?: Icons.Rounded.Circle,
                                    contentDescription = null,
                                    tint = if (visible) gradient.accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (visible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (route == "home") {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = "Toujours actif",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = zoneBadgeBg
                                ) {
                                    Text(
                                        text = zoneBadgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = zoneBadgeFg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Switch(
                                checked = visible,
                                onCheckedChange = { edits = draft.setVisible(route, it) },
                                enabled = route != "home" && (!visible || draft.hidden.size < NavigationOptions.maxHidden),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = gradient.accentColor
                                ),
                                modifier = Modifier
                                    .testTag("nav_visible_$route")
                                    .semantics { contentDescription = "Afficher $name" }
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 52.dp, top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                TextButton(
                                    onClick = { showIcons = true },
                                    modifier = Modifier.testTag("nav_icon_$route")
                                ) {
                                    Text("Icône : ${navigationIconLabel(draft.icons[route])}")
                                }
                                DropdownMenu(expanded = showIcons, onDismissRequest = { showIcons = false }) {
                                    (listOf(null) + NavigationOptions.icons).forEach { icon ->
                                        DropdownMenuItem(
                                            text = { Text(navigationIconLabel(icon)) },
                                            leadingIcon = {
                                                Icon(
                                                    navigationIcon(icon) ?: defaultIcons[route] ?: Icons.Rounded.Circle,
                                                    null
                                                )
                                            },
                                            onClick = {
                                                showIcons = false
                                                edits = draft.copy(
                                                    icons = if (icon == null) draft.icons - route else draft.icons + (route to icon)
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { edits = draft.move(route, -1) },
                                enabled = index > 0,
                                modifier = Modifier
                                    .size(LightTouchTarget.minimum)
                                    .testTag("nav_up_$route")
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, "Remonter $name")
                            }
                            IconButton(
                                onClick = { edits = draft.move(route, 1) },
                                enabled = index < draft.order.lastIndex,
                                modifier = Modifier
                                    .size(LightTouchTarget.minimum)
                                    .testTag("nav_down_$route")
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, "Descendre $name")
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = "Les pages désactivées restent accessibles à tout moment depuis Explorer.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Button(
            onClick = { onSave(draft.normalized()) },
            enabled = draft != layout,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = gradient.accentColor,
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("save_navigation_layout")
        ) {
            Text("Enregistrer", fontWeight = FontWeight.Bold)
        }
    }
}
