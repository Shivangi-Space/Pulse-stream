package com.pulsestream.app

import com.pulsestream.app.domain.markdown.IncrementalMarkdownParser
import com.pulsestream.app.domain.markdown.InlineSpan
import com.pulsestream.app.domain.markdown.MarkdownBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncrementalMarkdownParserTest {

    @Test
    fun `renders unclosed code fence mid-stream without layout jump`() {
        val partial = """
            ## Title
            ```kotlin
            val x = 1
        """.trimIndent()

        val blocks = IncrementalMarkdownParser.parse(partial, isStreaming = true)
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        val code = blocks[1] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", code.language)
        assertEquals("val x = 1", code.code)
        assertFalse(code.isClosed)
    }

    @Test
    fun `renders unclosed bold and inline code cleanly while streaming`() {
        val partial = "Using **fast and `inline"
        val blocks = IncrementalMarkdownParser.parse(partial, isStreaming = true)
        val para = blocks.single() as MarkdownBlock.Paragraph

        assertEquals(
            listOf(
                InlineSpan.Text("Using "),
                InlineSpan.Bold("fast and `inline")
            ),
            para.spans
        )
    }

    @Test
    fun `parses citations, bullets, and numbered items`() {
        val md = """
            Summary [1]
            - Bullet **one**
            1. Step `two`
        """.trimIndent()

        val blocks = IncrementalMarkdownParser.parse(md, isStreaming = false)
        assertEquals(3, blocks.size)
        val p = blocks[0] as MarkdownBlock.Paragraph
        assertTrue(p.spans.any { it is InlineSpan.Citation && it.index == 1 })
        assertTrue(blocks[1] is MarkdownBlock.BulletItem)
        assertTrue(blocks[2] is MarkdownBlock.NumberedItem)
    }
}
