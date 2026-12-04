package com.currychawal.ui.components

import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for MarkdownText parsing functions.
 *
 * These tests validate the markdown parsing logic without requiring
 * Compose runtime or Android UI components.
 */
class MarkdownTextTest {

    @Test
    fun `empty string produces empty block list`() {
        val blocks = splitMarkdownBlocks("")
        assertTrue(blocks.isEmpty())
    }

    @Test
    fun `single paragraph is parsed correctly`() {
        val blocks = splitMarkdownBlocks("Hello world")
        assertEquals(1, blocks.size)
        assertEquals(BlockKind.PARAGRAPH, blocks[0].kind)
        assertEquals("Hello world", blocks[0].content)
    }

    @Test
    fun `multiple paragraphs are separated correctly`() {
        val text = "First paragraph.\n\nSecond paragraph."
        val blocks = splitMarkdownBlocks(text)
        assertEquals(2, blocks.size)
        assertEquals("First paragraph.", blocks[0].content)
        assertEquals("Second paragraph.", blocks[1].content)
    }

    @Test
    fun `fenced code block is parsed correctly`() {
        val text = """
            Here is code:

            ```python
            def hello():
                print("world")
            ```

            End.
        """.trimIndent()

        val blocks = splitMarkdownBlocks(text)
        assertEquals(3, blocks.size)

        // First is a paragraph
        assertEquals(BlockKind.PARAGRAPH, blocks[0].kind)
        assertEquals("Here is code:", blocks[0].content)

        // Second is code block: content is the code body (language is only a
        // placeholder when the body is empty).
        assertEquals(BlockKind.CODE, blocks[1].kind)
        assertTrue(blocks[1].content.contains("def hello()"))
        assertTrue(blocks[1].content.contains("print(\"world\")"))

        // Third is a paragraph
        assertEquals(BlockKind.PARAGRAPH, blocks[2].kind)
        assertEquals("End.", blocks[2].content)
    }

    @Test
    fun `header with single hash is parsed correctly`() {
        val blocks = splitMarkdownBlocks("# Main Title")
        assertEquals(1, blocks.size)
        assertEquals(BlockKind.HEADER, blocks[0].kind)
        assertEquals(1, blocks[0].level)
        assertEquals("Main Title", blocks[0].content)
    }

    @Test
    fun `header with multiple hashes is parsed correctly`() {
        val blocks = splitMarkdownBlocks("## Subsection")
        assertEquals(1, blocks.size)
        assertEquals(BlockKind.HEADER, blocks[0].kind)
        assertEquals(2, blocks[0].level)
        assertEquals("Subsection", blocks[0].content)
    }

    @Test
    fun `level 3 header is parsed correctly`() {
        val blocks = splitMarkdownBlocks("### Small Title")
        assertEquals(1, blocks.size)
        assertEquals(3, blocks[0].level)
    }

    @Test
    fun `unordered list item is parsed correctly`() {
        val blocks = splitMarkdownBlocks("- Item one")
        assertEquals(1, blocks.size)
        assertEquals(BlockKind.LIST, blocks[0].kind)
        assertFalse(blocks[0].listOrdered)
        assertEquals("Item one", blocks[0].content)
    }

    @Test
    fun `ordered list item is parsed correctly`() {
        val blocks = splitMarkdownBlocks("1. First thing")
        assertEquals(1, blocks.size)
        assertEquals(BlockKind.LIST, blocks[0].kind)
        assertTrue(blocks[0].listOrdered)
        assertEquals("First thing", blocks[0].content)
    }

    @Test
    fun `list item with indentation is parsed correctly`() {
        val blocks = splitMarkdownBlocks("  - Indented item")
        assertEquals(1, blocks.size)
        assertEquals(1, blocks[0].level) // 2 leading spaces / 2 = level 1
    }

    @Test
    fun `mixed content is parsed and ordered correctly`() {
        val text = """
            # Document

            This is intro text.

            - Item A
            - Item B

            ## Section 2

            ```javascript
            console.log("test")
            ```
        """.trimIndent()

        val blocks = splitMarkdownBlocks(text)
        assertEquals(6, blocks.size)

        assertEquals(BlockKind.HEADER, blocks[0].kind)
        assertEquals(1, blocks[0].level)

        assertEquals(BlockKind.PARAGRAPH, blocks[1].kind)

        assertEquals(BlockKind.LIST, blocks[2].kind)
        assertEquals("Item A", blocks[2].content)

        assertEquals(BlockKind.LIST, blocks[3].kind)
        assertEquals("Item B", blocks[3].content)

        assertEquals(BlockKind.HEADER, blocks[4].kind)
        assertEquals(2, blocks[4].level)

        assertEquals(BlockKind.CODE, blocks[5].kind)
    }

    @Test
    fun `inline bold span is located correctly`() {
        val spans = locateInlineSpans("This is **bold text** here")
        assertEquals(3, spans.size)
        assertEquals("This is ", (spans[0] as InlineSpan.Plain).text)
        assertEquals("bold text", (spans[1] as InlineSpan.Bold).text)
        assertEquals(" here", (spans[2] as InlineSpan.Plain).text)
    }

    @Test
    fun `inline italic span is located correctly`() {
        val spans = locateInlineSpans("This is *italic* here")
        assertEquals("italic", (spans[1] as InlineSpan.Italic).text)
    }

    @Test
    fun `inline code span is located correctly`() {
        val spans = locateInlineSpans("Use the `print()` function")
        assertEquals(3, spans.size)
        assertEquals("print()", (spans[1] as InlineSpan.Code).text)
    }

    @Test
    fun `multiple inline spans parse in order`() {
        val spans = locateInlineSpans("**bold** and `code`")
        assertEquals(3, spans.size)
        assertTrue(spans[0] is InlineSpan.Bold)
        assertTrue(spans[1] is InlineSpan.Plain)
        assertTrue(spans[2] is InlineSpan.Code)
    }

    @Test
    fun `unmatched bold falls back to plain text`() {
        val spans = locateInlineSpans("Unmatched **bold text")
        // "Unmatched " + "**bold text" as two plain runs — no text lost.
        assertEquals(2, spans.size)
        assertEquals("Unmatched **bold text", spans.joinToString("") { it.text })
    }

    @Test
    fun `unmatched code span falls back to plain text`() {
        val spans = locateInlineSpans("Backtick `without close")
        assertEquals(2, spans.size)
        assertEquals("Backtick `without close", spans.joinToString("") { it.text })
    }

    @Test
    fun `plain text with no markers produces single span`() {
        val spans = locateInlineSpans("Just plain text")
        assertEquals(1, spans.size)
        assertEquals("Just plain text", (spans[0] as InlineSpan.Plain).text)
    }

    @Test
    fun `empty string produces no spans`() {
        assertTrue(locateInlineSpans("").isEmpty())
    }

    @Test
    fun `matchHeader returns correct level`() {
        assertEquals(1 to "Title", matchHeader("# Title"))
        assertEquals(2 to "Subtitle", matchHeader("## Subtitle"))
        assertEquals(3 to "Section", matchHeader("### Section"))
        assertEquals(6 to "Max", matchHeader("###### Max"))
    }

    @Test
    fun `matchHeader returns null for invalid`() {
        assertNull(matchHeader("Not a header"))
        assertNull(matchHeader("7 # Too many"))
        assertNull(matchHeader("#"))
        assertNull(matchHeader("##"))
    }

    @Test
    fun `matchListItem parses unordered list correctly`() {
        val result = matchListItem("- Item")
        assertNotNull(result)
        with (result!!) {
            assertFalse(first) // not ordered
            assertEquals("Item", second)
            assertEquals(0, third) // no indent
        }
    }

    @Test
    fun `matchListItem parses ordered list correctly`() {
        val result = matchListItem("1. Item")
        assertNotNull(result)
        with (result!!) {
            assertTrue(first) // ordered
            assertEquals("Item", second)
        }
    }

    @Test
    fun `matchListItem returns null for non-list`() {
        assertNull(matchListItem("Regular text"))
        assertNull(matchListItem("# Header"))
    }

    @Test
    fun `code block with language specifier`() {
        val blocks = splitMarkdownBlocks("```kotlin\nfun main() {}\n```")
        assertEquals(1, blocks.size)
        assertEquals(BlockKind.CODE, blocks[0].kind)
        assertEquals("fun main() {}", blocks[0].content)
    }

    @Test
    fun `code block without language specifier`() {
        val blocks = splitMarkdownBlocks("```\ncode content\n```")
        assertEquals(1, blocks.size)
        assertEquals(BlockKind.CODE, blocks[0].kind)
        assertEquals("code content", blocks[0].content)
    }

    @Test
    fun `empty code block falls back to language name`() {
        val blocks = splitMarkdownBlocks("```kotlin\n```")
        assertEquals(1, blocks.size)
        assertEquals(BlockKind.CODE, blocks[0].kind)
        assertEquals("kotlin", blocks[0].content)
    }
}