package com.pulsestream.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsestream.app.telemetry.StreamMetrics
import com.pulsestream.app.ui.theme.PulseBg
import com.pulsestream.app.ui.theme.PulseBorder
import com.pulsestream.app.ui.theme.PulseSuccess
import com.pulsestream.app.ui.theme.PulseSurface
import com.pulsestream.app.ui.theme.PulseSurfaceVariant
import com.pulsestream.app.ui.theme.PulseTeal
import com.pulsestream.app.ui.theme.PulseTextPrimary
import com.pulsestream.app.ui.theme.PulseTextSecondary
import com.pulsestream.app.ui.theme.PulseWarning
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelemetrySheet(
    activeMetrics: StreamMetrics,
    history: List<StreamMetrics>,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PulseSurface,
        contentColor = PulseTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Streaming & Frame Telemetry",
                        style = MaterialTheme.typography.titleMedium,
                        color = PulseTextPrimary
                    )
                    Text(
                        text = "${activeMetrics.modeLabel} • " +
                            if (activeMetrics.coalescingEnabled) "16ms Frame-Paced" else "Unbatched",
                        style = MaterialTheme.typography.labelMedium,
                        color = PulseTeal
                    )
                }
                if (history.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Text("Clear", color = PulseTextSecondary)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = "TTFT",
                    value = activeMetrics.ttftMs?.let { "${it} ms" } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Throughput",
                    value = String.format(Locale.US, "%.1f tok/s", activeMetrics.tokensPerSecond),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "p95 Frame",
                    value = String.format(Locale.US, "%.1f ms", activeMetrics.p95FrameMs),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = "Jank Frames",
                    value = "${activeMetrics.jankFrames}/${activeMetrics.totalFrames}",
                    accent = if (activeMetrics.jankRatePercent > 5.0) PulseWarning else PulseSuccess,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Severe (>33ms)",
                    value = "${activeMetrics.severeJankFrames}",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Duration",
                    value = "${activeMetrics.totalDurationMs} ms",
                    modifier = Modifier.weight(1f)
                )
            }

            if (history.isNotEmpty()) {
                HorizontalDivider(color = PulseBorder)
                Text(
                    text = "Recent Runs (${history.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = PulseTextSecondary
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(history.reversed()) { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(PulseBg)
                                .border(1.dp, PulseBorder, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "#${history.size - idx} • ${if (item.coalescingEnabled) "Coalesced" else "Unbatched"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PulseTextPrimary
                                )
                                Text(
                                    text = "${item.modeLabel} • ${item.estimatedTokens} tok",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PulseTextSecondary
                                )
                            }
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "TTFT %s ms | Jank %.1f%% | p95 %.1f ms",
                                    item.ttftMs?.toString() ?: "—",
                                    item.jankRatePercent,
                                    item.p95FrameMs
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = PulseTeal
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: androidx.compose.ui.graphics.Color = PulseTextPrimary
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(PulseSurfaceVariant)
            .border(1.dp, PulseBorder, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = PulseTextSecondary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = accent
        )
    }
}
