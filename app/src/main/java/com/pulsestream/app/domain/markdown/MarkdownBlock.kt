package com.pulsestream.app.domain.markdown

sealed interface InlineSpan {
    data class Text(val text: String) : InlineSpan
    data class Bold(val text: String) : InlineSpan
    data class Italic(val text: String) : InlineSpan
    data class Code(val text: String) : InlineSpan
    data class Link(val label: String, val url: String) : InlineSpan
    data class Citation(val index: Int) : InlineSpan
}

sealed interface MarkdownBlock {
    data class Heading(
        val level: Int,
        val spans: List<InlineSpan>
    ) : MarkdownBlock

    data class Paragraph(
        val spans: List<InlineSpan>
    ) : MarkdownBlock

    data class CodeBlock(
        val language: String?,
        val code: String,
        val isClosed: Boolean
    ) : MarkdownBlock

    data class BulletItem(
        val spans: List<InlineSpan>
    ) : MarkdownBlock

    data class NumberedItem(
        val number: String,
        val spans: List<InlineSpan>
    ) : MarkdownBlock

    data class BlockQuote(
        val spans: List<InlineSpan>
    ) : MarkdownBlock

    data object Divider : MarkdownBlock
}
