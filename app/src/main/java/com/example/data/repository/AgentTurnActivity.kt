package com.example.data.repository

enum class AgentTurnPhase {
    REQUESTING, STREAMING, CHECKING_TOOL, AWAITING_APPROVAL, RUNNING_TOOL, RESUMING,
}

data class AgentActivity(
    val phase: AgentTurnPhase,
    val toolName: String? = null,
    val action: AgentActionLog? = null,
    val reasoningText: String = "",
)

/** Only locally observed events plus optional model thinking stream for display. */
data class AgentTurnProgress internal constructor(
    val messageId: String,
    val startedAtMillis: Long,
    internal val activity: AgentActivity = AgentActivity(AgentTurnPhase.REQUESTING),
    val tools: List<AgentActionLog> = emptyList(),
    val reasoningText: String = "",
) {
    internal fun record(event: AgentActivity): AgentTurnProgress = copy(
        activity = event,
        tools = event.action?.let { tools + it } ?: tools,
        reasoningText = if (event.reasoningText.isNotBlank()) event.reasoningText else reasoningText,
    )
}

/** Late events can update only the turn still owned by this conversation. */
internal fun AgentTurnProgress?.belongsTo(id: String): Boolean = this?.messageId == id

private val CLOSED_THINK_TAG_REGEX = Regex("""<think>([\s\S]*?)</think>""", RegexOption.IGNORE_CASE)
private val UNCLOSED_THINK_TAG_REGEX = Regex("""<think>([\s\S]*)$""", RegexOption.IGNORE_CASE)

/**
 * Separates inline `<think>...</think>` blocks (including unclosed streaming blocks)
 * from the visible assistant reply so thinking never leaks as raw text in the chat.
 */
internal fun extractAgentReasoning(raw: String): Pair<String?, String> {
    if (!raw.contains("<think", ignoreCase = true)) return null to raw
    val thoughts = mutableListOf<String>()
    var visible = CLOSED_THINK_TAG_REGEX.replace(raw) { match ->
        match.groupValues[1].trim().takeIf { it.isNotEmpty() }?.let { thoughts += it }
        ""
    }
    visible = UNCLOSED_THINK_TAG_REGEX.replace(visible) { match ->
        match.groupValues[1].trim().takeIf { it.isNotEmpty() }?.let { thoughts += it }
        ""
    }
    val combinedThoughts = thoughts.joinToString("\n\n").trim().takeIf { it.isNotEmpty() }
    val cleanVisible = visible
        .replace(Regex("\n{3,}"), "\n\n")
        .trimStart('\r', '\n')
    return combinedThoughts to cleanVisible
}

/** Accumulates display-safe text deltas and calls even if the last chunk carries neither. */
internal class AgentReplyBuffer<Call>(private val callKey: (Call) -> Any) {
    private val text = StringBuilder()
    private val calls = linkedMapOf<Any, Call>()
    var received: Boolean = false
        private set
    val reply: String get() = text.toString()
    val requestedCalls: List<Call> get() = calls.values.toList()

    fun append(delta: String?, toolCalls: List<Call>) {
        received = true
        if (delta != null) text.append(delta)
        for (call in toolCalls) calls[callKey(call)] = call
    }
}
