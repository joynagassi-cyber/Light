package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.extractAgentReasoning
import com.example.ui.theme.LightSpacing
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text as MarkdownText
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.Parser

private const val MAX_RENDERED_MARKDOWN = 32_768
private const val MAX_MARKDOWN_DEPTH = 16
private val markdownParser = Parser.builder().build()

internal sealed interface AgentMarkdownBlock {
    data class Text(val text: AnnotatedString, val heading: Int? = null, val indent: Int = 0) : AgentMarkdownBlock
    data class Code(val text: String, val language: String?) : AgentMarkdownBlock
    data class Math(val text: String, val display: Boolean) : AgentMarkdownBlock
    data class Diagram(val text: String, val kind: String) : AgentMarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : AgentMarkdownBlock
    data object Rule : AgentMarkdownBlock
}

private fun Node.children(): Sequence<Node> = generateSequence(firstChild) { it.next }

private val INLINE_MATH_REPLACEMENTS = listOf(
    "\\times" to "×",
    "\\cdot" to "·",
    "\\div" to "÷",
    "\\pm" to "±",
    "\\leq" to "≤",
    "\\le" to "≤",
    "\\geq" to "≥",
    "\\ge" to "≥",
    "\\neq" to "≠",
    "\\approx" to "≈",
    "\\infty" to "∞",
    "\\alpha" to "α",
    "\\beta" to "β",
    "\\gamma" to "γ",
    "\\delta" to "δ",
    "\\theta" to "θ",
    "\\lambda" to "λ",
    "\\mu" to "μ",
    "\\pi" to "π",
    "\\sigma" to "σ",
    "\\omega" to "ω",
    "\\sum" to "∑",
    "\\prod" to "∏",
    "\\int" to "∫",
    "\\sqrt" to "√",
    "\\to" to "→",
    "\\rightarrow" to "→",
    "\\leftarrow" to "←",
    "\\Rightarrow" to "⇒",
    "\\in" to "∈",
    "\\notin" to "∉",
    "\\subset" to "⊂",
    "\\forall" to "∀",
    "\\exists" to "∃",
)

private fun beautifyInlineLatex(raw: String): String {
    var out = raw.trim()
    for ((cmd, symbol) in INLINE_MATH_REPLACEMENTS) {
        out = out.replace(cmd, symbol)
    }
    return out
        .replace(Regex("""\\frac\{([^}]+)\}\{([^}]+)\}"""), "($1)/($2)")
        .replace("\\left", "")
        .replace("\\right", "")
        .replace(Regex("""\\text\{([^}]+)\}"""), "$1")
}

private val INLINE_DOLLAR_MATH_REGEX = Regex("""(?<!\\)\$([^$\n]{1,200}?)(?<!\\)\$""")

private fun AnnotatedString.Builder.appendFormattedTextLiteral(literal: String) {
    if (!literal.contains('$')) {
        append(literal)
        return
    }
    var last = 0
    for (match in INLINE_DOLLAR_MATH_REGEX.findAll(literal)) {
        val inner = match.groupValues[1]
        // Skip likely currency values like "$10 and $20" where inner starts with digits/whitespace
        val looksLikeCurrencySpan = inner.firstOrNull()?.isWhitespace() == true ||
            (inner.firstOrNull()?.isDigit() == true && !inner.any { it in "=+-*/^_\\()" })
        if (looksLikeCurrencySpan) continue
        if (match.range.first > last) append(literal.substring(last, match.range.first))
        withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)) {
            append(beautifyInlineLatex(inner))
        }
        last = match.range.last + 1
    }
    if (last < literal.length) append(literal.substring(last))
}

private fun AnnotatedString.Builder.appendInline(node: Node, depth: Int) {
    if (depth >= MAX_MARKDOWN_DEPTH) return
    when (node) {
        is MarkdownText -> appendFormattedTextLiteral(node.literal)
        is Code -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(node.literal) }
        is StrongEmphasis -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { node.children().forEach { appendInline(it, depth + 1) } }
        is Emphasis -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { node.children().forEach { appendInline(it, depth + 1) } }
        // Links and images are labels only: this renderer never opens a URI or fetches a remote image.
        is Link -> withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { node.children().forEach { appendInline(it, depth + 1) } }
        is Image -> { append("[Image : "); node.children().forEach { appendInline(it, depth + 1) }; append("]") }
        is SoftLineBreak -> append('\n')
        is HardLineBreak -> append('\n')
        is HtmlInline -> append(node.literal)
        else -> node.children().forEach { appendInline(it, depth + 1) }
    }
}

private fun codeBlockToMarkdownBlock(info: String, literal: String): AgentMarkdownBlock {
    val lang = info.substringBefore(' ').trim().lowercase().take(24)
    return when (lang) {
        "math", "latex", "katex" -> AgentMarkdownBlock.Math(literal.trim(), display = true)
        "mermaid" -> AgentMarkdownBlock.Diagram(literal.trim(), "mermaid")
        "excalidraw" -> AgentMarkdownBlock.Diagram(literal.trim(), "excalidraw")
        "openui" -> AgentMarkdownBlock.Diagram(literal.trim(), "openui")
        else -> AgentMarkdownBlock.Code(literal, lang.ifBlank { null })
    }
}

private fun splitPipeRow(line: String): List<String> =
    line.trim()
        .removePrefix("|")
        .removeSuffix("|")
        .split('|')
        .map { it.trim() }

private val TABLE_SEPARATOR_REGEX = Regex("""^\|?(\s*:?-{3,}:?\s*\|)+\s*:?-{3,}:?\s*\|?$""")

private sealed interface MarkdownSegment {
    data class Prose(val text: String) : MarkdownSegment
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownSegment
    data class DisplayMath(val latex: String) : MarkdownSegment
}

private fun splitTablesAndDisplayMath(input: String): List<MarkdownSegment> {
    val lines = input.lines()
    val segments = mutableListOf<MarkdownSegment>()
    val prose = StringBuilder()
    var inFence = false
    var i = 0

    fun flushProse() {
        val text = prose.toString().trim()
        if (text.isNotEmpty()) segments += MarkdownSegment.Prose(text)
        prose.setLength(0)
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            inFence = !inFence
            prose.appendLine(line)
            i++
            continue
        }
        if (!inFence) {
            // Standalone $$...$$ display math block
            if (trimmed.startsWith("$$")) {
                val sameLineClose = trimmed.length > 4 && trimmed.endsWith("$$")
                if (sameLineClose) {
                    flushProse()
                    segments += MarkdownSegment.DisplayMath(trimmed.removePrefix("$$").removeSuffix("$$").trim())
                    i++
                    continue
                }
                val endIdx = (i + 1 until lines.size).firstOrNull { lines[it].trim().endsWith("$$") }
                if (endIdx != null) {
                    flushProse()
                    val body = buildString {
                        appendLine(trimmed.removePrefix("$$"))
                        for (k in (i + 1) until endIdx) appendLine(lines[k])
                        append(lines[endIdx].trim().removeSuffix("$$"))
                    }.trim()
                    segments += MarkdownSegment.DisplayMath(body)
                    i = endIdx + 1
                    continue
                }
            }

            // GFM pipe table detection (header + separator row)
            if (trimmed.contains('|') && i + 1 < lines.size && TABLE_SEPARATOR_REGEX.matches(lines[i + 1].trim())) {
                val headers = splitPipeRow(trimmed)
                if (headers.isNotEmpty()) {
                    flushProse()
                    i += 2
                    val rows = mutableListOf<List<String>>()
                    while (i < lines.size) {
                        val rowTrimmed = lines[i].trim()
                        if (rowTrimmed.isEmpty() || !rowTrimmed.contains('|')) break
                        val cells = splitPipeRow(rowTrimmed)
                        val normalized = List(headers.size) { col -> cells.getOrElse(col) { "" } }
                        rows += normalized
                        i++
                    }
                    segments += MarkdownSegment.Table(headers, rows)
                    continue
                }
            }
        }
        prose.appendLine(line)
        i++
    }
    flushProse()
    return segments
}

internal fun parseAgentMarkdown(input: String): List<AgentMarkdownBlock> = buildList {
    val sanitized = extractAgentReasoning(input).second
    val plain = sanitized.take(MAX_RENDERED_MARKDOWN)

    fun addNode(node: Node, depth: Int, indent: Int = 0, prefix: String = "") {
        if (depth >= MAX_MARKDOWN_DEPTH) return
        when (node) {
            is FencedCodeBlock -> add(codeBlockToMarkdownBlock(node.info.orEmpty(), node.literal))
            is IndentedCodeBlock -> add(AgentMarkdownBlock.Code(node.literal, null))
            is ThematicBreak -> add(AgentMarkdownBlock.Rule)
            is HtmlBlock -> add(AgentMarkdownBlock.Text(AnnotatedString(node.literal.trimEnd()), indent = indent))
            is Heading, is Paragraph -> {
                add(
                    AgentMarkdownBlock.Text(
                        text = buildAnnotatedString {
                            append(prefix)
                            node.children().forEach { appendInline(it, 0) }
                        },
                        heading = (node as? Heading)?.level,
                        indent = indent,
                    )
                )
            }
            is BlockQuote -> node.children().forEach { addNode(it, depth + 1, indent + 1, "› ") }
            is BulletList, is OrderedList -> node.children().forEachIndexed { index, item ->
                val marker = if (node is OrderedList) "${(node.markerStartNumber ?: 1).toLong() + index}. " else "• "
                item.children().forEachIndexed { partIndex, child ->
                    addNode(child, depth + 1, indent + 1, if (partIndex == 0) marker else "")
                }
            }
            else -> node.children().forEach { addNode(it, depth + 1, indent, prefix) }
        }
    }

    splitTablesAndDisplayMath(plain).forEach { segment ->
        when (segment) {
            is MarkdownSegment.Prose -> addNode(markdownParser.parse(segment.text), 0)
            is MarkdownSegment.Table -> add(AgentMarkdownBlock.Table(segment.headers, segment.rows))
            is MarkdownSegment.DisplayMath -> add(AgentMarkdownBlock.Math(segment.latex, display = true))
        }
    }
    if (sanitized.length > MAX_RENDERED_MARKDOWN) {
        add(AgentMarkdownBlock.Text(AnnotatedString("Affichage limité : le message complet est conservé dans l’historique.")))
    }
}

@Composable
internal fun AgentMarkdown(text: String, modifier: Modifier = Modifier) {
    val blocks = remember(text) { parseAgentMarkdown(text) }
    SelectionContainer(modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(LightSpacing.one)) {
            blocks.forEachIndexed { index, block ->
                when (block) {
                    is AgentMarkdownBlock.Text -> {
                        val style = when (block.heading) {
                            1, 2 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            3, 4, 5, 6 -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            else -> MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp)
                        }
                        Text(
                            text = block.text,
                            style = style,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .padding(start = LightSpacing.one * block.indent.coerceAtMost(4))
                                .then(if (block.heading != null) Modifier.semantics { heading() } else Modifier),
                        )
                    }
                    is AgentMarkdownBlock.Code -> AgentCodeBlock(block, index)
                    is AgentMarkdownBlock.Math -> AgentMathBlock(block, index)
                    is AgentMarkdownBlock.Diagram -> AgentDiagramBlock(block, index)
                    is AgentMarkdownBlock.Table -> AgentTableBlock(block, index)
                    AgentMarkdownBlock.Rule -> HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                }
            }
        }
    }
}

@Composable
private fun AgentTableBlock(block: AgentMarkdownBlock.Table, index: Int) {
    LightPanel(Modifier.fillMaxWidth().testTag("agent_markdown_table_$index")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                block.headers.forEach { header ->
                    Text(
                        text = header,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.widthIn(min = 84.dp, max = 200.dp),
                    )
                }
            }
            block.rows.forEachIndexed { rowIdx, row ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                Row(
                    modifier = Modifier
                        .background(
                            if (rowIdx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { cell ->
                        Text(
                            text = cell,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.widthIn(min = 84.dp, max = 200.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentCodeBlock(block: AgentMarkdownBlock.Code, index: Int) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(block.text) { mutableStateOf(false) }
    LightPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(LightSpacing.one)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = block.language?.uppercase() ?: "CODE",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(
                    onClick = { clipboard.setText(AnnotatedString(block.text)); copied = true },
                    modifier = Modifier.testTag("copy_agent_code_$index"),
                ) { Text(if (copied) "Copié" else "Copier") }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(10.dp)
            ) {
                Text(
                    text = block.text,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                )
            }
        }
    }
}

@Composable
private fun AgentMathBlock(block: AgentMarkdownBlock.Math, index: Int) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(block.text) { mutableStateOf(false) }
    LightPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(LightSpacing.one)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Formule",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(
                    onClick = { clipboard.setText(AnnotatedString(block.text)); copied = true },
                    modifier = Modifier.testTag("copy_agent_math_$index"),
                ) { Text(if (copied) "Copié" else "Copier") }
            }
            Text(
                text = beautifyInlineLatex(block.text),
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            )
        }
    }
}

@Composable
private fun AgentDiagramBlock(block: AgentMarkdownBlock.Diagram, index: Int) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(block.text) { mutableStateOf(false) }
    val label = when (block.kind) {
        "mermaid" -> "Diagramme Mermaid"
        "excalidraw" -> "Schéma Excalidraw"
        "openui" -> "Aperçu structuré"
        else -> "Diagramme"
    }
    LightPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(LightSpacing.one)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(
                    onClick = { clipboard.setText(AnnotatedString(block.text)); copied = true },
                    modifier = Modifier.testTag("copy_agent_diagram_$index"),
                ) { Text(if (copied) "Copié" else "Copier") }
            }
            Text(
                text = block.text,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            )
        }
    }
}
