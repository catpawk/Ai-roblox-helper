package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.ai.ArenaGameType
import com.example.ai.CoPilotVisionUiState
import com.example.ai.ConnectFourState
import com.example.ai.EngineStatus
import com.example.ai.ExecutedTaskAction
import com.example.ai.NimState
import com.example.ai.PlayerTwoSkill
import com.example.ai.SwordDuelAction
import com.example.ai.SwordDuelState
import com.example.ai.TicTacToeState
import com.example.ai.UniversalGameTurn
import com.example.ai.VoiceUiState
import com.example.data.local.TaskItemEntity

@Composable
fun PlayTasksScreen(
    engineStatus: EngineStatus,
    selectedArenaGame: ArenaGameType,
    playerTwoSkill: PlayerTwoSkill,
    swordDuelState: SwordDuelState,
    voiceUiState: VoiceUiState,
    ticTacToeState: TicTacToeState,
    connectFourState: ConnectFourState,
    nimState: NimState,
    universalTurns: List<UniversalGameTurn>,
    coPilotVisionState: CoPilotVisionUiState,
    orbSizeDp: Float,
    orbAlpha: Float,
    floatOverApps: Boolean,
    isPlayAiBusy: Boolean,
    tasks: List<TaskItemEntity>,
    executedActions: List<ExecutedTaskAction>,
    isTaskAgentBusy: Boolean,
    activeTimerSecondsLeft: Int?,
    activeTimerLabel: String?,
    timerRunning: Boolean,
    onSelectArenaGame: (ArenaGameType) -> Unit,
    onSelectPlayerTwoSkill: (PlayerTwoSkill) -> Unit,
    onSwordDuelAction: (SwordDuelAction) -> Unit,
    onSwordDuelWalkToTile: (Int) -> Unit,
    onToggleSwordDuelAutoPilot: () -> Unit,
    onResetSwordDuel: () -> Unit,
    onStartVoiceForSwordDuel: () -> Unit,
    onSwordDuelVoiceText: (String) -> Unit,
    onToggleSpeakCallouts: (Boolean) -> Unit,
    onStartVoiceInput: ((String) -> Unit) -> Unit,
    onPlayTicTacToe: (Int) -> Unit,
    onResetTicTacToe: () -> Unit,
    onDropConnectFour: (Int) -> Unit,
    onResetConnectFour: () -> Unit,
    onPlayNim: (Int, Int) -> Unit,
    onResetNim: () -> Unit,
    onRequestUniversalP2Move: (String, String, String) -> Unit,
    onClearUniversalTurns: () -> Unit,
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
    onExecuteSimpleTask: (String) -> Unit,
    onToggleTimerPause: () -> Unit,
    onCancelTimer: () -> Unit,
    onAddManualTask: (String) -> Unit,
    onToggleTaskCompleted: (Long, Boolean) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onClearCompletedTasks: () -> Unit,
    onOpenModelsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Player 2 Games, 1 = Do Tasks For Me

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.SportsEsports,
                            contentDescription = "Player 2 Games",
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("tab_player2_games")
                ) {
                    Text("Player 2 Games")
                }
                SegmentedButton(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.TaskAlt,
                            contentDescription = "Do Tasks For Me",
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("tab_do_tasks")
                ) {
                    Text("Do Tasks For Me")
                }
            }
        }

        if (activeTab == 0) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ArenaGameType.entries.forEach { game ->
                            FilterChip(
                                selected = selectedArenaGame == game,
                                onClick = { onSelectArenaGame(game) },
                                label = { Text(game.label) },
                                modifier = Modifier.testTag("game_chip_${game.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedArenaGame.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PlayerTwoSkill.entries.forEach { skill ->
                                FilterChip(
                                    selected = playerTwoSkill == skill,
                                    onClick = { onSelectPlayerTwoSkill(skill) },
                                    label = { Text(skill.label) }
                                )
                            }
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "In-app P2 defaults to Basic / Dumb AI and runs any custom move you ask. Use Game Q&A or the Co-Pilot switch for smart Roblox & game answers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            item {
                when (selectedArenaGame) {
                    ArenaGameType.SWORD_DUEL -> SwordDuelBoard(
                        state = swordDuelState,
                        voiceState = voiceUiState,
                        onAction = onSwordDuelAction,
                        onWalkToTile = onSwordDuelWalkToTile,
                        onToggleAutoPilot = onToggleSwordDuelAutoPilot,
                        onReset = onResetSwordDuel,
                        onStartVoiceDuel = onStartVoiceForSwordDuel,
                        onVoiceTextCommand = onSwordDuelVoiceText,
                        onToggleSpeakCallouts = onToggleSpeakCallouts
                    )
                    ArenaGameType.TIC_TAC_TOE -> TicTacToeBoard(
                        state = ticTacToeState,
                        onCellTap = onPlayTicTacToe,
                        onReset = onResetTicTacToe
                    )
                    ArenaGameType.CONNECT_FOUR -> ConnectFourBoard(
                        state = connectFourState,
                        onDropColumn = onDropConnectFour,
                        onReset = onResetConnectFour
                    )
                    ArenaGameType.NIM -> NimStonesBoard(
                        state = nimState,
                        onTakeFromPile = onPlayNim,
                        onReset = onResetNim
                    )
                    ArenaGameType.ANY_GAME -> UniversalAnyGameController(
                        turns = universalTurns,
                        voiceState = voiceUiState,
                        visionState = coPilotVisionState,
                        orbSizeDp = orbSizeDp,
                        orbAlpha = orbAlpha,
                        floatOverApps = floatOverApps,
                        isBusy = isPlayAiBusy,
                        isModelReady = engineStatus.isReady,
                        onPlayTurn = onRequestUniversalP2Move,
                        onStartVoiceInput = onStartVoiceInput,
                        onClearTurns = onClearUniversalTurns,
                        onOpenModelsTab = onOpenModelsTab,
                        onStartScreenWatch = onStartScreenWatch,
                        onStopScreenWatch = onStopScreenWatch,
                        onAnalyzeScreenshot = onAnalyzeScreenshot,
                        onToggleAutoSpeakVision = onToggleAutoSpeakVision,
                        onToggleLlmVisionRefinement = onToggleLlmVisionRefinement,
                        onSpeakCallout = onSpeakCallout,
                        onClearCallouts = onClearCallouts,
                        onWatchedGameContextChange = onWatchedGameContextChange,
                        onOrbSizeChange = onOrbSizeChange,
                        onOrbAlphaChange = onOrbAlphaChange,
                        onToggleFloatOverApps = onToggleFloatOverApps,
                        onRefreshOverlayOrb = onRefreshOverlayOrb
                    )
                }
            }
        } else {
            item {
                TaskAgentCommandCard(
                    isBusy = isTaskAgentBusy,
                    isModelReady = engineStatus.isReady,
                    onExecuteTask = onExecuteSimpleTask
                )
            }

            if (activeTimerSecondsLeft != null) {
                item {
                    ActiveFocusTimerCard(
                        secondsLeft = activeTimerSecondsLeft,
                        label = activeTimerLabel ?: "Focus Timer",
                        isRunning = timerRunning,
                        onTogglePause = onToggleTimerPause,
                        onCancel = onCancelTimer
                    )
                }
            }

            if (executedActions.isNotEmpty()) {
                item {
                    Text(
                        text = "Completed For You",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(executedActions, key = { it.id }) { action ->
                    ExecutedActionCard(action = action)
                }
            }

            item {
                ChecklistHeaderAndQuickAdd(
                    hasCompleted = tasks.any { it.isCompleted },
                    onAddManualTask = onAddManualTask,
                    onClearCompleted = onClearCompletedTasks
                )
            }

            if (tasks.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No tasks yet. Ask GemAI above to plan a checklist, split a bill, start a timer, or add a task manually.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(tasks, key = { it.id }) { item ->
                    TaskChecklistRow(
                        item = item,
                        onToggle = { checked -> onToggleTaskCompleted(item.id, checked) },
                        onDelete = { onDeleteTask(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskAgentCommandCard(
    isBusy: Boolean,
    isModelReady: Boolean,
    onExecuteTask: (String) -> Unit
) {
    var taskPrompt by remember { mutableStateOf("") }
    val quickExamples = listOf(
        "Plan a 4-step biology exam review checklist",
        "Split $86.40 bill for 4 people with 18% tip",
        "Draft a polite text saying I'll be 15 min late",
        "Start a 10 minute focus timer",
        "Save to notes: Newton's 2nd law is F = m * a"
    )

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Tell GemAI a Simple Task to Do",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = if (isModelReady) {
                    "Runs offline on your device: builds checklists, splits bills, solves math, drafts copyable messages, saves notes, and runs timers."
                } else {
                    "Timers, bill splits, math, and checklist plans work immediately offline. Load a model in Models for AI message drafting."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = taskPrompt,
                onValueChange = { taskPrompt = it },
                label = { Text("What should I handle for you?") },
                placeholder = { Text("e.g. Plan groceries for pasta, or Split $64 for 3...") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_agent_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickExamples.forEach { sample ->
                    FilterChip(
                        selected = false,
                        onClick = { taskPrompt = sample },
                        label = { Text(sample.take(30) + if (sample.length > 30) "…" else "") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = {
                        val trimmed = taskPrompt.trim()
                        if (trimmed.isNotEmpty()) {
                            onExecuteTask(trimmed)
                            taskPrompt = ""
                        }
                    },
                    enabled = !isBusy && taskPrompt.isNotBlank(),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("task_agent_execute_btn")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Doing Task…")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Do task for me",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Do It For Me")
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveFocusTimerCard(
    secondsLeft: Int,
    label: String,
    isRunning: Boolean,
    onTogglePause: () -> Unit,
    onCancel: () -> Unit
) {
    val mins = secondsLeft / 60
    val secs = secondsLeft % 60
    val formatted = String.format("%02d:%02d", mins, secs)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = "Focus timer",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Column {
                    Text(
                        text = formatted,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onTogglePause, modifier = Modifier.testTag("timer_toggle_btn")) {
                    Icon(
                        imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isRunning) "Pause timer" else "Resume timer",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                IconButton(onClick = onCancel, modifier = Modifier.testTag("timer_cancel_btn")) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cancel timer",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun ExecutedActionCard(action: ExecutedTaskAction) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = action.actionType.label,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = action.actionType.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                val shareBody = action.copyableText
                if (!shareBody.isNullOrBlank()) {
                    Row {
                        IconButton(
                            onClick = { clipboard.setText(AnnotatedString(shareBody)) }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy result"
                            )
                        }
                        IconButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareBody)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share result"))
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share result"
                            )
                        }
                    }
                }
            }

            Text(
                text = "Request: ${action.request}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = action.summary,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun ChecklistHeaderAndQuickAdd(
    hasCompleted: Boolean,
    onAddManualTask: (String) -> Unit,
    onClearCompleted: () -> Unit
) {
    var manualTitle by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "My Offline Checklist",
                style = MaterialTheme.typography.titleMedium
            )
            if (hasCompleted) {
                TextButton(onClick = onClearCompleted) {
                    Text("Clear Done")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = manualTitle,
                onValueChange = { manualTitle = it },
                placeholder = { Text("Add a quick task manually…") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("manual_task_input")
            )
            OutlinedButton(
                onClick = {
                    val clean = manualTitle.trim()
                    if (clean.isNotEmpty()) {
                        onAddManualTask(clean)
                        manualTitle = ""
                    }
                },
                enabled = manualTitle.isNotBlank(),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("manual_task_add_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add manual task"
                )
            }
        }
    }
}

@Composable
private fun TaskChecklistRow(
    item: TaskItemEntity,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = item.isCompleted,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("task_checkbox_${item.id}")
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (item.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
                if (item.createdByAi) {
                    Text(
                        text = item.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("task_delete_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete task",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
