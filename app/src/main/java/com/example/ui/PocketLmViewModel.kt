package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ArenaGameType
import com.example.ai.CalloutUrgency
import com.example.ai.CoPilotCalloutEntry
import com.example.ai.CoPilotOrbControlBus
import com.example.ai.CoPilotOrbOverlayManager
import com.example.ai.CoPilotVisionUiState
import com.example.ai.ConnectFourState
import com.example.ai.CuratedModelSpec
import com.example.ai.DownloadState
import com.example.ai.EngineStatus
import com.example.ai.ExecutedTaskAction
import com.example.ai.GamePlayerTwoEngine
import com.example.ai.GameScreenWatcherService
import com.example.ai.GameVisionAnalyzer
import com.example.ai.GameVisionSessionBus
import com.example.ai.InstalledModelFile
import com.example.ai.LiteRtEngineController
import com.example.ai.ModelCatalog
import com.example.ai.ModelStorageRepository
import com.example.ai.NimState
import com.example.ai.OfflineTaskPlanner
import com.example.ai.PlayerTwoSkill
import com.example.ai.ScreenWatcherEvent
import com.example.ai.SwordDuelAction
import com.example.ai.SwordDuelState
import com.example.ai.TaskExecutionType
import com.example.ai.TicTacToeState
import com.example.ai.UniversalGameTurn
import com.example.ai.VoiceCommandController
import com.example.ai.VoiceUiState
import com.example.data.knowledge.EncyclopediaRepository
import com.example.data.knowledge.InterestSource
import com.example.data.knowledge.KnowledgePack
import com.example.data.knowledge.UserInterestRepository
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatRepository
import com.example.data.local.ChatSessionEntity
import com.example.data.local.KnowledgeArticleEntity
import com.example.data.local.PocketLmDatabase
import com.example.data.local.TaskItemEntity
import com.example.data.local.UserInterestEntity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.InferenceBackendOption
import com.example.data.preferences.IntelligenceMode
import com.example.data.preferences.SamplerProfile
import com.example.data.telemetry.DeviceResourceMonitor
import com.example.data.telemetry.DeviceResourceSnapshot
import com.example.data.telemetry.ModelCompatibility
import com.example.data.telemetry.ResourceBudgetRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class PocketLmViewModel(application: Application) : AndroidViewModel(application) {

    private val database = PocketLmDatabase.getInstance(application)
    private val chatRepository = ChatRepository(database.chatDao())
    private val encyclopediaRepository = EncyclopediaRepository(database.knowledgeDao())
    private val taskDao = database.taskDao()
    private val userInterestRepository = UserInterestRepository(
        interestDao = database.userInterestDao(),
        encyclopediaRepository = encyclopediaRepository
    )
    private val preferencesRepository = AppPreferencesRepository(application)
    private val resourceMonitor = DeviceResourceMonitor(application)
    private val modelStorage = ModelStorageRepository(application)
    private val engineController = LiteRtEngineController(application)
    private val voiceController = VoiceCommandController(application)

    val preferences: StateFlow<AppPreferences> = preferencesRepository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppPreferences()
        )

    private val _telemetry = MutableStateFlow(
        resourceMonitor.captureSnapshot(ResourceBudgetRules.DEFAULT_BUDGET_MB)
    )
    val telemetry: StateFlow<DeviceResourceSnapshot> = _telemetry.asStateFlow()

    private val _installedModels = MutableStateFlow<List<InstalledModelFile>>(emptyList())
    val installedModels: StateFlow<List<InstalledModelFile>> = _installedModels.asStateFlow()

    val knowledgeArticles: StateFlow<List<KnowledgeArticleEntity>> = encyclopediaRepository.allArticles
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _isSyncingKnowledge = MutableStateFlow(false)
    val isSyncingKnowledge: StateFlow<Boolean> = _isSyncingKnowledge.asStateFlow()

    val downloadState: StateFlow<DownloadState> = modelStorage.downloadState
    val engineStatus: StateFlow<EngineStatus> = engineController.status

    val sessions: StateFlow<List<ChatSessionEntity>> = chatRepository.sessions
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _activeSessionId = MutableStateFlow<Long?>(null)
    val activeSessionId: StateFlow<Long?> = _activeSessionId.asStateFlow()

    val messages: StateFlow<List<ChatMessageEntity>> = _activeSessionId
        .flatMapLatest { sessionId ->
            if (sessionId == null) flowOf(emptyList())
            else chatRepository.observeMessages(sessionId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _pendingGuardOverrideModel = MutableStateFlow<InstalledModelFile?>(null)
    val pendingGuardOverrideModel: StateFlow<InstalledModelFile?> =
        _pendingGuardOverrideModel.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    // --- Player 2 Game Arena & Voice Sword Duel ---
    private val _selectedArenaGame = MutableStateFlow(ArenaGameType.SWORD_DUEL)
    val selectedArenaGame: StateFlow<ArenaGameType> = _selectedArenaGame.asStateFlow()

    val voiceUiState: StateFlow<VoiceUiState> = voiceController.state

    private val _swordDuelState = MutableStateFlow(SwordDuelState())
    val swordDuelState: StateFlow<SwordDuelState> = _swordDuelState.asStateFlow()

    private val _playerTwoSkill = MutableStateFlow(PlayerTwoSkill.CASUAL)
    val playerTwoSkill: StateFlow<PlayerTwoSkill> = _playerTwoSkill.asStateFlow()

    private val _isCoPilotLaunched = MutableStateFlow(false)
    val isCoPilotLaunched: StateFlow<Boolean> = _isCoPilotLaunched.asStateFlow()

    val isSystemOverlayOrbShowing: StateFlow<Boolean> = CoPilotOrbControlBus.isSystemOverlayShowing

    private val _coPilotVisionState = MutableStateFlow(CoPilotVisionUiState())
    val coPilotVisionState: StateFlow<CoPilotVisionUiState> = _coPilotVisionState.asStateFlow()

    private var previousVisionGrid: IntArray? = null
    private var lastSpokenCalloutMs: Long = 0L
    private var lastLlmVisionCalloutMs: Long = 0L
    private var lastSpokenHeadline: String = ""
    private var watchedGameTitle: String = "Roblox Sword Duel"
    private var watchedGameRules: String =
        "Voice Co-Pilot: give fast step-by-step tactical callouts for movement, spacing, and winning sword fights."

    private val _ticTacToeState = MutableStateFlow(TicTacToeState())
    val ticTacToeState: StateFlow<TicTacToeState> = _ticTacToeState.asStateFlow()

    private val _connectFourState = MutableStateFlow(ConnectFourState())
    val connectFourState: StateFlow<ConnectFourState> = _connectFourState.asStateFlow()

    private val _nimState = MutableStateFlow(NimState())
    val nimState: StateFlow<NimState> = _nimState.asStateFlow()

    private val _universalGameTurns = MutableStateFlow<List<UniversalGameTurn>>(emptyList())
    val universalGameTurns: StateFlow<List<UniversalGameTurn>> = _universalGameTurns.asStateFlow()

    private val _isPlayAiBusy = MutableStateFlow(false)
    val isPlayAiBusy: StateFlow<Boolean> = _isPlayAiBusy.asStateFlow()

    // --- Offline Do-It-For-Me Task Agent ---
    val tasks: StateFlow<List<TaskItemEntity>> = taskDao.observeTasks()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _executedTaskActions = MutableStateFlow<List<ExecutedTaskAction>>(emptyList())
    val executedTaskActions: StateFlow<List<ExecutedTaskAction>> = _executedTaskActions.asStateFlow()

    private val _isTaskAgentBusy = MutableStateFlow(false)
    val isTaskAgentBusy: StateFlow<Boolean> = _isTaskAgentBusy.asStateFlow()

    private val _activeTimerSecondsLeft = MutableStateFlow<Int?>(null)
    val activeTimerSecondsLeft: StateFlow<Int?> = _activeTimerSecondsLeft.asStateFlow()

    private val _activeTimerLabel = MutableStateFlow<String?>(null)
    val activeTimerLabel: StateFlow<String?> = _activeTimerLabel.asStateFlow()

    private val _timerRunning = MutableStateFlow(false)
    val timerRunning: StateFlow<Boolean> = _timerRunning.asStateFlow()

    // --- Learned User Interests & Internet Auto-Sync ---
    val learnedInterests: StateFlow<List<UserInterestEntity>> = userInterestRepository.topInterests
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _isSyncingInterests = MutableStateFlow(false)
    val isSyncingInterests: StateFlow<Boolean> = _isSyncingInterests.asStateFlow()

    private val _lastAutoSyncNote = MutableStateFlow<String?>(null)
    val lastAutoSyncNote: StateFlow<String?> = _lastAutoSyncNote.asStateFlow()

    private var activeTransferJob: Job? = null
    private var timerJob: Job? = null
    private var autoPilotDuelJob: Job? = null
    private var networkCallbackRegistered = false
    private val connectivityManager: ConnectivityManager? =
        application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            maybeAutoSyncTopInterests()
        }
    }

    init {
        viewModelScope.launch {
            encyclopediaRepository.ensureCoreKnowledgeSeeded()
            refreshStorageAndTelemetry()
            val prefs = preferencesRepository.preferences.first()
            val existingSessions = chatRepository.sessions.first()
            if (existingSessions.isEmpty()) {
                _activeSessionId.value = chatRepository.ensureInitialSession("No model loaded")
            } else {
                _activeSessionId.value = existingSessions.first().id
            }

            val savedPath = prefs.activeModelPath
            val installed = _installedModels.value
            val matching = installed.firstOrNull { it.absolutePath == savedPath }
                ?: installed.firstOrNull { it.compatibility != ModelCompatibility.EXCEEDS_4GB_OR_BUDGET }

            if (matching != null &&
                (!prefs.ramSafetyGuardEnabled || matching.compatibility != ModelCompatibility.EXCEEDS_4GB_OR_BUDGET)
            ) {
                loadModel(matching, bypassGuard = true)
            }
            maybeAutoSyncTopInterests()
        }

        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        }

        viewModelScope.launch {
            GameVisionSessionBus.isRunning.collect { running ->
                _coPilotVisionState.value = _coPilotVisionState.value.copy(isWatchingScreen = running)
            }
        }

        viewModelScope.launch {
            GameVisionSessionBus.events.collect { event ->
                when (event) {
                    is ScreenWatcherEvent.FrameCaptured -> {
                        processObservedBitmap(event.bitmap, sourceLabel = "Live Screen")
                    }
                    is ScreenWatcherEvent.SessionStopped -> {
                        previousVisionGrid = null
                        _coPilotVisionState.value = _coPilotVisionState.value.copy(
                            isWatchingScreen = false,
                            statusNote = event.reason
                        )
                    }
                    is ScreenWatcherEvent.Error -> {
                        _coPilotVisionState.value = _coPilotVisionState.value.copy(
                            isWatchingScreen = false,
                            statusNote = event.message
                        )
                        _snackbarMessage.value = event.message
                    }
                }
            }
        }

        viewModelScope.launch {
            CoPilotOrbControlBus.closeRequests.collect {
                closeCoPilotFromOrb()
            }
        }

        viewModelScope.launch {
            combine(
                _isCoPilotLaunched,
                _coPilotVisionState,
                preferences
            ) { launched, vision, prefs ->
                Triple(launched || vision.isWatchingScreen, prefs.coPilotFloatOverApps, prefs.coPilotOrbSizeDp to prefs.coPilotOrbAlpha)
            }.collect { (shouldShow, floatOverApps, style) ->
                val app = getApplication<Application>()
                if (shouldShow && floatOverApps && CoPilotOrbOverlayManager.canDrawOverlay(app)) {
                    CoPilotOrbOverlayManager.showOrUpdate(
                        context = app,
                        sizeDp = style.first,
                        alpha = style.second
                    )
                } else {
                    CoPilotOrbOverlayManager.hide(app)
                }
            }
        }

        viewModelScope.launch {
            while (isActive) {
                delay(2_000L)
                val budgetMb = preferences.value.storageBudgetMb
                val snapshot = withContext(Dispatchers.IO) {
                    resourceMonitor.captureSnapshot(budgetMb)
                }
                _telemetry.value = snapshot
            }
        }
    }

    fun refreshStorageAndTelemetry() {
        viewModelScope.launch {
            val budgetMb = preferencesRepository.preferences.first().storageBudgetMb
            val (snapshot, models) = withContext(Dispatchers.IO) {
                val snap = resourceMonitor.captureSnapshot(budgetMb)
                val list = modelStorage.listInstalledModels(snap)
                snap to list
            }
            _telemetry.value = snapshot
            _installedModels.value = models
        }
    }

    fun isUnmeteredWifi(): Boolean = modelStorage.isUnmeteredWifiConnected()

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        learnFromInteraction(text, InterestSource.CHAT)

        val prefs = preferences.value
        val mode = prefs.intelligenceMode
        val status = engineStatus.value

        if (!status.isReady || status.isGenerating) {
            _snackbarMessage.value = "Load an offline .litertlm model first in the Models tab."
            return
        }

        viewModelScope.launch {
            val modelLabel = status.loadedModelName ?: "Offline Model"
            val sessionId = _activeSessionId.value ?: chatRepository.createSession(
                title = text.take(40),
                modelName = modelLabel
            ).also { _activeSessionId.value = it }

            val existingMsgs = messages.value
            if (existingMsgs.isEmpty()) {
                val cleanTitle = text.replace('\n', ' ').take(38).let {
                    if (text.length > 38) "$it…" else it
                }
                chatRepository.updateSessionMeta(sessionId, cleanTitle, modelLabel)
            } else {
                val currentSession = sessions.value.firstOrNull { it.id == sessionId }
                chatRepository.updateSessionMeta(
                    sessionId,
                    currentSession?.title ?: "Offline Chat",
                    modelLabel
                )
            }

            chatRepository.appendMessage(
                ChatMessageEntity(
                    sessionId = sessionId,
                    role = "user",
                    content = text
                )
            )

            val isDeepThink = mode == IntelligenceMode.DEEP_THINK_LOCAL
            engineController.setPreInferenceStage(
                if (isDeepThink) "1/3 Searching Offline Knowledge Vault & Math…" else "1/2 Checking Offline Vault…"
            )

            val grounded = encyclopediaRepository.retrieveOfflineGrounding(
                query = text,
                useKnowledgeVault = prefs.offlineKnowledgeGrounding
            )

            val sourceParts = buildList {
                if (!grounded.verifiedCalculation.isNullOrBlank()) {
                    add("Offline Math")
                }
                grounded.articles.forEach { add(it.title) }
            }
            val sourceNames = sourceParts.joinToString(", ").takeIf { it.isNotBlank() }

            engineController.sendMessage(
                userQuestion = text,
                deepThink = isDeepThink,
                groundedArticles = grounded.articles,
                verifiedCalculation = grounded.verifiedCalculation,
                onComplete = { metrics ->
                    val snap = withContext(Dispatchers.IO) {
                        resourceMonitor.captureSnapshot(preferences.value.storageBudgetMb)
                    }
                    _telemetry.value = snap
                    val usedRamMb = ((snap.totalRamBytes - snap.availableRamBytes) / 1_000_000L).toInt()
                    chatRepository.appendMessage(
                        ChatMessageEntity(
                            sessionId = sessionId,
                            role = "assistant",
                            content = metrics.text,
                            tokensPerSecond = metrics.tokensPerSecond,
                            ttftMs = metrics.ttftMs,
                            peakRamMb = usedRamMb,
                            groundedSources = sourceNames,
                            reasoningStageLabel = metrics.stageSummary
                        )
                    )
                },
                onFailure = { errorMsg ->
                    chatRepository.appendMessage(
                        ChatMessageEntity(
                            sessionId = sessionId,
                            role = "assistant",
                            content = errorMsg,
                            isError = true
                        )
                    )
                }
            )
        }
    }

    fun stopGeneration() {
        engineController.cancelGeneration()
    }

    fun startNewChat() {
        viewModelScope.launch {
            val prefs = preferences.value
            val modelName = engineStatus.value.loadedModelName ?: "No model loaded"
            val newId = chatRepository.createSession("New Offline Chat", modelName)
            _activeSessionId.value = newId
            if (engineStatus.value.isReady) {
                engineController.resetConversation(prefs.systemPrompt, prefs.samplerProfile)
            }
            refreshStorageAndTelemetry()
        }
    }

    fun selectSession(sessionId: Long) {
        viewModelScope.launch {
            _activeSessionId.value = sessionId
            val prefs = preferences.value
            if (engineStatus.value.isReady) {
                engineController.resetConversation(prefs.systemPrompt, prefs.samplerProfile)
            }
        }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            chatRepository.deleteSession(sessionId)
            if (_activeSessionId.value == sessionId) {
                val remaining = chatRepository.sessions.first()
                _activeSessionId.value = remaining.firstOrNull()?.id
                    ?: chatRepository.ensureInitialSession(
                        engineStatus.value.loadedModelName ?: "No model loaded"
                    )
            }
            refreshStorageAndTelemetry()
        }
    }

    fun loadModel(model: InstalledModelFile, bypassGuard: Boolean = false) {
        val prefs = preferences.value
        if (prefs.ramSafetyGuardEnabled &&
            !bypassGuard &&
            model.compatibility == ModelCompatibility.EXCEEDS_4GB_OR_BUDGET
        ) {
            _pendingGuardOverrideModel.value = model
            return
        }

        _pendingGuardOverrideModel.value = null
        viewModelScope.launch {
            preferencesRepository.setActiveModelPath(model.absolutePath)
            engineController.loadModel(
                modelPath = model.absolutePath,
                modelName = model.displayName,
                backendOption = prefs.preferredBackend,
                samplerProfile = prefs.samplerProfile,
                systemPrompt = prefs.systemPrompt
            )
        }
    }

    fun dismissGuardOverrideDialog() {
        _pendingGuardOverrideModel.value = null
    }

    fun confirmGuardOverrideLoad() {
        val target = _pendingGuardOverrideModel.value ?: return
        loadModel(target, bypassGuard = true)
    }

    fun unloadModel() {
        viewModelScope.launch {
            preferencesRepository.setActiveModelPath(null)
            engineController.unloadModel()
            refreshStorageAndTelemetry()
            _snackbarMessage.value = "Model unloaded from RAM."
        }
    }

    fun downloadCuratedModel(spec: CuratedModelSpec) {
        if (activeTransferJob?.isActive == true) {
            _snackbarMessage.value = "Another model download or import is already running."
            return
        }
        val prefs = preferences.value
        val snapshot = _telemetry.value
        activeTransferJob = viewModelScope.launch {
            val result = modelStorage.downloadModel(
                url = spec.downloadUrl,
                fileName = spec.fileName,
                displayName = spec.displayName,
                expectedBytes = spec.approximateWeightsBytes,
                snapshot = snapshot,
                enforceBudgetGuard = prefs.ramSafetyGuardEnabled
            )
            refreshStorageAndTelemetry()
            result.onSuccess { installed ->
                _snackbarMessage.value = "Downloaded ${installed.displayName}. Loading engine…"
                if (!prefs.ramSafetyGuardEnabled ||
                    installed.compatibility != ModelCompatibility.EXCEEDS_4GB_OR_BUDGET
                ) {
                    loadModel(installed, bypassGuard = true)
                }
            }
        }
    }

    fun downloadCustomModel(url: String, customFileName: String) {
        if (activeTransferJob?.isActive == true) {
            _snackbarMessage.value = "Another model transfer is already in progress."
            return
        }
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://")) {
            _snackbarMessage.value = "Enter a valid https:// download URL for a .litertlm file."
            return
        }
        val inferredName = customFileName.trim().ifBlank {
            cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank { "custom_model.litertlm" }
        }
        val prefs = preferences.value
        val snapshot = _telemetry.value

        activeTransferJob = viewModelScope.launch {
            val result = modelStorage.downloadModel(
                url = cleanUrl,
                fileName = inferredName,
                displayName = ModelCatalog.friendlyNameForFile(inferredName),
                expectedBytes = 0L,
                snapshot = snapshot,
                enforceBudgetGuard = prefs.ramSafetyGuardEnabled
            )
            refreshStorageAndTelemetry()
            result.onSuccess { installed ->
                _snackbarMessage.value = "Downloaded ${installed.fileName}."
            }
        }
    }

    fun importLocalModel(uri: Uri) {
        if (activeTransferJob?.isActive == true) {
            _snackbarMessage.value = "Wait for the current transfer to finish before importing."
            return
        }
        val prefs = preferences.value
        val snapshot = _telemetry.value
        activeTransferJob = viewModelScope.launch {
            val result = modelStorage.importModelFromUri(
                uri = uri,
                snapshot = snapshot,
                enforceBudgetGuard = prefs.ramSafetyGuardEnabled
            )
            refreshStorageAndTelemetry()
            result.onSuccess { installed ->
                _snackbarMessage.value = "Imported ${installed.fileName} (${ResourceBudgetRules.formatBytes(installed.sizeBytes)})."
                if (!prefs.ramSafetyGuardEnabled ||
                    installed.compatibility != ModelCompatibility.EXCEEDS_4GB_OR_BUDGET
                ) {
                    loadModel(installed, bypassGuard = true)
                }
            }
        }
    }

    fun cancelActiveTransfer() {
        modelStorage.cancelActiveTransfer(activeTransferJob)
        activeTransferJob = null
        refreshStorageAndTelemetry()
    }

    fun dismissTransferBanner() {
        modelStorage.dismissTransferBanner()
    }

    fun deleteModel(model: InstalledModelFile) {
        viewModelScope.launch {
            if (engineStatus.value.loadedModelPath == model.absolutePath) {
                engineController.unloadModel()
                preferencesRepository.setActiveModelPath(null)
            }
            val deleted = withContext(Dispatchers.IO) {
                modelStorage.deleteModel(model.absolutePath)
            }
            refreshStorageAndTelemetry()
            _snackbarMessage.value = if (deleted) {
                "Deleted ${model.fileName} (${ResourceBudgetRules.formatBytes(model.sizeBytes)} freed)."
            } else {
                "Could not delete ${model.fileName}."
            }
        }
    }

    fun addCustomOfflineNote(title: String, category: String, content: String) {
        viewModelScope.launch {
            val result = encyclopediaRepository.addCustomOfflineNote(
                title = title,
                category = category,
                content = content,
                snapshot = _telemetry.value
            )
            refreshStorageAndTelemetry()
            result.onSuccess { article ->
                learnFromInteraction("${article.title} ${article.category}", InterestSource.SAVED_NOTE)
                _snackbarMessage.value = "Saved '${article.title}' to Offline Knowledge Vault."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not save note."
            }
        }
    }

    fun fetchKnowledgeTopic(topic: String) {
        val clean = topic.trim()
        if (clean.isBlank() || _isSyncingKnowledge.value) return
        learnFromInteraction(clean, InterestSource.SAVED_NOTE)
        if (!modelStorage.hasNetworkConnection()) {
            _snackbarMessage.value = "Connect briefly to sync new topics, or add offline notes manually."
            return
        }
        viewModelScope.launch {
            _isSyncingKnowledge.value = true
            val result = encyclopediaRepository.fetchAndCacheSingleTopic(clean, _telemetry.value)
            _isSyncingKnowledge.value = false
            refreshStorageAndTelemetry()
            result.onSuccess { article ->
                _snackbarMessage.value = "Saved '${article.title}' for offline Deep Think."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Failed to sync topic."
            }
        }
    }

    fun downloadKnowledgePack(pack: KnowledgePack) {
        if (_isSyncingKnowledge.value) return
        if (!modelStorage.hasNetworkConnection()) {
            _snackbarMessage.value = "Internet required to pre-download a subject pack for offline use."
            return
        }
        viewModelScope.launch {
            _isSyncingKnowledge.value = true
            val result = encyclopediaRepository.cacheTopicPack(pack, _telemetry.value)
            _isSyncingKnowledge.value = false
            refreshStorageAndTelemetry()
            result.onSuccess { count ->
                _snackbarMessage.value = "Cached $count articles from '${pack.title}' for offline use."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Pack download failed."
            }
        }
    }

    fun deleteKnowledgeArticle(id: Long) {
        viewModelScope.launch {
            encyclopediaRepository.deleteArticle(id)
            refreshStorageAndTelemetry()
        }
    }

    fun clearCachedWebKnowledge() {
        viewModelScope.launch {
            encyclopediaRepository.clearCachedWebArticles()
            refreshStorageAndTelemetry()
            _snackbarMessage.value = "Cleared non-core cached knowledge articles."
        }
    }

    fun updateIntelligenceMode(mode: IntelligenceMode) {
        viewModelScope.launch {
            preferencesRepository.setIntelligenceMode(mode)
        }
    }

    fun updateOfflineKnowledgeGrounding(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setOfflineKnowledgeGrounding(enabled)
        }
    }

    fun updateStorageBudgetMb(mb: Int) {
        viewModelScope.launch {
            preferencesRepository.setStorageBudgetMb(mb)
            refreshStorageAndTelemetry()
        }
    }

    fun updateBackend(backend: InferenceBackendOption) {
        viewModelScope.launch {
            preferencesRepository.setPreferredBackend(backend)
            val currentPath = engineStatus.value.loadedModelPath
            val currentName = engineStatus.value.loadedModelName
            if (currentPath != null && currentName != null) {
                val prefs = preferencesRepository.preferences.first()
                engineController.loadModel(
                    modelPath = currentPath,
                    modelName = currentName,
                    backendOption = backend,
                    samplerProfile = prefs.samplerProfile,
                    systemPrompt = prefs.systemPrompt
                )
            }
        }
    }

    fun updateRamSafetyGuard(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setRamSafetyGuard(enabled)
        }
    }

    fun updateSamplerProfile(profile: SamplerProfile) {
        viewModelScope.launch {
            preferencesRepository.setSamplerProfile(profile)
            val prefs = preferencesRepository.preferences.first()
            if (engineStatus.value.isReady) {
                engineController.resetConversation(prefs.systemPrompt, profile)
            }
        }
    }

    fun updateSystemPrompt(prompt: String) {
        viewModelScope.launch {
            preferencesRepository.setSystemPrompt(prompt)
            val prefs = preferencesRepository.preferences.first()
            if (engineStatus.value.isReady) {
                engineController.resetConversation(prompt, prefs.samplerProfile)
            }
            _snackbarMessage.value = "System prompt updated for active conversation."
        }
    }

    fun clearCompiledCache() {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                resourceMonitor.clearCompiledCache()
            }
            refreshStorageAndTelemetry()
            _snackbarMessage.value = "Cleared ${ResourceBudgetRules.formatBytes(freed)} of compiled cache."
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    // --- Player 2 Game Arena & Universal Controller Actions ---

    fun selectArenaGame(gameType: ArenaGameType) {
        _selectedArenaGame.value = gameType
        _isCoPilotLaunched.value = (gameType == ArenaGameType.ANY_GAME)
        if (gameType != ArenaGameType.ANY_GAME) {
            learnFromInteraction("${gameType.label} strategy game", InterestSource.GAME)
        }
    }

    fun setCoPilotSwitch(enabled: Boolean) {
        _isCoPilotLaunched.value = enabled
        if (enabled) {
            _selectedArenaGame.value = ArenaGameType.ANY_GAME
            learnFromInteraction("Roblox Co-Pilot", InterestSource.GAME)
        } else {
            if (GameVisionSessionBus.isRunning.value) {
                stopScreenWatch()
            }
            CoPilotOrbOverlayManager.hide(getApplication())
        }
    }

    fun closeCoPilotFromOrb() {
        _isCoPilotLaunched.value = false
        if (GameVisionSessionBus.isRunning.value) {
            stopScreenWatch()
        }
        voiceController.stopListening()
        CoPilotOrbOverlayManager.hide(getApplication())
        _snackbarMessage.value = "Co-Pilot AI closed."
    }

    fun updateCoPilotOrbSizeDp(sizeDp: Float) {
        viewModelScope.launch {
            preferencesRepository.setCoPilotOrbSizeDp(sizeDp)
        }
    }

    fun updateCoPilotOrbAlpha(alpha: Float) {
        viewModelScope.launch {
            preferencesRepository.setCoPilotOrbAlpha(alpha)
        }
    }

    fun updateCoPilotFloatOverApps(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setCoPilotFloatOverApps(enabled)
        }
    }

    fun refreshSystemOverlayOrb() {
        val app = getApplication<Application>()
        val prefs = preferences.value
        val active = _isCoPilotLaunched.value || _coPilotVisionState.value.isWatchingScreen
        if (active && prefs.coPilotFloatOverApps && CoPilotOrbOverlayManager.canDrawOverlay(app)) {
            CoPilotOrbOverlayManager.showOrUpdate(
                context = app,
                sizeDp = prefs.coPilotOrbSizeDp,
                alpha = prefs.coPilotOrbAlpha
            )
        } else {
            CoPilotOrbOverlayManager.hide(app)
        }
    }

    fun updateWatchedGameContext(title: String, rules: String) {
        watchedGameTitle = title.trim().ifBlank { "Roblox Game" }
        watchedGameRules = rules.trim()
    }

    fun startScreenWatch(resultCode: Int, data: Intent) {
        val ctx = getApplication<Application>()
        _isCoPilotLaunched.value = true
        _selectedArenaGame.value = ArenaGameType.ANY_GAME
        _coPilotVisionState.value = _coPilotVisionState.value.copy(
            statusNote = "Starting live game vision for $watchedGameTitle…"
        )
        ContextCompat.startForegroundService(
            ctx,
            GameScreenWatcherService.startServiceIntent(ctx, resultCode, data)
        )
        voiceController.speak("Co-Pilot vision active. Watching $watchedGameTitle.")
    }

    fun stopScreenWatch() {
        val ctx = getApplication<Application>()
        runCatching { ctx.startService(GameScreenWatcherService.stopServiceIntent(ctx)) }
        previousVisionGrid = null
        _coPilotVisionState.value = _coPilotVisionState.value.copy(
            isWatchingScreen = false,
            statusNote = "Live game watch stopped."
        )
    }

    fun setAutoSpeakVisionCallouts(enabled: Boolean) {
        _coPilotVisionState.value = _coPilotVisionState.value.copy(autoSpeakCallouts = enabled)
    }

    fun setUseLlmVisionRefinement(enabled: Boolean) {
        _coPilotVisionState.value = _coPilotVisionState.value.copy(useLlmRefinement = enabled)
    }

    fun speakVisionCallout(text: String) {
        voiceController.speak(text)
    }

    fun clearCalloutHistory() {
        _coPilotVisionState.value = _coPilotVisionState.value.copy(
            latestCallout = null,
            calloutHistory = emptyList()
        )
    }

    fun analyzeGameScreenshot(uri: Uri) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
                var sample = 1
                while (maxDim / sample > 480) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            }
            if (bitmap == null) {
                _snackbarMessage.value = "Could not open game screenshot."
                return@launch
            }
            processObservedBitmap(bitmap, sourceLabel = "Screenshot")
        }
    }

    private suspend fun processObservedBitmap(bitmap: Bitmap, sourceLabel: String) {
        val (metrics, nextGrid) = try {
            withContext(Dispatchers.Default) {
                GameVisionAnalyzer.analyzeBitmap(
                    bitmap = bitmap,
                    previousGrid = previousVisionGrid,
                    gameTitle = watchedGameTitle
                )
            }
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
        previousVisionGrid = nextGrid

        val currentUi = _coPilotVisionState.value
        val now = System.currentTimeMillis()
        var finalHeadline = metrics.spokenCallout
        var finalDetail = metrics.tacticalDetail
        val isManualScreenshot = sourceLabel == "Screenshot"

        // Optionally refine high-signal frames with the offline .litertlm model when ready & idle
        val llmGapMs = if (metrics.urgency == CalloutUrgency.CRITICAL) 4_000L else 6_500L
        if (currentUi.useLlmRefinement &&
            engineStatus.value.isReady &&
            !engineStatus.value.isGenerating &&
            !_isPlayAiBusy.value &&
            (isManualScreenshot || (metrics.urgency != CalloutUrgency.INFO && now - lastLlmVisionCalloutMs >= llmGapMs))
        ) {
            lastLlmVisionCalloutMs = now
            val sysPrompt =
                "You are GemAI Live Co-Pilot watching '$watchedGameTitle' in real time. " +
                    "Output ONE crisp tactical callout (max 14 words) based on the screen telemetry."
            val userPrompt =
                "Goal/Rules: $watchedGameRules\n" +
                    "Visual Frame: ${metrics.telemetrySummary}\n" +
                    "Base Detector Callout: ${metrics.spokenCallout}\n" +
                    "What is the best immediate callout for the player?"
            engineController.runIsolatedPrompt(
                systemInstruction = sysPrompt,
                prompt = userPrompt,
                samplerProfile = preferences.value.samplerProfile
            ).onSuccess { aiCallout ->
                val cleaned = aiCallout.replace('\n', ' ').trim()
                if (cleaned.isNotBlank()) {
                    finalHeadline = cleaned.take(120)
                    finalDetail = "Visual: ${metrics.telemetrySummary} • Base: ${metrics.spokenCallout}"
                }
            }
        }

        val entry = CoPilotCalloutEntry(
            id = now,
            timestampMs = now,
            urgency = metrics.urgency,
            source = sourceLabel,
            headline = finalHeadline,
            detail = finalDetail
        )

        val shouldAppend = isManualScreenshot ||
            currentUi.calloutHistory.isEmpty() ||
            metrics.urgency == CalloutUrgency.CRITICAL ||
            finalHeadline != lastSpokenHeadline

        val nextHistory = if (shouldAppend) {
            (listOf(entry) + currentUi.calloutHistory).take(12)
        } else {
            currentUi.calloutHistory
        }

        _coPilotVisionState.value = currentUi.copy(
            lastSourceLabel = sourceLabel,
            framesAnalyzed = currentUi.framesAnalyzed + 1,
            latestMetrics = metrics,
            latestCallout = entry,
            calloutHistory = nextHistory,
            statusNote = if (currentUi.isWatchingScreen) {
                "Watching $watchedGameTitle live • ${metrics.hotZone.label}"
            } else {
                "Analyzed $sourceLabel for $watchedGameTitle"
            }
        )

        if (currentUi.isWatchingScreen) {
            GameScreenWatcherService.updateCalloutNotification(
                getApplication(),
                "[${metrics.urgency.label}] $finalHeadline"
            )
        }

        val cooldownMs = if (metrics.urgency == CalloutUrgency.CRITICAL) 2_200L else 4_500L
        val shouldSpeak = currentUi.autoSpeakCallouts && (
            isManualScreenshot ||
                (finalHeadline != lastSpokenHeadline && now - lastSpokenCalloutMs >= cooldownMs) ||
                (metrics.urgency == CalloutUrgency.CRITICAL && now - lastSpokenCalloutMs >= cooldownMs)
            )
        if (shouldSpeak) {
            lastSpokenCalloutMs = now
            lastSpokenHeadline = finalHeadline
            voiceController.speak(finalHeadline)
        }
    }

    fun setPlayerTwoSkill(skill: PlayerTwoSkill) {
        _playerTwoSkill.value = skill
    }

    fun playTicTacToe(cellIndex: Int) {
        _ticTacToeState.value = GamePlayerTwoEngine.playTicTacToeMove(
            state = _ticTacToeState.value,
            cellIndex = cellIndex,
            skill = _playerTwoSkill.value
        )
    }

    fun resetTicTacToe() {
        val current = _ticTacToeState.value
        _ticTacToeState.value = TicTacToeState(
            youScore = current.youScore,
            aiScore = current.aiScore
        )
    }

    fun dropConnectFour(col: Int) {
        _connectFourState.value = GamePlayerTwoEngine.dropConnectFourDisc(
            state = _connectFourState.value,
            col = col,
            skill = _playerTwoSkill.value
        )
    }

    fun resetConnectFour() {
        val current = _connectFourState.value
        _connectFourState.value = ConnectFourState(
            youScore = current.youScore,
            aiScore = current.aiScore
        )
    }

    fun playNim(pileIndex: Int, takeCount: Int) {
        _nimState.value = GamePlayerTwoEngine.playNimMove(
            state = _nimState.value,
            pileIndex = pileIndex,
            takeCount = takeCount,
            skill = _playerTwoSkill.value
        )
    }

    fun resetNim() {
        val current = _nimState.value
        _nimState.value = NimState(
            youScore = current.youScore,
            aiScore = current.aiScore
        )
    }

    // --- Voice-Controlled Sword Duel & Voice Commands ---

    fun playSwordDuelAction(action: SwordDuelAction) {
        stopSwordDuelAutoPilot()
        val next = GamePlayerTwoEngine.playSwordDuelTurn(
            state = _swordDuelState.value,
            playerAction = action,
            skill = _playerTwoSkill.value
        )
        _swordDuelState.value = next
        if (next.winner != 0) {
            voiceController.speak(if (next.winner == 1) "Victory! You won the sword duel." else "Player 2 won the duel.")
        }
    }

    fun walkSwordDuelToTile(tileIndex: Int) {
        stopSwordDuelAutoPilot()
        autoPilotDuelJob = viewModelScope.launch {
            var current = _swordDuelState.value.copy(targetSpot = tileIndex.coerceIn(0, 8))
            _swordDuelState.value = current
            var guardCount = 0
            while (isActive && current.winner == 0 && current.playerPos != tileIndex.coerceIn(0, 8) && guardCount < 6) {
                current = GamePlayerTwoEngine.walkPlayerTowardSpot(current, tileIndex, _playerTwoSkill.value)
                _swordDuelState.value = current
                guardCount++
                delay(420L)
            }
            if (current.playerPos == tileIndex.coerceIn(0, 8)) {
                voiceController.speak("Arrived at tile ${tileIndex + 1}.")
            }
        }
    }

    fun toggleSwordDuelAutoPilot() {
        val current = _swordDuelState.value
        if (current.winner != 0) return
        if (current.autoPilotActive) {
            stopSwordDuelAutoPilot()
            return
        }
        autoPilotDuelJob?.cancel()
        _swordDuelState.value = current.copy(
            autoPilotActive = true,
            lastActionLog = "GemAI Auto-Duel engaged! Fighting Player 2 for you…"
        )
        voiceController.speak("Auto duel active. Fighting Player 2.")
        autoPilotDuelJob = viewModelScope.launch {
            while (isActive && _swordDuelState.value.winner == 0 && _swordDuelState.value.autoPilotActive) {
                val snap = _swordDuelState.value
                val bestMove = GamePlayerTwoEngine.chooseAutoPilotSwordAction(snap)
                val updated = GamePlayerTwoEngine.playSwordDuelTurn(snap, bestMove, _playerTwoSkill.value)
                _swordDuelState.value = updated.copy(autoPilotActive = updated.winner == 0)
                if (updated.winner != 0) {
                    voiceController.speak(if (updated.winner == 1) "GemAI won the sword duel for you!" else "Player 2 won this round.")
                    break
                }
                delay(650L)
            }
        }
    }

    private fun stopSwordDuelAutoPilot() {
        autoPilotDuelJob?.cancel()
        autoPilotDuelJob = null
        if (_swordDuelState.value.autoPilotActive) {
            _swordDuelState.value = _swordDuelState.value.copy(autoPilotActive = false)
        }
    }

    fun resetSwordDuel() {
        stopSwordDuelAutoPilot()
        val current = _swordDuelState.value
        _swordDuelState.value = SwordDuelState(
            youScore = current.youScore,
            aiScore = current.aiScore
        )
    }

    fun executeSwordDuelVoiceText(spokenText: String) {
        val clean = spokenText.trim()
        if (clean.isBlank()) return
        learnFromInteraction(clean, InterestSource.GAME)

        val lower = clean.lowercase()
        if (listOf("win", "auto", "play for me", "take over", "beat him", "defeat")
                .any { term -> Regex("""\b${Regex.escape(term)}\b""").containsMatchIn(lower) }
        ) {
            if (!_swordDuelState.value.autoPilotActive) {
                toggleSwordDuelAutoPilot()
            }
            return
        }

        val (parsedAction, targetTile) = GamePlayerTwoEngine.parseSwordDuelVoiceCommand(clean, _swordDuelState.value)
        if (targetTile != null) {
            walkSwordDuelToTile(targetTile)
        } else {
            stopSwordDuelAutoPilot()
            val updated = GamePlayerTwoEngine.executeCustomInGameCommand(
                state = _swordDuelState.value,
                commandText = clean,
                skill = _playerTwoSkill.value
            )
            _swordDuelState.value = updated
            voiceController.speak(parsedAction?.label ?: clean)
        }
    }

    fun startVoiceListeningForSwordDuel() {
        if (voiceController.state.value.isListening) {
            voiceController.stopListening()
            return
        }
        voiceController.startListening { spoken ->
            executeSwordDuelVoiceText(spoken)
        }
    }

    fun startVoiceListening(onRecognized: (String) -> Unit) {
        if (voiceController.state.value.isListening) {
            voiceController.stopListening()
            return
        }
        voiceController.startListening(onRecognized)
    }

    fun stopVoiceListening() {
        voiceController.stopListening()
    }

    fun setSpeakCalloutsEnabled(enabled: Boolean) {
        voiceController.setSpeakCalloutsEnabled(enabled)
    }

    fun clearVoiceError() {
        voiceController.clearError()
    }

    fun clearUniversalTurns() {
        _universalGameTurns.value = emptyList()
    }

    fun requestUniversalPlayerTwoMove(
        gameTitle: String,
        rulesOrRole: String,
        playerOneMove: String
    ) {
        val cleanGame = gameTitle.trim().ifBlank { "Custom Game" }
        val cleanMove = playerOneMove.trim()
        if (cleanMove.isBlank()) {
            _snackbarMessage.value = "Describe Player 1's move or board state so Player 2 can respond."
            return
        }
        learnFromInteraction("$cleanGame strategy", InterestSource.GAME)
        if (!engineStatus.value.isReady || engineStatus.value.isGenerating || _isPlayAiBusy.value) {
            _snackbarMessage.value = "Load an offline .litertlm model in Models to power Any-Game Player 2 AI."
            return
        }

        val recentHistory = _universalGameTurns.value
            .take(4)
            .reversed()
            .joinToString("\n") { turn ->
                "P1: ${turn.playerOneInput}\nP2: ${turn.playerTwoMove}"
            }

        val sysPrompt = """
            You are Player 2 playing "$cleanGame" offline against the user (Player 1).
            Skill level: ${_playerTwoSkill.value.label}.
            Follow the game's real rules strictly and make a legal, strategic Player 2 counter-move.
            Format clearly in 3 concise lines:
            PLAYER 2 MOVE: <exact move/action>
            WHY: <1-2 sentence tactical reasoning>
            YOUR TURN: <short prompt for Player 1>
        """.trimIndent()

        val userPrompt = buildString {
            if (rulesOrRole.isNotBlank()) {
                append("Game Rules / Setup: ${rulesOrRole.trim()}\n\n")
            }
            if (recentHistory.isNotBlank()) {
                append("Recent Turns:\n$recentHistory\n\n")
            }
            append("Player 1 just did: $cleanMove\nWhat is Player 2's move?")
        }

        viewModelScope.launch {
            _isPlayAiBusy.value = true
            val result = engineController.runIsolatedPrompt(
                systemInstruction = sysPrompt,
                prompt = userPrompt,
                samplerProfile = preferences.value.samplerProfile
            )
            _isPlayAiBusy.value = false
            result.onSuccess { reply ->
                val turn = UniversalGameTurn(
                    gameTitle = cleanGame,
                    playerOneInput = cleanMove,
                    playerTwoMove = reply,
                    usedLlm = true
                )
                _universalGameTurns.value = listOf(turn) + _universalGameTurns.value.take(19)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Player 2 failed to generate a move."
            }
        }
    }

    // --- Offline Do-It-For-Me Task Agent Actions ---

    fun executeSimpleTask(rawRequest: String) {
        val request = rawRequest.trim()
        if (request.isBlank() || _isTaskAgentBusy.value) return

        learnFromInteraction(request, InterestSource.TASK)

        // 1. Timer execution (runs immediately offline)
        val timerMins = OfflineTaskPlanner.extractTimerMinutes(request)
        if (timerMins != null) {
            startFocusTimer(minutes = timerMins, label = request.take(48))
            _executedTaskActions.value = listOf(
                ExecutedTaskAction(
                    request = request,
                    actionType = TaskExecutionType.TIMER_STARTED,
                    summary = "Started a $timerMins-minute offline focus timer.",
                    timerMinutes = timerMins
                )
            ) + _executedTaskActions.value.take(15)
            return
        }

        // 2. Direct math / bill split / unit conversion (deterministic offline solver)
        val directMath = OfflineTaskPlanner.evaluateDirectMath(request)
        if (directMath != null && !OfflineTaskPlanner.looksLikeSaveNote(request)) {
            _executedTaskActions.value = listOf(
                ExecutedTaskAction(
                    request = request,
                    actionType = TaskExecutionType.MATH_SOLVED,
                    summary = directMath,
                    copyableText = directMath
                )
            ) + _executedTaskActions.value.take(15)
            return
        }

        viewModelScope.launch {
            _isTaskAgentBusy.value = true
            try {
                when {
                    OfflineTaskPlanner.looksLikeSaveNote(request) -> {
                        val noteBody = if (engineStatus.value.isReady) {
                            engineController.runIsolatedPrompt(
                                systemInstruction = "Summarize and cleanly format the user's offline reference note so it is clear, accurate, and easy to study later.",
                                prompt = request,
                                samplerProfile = preferences.value.samplerProfile
                            ).getOrElse { request }
                        } else {
                            request
                        }
                        val draftEntity = OfflineTaskPlanner.buildKnowledgeArticleFromTask(request, noteBody)
                        val saveRes = encyclopediaRepository.addCustomOfflineNote(
                            title = draftEntity.title,
                            category = draftEntity.category,
                            content = draftEntity.content,
                            snapshot = _telemetry.value
                        )
                        refreshStorageAndTelemetry()
                        saveRes.onSuccess { saved ->
                            _executedTaskActions.value = listOf(
                                ExecutedTaskAction(
                                    request = request,
                                    actionType = TaskExecutionType.NOTE_SAVED,
                                    summary = "Saved '${saved.title}' into your Offline Knowledge Vault.",
                                    copyableText = saved.content
                                )
                            ) + _executedTaskActions.value.take(15)
                        }.onFailure { err ->
                            _snackbarMessage.value = err.message ?: "Could not save note to Vault."
                        }
                    }

                    OfflineTaskPlanner.looksLikeMessageDraft(request) -> {
                        if (!engineStatus.value.isReady) {
                            _snackbarMessage.value = "Load an offline .litertlm model in Models to draft messages automatically."
                            return@launch
                        }
                        val draftResult = engineController.runIsolatedPrompt(
                            systemInstruction = "Write ONLY the ready-to-send message requested by the user. Keep it natural, polite, and concise with no extra commentary.",
                            prompt = request,
                            samplerProfile = preferences.value.samplerProfile
                        )
                        draftResult.onSuccess { draft ->
                            _executedTaskActions.value = listOf(
                                ExecutedTaskAction(
                                    request = request,
                                    actionType = TaskExecutionType.MESSAGE_DRAFTED,
                                    summary = draft,
                                    copyableText = draft
                                )
                            ) + _executedTaskActions.value.take(15)
                        }.onFailure { err ->
                            _snackbarMessage.value = err.localizedMessage ?: "Failed to draft message."
                        }
                    }

                    else -> {
                        // Actionable Checklist creation (AI-generated when model is loaded, deterministic template otherwise)
                        val steps: List<TaskItemEntity> = if (engineStatus.value.isReady) {
                            val aiPlan = engineController.runIsolatedPrompt(
                                systemInstruction = "Break the user's task into 3 to 5 concrete, actionable checklist steps. Output ONLY numbered lines (1. ...), max 12 words per step.",
                                prompt = request,
                                samplerProfile = preferences.value.samplerProfile
                            )
                            aiPlan.fold(
                                onSuccess = { out -> OfflineTaskPlanner.parseChecklistSteps(out, request) },
                                onFailure = { OfflineTaskPlanner.buildDeterministicFallbackChecklist(request) }
                            )
                        } else {
                            OfflineTaskPlanner.buildDeterministicFallbackChecklist(request)
                        }
                        taskDao.insertTasks(steps)
                        val summaryText = steps.mapIndexed { idx, t -> "${idx + 1}. ${t.title}" }.joinToString("\n")
                        _executedTaskActions.value = listOf(
                            ExecutedTaskAction(
                                request = request,
                                actionType = TaskExecutionType.CHECKLIST,
                                summary = "Added ${steps.size} steps to My Tasks:\n$summaryText",
                                copyableText = summaryText
                            )
                        ) + _executedTaskActions.value.take(15)
                    }
                }
            } finally {
                _isTaskAgentBusy.value = false
            }
        }
    }

    private fun startFocusTimer(minutes: Int, label: String) {
        timerJob?.cancel()
        _activeTimerLabel.value = label
        _activeTimerSecondsLeft.value = minutes * 60
        _timerRunning.value = true
        launchTimerLoop()
    }

    private fun launchTimerLoop() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive && _timerRunning.value) {
                val left = _activeTimerSecondsLeft.value ?: break
                if (left <= 0) {
                    _timerRunning.value = false
                    _activeTimerSecondsLeft.value = null
                    _snackbarMessage.value = "Focus timer complete: ${_activeTimerLabel.value ?: "Task"}"
                    break
                }
                delay(1_000L)
                if (_timerRunning.value) {
                    val updated = (_activeTimerSecondsLeft.value ?: 0) - 1
                    _activeTimerSecondsLeft.value = updated.coerceAtLeast(0)
                    if (updated <= 0) {
                        _timerRunning.value = false
                        _activeTimerSecondsLeft.value = null
                        _snackbarMessage.value = "Focus timer complete: ${_activeTimerLabel.value ?: "Task"}"
                        break
                    }
                }
            }
        }
    }

    fun toggleTimerPause() {
        if (_activeTimerSecondsLeft.value == null) return
        val nextRunning = !_timerRunning.value
        _timerRunning.value = nextRunning
        if (nextRunning) {
            launchTimerLoop()
        } else {
            timerJob?.cancel()
        }
    }

    fun cancelTimer() {
        timerJob?.cancel()
        _timerRunning.value = false
        _activeTimerSecondsLeft.value = null
        _activeTimerLabel.value = null
    }

    fun addManualTask(title: String) {
        val clean = title.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            taskDao.insertTask(
                TaskItemEntity(
                    title = clean,
                    category = "Manual",
                    createdByAi = false
                )
            )
        }
    }

    fun toggleTaskCompleted(taskId: Long, completed: Boolean) {
        viewModelScope.launch {
            taskDao.setCompleted(taskId, completed)
        }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch {
            taskDao.deleteTask(taskId)
        }
    }

    fun clearCompletedTasks() {
        viewModelScope.launch {
            taskDao.clearCompleted()
        }
    }

    // --- User Interest Learning & Internet Auto-Downloader ---

    private fun learnFromInteraction(text: String, source: InterestSource) {
        viewModelScope.launch {
            userInterestRepository.recordInteraction(text, source)
            maybeAutoSyncTopInterests()
        }
    }

    fun addFavoriteTopic(topic: String) {
        val clean = topic.trim()
        if (clean.length < 2) return
        viewModelScope.launch {
            userInterestRepository.recordExplicitInterest(clean)
            _snackbarMessage.value = "Added '$clean' to your Learned Favorites."
            maybeAutoSyncTopInterests()
        }
    }

    fun syncLearnedInterestsNow() {
        if (_isSyncingInterests.value) return
        if (!modelStorage.hasNetworkConnection()) {
            _snackbarMessage.value = "Connect to the internet to download your top favorite topics."
            return
        }
        viewModelScope.launch {
            _isSyncingInterests.value = true
            val result = userInterestRepository.syncTopInterestsFromInternet(
                snapshot = _telemetry.value,
                onlyStrongFavorites = false,
                maxDownloads = 3
            )
            _isSyncingInterests.value = false
            refreshStorageAndTelemetry()
            result.onSuccess { count ->
                val msg = if (count > 0) {
                    "Downloaded $count favorite topic(s) from the internet for offline use!"
                } else {
                    "All your top learned interests are already downloaded offline."
                }
                _lastAutoSyncNote.value = msg
                _snackbarMessage.value = msg
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Favorite topic sync failed."
            }
        }
    }

    fun maybeAutoSyncTopInterests() {
        val prefs = preferences.value
        if (!prefs.autoLearnAndDownloadInterests || _isSyncingInterests.value) return
        val networkAllowed = if (prefs.autoDownloadWifiOnly) {
            modelStorage.isUnmeteredWifiConnected()
        } else {
            modelStorage.hasNetworkConnection()
        }
        if (!networkAllowed) return

        viewModelScope.launch {
            if (_isSyncingInterests.value) return@launch
            _isSyncingInterests.value = true
            val result = userInterestRepository.syncTopInterestsFromInternet(
                snapshot = _telemetry.value,
                onlyStrongFavorites = true,
                maxDownloads = 2
            )
            _isSyncingInterests.value = false
            val downloaded = result.getOrDefault(0)
            if (downloaded > 0) {
                refreshStorageAndTelemetry()
                _lastAutoSyncNote.value = "Auto-downloaded $downloaded favorite topic(s) offline"
            }
        }
    }

    fun deleteLearnedInterest(id: Long) {
        viewModelScope.launch {
            userInterestRepository.deleteInterest(id)
        }
    }

    fun clearLearnedInterests() {
        viewModelScope.launch {
            userInterestRepository.clearAllInterests()
            _lastAutoSyncNote.value = null
            _snackbarMessage.value = "Cleared learned interest history."
        }
    }

    fun updateAutoLearnInterests(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoLearnAndDownloadInterests(enabled)
            if (enabled) maybeAutoSyncTopInterests()
        }
    }

    fun updateAutoDownloadWifiOnly(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoDownloadWifiOnly(enabled)
            if (!enabled) maybeAutoSyncTopInterests()
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        autoPilotDuelJob?.cancel()
        CoPilotOrbOverlayManager.hide(getApplication())
        if (GameVisionSessionBus.isRunning.value) {
            runCatching {
                val ctx = getApplication<Application>()
                ctx.startService(GameScreenWatcherService.stopServiceIntent(ctx))
            }
        }
        if (networkCallbackRegistered) {
            runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
        }
        voiceController.release()
        engineController.shutdown()
    }
}
