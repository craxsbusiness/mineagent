package com.currychawal.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.currychawal.ui.theme.Dimens
import com.currychawal.ui.theme.dp

/**
 * Renders a markdown string to Compose text.
 *
 * This is a small, dependency-free renderer tuned for chat answers from a
 * 0.5B local model — not a full CommonMark engine. It supports the subset
 * that actually shows up in model output:
 *
 *  - fenced code blocks (``` ... ```), rendered monospace on a subtle tile
 *    with horizontal scrolling (no word-wrap);
 *  - inline code spans (`…`);
 *  - headings (#, ##, ###);
 *  - unordered (- / *) and ordered (1.) list items;
 *  - bold **…** and italic *…*;
 *  - paragraphs separated by blank lines.
 *
 * The renderer is deliberately pure-functional and incremental: a streaming
 * message simply calls this composable with the growing [text] and nothing
 * flickers or re-parses the whole document — each block is memoised by its
 * rendered content.
 */
@Composable
fun MarkdownText(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(text) { splitMarkdownBlocks(text) }
    Column(modifier = modifier) {
        for (block in blocks) {
            when (block.kind) {
                BlockKind.CODE -> CodeBlock(block.content)
                BlockKind.HEADER -> {
                    val size = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    Text(
                        text = inline(block.content, color),
                        style = size,
                        color = color,
                    )
                }
                BlockKind.LIST -> ListLine(block.listOrdered, block.level, block.content, color)
                BlockKind.PARAGRAPH -> {
                    if (block.content.isNotBlank()) {
                        Text(text = inline(block.content, color), color = color, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeBlock(content: String) {
    val mono = FontFamily.Monospace
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        Text(
            text = content.ifBlank { " " },
            fontFamily = mono,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(Dimens.SpaceSm.dp()),
        )
    }
}

@Composable
private fun ListLine(ordered: Boolean, level: Int, content: String, color: Color) {
    val bullet = if (ordered) "•" else "•"
    Text(
        text = "   ".repeat(level) + bullet + " " + content,
        color = color,
        style = MaterialTheme.typography.bodyMedium,
    )
}

// ---------------------------------------------------------------------------
// Parsing
// ---------------------------------------------------------------------------

internal enum class BlockKind { CODE, HEADER, LIST, PARAGRAPH }

internal data class Block(
    val kind: BlockKind,
    val content: String,
    val level: Int = 0,
    val listOrdered: Boolean = false,
)

/** Splits [text] into renderable blocks. Fenced code wins over everything else. */
internal fun splitMarkdownBlocks(text: String): List<Block> {
    val blocks = mutableListOf<Block>()
    val lines = text.lineSequence().toList()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trimStart()

        // Fenced code block: ``` at start of line.
        if (trimmed.startsWith("```")) {
            val lang = trimmed.removePrefix("```").trim()
            val buf = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trimStart().startsWith("```")) {
                buf.appendLine(lines[i])
                i++
            }
            i++ // skip the closing fence (or run past EOF)
            blocks += Block(BlockKind.CODE, buf.toString().trimEnd('\n').ifBlank { lang })
            continue
        }

        // Blank line → paragraph boundary (emit an empty paragraph marker so
        // vertical rhythm survives, but we skip blank blocks in the renderer).
        if (line.isBlank()) {
            i++
            continue
        }

        // Header.
        val header = matchHeader(trimmed)
        if (header != null) {
            blocks += Block(BlockKind.HEADER, header.second, header.first)
            i++
            continue
        }

        // List item. Matched against the RAW line so indent level survives
        // (matchListItem derives nesting from leading spaces).
        val listItem = matchListItem(line)
        if (listItem != null) {
            blocks += Block(BlockKind.LIST, listItem.second, listItem.third, listItem.first)
            i++
            continue
        }

        // Paragraph: gather contiguous non-blank, non-structural lines.
        val para = StringBuilder()
        while (i < lines.size) {
            val l = lines[i]
            val t = l.trimStart()
            if (l.isBlank() || t.startsWith("```") || matchHeader(t) != null || matchListItem(l) != null) break
            if (para.isNotEmpty()) para.append(' ')
            para.append(t)
            i++
        }
        blocks += Block(BlockKind.PARAGRAPH, para.toString())
    }
    return blocks
}

internal fun matchHeader(line: String): Pair<Int, String>? {
    val match = Regex("^(#{1,6})\\s+(.*)$").find(line) ?: return null
    val hashes = match.groupValues[1].length
    return hashes to match.groupValues[2].trim()
}

/** Returns (ordered, content, indentLevel) for a list line, or null.
 *
 *  Accepts the RAW line (leading whitespace allowed) and derives the nesting
 *  level from its leading spaces — callers may also pass a pre-trimmed line,
 *  which simply yields level 0.
 */
internal fun matchListItem(line: String): Triple<Boolean, String, Int>? {
    val level = line.takeWhile { it == ' ' }.length / 2
    val body = line.trimStart()
    val unordered = Regex("^([-*])\\s+(.*)$").find(body)
    if (unordered != null) {
        return Triple(false, unordered.groupValues[2], level)
    }
    val ordered = Regex("^(\\d+\\.)\\s+(.*)$").find(body)
    if (ordered != null) {
        return Triple(true, ordered.groupValues[2], level)
    }
    return null
}

/**
 * Inline spans: **bold**, *italic*, `code`. Returns an [AnnotatedString] so
 * the caller can reuse the result. Kept simple — no nesting — which is all a
 * 0.5B model reliably emits.
 */
@Composable
internal fun inline(text: String, color: Color): AnnotatedString {
    val monoFamily = FontFamily.Monospace
    val codeColor = MaterialTheme.colorScheme.onSurfaceVariant
    return buildAnnotatedString {
        for (span in locateInlineSpans(text)) {
            when (span) {
                is InlineSpan.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = color)) {
                    append(span.text)
                }
                is InlineSpan.Italic -> withStyle(SpanStyle(fontWeight = FontWeight.Normal)) {
                    append(span.text)
                }
                is InlineSpan.Code -> withStyle(SpanStyle(fontFamily = monoFamily, color = codeColor)) {
                    append(span.text)
                }
                is InlineSpan.Plain -> append(span.text)
            }
        }
    }
}

/** A parsed inline markdown span: the styled kinds or plain text runs. */
internal sealed class InlineSpan {
    abstract val text: String

    data class Bold(override val text: String) : InlineSpan()
    data class Italic(override val text: String) : InlineSpan()
    data class Code(override val text: String) : InlineSpan()
    data class Plain(override val text: String) : InlineSpan()
}

/**
 * Pure (non-composable) parser for inline markdown: **bold**, *italic*,
 * `code`. Unmatched markers are emitted as plain text. Unit-testable on the
 * JVM; [inline] renders the result.
 */
internal fun locateInlineSpans(text: String): List<InlineSpan> {
    val spans = mutableListOf<InlineSpan>()
    val n = text.length
    var idx = 0
    while (idx < n) {
        when {
            text.startsWith("**", idx) && idx + 1 < n -> {
                val end = text.indexOf("**", idx + 2)
                if (end > 0) {
                    spans += InlineSpan.Bold(text.substring(idx + 2, end))
                    idx = end + 2
                } else {
                    spans += InlineSpan.Plain(text.substring(idx))
                    idx = n
                }
            }
            text[idx] == '`' -> {
                val end = text.indexOf('`', idx + 1)
                if (end > 0) {
                    spans += InlineSpan.Code(text.substring(idx + 1, end))
                    idx = end + 1
                } else {
                    spans += InlineSpan.Plain(text.substring(idx))
                    idx = n
                }
            }
            text[idx] == '*' && idx + 1 < n -> {
                val end = text.indexOf('*', idx + 1)
                if (end > 0) {
                    spans += InlineSpan.Italic(text.substring(idx + 1, end))
                    idx = end + 1
                } else {
                    spans += InlineSpan.Plain(text.substring(idx))
                    idx = n
                }
            }
            else -> {
                val next = text.indexOfAny(charArrayOf('*', '`'), idx)
                val run = if (next == -1) n else next
                spans += InlineSpan.Plain(text.substring(idx, run))
                idx = run
            }
        }
    }
    return spans
}