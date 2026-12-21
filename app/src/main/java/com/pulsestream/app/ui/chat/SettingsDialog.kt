package com.pulsestream.app.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.pulsestream.app.ui.theme.PulseSurface
import com.pulsestream.app.ui.theme.PulseTextPrimary
import com.pulsestream.app.ui.theme.PulseTextSecondary

@Composable
fun SettingsDialog(
    current: AppSettings,
    onSave: (AppSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(current) { mutableStateOf(current) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PulseSurface,
        titleContentColor = PulseTextPrimary,
        textContentColor = PulseTextPrimary,
        title = { Text("Streaming & Benchmark Settings") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Transport Mode",
                    style = MaterialTheme.typography.labelMedium,
                    color = PulseTextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StreamingMode.entries.forEach { mode ->
                        FilterChip(
                            selected = draft.mode == mode,
                            onClick = { draft = draft.copy(mode = mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Frame-Paced Coalescing (16ms)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Batch rapid SSE deltas to reduce Compose layout passes",
                            style = MaterialTheme.typography.labelSmall,
                            color = PulseTextSecondary
                        )
                    }
                    Switch(
                        checked = draft.frameCoalescingEnabled,
                        onCheckedChange = { draft = draft.copy(frameCoalescingEnabled = it) }
                    )
                }

                if (draft.mode == StreamingMode.SIMULATED_SSE) {
                    Column {
                        Text(
                            text = "Simulated TTFT: ${draft.simulatedTtftMs} ms",
                            style = MaterialTheme.typography.labelMedium,
                            color = PulseTextSecondary
                        )
                        Slider(
                            value = draft.simulatedTtftMs.toFloat(),
                            onValueChange = { draft = draft.copy(simulatedTtftMs = it.toLong()) },
                            valueRange = 40f..600f
                        )
                    }
                    Column {
                        Text(
                            text = "Token Interval: ${draft.simulatedTokenIntervalMs} ms",
                            style = MaterialTheme.typography.labelMedium,
                            color = PulseTextSecondary
                        )
                        Slider(
                            value = draft.simulatedTokenIntervalMs.toFloat(),
                            onValueChange = {
                                draft = draft.copy(simulatedTokenIntervalMs = it.toLong())
                            },
                            valueRange = 6f..60f
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = draft.baseUrl,
                        onValueChange = { draft = draft.copy(baseUrl = it) },
                        label = { Text("Base URL (OpenAI-compatible)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.model,
                        onValueChange = { draft = draft.copy(model = it) },
                        label = { Text("Model") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.apiKey,
                        onValueChange = { draft = draft.copy(apiKey = it) },
                        label = { Text("API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(draft)
                onDismiss()
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = PulseTextSecondary)
            }
        }
    )
}
