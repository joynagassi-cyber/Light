package com.example.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.AgentActionLog
import com.example.data.repository.AgentToolContract
import com.example.data.repository.AgentTurnPhase
import com.example.data.repository.AgentTurnProgress
import com.example.ui.theme.AppleEmerald
import com.example.ui.theme.AppleRose
import com.example.ui.theme.LocalLightGradient
import kotlinx.coroutines.delay

private fun AgentTurnPhase?.activityLabel(hasReasoning: Boolean) = when (this) {
    AgentTurnPhase.STREAMING -> "Rédaction en cours"
    AgentTurnPhase.CHECKING_TOOL -> "Analyse des outils disponibles"
    AgentTurnPhase.AWAITING_APPROVAL -> "En attente de votre validation"
    AgentTurnPhase.RUNNING_TOOL -> "Exécution d’un outil"
    AgentTurnPhase.RESUMING -> "Reprise de la réflexion"
    AgentTurnPhase.REQUESTING -> if (hasReasoning) "Réflexion approfondie…" else "Réflexion en cours…"
    null -> "Réflexion terminée"
}

internal fun formatAgentActivityTime(elapsedMillis: Long): String {
    val seconds = elapsedMillis.coerceAtLeast(0) / 1000L
    return if (seconds < 60) "${seconds} s" else "${seconds / 60} min ${seconds % 60} s"
}

@Composable
internal fun AgentActivityPanel(
    messageId: String,
    live: AgentTurnProgress?,
    completedActions: List<AgentActionLog>,
    completedMillis: Long?,
    reasoningText: String = "",
) {
    val effectiveReasoning = remember(live?.reasoningText, reasoningText) {
        (live?.reasoningText?.takeIf { it.isNotBlank() } ?: reasoningText).trim()
    }
    if (live == null && completedActions.isEmpty() && completedMillis == null && effectiveReasoning.isBlank()) return

    val gradient = LocalLightGradient.current
    var expanded by rememberSaveable(messageId) { mutableStateOf(live != null) }
    val startedAt = live?.startedAtMillis
    var elapsed by remember(startedAt, completedMillis) { mutableLongStateOf(completedMillis ?: 0L) }
    LaunchedEffect(startedAt) {
        if (startedAt != null) while (true) {
            elapsed = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0)
            delay(500)
        }
    }
    val isThinking = live != null
    val label = live?.activity?.phase?.let { it.activityLabel(effectiveReasoning.isNotBlank()) } ?: when {
        completedActions.isNotEmpty() -> "Outils utilisés · ${completedActions.size}"
        effectiveReasoning.isNotBlank() -> "Réflexion terminée"
        else -> "Répondu"
    }
    val actions = live?.tools ?: completedActions
    val infiniteTransition = rememberInfiniteTransition(label = "thinkingDots")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dotAlpha",
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isThinking) gradient.softContainer.copy(alpha = 0.72f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
        border = BorderStroke(
            0.7.dp,
            if (isThinking) gradient.accentColor.copy(alpha = 0.34f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agent_thinking_panel"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(gradient.accentColor.copy(alpha = if (isThinking) 0.18f else 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = gradient.accentColor,
                        modifier = Modifier
                            .size(16.dp)
                            .alpha(if (isThinking) dotAlpha else 1f),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { if (isThinking) liveRegion = LiveRegionMode.Polite },
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (startedAt != null || completedMillis != null) {
                            Text(
                                text = formatAgentActivityTime(elapsed),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (actions.isNotEmpty()) {
                            Text(
                                text = "· ${actions.size} outil${if (actions.size > 1) "s" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isThinking) {
                            Text(
                                text = "· en réflexion",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = gradient.accentColor,
                            )
                        }
                    }
                }
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("agent_activity_toggle"),
                ) {
                    Text(if (expanded) "Masquer" else "Détails")
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Replier" else "Afficher",
                    )
                }
            }

            if (isThinking) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(3) { idx ->
                        val alpha = when (idx) {
                            0 -> dotAlpha
                            1 -> (dotAlpha * 0.8f + 0.2f).coerceIn(0.3f, 1f)
                            else -> (1.1f - dotAlpha).coerceIn(0.3f, 1f)
                        }
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(gradient.accentColor.copy(alpha = alpha))
                        )
                    }
                    Text(
                        text = when (live?.activity?.phase) {
                            AgentTurnPhase.CHECKING_TOOL, AgentTurnPhase.RUNNING_TOOL ->
                                "Exécution de « ${live.activity.toolName ?: "outil"} »…"
                            AgentTurnPhase.STREAMING -> "Mise en forme de la réponse…"
                            AgentTurnPhase.AWAITING_APPROVAL -> "Action en attente de votre validation…"
                            else -> "Analyse de votre demande et structuration…"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 2.dp, bottom = 2.dp)
                        .testTag("agent_activity_details"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Parcours de réflexion",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (effectiveReasoning.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = effectiveReasoning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    live?.activity?.toolName?.let { name ->
                        val title = AgentToolContract[name]?.description?.substringBefore(". Demander confirmation")
                            ?: "Outil en cours d’évaluation"
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = title.removeSuffix("."),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    if (actions.isEmpty()) {
                        if (effectiveReasoning.isBlank()) {
                            Text(
                                text = "Aucun outil sollicité pour ce tour — réponse directe.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        actions.forEach { action ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 0.5.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (action.succeeded) AppleEmerald else AppleRose)
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(action.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                        Text(
                                            text = if (action.succeeded) "Exécuté avec succès" else "Non effectué",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (action.succeeded) AppleEmerald else AppleRose,
                                        )
                                    }
                                    action.elapsedMillis?.let {
                                        Text(
                                            text = formatAgentActivityTime(it),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
