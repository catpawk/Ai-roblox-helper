package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ai.CalloutUrgency
import com.example.ai.CoPilotOrbOverlayManager
import com.example.ai.CoPilotVisionUiState
import com.example.ai.ConnectFourState
import com.example.ai.NimState
import com.example.ai.TicTacToeState
import com.example.ai.UniversalGameTurn
import com.example.ai.VoiceUiState
import com.example.ui.components.OrbCustomizationPanel

@Composable
private fun ArenaScoreAndReasonBanner(
    youScore: Int,
    aiScore: Int,
    reason: String,
    winner: Int,
    onReset: () -> Unit,
    resetTestTag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        text = "You: $youScore",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "AI P2: $aiScore",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            OutlinedButton(
                onClick = onReset,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(resetTestTag)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "New round",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("New Round")
            }
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = when (winner) {
                1 -> MaterialTheme.colorScheme.primaryContainer
                2 -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = reason,
                style = MaterialTheme.typography.bodyMedium,
                color = when (winner) {
                    1 -> MaterialTheme.colorScheme.onPrimaryContainer
                    2 -> MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
fun TicTacToeBoard(
    state: TicTacToeState,
    onCellTap: (Int) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ArenaScoreAndReasonBanner(
                youScore = state.youScore,
                aiScore = state.aiScore,
                reason = state.lastAiReason,
                winner = state.winner,
                onReset = onReset,
                resetTestTag = "ttt_reset_btn"
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (row in 0 until 3) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        for (col in 0 until 3) {
                            val idx = row * 3 + col
                            val value = state.board[idx]
                            val canTap = state.winner == 0 && value == 0
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = when (value) {
                                    1 -> MaterialTheme.colorScheme.primaryContainer
                                    2 -> MaterialTheme.colorScheme.secondaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (value == 0) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable(enabled = canTap) { onCellTap(idx) }
                                    .testTag("ttt_cell_$idx")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = when (value) {
                                            1 -> "X"
                                            2 -> "O"
                                            else -> ""
                                        },
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = when (value) {
                                            1 -> MaterialTheme.colorScheme.primary
                                            2 -> MaterialTheme.colorScheme.secondary
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConnectFourBoard(
    state: ConnectFourState,
    onDropColumn: (Int) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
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
            ArenaScoreAndReasonBanner(
                youScore = state.youScore,
                aiScore = state.aiScore,
                reason = state.lastAiReason,
                winner = state.winner,
                onReset = onReset,
                resetTestTag = "c4_reset_btn"
            )

            // Column drop buttons
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (col in 0 until 7) {
                    val colHasSpace = state.grid[col] == 0 && state.winner == 0
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (colHasSpace) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable(enabled = colHasSpace) { onDropColumn(col) }
                            .testTag("c4_drop_$col")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = "Drop disc in column ${col + 1}",
                                tint = if (colHasSpace) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 6x7 Grid
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (r in 0 until 6) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            for (c in 0 until 7) {
                                val cell = state.grid[r * 7 + c]
                                val isColEnabled = state.grid[c] == 0 && state.winner == 0
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(CircleShape)
                                        .background(
                                            when (cell) {
                                                1 -> MaterialTheme.colorScheme.primary
                                                2 -> MaterialTheme.colorScheme.secondary
                                                else -> MaterialTheme.colorScheme.surface
                                            }
                                        )
                                        .border(
                                            width = if (state.lastAiCol == c && cell == 2) 2.dp else 1.dp,
                                            color = MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .clickable(enabled = isColEnabled) { onDropColumn(c) }
                                )
                            }
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Text("You (Player 1)", style = MaterialTheme.typography.labelMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondary)
                    )
                    Text("AI (Player 2)", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun NimStonesBoard(
    state: NimState,
    onTakeFromPile: (Int, Int) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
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
            ArenaScoreAndReasonBanner(
                youScore = state.youScore,
                aiScore = state.aiScore,
                reason = state.lastAiReason,
                winner = state.winner,
                onReset = onReset,
                resetTestTag = "nim_reset_btn"
            )

            state.piles.forEachIndexed { pileIndex, count ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Pile ${pileIndex + 1} ($count left)",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                repeat(count) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                                if (count == 0) {
                                    Text(
                                        text = "Empty",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (count > 0 && state.winner == 0) {
                            val options = buildList {
                                for (k in 1..minOf(3, count)) add(k)
                                if (count > 3) add(count)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                options.forEach { takeAmt ->
                                    val label = if (takeAmt == count && count > 1) "All ($takeAmt)" else "Take $takeAmt"
                                    OutlinedButton(
                                        onClick = { onTakeFromPile(pileIndex, takeAmt) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("nim_pile_${pileIndex}_take_$takeAmt")
                                    ) {
                                        Text(label)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UniversalAnyGameController(
    turns: List<UniversalGameTurn>,
    voiceState: VoiceUiState,
    visionState: CoPilotVisionUiState,
    orbSizeDp: Float,
    orbAlpha: Float,
    floatOverApps: Boolean,
    isBusy: Boolean,
    isModelReady: Boolean,
    onPlayTurn: (gameTitle: String, rulesOrRole: String, playerOneMove: String) -> Unit,
    onStartVoiceInput: ((String) -> Unit) -> Unit,
    onClearTurns: () -> Unit,
    onOpenModelsTab: () -> Unit,
    onStartScreenWatch: (Int, Intent) -> Unit,
    onStopScreenWatch: () -> Unit,
    onAnalyzeScreenshot: (Uri) -> Unit,
    onToggleAutoSpeakVision: (Boolean) -> Unit,
    onToggleLlmVisionRefinement: (Boolean) -> Unit,
    onSpeakCallout: (String) -> Unit,
    onClearCallouts: () -> Unit,
    onWatchedGameContextChange: (String, String) -> Unit,
    onOrbSizeChange: (Float) -> Unit,
    onOrbAlphaChange: (Float) -> Unit,
    onToggleFloatOverApps: (Boolean) -> Unit,
    onRefreshOverlayOrb: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var gameTitle by remember { mutableStateOf("Roblox Sword Duel") }
    var rulesOrRole by remember { mutableStateOf("Voice Co-Pilot: give fast step-by-step tactical callouts for movement, spacing, and winning sword fights.") }
    var playerOneMove by remember { mutableStateOf("") }

    LaunchedEffect(gameTitle, rulesOrRole) {
        onWatchedGameContextChange(gameTitle, rulesOrRole)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartVoiceInput { spoken ->
                playerOneMove = spoken
                onPlayTurn(gameTitle, rulesOrRole, spoken)
            }
        }
    }

    val presets = listOf(
        "Roblox Sword Duel" to "Voice Co-Pilot: give fast movement & counter-slash tips for Roblox sword fights.",
        "Roblox Obby / Quest" to "Voice Co-Pilot: help navigate checkpoints, jump timing, and route choices.",
        "Chess" to "Standard chess rules. AI plays Black (Player 2).",
        "Checkers" to "8x8 checkers. AI plays Dark pieces (Player 2).",
        "Trivia Duel" to "Quiz each other with 1 question and answer per turn."
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CoPilotLiveVisionCard(
            visionState = visionState,
            isModelReady = isModelReady,
            gameTitle = gameTitle,
            orbSizeDp = orbSizeDp,
            orbAlpha = orbAlpha,
            floatOverApps = floatOverApps,
            onStartScreenWatch = onStartScreenWatch,
            onStopScreenWatch = onStopScreenWatch,
            onAnalyzeScreenshot = onAnalyzeScreenshot,
            onToggleAutoSpeak = onToggleAutoSpeakVision,
            onToggleLlmRefinement = onToggleLlmVisionRefinement,
            onSpeakCallout = onSpeakCallout,
            onClearCallouts = onClearCallouts,
            onOrbSizeChange = onOrbSizeChange,
            onOrbAlphaChange = onOrbAlphaChange,
            onToggleFloatOverApps = onToggleFloatOverApps,
            onRefreshOverlayOrb = onRefreshOverlayOrb
        )

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "Android isolation notice",
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "In Co-Pilot mode, GemAI watches your selected game screen or screenshots to give live spoken callouts while you play Roblox or any game, without injecting taps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!isModelReady) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Load an offline model in Models to enable Any-Game AI Player 2.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenModelsTab) {
                        Text("Models")
                    }
                }
            }
        }

        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { (presetName, presetRules) ->
                        FilterChip(
                            selected = gameTitle.equals(presetName, ignoreCase = true),
                            onClick = {
                                gameTitle = presetName
                                if (presetRules.isNotBlank()) rulesOrRole = presetRules
                            },
                            label = { Text(presetName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = gameTitle,
                    onValueChange = { gameTitle = it },
                    label = { Text("Game Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("universal_game_name_input")
                )

                OutlinedTextField(
                    value = rulesOrRole,
                    onValueChange = { rulesOrRole = it },
                    label = { Text("Rules or Player 2 Role (Optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = playerOneMove,
                    onValueChange = { playerOneMove = it },
                    label = { Text("Your Move (Player 1) or Current State") },
                    placeholder = { Text("e.g. e2 to e4, or 'I drew a 7 of Hearts'") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("universal_p1_move_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    onStartVoiceInput { spoken ->
                                        playerOneMove = spoken
                                        onPlayTurn(gameTitle, rulesOrRole, spoken)
                                    }
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("universal_voice_btn")
                        ) {
                            Icon(
                                imageVector = if (voiceState.isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = "Voice input",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (voiceState.isListening) "Listening…" else "Voice")
                        }

                        if (turns.isNotEmpty()) {
                            TextButton(onClick = onClearTurns) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = "Clear match history",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onPlayTurn(gameTitle, rulesOrRole, playerOneMove)
                            if (isModelReady && !isBusy && playerOneMove.isNotBlank()) {
                                playerOneMove = ""
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("universal_p2_play_btn")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Thinking…")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Play Player 2 turn",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Play P2 / Coach")
                        }
                    }
                }
            }
        }

        if (turns.isEmpty()) {
            Text(
                text = "Enter Player 1's move above and tap Play P2 Turn to have GemAI respond as Player 2.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            )
        } else {
            turns.forEach { turn ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${turn.gameTitle} • Player 1 → Player 2",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(
                                onClick = { clipboard.setText(AnnotatedString(turn.playerTwoMove)) }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy Player 2 move"
                                )
                            }
                        }
                        Text(
                            text = "You (P1): ${turn.playerOneInput}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = turn.playerTwoMove,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoPilotLiveVisionCard(
    visionState: CoPilotVisionUiState,
    isModelReady: Boolean,
    gameTitle: String,
    orbSizeDp: Float,
    orbAlpha: Float,
    floatOverApps: Boolean,
    onStartScreenWatch: (Int, Intent) -> Unit,
    onStopScreenWatch: () -> Unit,
    onAnalyzeScreenshot: (Uri) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onToggleLlmRefinement: (Boolean) -> Unit,
    onSpeakCallout: (String) -> Unit,
    onClearCallouts: () -> Unit,
    onOrbSizeChange: (Float) -> Unit,
    onOrbAlphaChange: (Float) -> Unit,
    onToggleFloatOverApps: (Boolean) -> Unit,
    onRefreshOverlayOrb: () -> Unit
) {
    val context = LocalContext.current
    var overlayCheckTick by remember { mutableIntStateOf(0) }
    val hasOverlayPermission = remember(overlayCheckTick) {
        CoPilotOrbOverlayManager.canDrawOverlay(context)
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        overlayCheckTick++
        onRefreshOverlayOrb()
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            onStartScreenWatch(result.resultCode, data)
        }
    }

    fun launchScreenCapturePrompt() {
        val projectionManager =
            context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenCaptureLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        // Proceed with MediaProjection consent prompt whether notification permission was granted or skipped
        launchScreenCapturePrompt()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAnalyzeScreenshot(uri)
        }
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (visionState.isWatchingScreen) 1.5.dp else 1.dp,
            color = if (visionState.isWatchingScreen) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("copilot_live_vision_card")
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RemoveRedEye,
                        contentDescription = "Live game vision",
                        tint = if (visionState.isWatchingScreen) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Column {
                        Text(
                            text = if (visionState.isWatchingScreen) {
                                "Co-Pilot Watching Live"
                            } else {
                                "Live Game Vision & Callouts"
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = visionState.statusNote
                                ?: "Looks at $gameTitle and makes real-time spoken tactical callouts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (visionState.framesAnalyzed > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${visionState.framesAnalyzed} frames",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Watch Screen Live / Stop + Zero-Permission Screenshot Picker
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (visionState.isWatchingScreen) {
                    Button(
                        onClick = onStopScreenWatch,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("copilot_stop_watch_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop watching game",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Stop Watching")
                    }
                } else {
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                launchScreenCapturePrompt()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("copilot_watch_screen_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RemoveRedEye,
                            contentDescription = "Watch game screen",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Watch Game Screen")
                    }
                }

                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("copilot_pick_screenshot_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ImageSearch,
                        contentDescription = "Analyze screenshot",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Screenshot")
                }
            }

            // Latest Active Callout Banner
            val latest = visionState.latestCallout
            if (latest != null) {
                val bannerContainer = when (latest.urgency) {
                    CalloutUrgency.CRITICAL -> MaterialTheme.colorScheme.errorContainer
                    CalloutUrgency.TACTICAL -> MaterialTheme.colorScheme.primaryContainer
                    CalloutUrgency.INFO -> MaterialTheme.colorScheme.surfaceVariant
                }
                val bannerContent = when (latest.urgency) {
                    CalloutUrgency.CRITICAL -> MaterialTheme.colorScheme.onErrorContainer
                    CalloutUrgency.TACTICAL -> MaterialTheme.colorScheme.onPrimaryContainer
                    CalloutUrgency.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = bannerContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("copilot_latest_callout_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Campaign,
                            contentDescription = "Live callout",
                            tint = bannerContent
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${latest.urgency.label} • ${latest.source}",
                                style = MaterialTheme.typography.labelSmall,
                                color = bannerContent
                            )
                            Text(
                                text = latest.headline,
                                style = MaterialTheme.typography.titleSmall,
                                color = bannerContent
                            )
                            Text(
                                text = latest.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = bannerContent
                            )
                        }
                        IconButton(
                            onClick = { onSpeakCallout(latest.headline) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = "Speak callout",
                                tint = bannerContent
                            )
                        }
                    }
                }

                // Visual Telemetry Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VisionStatPill("Zone: ${visionState.latestMetrics.hotZone.label}")
                    VisionStatPill("Danger: ${visionState.latestMetrics.dangerPercent}%")
                    VisionStatPill("Motion: ${visionState.latestMetrics.motionPercent}%")
                }
            }

            // Callout Voice & Smart Model Toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Auto-Speak", style = MaterialTheme.typography.labelMedium)
                    Switch(
                        checked = visionState.autoSpeakCallouts,
                        onCheckedChange = onToggleAutoSpeak,
                        modifier = Modifier.testTag("copilot_autospeak_switch")
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isModelReady) "AI Callouts" else "Fast Vision",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Switch(
                        checked = visionState.useLlmRefinement,
                        onCheckedChange = onToggleLlmRefinement,
                        enabled = isModelReady,
                        modifier = Modifier.testTag("copilot_ai_callouts_switch")
                    )
                }
            }

            OrbCustomizationPanel(
                orbSizeDp = orbSizeDp,
                orbAlpha = orbAlpha,
                floatOverApps = floatOverApps,
                hasOverlayPermission = hasOverlayPermission,
                onOrbSizeChange = onOrbSizeChange,
                onOrbAlphaChange = onOrbAlphaChange,
                onToggleFloatOverApps = onToggleFloatOverApps,
                onRequestOverlayPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        overlayPermissionLauncher.launch(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    } else {
                        onRefreshOverlayOrb()
                    }
                }
            )

            if (visionState.calloutHistory.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent Callouts",
                        style = MaterialTheme.typography.labelLarge
                    )
                    TextButton(onClick = onClearCallouts) {
                        Text("Clear")
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    visionState.calloutHistory.drop(1).take(4).forEach { item ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSpeakCallout(item.headline) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "[${item.urgency.label}] ${item.headline}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.VolumeUp,
                                    contentDescription = "Replay callout",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VisionStatPill(text: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
