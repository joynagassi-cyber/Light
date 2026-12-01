package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.a2ui.A2uiMessageSurfaces
import com.example.a2ui.extractA2ui
import com.example.data.document.isAgentMarkdownDocument
import com.example.data.repository.AgentActionApproval
import com.example.data.repository.AgentActionLog
import com.example.data.repository.AgentChatMessage
import com.example.data.repository.AgentPlanPreview
import com.example.data.repository.AgentTurnPhase
import com.example.data.repository.AgentTurnProgress
import com.example.data.repository.extractAgentReasoning
import com.example.ui.theme.AppleRose
import com.example.ui.theme.LocalLightGradient

/**
 * Fil de conversation natif de Light Agent. Light conserve sa propre liste de messages
 * ([AgentChatMessage]) comme source de vérité ; ce composant se contente de la rendre —
 * aucun SDK de chat tiers ni appel réseau n'est requis ici.
 */
@Composable
internal fun AgentMessageFeed(
    messages: List<AgentChatMessage>,
    approval: AgentActionApproval?,
    progress: AgentTurnProgress?,
    isBusy: Boolean,
    onResolveApproval: (actionId: String, approved: Boolean) -> Unit,
    onOpenDocument: (messageId: String) -> Unit,
    onSaveToLibrary: ((AgentChatMessage) -> Unit)?,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (messages.isEmpty() && !isBusy) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                "Light Agent vous attend…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 48.dp).testTag("agent_empty_state")
            )
        }
        return
    }

    val liveMessageId = if (isBusy) progress?.messageId else null
    val hasLiveAssistantMessage = liveMessageId != null && messages.any { it.id == liveMessageId && !it.isUser }
    val showFallbackBusyRow = isBusy && !hasLiveAssistantMessage
    val listState = rememberLazyListState()
    val itemCount = messages.size + (if (showFallbackBusyRow) 1 else 0) + (if (!isBusy && messages.lastOrNull()?.isError == true && onRetry != null) 1 else 0)
    val lastTextLength = messages.lastOrNull()?.text?.length ?: 0
    val liveTools = progress?.tools?.size ?: 0
    val liveReasoningLength = progress?.reasoningText?.length ?: 0

    LaunchedEffect(itemCount, lastTextLength, liveTools, liveReasoningLength) {
        if (itemCount > 0) {
            listState.animateScrollToItem(itemCount - 1)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val lastAssistantId = messages.lastOrNull { !it.isUser }?.id
        val approvalTargetId = liveMessageId ?: lastAssistantId

        items(messages.size, key = { index -> messages[index].id }) { index ->
            val message = messages[index]
            val isLive = message.id == liveMessageId && !message.isUser
            if (message.isUser) {
                UserMessageRow(message)
            } else {
                AssistantMessageBlock(
                    message = message,
                    approval = if (approval != null && message.id == approvalTargetId) approval else null,
                    progress = if (isLive) progress else null,
                    liveToolLogs = if (isLive && progress != null) progress.tools.drop(message.actions.size) else emptyList(),
                    isLive = isLive,
                    onResolveApproval = onResolveApproval,
                    onOpenDocument = onOpenDocument,
                    onSaveToLibrary = onSaveToLibrary,
                )
            }
        }

        if (showFallbackBusyRow) {
            item(key = "agent_busy_footer") {
                BusyFooterRow(progress = progress)
            }
        } else if (!isBusy && messages.lastOrNull()?.isError == true && onRetry != null) {
            item(key = "agent_retry_footer") {
                Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    TextButton(onClick = onRetry, modifier = Modifier.testTag("agent_retry_button")) {
                        Text("Réessayer", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private val UserBubbleShape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)
private val AssistantBubbleShape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)

@Composable
private fun UserMessageRow(message: AgentChatMessage) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Surface(
            shape = UserBubbleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            tonalElevation = 1.dp,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .padding(start = 48.dp),
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp).testTag("agent_user_message"),
            )
        }
    }
}

@Composable
private fun AssistantMessageBlock(
    message: AgentChatMessage,
    approval: AgentActionApproval?,
    progress: AgentTurnProgress?,
    liveToolLogs: List<AgentActionLog>,
    isLive: Boolean,
    onResolveApproval: (actionId: String, approved: Boolean) -> Unit,
    onOpenDocument: (messageId: String) -> Unit,
    onSaveToLibrary: ((AgentChatMessage) -> Unit)?,
) {
    val gradient = LocalLightGradient.current
    val (inlineReasoning, visibleWithoutThink) = remember(message.text) {
        extractAgentReasoning(message.text)
    }
    val combinedReasoning = remember(isLive, progress?.reasoningText, message.reasoning, inlineReasoning) {
        when {
            isLive -> progress?.reasoningText?.takeIf { it.isNotBlank() } ?: inlineReasoning.orEmpty()
            message.reasoning.isNotBlank() -> message.reasoning
            else -> inlineReasoning.orEmpty()
        }
    }
    val extraction = remember(visibleWithoutThink) { extractA2ui(visibleWithoutThink) }
    val cleanText = extraction.cleanText.let { if (it == "…" && isLive) "" else it }

    Surface(
        shape = AssistantBubbleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(
            0.7.dp,
            if (message.isError) MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(gradient.softContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = gradient.accentColor,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Text(
                    text = "Light",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (!isLive && (message.elapsedMillis ?: 0L) > 0L) {
                    Text(
                        text = formatAgentActivityTime(message.elapsedMillis ?: 0L),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            AgentActivityPanel(
                messageId = message.id,
                live = progress,
                completedActions = message.actions,
                completedMillis = if (!isLive) message.elapsedMillis else null,
                reasoningText = combinedReasoning,
            )

            message.actions.forEachIndexed { index, log ->
                ToolLogRow(log = log, pending = false, index = index)
            }

            liveToolLogs.forEachIndexed { index, log ->
                ToolLogRow(log = log, pending = true, index = message.actions.size + index)
            }

            approval?.let { pending ->
                AgentApprovalCard(approval = pending, onResolve = onResolveApproval)
            }

            if (extraction.blocks.isNotEmpty()) {
                A2uiMessageSurfaces(
                    messageId = message.id,
                    extraction = extraction,
                    isGenerating = isLive,
                )
            }

            if (message.isError) {
                Text(
                    text = cleanText.ifBlank { message.text },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("agent_message_content"),
                )
            } else if (cleanText.isNotBlank()) {
                if (isAgentMarkdownDocument(cleanText)) {
                    AgentMessageDocumentCard(
                        text = cleanText,
                        streaming = isLive,
                        onOpen = { onOpenDocument(message.id) },
                    )
                } else {
                    AgentMarkdown(cleanText, Modifier.testTag("agent_message_content"))
                }
            } else if (isLive && progress == null && message.actions.isEmpty() && liveToolLogs.isEmpty() && approval == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Light rédige…",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("agent_generating_placeholder"),
                    )
                }
            }

            message.planPreview?.let { plan -> AgentPlanPreviewCard(plan) }

            if (!isLive && !message.isError && onSaveToLibrary != null && cleanText.length > 20) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = { onSaveToLibrary(message) },
                        modifier = Modifier.testTag("save_to_library_${message.id}"),
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Enregistrer dans la bibliothèque", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolLogRow(log: AgentActionLog, pending: Boolean, index: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (pending) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 1.6.dp,
                color = MaterialTheme.colorScheme.primary,
            )
        } else if (log.succeeded) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = AppleRose,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        val duration = log.elapsedMillis?.let { ms -> val tenths = ms / 100; " · ${tenths / 10}.${tenths % 10} s" } ?: ""
        Text(
            text = log.label + duration + if (pending) "…" else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("agent_tool_log_$index"),
        )
    }
}

@Composable
private fun AgentApprovalCard(
    approval: AgentActionApproval,
    onResolve: (actionId: String, approved: Boolean) -> Unit,
) {
    val isDestructive = approval.destructive
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isDestructive) MaterialTheme.colorScheme.error.copy(alpha = 0.55f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag("agent_approval_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isDestructive) Icons.Rounded.Warning else Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = approval.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
            approval.details.forEach { (key, value) ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "$key :",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 110.dp).padding(end = 8.dp),
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (isDestructive) {
                Text(
                    text = "Action irréversible : cette suppression ne peut pas être annulée depuis Light.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("agent_approval_destructive_note"),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = { onResolve(approval.id, false) },
                    modifier = Modifier.testTag("agent_approval_decline"),
                ) {
                    Text("Refuser", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = { onResolve(approval.id, true) },
                    shape = CircleShape,
                    color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("agent_approval_allow"),
                ) {
                    Text(
                        text = "Autoriser",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDestructive) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BusyFooterRow(progress: AgentTurnProgress?) {
    val label = when (progress?.activity?.phase) {
        AgentTurnPhase.REQUESTING -> "Connexion au modèle…"
        AgentTurnPhase.STREAMING -> "Light rédige…"
        AgentTurnPhase.CHECKING_TOOL -> "Prépare « ${progress.activity.toolName ?: "outil"} »…"
        AgentTurnPhase.RUNNING_TOOL -> "Exécute « ${progress.activity.toolName ?: "outil"} »…"
        AgentTurnPhase.AWAITING_APPROVAL -> "En attente de votre accord…"
        AgentTurnPhase.RESUMING -> "Light rédige…"
        null -> "Light rédige…"
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, top = 2.dp)) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            strokeWidth = 1.8.dp,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("agent_busy_indicator"),
        )
    }
}

@Composable
internal fun AgentPlanPreviewCard(plan: AgentPlanPreview) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("agent_plan_preview"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(plan.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (plan.summary.isNotBlank()) {
                Text(
                    plan.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            plan.items.forEachIndexed { index, item ->
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            "${index + 1}. ${item.title}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (item.detail.isNotBlank()) {
                            Text(
                                item.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val metadata = buildList {
                            if (item.dateIso.isNotBlank()) add(item.dateIso)
                            if (item.estimatedMinutes > 0) add("${item.estimatedMinutes} min")
                            add("Priorité ${item.priority}")
                        }.joinToString(" · ")
                        Text(metadata, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Text(
                "Aperçu uniquement : aucune tâche n'est créée tant que vous ne l'autorisez pas dans une carte d'action.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
