package com.pulsestream.app.domain.markdown

/**
 * Fast, streaming-safe Markdown parser.
 *
 * Designed for incremental LLM output:
 * - Unclosed fenced code blocks (```` ```kotlin ... ````) render immediately as [MarkdownBlock.CodeBlock]
 *   with `isClosed = false` so there is no layout jump when the closing fence arrives.
 * - Unclosed inline markers (`**bold`, `` `code ``) are rendered cleanly mid-stream without
 *   flashing raw syntax characters.
 * - Citation markers like `[1]` become [InlineSpan.Citation] badges.
 */
object IncrementalMarkdownParser {

    fun parse(markdown: String, isStreaming: Boolean = false): List<MarkdownBlock> {
        if (markdown.isEmpty()) return emptyList()

        val lines = markdown.split('\n')
        val blocks = ArrayList<MarkdownBlock>(lines.size / 2 + 1)
        val paragraphBuffer = StringBuilder()

        var inCodeFence = false
        var codeLang: String? = null
        val codeBuffer = StringBuilder()

        fun flushParagraph() {
            if (paragraphBuffer.isNotEmpty()) {
                blocks.add(
                    MarkdownBlock.Paragraph(
                        parseInline(paragraphBuffer.toString(), isStreaming = isStreaming)
                    )
                )
                paragraphBuffer.clear()
            }
        }

        for (rawLine in lines) {
            val line = rawLine.trimEnd('\r')
            val trimmed = line.trimStart()

            if (trimmed.startsWith("```")) {
                if (!inCodeFence) {
                    flushParagraph()
                    inCodeFence = true
                    codeLang = trimmed.removePrefix("```").trim().ifEmpty { null }
                    codeBuffer.clear()
                } else {
                    blocks.add(
                        MarkdownBlock.CodeBlock(
                            language = codeLang,
                            code = codeBuffer.toString().trimEnd('\n'),
                            isClosed = true
                        )
                    )
                    inCodeFence = false
                    codeLang = null
                    codeBuffer.clear()
                }
                continue
            }

            if (inCodeFence) {
                if (codeBuffer.isNotEmpty()) codeBuffer.append('\n')
                codeBuffer.append(line)
                continue
            }

            if (trimmed.isEmpty()) {
                flushParagraph()
                continue
            }

            if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
                flushParagraph()
                blocks.add(MarkdownBlock.Divider)
                continue
            }

            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                flushParagraph()
                val level = headingMatch.groupValues[1].length
                val text = headingMatch.groupValues[2]
                blocks.add(
                    MarkdownBlock.Heading(
                        level = level,
                        spans = parseInline(text, isStreaming = isStreaming)
                    )
                )
                continue
            }

            if (trimmed.startsWith("> ")) {
                flushParagraph()
                val quoteText = trimmed.removePrefix("> ")
                blocks.add(
                    MarkdownBlock.BlockQuote(
                        spans = parseInline(quoteText, isStreaming = isStreaming)
                    )
                )
                continue
            }

            if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                flushParagraph()
                val itemText = trimmed.substring(2)
                blocks.add(
                    MarkdownBlock.BulletItem(
                        spans = parseInline(itemText, isStreaming = isStreaming)
                    )
                )
                continue
            }

            val numberedMatch = NUMBERED_REGEX.matchEntire(trimmed)
            if (numberedMatch != null) {
                flushParagraph()
                blocks.add(
                    MarkdownBlock.NumberedItem(
                        number = numberedMatch.groupValues[1],
                        spans = parseInline(numberedMatch.groupValues[2], isStreaming = isStreaming)
                    )
                )
                continue
            }

            if (paragraphBuffer.isNotEmpty()) paragraphBuffer.append(' ')
            paragraphBuffer.append(trimmed)
        }

        if (inCodeFence) {
            blocks.add(
                MarkdownBlock.CodeBlock(
                    language = codeLang,
                    code = codeBuffer.toString(),
                    isClosed = false
                )
            )
        } else {
            flushParagraph()
        }

        return blocks
    }

    internal fun parseInline(text: String, isStreaming: Boolean = false): List<InlineSpan> {
        if (text.isEmpty()) return emptyList()
        val spans = ArrayList<InlineSpan>(4)
        val plain = StringBuilder()
        var i = 0

        fun flushPlain() {
            if (plain.isNotEmpty()) {
                spans.add(InlineSpan.Text(plain.toString()))
                plain.clear()
            }
        }

        while (i < text.length) {
            // Inline code: `...`
            if (text[i] == '`') {
                val close = text.indexOf('`', i + 1)
                if (close != -1) {
                    flushPlain()
                    spans.add(InlineSpan.Code(text.substring(i + 1, close)))
                    i = close + 1
                    continue
                } else if (isStreaming) {
                    flushPlain()
                    spans.add(InlineSpan.Code(text.substring(i + 1)))
                    break
                }
            }

            // Bold: **...**
            if (i + 1 < text.length && text[i] == '*' && text[i + 1] == '*') {
                val close = text.indexOf("**", i + 2)
                if (close != -1) {
                    flushPlain()
                    spans.add(InlineSpan.Bold(text.substring(i + 2, close)))
                    i = close + 2
                    continue
                } else if (isStreaming) {
                    flushPlain()
                    spans.add(InlineSpan.Bold(text.substring(i + 2)))
                    break
                }
            }

            // Italic: *...* (single asterisk, not followed by another *)
            if (text[i] == '*' && (i + 1 >= text.length || text[i + 1] != '*')) {
                val close = text.indexOf('*', i + 1)
                if (close != -1 && close > i + 1) {
                    flushPlain()
                    spans.add(InlineSpan.Italic(text.substring(i + 1, close)))
                    i = close + 1
                    continue
                }
            }

            // Citation [1] or Markdown Link [label](url)
            if (text[i] == '[') {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket != -1) {
                    val inside = text.substring(i + 1, closeBracket)
                    val citationNum = inside.toIntOrNull()
                    if (citationNum != null && citationNum > 0) {
                        flushPlain()
                        spans.add(InlineSpan.Citation(citationNum))
                        i = closeBracket + 1
                        continue
                    }
                    if (closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                        val closeParen = text.indexOf(')', closeBracket + 2)
                        if (closeParen != -1) {
                            val url = text.substring(closeBracket + 2, closeParen)
                            flushPlain()
                            spans.add(InlineSpan.Link(label = inside, url = url))
                            i = closeParen + 1
                            continue
                        }
                    }
                }
            }

            plain.append(text[i])
            i++
        }

        flushPlain()
        return spans
    }

    private val HEADING_REGEX = Regex("^(#{1,4})\\s+(.+)$")
    private val NUMBERED_REGEX = Regex("^(\\d+)\\.\\s+(.+)$")
}
