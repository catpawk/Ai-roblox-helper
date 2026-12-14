package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.telemetry.DeviceResourceSnapshot
import com.example.data.telemetry.RamHealthLevel
import com.example.data.telemetry.ResourceBudgetRules

@Composable
fun CompactResourcePill(
    snapshot: DeviceResourceSnapshot,
    modifier: Modifier = Modifier
) {
    val ramStatusColor by animateColorAsState(
        targetValue = when (snapshot.ramHealth) {
            RamHealthLevel.OPTIMAL -> MaterialTheme.colorScheme.primary
            RamHealthLevel.TIGHT -> MaterialTheme.colorScheme.secondary
            RamHealthLevel.CRITICAL -> MaterialTheme.colorScheme.error
        },
        label = "ramStatusColor"
    )
    val availRamLabel = ResourceBudgetRules.formatBytes(snapshot.availableRamBytes)
    val diskUsedLabel = ResourceBudgetRules.formatBytes(snapshot.totalAppStorageBytes)
    val budgetLabel = ResourceBudgetRules.formatBytes(snapshot.storageBudgetBytes)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(ramStatusColor)
                )
                Icon(
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = "Available RAM",
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$availRamLabel free",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(12.dp)
                    .background(MaterialTheme.colorScheme.outline)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SdStorage,
                    contentDescription = "App Storage Used",
                    modifier = Modifier.size(14.dp),
                    tint = if (snapshot.isWithinStorageBudget) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
                Text(
                    text = "$diskUsedLabel / $budgetLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (snapshot.isWithinStorageBudget) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SegmentedStorageBudgetBar(
    snapshot: DeviceResourceSnapshot,
    modifier: Modifier = Modifier
) {
    val budget = snapshot.storageBudgetBytes.coerceAtLeast(1L).toFloat()
    val weightsFraction by animateFloatAsState(
        targetValue = (snapshot.modelWeightsBytes / budget).coerceIn(0f, 1f),
        label = "weightsFrac"
    )
    val cacheFraction by animateFloatAsState(
        targetValue = (snapshot.compiledCacheBytes / budget).coerceIn(0f, 1f - weightsFraction),
        label = "cacheFrac"
    )
    val dbFraction by animateFloatAsState(
        targetValue = (snapshot.databaseBytes / budget).coerceIn(0f, (1f - weightsFraction - cacheFraction).coerceAtLeast(0f)),
        label = "dbFrac"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                if (weightsFraction > 0.005f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(weightsFraction)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                if (cacheFraction > 0.005f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(
                                (cacheFraction / (1f - weightsFraction).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                            )
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.secondary)
                    )
                }
                if (dbFraction > 0.005f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(
                                (dbFraction / (1f - weightsFraction - cacheFraction).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                            )
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.tertiary)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LegendDot(
                color = MaterialTheme.colorScheme.primary,
                label = "AI ${ResourceBudgetRules.formatBytes(snapshot.modelWeightsBytes)}"
            )
            LegendDot(
                color = MaterialTheme.colorScheme.secondary,
                label = "Cache ${ResourceBudgetRules.formatBytes(snapshot.compiledCacheBytes)}"
            )
            LegendDot(
                color = MaterialTheme.colorScheme.tertiary,
                label = "Roblox Q&A ${ResourceBudgetRules.formatBytes(snapshot.databaseBytes)}"
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Storage split: ${ResourceBudgetRules.formatBytes(snapshot.robloxQaBudgetBytes)} (50%) reserved for Roblox Q&A & Knowledge • ${ResourceBudgetRules.formatBytes(snapshot.modelAndCacheBudgetBytes)} (50%) for AI model",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
