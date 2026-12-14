package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ai.SwordDuelAction
import com.example.ai.SwordDuelState
import com.example.ai.VoiceUiState

@Composable
fun SwordDuelBoard(
    state: SwordDuelState,
    voiceState: VoiceUiState,
    onAction: (SwordDuelAction) -> Unit,
    onWalkToTile: (Int) -> Unit,
    onToggleAutoPilot: () -> Unit,
    onReset: () -> Unit,
    onStartVoiceDuel: () -> Unit,
    onVoiceTextCommand: (String) -> Unit,
    onToggleSpeakCallouts: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var micDeniedNote by remember { mutableStateOf(false) }
    var typedVoiceCommand by remember { mutableStateOf("") }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        micDeniedNote = !granted
        if (granted) {
            onStartVoiceDuel()
        }
    }

    fun requestMicAndListen() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            micDeniedNote = false
            onStartVoiceDuel()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Score + TTS Toggle + Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "You: ${state.youScore}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "AI P2: ${state.aiScore}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onToggleSpeakCallouts(!voiceState.speakCalloutsEnabled) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (voiceState.speakCalloutsEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            contentDescription = if (voiceState.speakCalloutsEnabled) "Mute spoken callouts" else "Enable spoken callouts"
                        )
                    }
                    OutlinedButton(
                        onClick = onReset,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("duel_reset_btn")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset duel", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            }

            // HP & Stamina Bars
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FighterStatCard(
                    name = "You (Tile ${state.playerPos + 1})",
                    hp = state.playerHp,
                    stamina = state.playerStamina,
                    guardUp = state.playerGuardUp,
                    isPlayer = true,
                    modifier = Modifier.weight(1f)
                )
                FighterStatCard(
                    name = "AI P2 (Tile ${state.aiPos + 1})",
                    hp = state.aiHp,
                    stamina = state.aiStamina,
                    guardUp = state.aiGuardUp,
                    isPlayer = false,
                    modifier = Modifier.weight(1f)
                )
            }

            // 9-Tile Arena Track (tap any tile to walk there)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Arena Map (Tap any tile or command anything in-game)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (tile in 0..8) {
                        val isYou = state.playerPos == tile
                        val isAi = state.aiPos == tile
                        val isGoal = state.targetSpot == tile && !isYou && !isAi
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = when {
                                isYou -> MaterialTheme.colorScheme.primaryContainer
                                isAi -> MaterialTheme.colorScheme.secondaryContainer
                                isGoal -> MaterialTheme.colorScheme.tertiaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(
                                width = if (isYou || isAi) 1.5.dp else 1.dp,
                                color = if (isYou) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .clip(MaterialTheme.shapes.small)
                                .clickable(enabled = state.winner == 0 && !isAi) { onWalkToTile(tile) }
                                .testTag("duel_tile_$tile")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "${tile + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = when {
                                        isYou -> "YOU"
                                        isAi -> "P2"
                                        isGoal -> "★"
                                        else -> "·"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isYou -> MaterialTheme.colorScheme.primary
                                        isAi -> MaterialTheme.colorScheme.secondary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Combat / Action Log
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = when (state.winner) {
                    1 -> MaterialTheme.colorScheme.primaryContainer
                    2 -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = state.lastActionLog,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when (state.winner) {
                        1 -> MaterialTheme.colorScheme.onPrimaryContainer
                        2 -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(12.dp)
                )
            }

            // Voice & Auto-Win Duel Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { requestMicAndListen() },
                    colors = if (voiceState.isListening) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("sword_duel_mic_btn")
                ) {
                    Icon(
                        imageVector = if (voiceState.isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (voiceState.isListening) "Stop listening" else "Speak voice command",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (voiceState.isListening) "Listening…" else "Voice Command")
                }

                OutlinedButton(
                    onClick = onToggleAutoPilot,
                    enabled = state.winner == 0,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("sword_duel_autopilot_btn")
                ) {
                    Icon(
                        imageVector = if (state.autoPilotActive) Icons.Rounded.Stop else Icons.Rounded.AutoAwesome,
                        contentDescription = if (state.autoPilotActive) "Stop Auto-Duel" else "Auto-Win Duel",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.autoPilotActive) "Stop AI" else "Auto-Win Duel")
                }
            }

            if (voiceState.partialTranscript.isNotBlank() || voiceState.lastHeardCommand != null || voiceState.error != null || micDeniedNote) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = when {
                            micDeniedNote -> "Microphone permission denied. Type a command below or tap action buttons."
                            voiceState.error != null -> voiceState.error
                            voiceState.partialTranscript.isNotBlank() -> "Hearing: \"${voiceState.partialTranscript}\""
                            else -> "Last voice command: \"${voiceState.lastHeardCommand}\""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Quick Combat & Walk Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    SwordDuelAction.STEP_LEFT to "Walk Left",
                    SwordDuelAction.STEP_RIGHT to "Walk Right",
                    SwordDuelAction.DASH_TOWARD to "Dash",
                    SwordDuelAction.SLASH to "Slash",
                    SwordDuelAction.HEAVY_LUNGE to "Lunge",
                    SwordDuelAction.PARRY to "Parry",
                    SwordDuelAction.DODGE_BACK to "Dodge",
                    SwordDuelAction.REST to "Rest"
                ).forEach { (action, label) ->
                    OutlinedButton(
                        onClick = { onAction(action) },
                        enabled = state.winner == 0,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("duel_btn_${action.name.lowercase()}")
                    ) {
                        Text(label)
                    }
                }
            }

            // Text Command Fallback (same parser as voice!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = typedVoiceCommand,
                    onValueChange = { typedVoiceCommand = it },
                    placeholder = { Text("Do anything: 'heal potion', 'spin slash', 'dance', 'walk to 7'") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("duel_command_input")
                )
                IconButton(
                    onClick = {
                        val cmd = typedVoiceCommand.trim()
                        if (cmd.isNotEmpty()) {
                            onVoiceTextCommand(cmd)
                            typedVoiceCommand = ""
                        }
                    },
                    enabled = typedVoiceCommand.isNotBlank(),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("duel_command_send_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Run duel command")
                }
            }

            // Honest Roblox Disclosure
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "Roblox boundary notice",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Voice movement & sword dueling run live inside GemAI's arena. Android and Google Play prohibit injecting automated taps inside external apps like Roblox — use 'Roblox & Any Game' for spoken strategy callouts while you play.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun FighterStatCard(
    name: String,
    hp: Int,
    stamina: Int,
    guardUp: Boolean,
    isPlayer: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(name, style = MaterialTheme.typography.labelLarge)
                if (guardUp) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = "Guard up",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Text("HP $hp/100", style = MaterialTheme.typography.labelSmall)
            LinearProgressIndicator(
                progress = { (hp / 100f).coerceIn(0f, 1f) },
                color = if (isPlayer) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
            Text(
                text = "Stamina $stamina%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
