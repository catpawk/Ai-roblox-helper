package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.ModelTraining
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.ModelTraining
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.telemetry.ResourceBudgetRules
import com.example.ui.components.CompactResourcePill
import com.example.ui.components.DraggableInAppCoPilotOrb
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.PlayTasksScreen
import com.example.ui.screens.ResourcesScreen
import kotlinx.serialization.Serializable

@Serializable
data object ChatRoute

@Serializable
data object PlayTasksRoute

@Serializable
data object ModelsRoute

@Serializable
data object ResourcesRoute

private data class NavDestinationItem(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TopDestinations = listOf(
    NavDestinationItem(
        route = ChatRoute,
        label = "Game Q&A",
        selectedIcon = Icons.Rounded.ChatBubble,
        unselectedIcon = Icons.Outlined.ChatBubbleOutline,
        testTag = "nav_chat"
    ),
    NavDestinationItem(
        route = PlayTasksRoute,
        label = "Play P2",
        selectedIcon = Icons.Rounded.SportsEsports,
        unselectedIcon = Icons.Outlined.SportsEsports,
        testTag = "nav_play_tasks"
    ),
    NavDestinationItem(
        route = ModelsRoute,
        label = "Models",
        selectedIcon = Icons.Rounded.ModelTraining,
        unselectedIcon = Icons.Outlined.ModelTraining,
        testTag = "nav_models"
    ),
    NavDestinationItem(
        route = ResourcesRoute,
        label = "Resources",
        selectedIcon = Icons.Rounded.Memory,
        unselectedIcon = Icons.Outlined.Memory,
        testTag = "nav_resources"
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketLmApp(
    viewModel: PocketLmViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val installedModels by viewModel.installedModels.collectAsStateWithLifecycle()
    val knowledgeArticles by viewModel.knowledgeArticles.collectAsStateWithLifecycle()
    val isSyncingKnowledge by viewModel.isSyncingKnowledge.collectAsStateWithLifecycle()
    val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()
    val engineStatus by viewModel.engineStatus.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val pendingOverrideModel by viewModel.pendingGuardOverrideModel.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val selectedArenaGame by viewModel.selectedArenaGame.collectAsStateWithLifecycle()
    val playerTwoSkill by viewModel.playerTwoSkill.collectAsStateWithLifecycle()
    val isCoPilotLaunched by viewModel.isCoPilotLaunched.collectAsStateWithLifecycle()
    val isSystemOverlayOrbShowing by viewModel.isSystemOverlayOrbShowing.collectAsStateWithLifecycle()
    val coPilotVisionState by viewModel.coPilotVisionState.collectAsStateWithLifecycle()
    val swordDuelState by viewModel.swordDuelState.collectAsStateWithLifecycle()
    val voiceUiState by viewModel.voiceUiState.collectAsStateWithLifecycle()
    val ticTacToeState by viewModel.ticTacToeState.collectAsStateWithLifecycle()
    val connectFourState by viewModel.connectFourState.collectAsStateWithLifecycle()
    val nimState by viewModel.nimState.collectAsStateWithLifecycle()
    val universalTurns by viewModel.universalGameTurns.collectAsStateWithLifecycle()
    val isPlayAiBusy by viewModel.isPlayAiBusy.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val executedTaskActions by viewModel.executedTaskActions.collectAsStateWithLifecycle()
    val isTaskAgentBusy by viewModel.isTaskAgentBusy.collectAsStateWithLifecycle()
    val activeTimerSecondsLeft by viewModel.activeTimerSecondsLeft.collectAsStateWithLifecycle()
    val activeTimerLabel by viewModel.activeTimerLabel.collectAsStateWithLifecycle()
    val timerRunning by viewModel.timerRunning.collectAsStateWithLifecycle()
    val learnedInterests by viewModel.learnedInterests.collectAsStateWithLifecycle()
    val isSyncingInterests by viewModel.isSyncingInterests.collectAsStateWithLifecycle()
    val lastAutoSyncNote by viewModel.lastAutoSyncNote.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    fun navigateTo(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 680.dp
        val showCompactPill = maxWidth >= 540.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "GemAI",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "The Game AI",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    actions = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            if (showCompactPill) {
                                CompactResourcePill(
                                    snapshot = telemetry,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                            }
                            Text(
                                text = "Co-Pilot",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isCoPilotLaunched) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Switch(
                                checked = isCoPilotLaunched,
                                onCheckedChange = { checked ->
                                    viewModel.setCoPilotSwitch(checked)
                                    if (checked) {
                                        navigateTo(PlayTasksRoute)
                                    } else if (currentDestination?.hasRoute(PlayTasksRoute::class) == true) {
                                        navigateTo(ChatRoute)
                                    }
                                },
                                modifier = Modifier.testTag("topbar_copilot_switch")
                            )
                            IconButton(
                                onClick = { navigateTo(ResourcesRoute) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("topbar_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Settings & Storage"
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar {
                        TopDestinations.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        TopDestinations.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ChatRoute,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 820.dp)
                    ) {
                        composable<ChatRoute> {
                            ChatScreen(
                                engineStatus = engineStatus,
                                preferences = preferences,
                                installedModels = installedModels,
                                sessions = sessions,
                                activeSessionId = activeSessionId,
                                messages = messages,
                                onSendMessage = viewModel::sendMessage,
                                onStopGeneration = viewModel::stopGeneration,
                                onNewChat = viewModel::startNewChat,
                                onSelectSession = viewModel::selectSession,
                                onDeleteSession = viewModel::deleteSession,
                                onSelectSampler = viewModel::updateSamplerProfile,
                                onSelectIntelligenceMode = viewModel::updateIntelligenceMode,
                                onToggleOfflineGrounding = viewModel::updateOfflineKnowledgeGrounding,
                                onLoadFirstSafeModel = { model -> viewModel.loadModel(model) },
                                onNavigateToModels = { navigateTo(ModelsRoute) }
                            )
                        }

                        composable<PlayTasksRoute> {
                            PlayTasksScreen(
                                engineStatus = engineStatus,
                                selectedArenaGame = selectedArenaGame,
                                playerTwoSkill = playerTwoSkill,
                                swordDuelState = swordDuelState,
                                voiceUiState = voiceUiState,
                                ticTacToeState = ticTacToeState,
                                connectFourState = connectFourState,
                                nimState = nimState,
                                universalTurns = universalTurns,
                                coPilotVisionState = coPilotVisionState,
                                orbSizeDp = preferences.coPilotOrbSizeDp,
                                orbAlpha = preferences.coPilotOrbAlpha,
                                floatOverApps = preferences.coPilotFloatOverApps,
                                isPlayAiBusy = isPlayAiBusy,
                                tasks = tasks,
                                executedActions = executedTaskActions,
                                isTaskAgentBusy = isTaskAgentBusy,
                                activeTimerSecondsLeft = activeTimerSecondsLeft,
                                activeTimerLabel = activeTimerLabel,
                                timerRunning = timerRunning,
                                onSelectArenaGame = viewModel::selectArenaGame,
                                onSelectPlayerTwoSkill = viewModel::setPlayerTwoSkill,
                                onSwordDuelAction = viewModel::playSwordDuelAction,
                                onSwordDuelWalkToTile = viewModel::walkSwordDuelToTile,
                                onToggleSwordDuelAutoPilot = viewModel::toggleSwordDuelAutoPilot,
                                onResetSwordDuel = viewModel::resetSwordDuel,
                                onStartVoiceForSwordDuel = viewModel::startVoiceListeningForSwordDuel,
                                onSwordDuelVoiceText = viewModel::executeSwordDuelVoiceText,
                                onToggleSpeakCallouts = viewModel::setSpeakCalloutsEnabled,
                                onStartVoiceInput = viewModel::startVoiceListening,
                                onPlayTicTacToe = viewModel::playTicTacToe,
                                onResetTicTacToe = viewModel::resetTicTacToe,
                                onDropConnectFour = viewModel::dropConnectFour,
                                onResetConnectFour = viewModel::resetConnectFour,
                                onPlayNim = viewModel::playNim,
                                onResetNim = viewModel::resetNim,
                                onRequestUniversalP2Move = viewModel::requestUniversalPlayerTwoMove,
                                onClearUniversalTurns = viewModel::clearUniversalTurns,
                                onStartScreenWatch = viewModel::startScreenWatch,
                                onStopScreenWatch = viewModel::stopScreenWatch,
                                onAnalyzeScreenshot = viewModel::analyzeGameScreenshot,
                                onToggleAutoSpeakVision = viewModel::setAutoSpeakVisionCallouts,
                                onToggleLlmVisionRefinement = viewModel::setUseLlmVisionRefinement,
                                onSpeakCallout = viewModel::speakVisionCallout,
                                onClearCallouts = viewModel::clearCalloutHistory,
                                onWatchedGameContextChange = viewModel::updateWatchedGameContext,
                                onOrbSizeChange = viewModel::updateCoPilotOrbSizeDp,
                                onOrbAlphaChange = viewModel::updateCoPilotOrbAlpha,
                                onToggleFloatOverApps = viewModel::updateCoPilotFloatOverApps,
                                onRefreshOverlayOrb = viewModel::refreshSystemOverlayOrb,
                                onExecuteSimpleTask = viewModel::executeSimpleTask,
                                onToggleTimerPause = viewModel::toggleTimerPause,
                                onCancelTimer = viewModel::cancelTimer,
                                onAddManualTask = viewModel::addManualTask,
                                onToggleTaskCompleted = viewModel::toggleTaskCompleted,
                                onDeleteTask = viewModel::deleteTask,
                                onClearCompletedTasks = viewModel::clearCompletedTasks,
                                onOpenModelsTab = { navigateTo(ModelsRoute) }
                            )
                        }

                        composable<ModelsRoute> {
                            ModelsScreen(
                                telemetry = telemetry,
                                preferences = preferences,
                                installedModels = installedModels,
                                knowledgeArticles = knowledgeArticles,
                                learnedInterests = learnedInterests,
                                isSyncingKnowledge = isSyncingKnowledge,
                                isSyncingInterests = isSyncingInterests,
                                lastAutoSyncNote = lastAutoSyncNote,
                                downloadState = downloadState,
                                engineStatus = engineStatus,
                                isWifiConnected = viewModel.isUnmeteredWifi(),
                                onDownloadCurated = viewModel::downloadCuratedModel,
                                onDownloadCustomUrl = viewModel::downloadCustomModel,
                                onImportLocalUri = viewModel::importLocalModel,
                                onCancelTransfer = viewModel::cancelActiveTransfer,
                                onDismissTransferBanner = viewModel::dismissTransferBanner,
                                onLoadModel = { model -> viewModel.loadModel(model) },
                                onUnloadModel = viewModel::unloadModel,
                                onDeleteModel = viewModel::deleteModel,
                                onFetchKnowledgeTopic = viewModel::fetchKnowledgeTopic,
                                onDownloadKnowledgePack = viewModel::downloadKnowledgePack,
                                onAddCustomOfflineNote = viewModel::addCustomOfflineNote,
                                onDeleteKnowledgeArticle = viewModel::deleteKnowledgeArticle,
                                onToggleAutoLearnInterests = viewModel::updateAutoLearnInterests,
                                onToggleAutoDownloadWifiOnly = viewModel::updateAutoDownloadWifiOnly,
                                onAddFavoriteTopic = viewModel::addFavoriteTopic,
                                onSyncFavoritesNow = viewModel::syncLearnedInterestsNow,
                                onDeleteLearnedInterest = viewModel::deleteLearnedInterest,
                                onClearLearnedInterests = viewModel::clearLearnedInterests
                            )
                        }

                        composable<ResourcesRoute> {
                            ResourcesScreen(
                                telemetry = telemetry,
                                preferences = preferences,
                                onRefreshTelemetry = viewModel::refreshStorageAndTelemetry,
                                onBudgetChangeMb = viewModel::updateStorageBudgetMb,
                                onClearCompiledCache = viewModel::clearCompiledCache,
                                onClearWebKnowledgeCache = viewModel::clearCachedWebKnowledge,
                                onBackendChange = viewModel::updateBackend,
                                onRamSafetyGuardChange = viewModel::updateRamSafetyGuard,
                                onOfflineKnowledgeGroundingChange = viewModel::updateOfflineKnowledgeGrounding,
                                onSystemPromptSave = viewModel::updateSystemPrompt
                            )
                        }
                    }
                }
            }
        }

        if ((isCoPilotLaunched || coPilotVisionState.isWatchingScreen) && !isSystemOverlayOrbShowing) {
            DraggableInAppCoPilotOrb(
                sizeDp = preferences.coPilotOrbSizeDp,
                orbAlpha = preferences.coPilotOrbAlpha,
                onCloseAi = {
                    viewModel.closeCoPilotFromOrb()
                    if (currentDestination?.hasRoute(PlayTasksRoute::class) == true) {
                        navigateTo(ChatRoute)
                    }
                }
            )
        }
    }

    pendingOverrideModel?.let { model ->
        AlertDialog(
            onDismissRequest = viewModel::dismissGuardOverrideDialog,
            title = { Text("4 GB RAM Guardrail Warning") },
            text = {
                Text(
                    "${model.displayName} (${ResourceBudgetRules.formatBytes(model.sizeBytes)}) exceeds the safe 4 GB RAM or ${ResourceBudgetRules.formatBytes(telemetry.storageBudgetBytes)} storage threshold. Loading it may cause Android to terminate the app under memory pressure."
                )
            },
            confirmButton = {
                Button(onClick = viewModel::confirmGuardOverrideLoad) {
                    Text("Load Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissGuardOverrideDialog) {
                    Text("Cancel")
                }
            }
        )
    }
}
