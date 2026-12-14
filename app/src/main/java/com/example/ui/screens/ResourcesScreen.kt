package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.InferenceBackendOption
import com.example.data.telemetry.DeviceResourceSnapshot
import com.example.data.telemetry.RamHealthLevel
import com.example.data.telemetry.ResourceBudgetRules
import com.example.ui.components.SegmentedStorageBudgetBar
import kotlin.math.roundToInt

@Composable
fun ResourcesScreen(
    telemetry: DeviceResourceSnapshot,
    preferences: AppPreferences,
    onRefreshTelemetry: () -> Unit,
    onBudgetChangeMb: (Int) -> Unit,
    onClearCompiledCache: () -> Unit,
    onClearWebKnowledgeCache: () -> Unit,
    onBackendChange: (InferenceBackendOption) -> Unit,
    onRamSafetyGuardChange: (Boolean) -> Unit,
    onOfflineKnowledgeGroundingChange: (Boolean) -> Unit,
    onSystemPromptSave: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var sliderMb by remember(preferences.storageBudgetMb) {
        mutableFloatStateOf(preferences.storageBudgetMb.toFloat())
    }
    var promptDraft by remember(preferences.systemPrompt) {
        mutableStateOf(preferences.systemPrompt)
    }

    LaunchedEffect(preferences.storageBudgetMb) {
        sliderMb = preferences.storageBudgetMb.toFloat()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Live 4 GB RAM Telemetry
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text("Live Phone RAM Telemetry", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (telemetry.isFourGbClassOrLower) {
                                        "4 GB RAM Device Profile Active"
                                    } else {
                                        "System Total: ${ResourceBudgetRules.formatBytes(telemetry.totalRamBytes)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onRefreshTelemetry,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("refresh_telemetry_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh telemetry")
                        }
                    }

                    LinearProgressIndicator(
                        progress = { telemetry.ramUsedPercent },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = when (telemetry.ramHealth) {
                            RamHealthLevel.OPTIMAL -> MaterialTheme.colorScheme.primary
                            RamHealthLevel.TIGHT -> MaterialTheme.colorScheme.secondary
                            RamHealthLevel.CRITICAL -> MaterialTheme.colorScheme.error
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricTile(
                            label = "Total RAM",
                            value = ResourceBudgetRules.formatBytes(telemetry.totalRamBytes),
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Available",
                            value = ResourceBudgetRules.formatBytes(telemetry.availableRamBytes),
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "App Native",
                            value = ResourceBudgetRules.formatBytes(telemetry.appNativeHeapBytes),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Low-Mem Threshold: ${ResourceBudgetRules.formatBytes(telemetry.lowMemoryThresholdBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = when (telemetry.ramHealth) {
                                RamHealthLevel.OPTIMAL -> MaterialTheme.colorScheme.primaryContainer
                                RamHealthLevel.TIGHT -> MaterialTheme.colorScheme.secondaryContainer
                                RamHealthLevel.CRITICAL -> MaterialTheme.colorScheme.errorContainer
                            }
                        ) {
                            Text(
                                text = when (telemetry.ramHealth) {
                                    RamHealthLevel.OPTIMAL -> "HEADROOM OK"
                                    RamHealthLevel.TIGHT -> "TIGHT RAM"
                                    RamHealthLevel.CRITICAL -> "LOW MEMORY"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. 1-2 GB Storage Cap & Breakdown
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SdStorage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("1–2 GB Storage Cap (50% Roblox Q&A)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Roblox Q&A reserve: ${ResourceBudgetRules.formatBytes(telemetry.robloxQaBudgetBytes)} • Free on phone: ${ResourceBudgetRules.formatBytes(telemetry.deviceFreeStorageBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Target Cap",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = ResourceBudgetRules.formatBytes(sliderMb.roundToInt().toLong() * 1_000_000L),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Slider(
                        value = sliderMb,
                        onValueChange = { sliderMb = it },
                        onValueChangeFinished = { onBudgetChangeMb(sliderMb.roundToInt()) },
                        valueRange = ResourceBudgetRules.MIN_BUDGET_MB.toFloat()..ResourceBudgetRules.MAX_BUDGET_MB.toFloat(),
                        steps = 15,
                        modifier = Modifier.testTag("storage_budget_slider")
                    )

                    SegmentedStorageBudgetBar(snapshot = telemetry)

                    OutlinedButton(
                        onClick = onClearCompiledCache,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clear_cache_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CleaningServices,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Purge Compiled Cache (${ResourceBudgetRules.formatBytes(telemetry.compiledCacheBytes)})")
                    }

                    OutlinedButton(
                        onClick = onClearWebKnowledgeCache,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clear_web_knowledge_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear Cached Web Encyclopedia Articles")
                    }
                }
            }
        }

        // 3. 4 GB RAM Guardrail & Knowledge Grounding
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text("Offline Knowledge Vault & Math", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Grounds every question with local Knowledge Vault references and deterministic offline math/unit calculations.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = preferences.offlineKnowledgeGrounding,
                            onCheckedChange = onOfflineKnowledgeGroundingChange,
                            modifier = Modifier.testTag("offline_grounding_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text("4 GB RAM & Cap Guardrail", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Blocks downloads or loads exceeding your 1–2 GB cap and safe 4 GB RAM ceiling.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = preferences.ramSafetyGuardEnabled,
                            onCheckedChange = onRamSafetyGuardChange,
                            modifier = Modifier.testTag("ram_guard_switch")
                        )
                    }

                    Text("Inference Compute Backend", style = MaterialTheme.typography.titleSmall)

                    InferenceBackendOption.entries.forEach { option ->
                        val selected = option == preferences.preferredBackend
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onBackendChange(option) },
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { onBackendChange(option) }
                                )
                                Column {
                                    Text(option.label, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = if (option == InferenceBackendOption.CPU) {
                                            "Uses memory-mapped INT4 weights with lower peak RAM on 4 GB phones."
                                        } else {
                                            "Uses OpenCL GPU shaders when supported; automatically falls back to CPU if unavailable."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. System Instruction
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("On-Device System Prompt", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = promptDraft,
                        onValueChange = { promptDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 5
                    )
                    Button(
                        onClick = { onSystemPromptSave(promptDraft) },
                        modifier = Modifier
                            .align(Alignment.End)
                            .testTag("save_system_prompt_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apply Prompt")
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.padding(horizontal = 3.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
