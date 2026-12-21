package com.pulsestream.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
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
import com.pulsestream.app.domain.markdown.InlineSpan
import com.pulsestream.app.domain.markdown.MarkdownBlock
import com.pulsestream.app.ui.theme.PulseBg
import com.pulsestream.app.ui.theme.PulseBorder
import com.pulsestream.app.ui.theme.PulseSurfaceVariant
import com.pulsestream.app.ui.theme.PulseTeal
import com.pulsestream.app.ui.theme.PulseTealContainer
import com.pulsestream.app.ui.theme.PulseTextPrimary
import com.pulsestream.app.ui.theme.PulseTextSecondary
import kotlinx.coroutines.delay

@Composable
fun IncrementalMarkdownView(
    messageId: String,
    blocks: List<MarkdownBlock>,
    isStreaming: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEachIndexed { index, block ->
            val isLast = index == blocks.lastIndex
            key("${messageId}_$index") {
                MarkdownBlockRow(
                    block = block,
                    showStreamingCursor = isStreaming && isLast
                )
            }
        }
    }
}

@Composable
private fun MarkdownBlockRow(
    block: MarkdownBlock,
    showStreamingCursor: Boolean
) {
    when (block) {
        is MarkdownBlock.Heading -> {
            val style = when (block.level) {
                1 -> MaterialTheme.typography.headlineSmall
                2 -> MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)
                else -> MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp)
            }
            Text(
                text = buildInlineAnnotatedString(block.spans, showStreamingCursor),
                style = style,
                color = PulseTextPrimary
            )
        }

        is MarkdownBlock.Paragraph -> {
            Text(
                text = buildInlineAnnotatedString(block.spans, showStreamingCursor),
                style = MaterialTheme.typography.bodyLarge,
                color = PulseTextPrimary
            )
        }

        is MarkdownBlock.BulletItem -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodyLarge,
                    color = PulseTeal,
                    modifier = Modifier.padding(end = 8.dp, start = 4.dp)
                )
                Text(
                    text = buildInlineAnnotatedString(block.spans, showStreamingCursor),
                    style = MaterialTheme.typography.bodyLarge,
                    color = PulseTextPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        is MarkdownBlock.NumberedItem -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = "${block.number}.",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = PulseTeal,
                    modifier = Modifier.padding(end = 8.dp, start = 2.dp)
                )
                Text(
                    text = buildInlineAnnotatedString(block.spans, showStreamingCursor),
                    style = MaterialTheme.typography.bodyLarge,
                    color = PulseTextPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        is MarkdownBlock.BlockQuote -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(PulseSurfaceVariant.copy(alpha = 0.55f))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(20.dp)
                        .background(PulseTeal, RoundedCornerShape(2.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = buildInlineAnnotatedString(block.spans, showStreamingCursor),
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = PulseTextSecondary
                )
            }
        }

        is MarkdownBlock.CodeBlock -> {
            CodeBlockCard(
                language = block.language,
                code = block.code,
                isClosed = block.isClosed
            )
        }

        MarkdownBlock.Divider -> {
            HorizontalDivider(
                color = PulseBorder,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String?,
    code: String,
    isClosed: Boolean
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PulseBg)
            .border(1.dp, PulseBorder, RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PulseSurfaceVariant)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = (language ?: "code") + if (!isClosed) " • streaming" else "",
                style = MaterialTheme.typography.labelSmall,
                color = PulseTextSecondary
            )
            IconButton(
                onClick = {
                    clipboard.setText(AnnotatedString(code))
                    copied = true
                },
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                    contentDescription = "Copy code",
                    tint = if (copied) PulseTeal else PulseTextSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        SelectionContainer {
            Text(
                text = code,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                ),
                color = PulseTextPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            )
        }
    }
}

@Composable
private fun buildInlineAnnotatedString(
    spans: List<InlineSpan>,
    showStreamingCursor: Boolean
): AnnotatedString {
    return buildAnnotatedString {
        for (span in spans) {
            when (span) {
                is InlineSpan.Text -> append(span.text)
                is InlineSpan.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(span.text)
                }
                is InlineSpan.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(span.text)
                }
                is InlineSpan.Code -> withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = PulseSurfaceVariant,
                        color = PulseTeal
                    )
                ) {
                    append(" ${span.text} ")
                }
                is InlineSpan.Link -> withStyle(
                    SpanStyle(
                        color = PulseTeal,
                        textDecoration = TextDecoration.Underline
                    )
                ) {
                    append(span.label)
                }
                is InlineSpan.Citation -> withStyle(
                    SpanStyle(
                        color = PulseTeal,
                        background = PulseTealContainer,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    )
                ) {
                    append(" [${span.index}] ")
                }
            }
        }
        if (showStreamingCursor) {
            withStyle(SpanStyle(color = PulseTeal, fontWeight = FontWeight.Bold)) {
                append(" ▍")
            }
        }
    }
}
