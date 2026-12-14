package com.example.ai

import android.content.Context
import android.util.Log
import com.example.data.local.KnowledgeArticleEntity
import com.example.data.preferences.InferenceBackendOption
import com.example.data.preferences.SamplerProfile
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "LiteRtEngineController"

data class EngineStatus(
    val loadedModelPath: String? = null,
    val loadedModelName: String? = null,
    val activeBackend: InferenceBackendOption? = null,
    val isLoading: Boolean = false,
    val isReady: Boolean = false,
    val isGenerating: Boolean = false,
    val thinkingStage: String? = null,
    val thinkingPreview: String = "",
    val streamingReply: String = "",
    val lastTtftMs: Long? = null,
    val lastTokensPerSec: Float? = null,
    val statusNote: String? = null,
    val error: String? = null
)

data class GenerationMetrics(
    val text: String,
    val ttftMs: Long,
    val tokensPerSecond: Float,
    val totalElapsedMs: Long,
    val stageSummary: String
)

class LiteRtEngineController(context: Context) {

    private val cacheDirPath: String = context.cacheDir.absolutePath
    private val executor = Executors.newSingleThreadExecutor()
    private val scope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var activeScratchpadConversation: Conversation? = null
    private var loadedSampler: SamplerProfile? = null
    private var loadedSystemPrompt: String? = null

    @Volatile
    private var cancelRequested: Boolean = false

    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    fun setPreInferenceStage(stageLabel: String?) {
        _status.update {
            it.copy(
                isGenerating = stageLabel != null,
                thinkingStage = stageLabel,
                thinkingPreview = "",
                streamingReply = "",
                error = null
            )
        }
    }

    fun loadModel(
        modelPath: String,
        modelName: String,
        backendOption: InferenceBackendOption,
        samplerProfile: SamplerProfile,
        systemPrompt: String
    ) {
        scope.launch {
            mutex.withLock {
                val file = File(modelPath)
                if (!file.exists() || file.length() == 0L) {
                    releaseInternal()
                    _status.value = EngineStatus(error = "Model file missing at $modelPath")
                    return@launch
                }

                if (engine?.engineConfig?.modelPath == modelPath &&
                    _status.value.isReady &&
                    _status.value.activeBackend == backendOption
                ) {
                    if (loadedSampler != samplerProfile || loadedSystemPrompt != systemPrompt) {
                        recreateConversationInternal(systemPrompt, samplerProfile)
                    }
                    return@launch
                }

                releaseInternal()
                _status.value = EngineStatus(
                    loadedModelPath = modelPath,
                    loadedModelName = modelName,
                    isLoading = true,
                    statusNote = "Initializing $modelName on ${backendOption.name}…"
                )

                var activeBackend = backendOption
                var fallbackNote: String? = null

                try {
                    val primaryBackend = if (backendOption == InferenceBackendOption.GPU) {
                        Backend.GPU()
                    } else {
                        Backend.CPU()
                    }
                    initializeEngineAndConversation(
                        modelPath = modelPath,
                        backend = primaryBackend,
                        systemPrompt = systemPrompt,
                        samplerProfile = samplerProfile
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to initialize on ${backendOption.name}: ${e.message}", e)
                    releaseInternal()

                    if (backendOption == InferenceBackendOption.GPU) {
                        activeBackend = InferenceBackendOption.CPU
                        fallbackNote = "GPU backend unavailable (${e.message ?: "OpenCL error"}); running safely on CPU."
                        try {
                            initializeEngineAndConversation(
                                modelPath = modelPath,
                                backend = Backend.CPU(),
                                systemPrompt = systemPrompt,
                                samplerProfile = samplerProfile
                            )
                        } catch (cpuError: Exception) {
                            releaseInternal()
                            _status.value = EngineStatus(
                                error = cpuError.localizedMessage ?: "Failed to load model on CPU."
                            )
                            return@launch
                        }
                    } else {
                        _status.value = EngineStatus(
                            error = e.localizedMessage ?: "Failed to initialize LiteRT-LM engine."
                        )
                        return@launch
                    }
                }

                _status.value = EngineStatus(
                    loadedModelPath = modelPath,
                    loadedModelName = modelName,
                    activeBackend = activeBackend,
                    isLoading = false,
                    isReady = true,
                    statusNote = fallbackNote
                )
            }
        }
    }

    private fun initializeEngineAndConversation(
        modelPath: String,
        backend: Backend,
        systemPrompt: String,
        samplerProfile: SamplerProfile
    ) {
        val config = EngineConfig(
            modelPath = modelPath,
            backend = backend,
            cacheDir = cacheDirPath
        )
        val createdEngine = Engine(config).also { it.initialize() }
        engine = createdEngine
        createConversationInternal(createdEngine, systemPrompt, samplerProfile)
    }

    private fun createConversationInternal(
        activeEngine: Engine,
        systemPrompt: String,
        samplerProfile: SamplerProfile
    ) {
        conversation = activeEngine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(systemPrompt),
                samplerConfig = SamplerConfig(
                    topK = samplerProfile.topK,
                    topP = samplerProfile.topP,
                    temperature = samplerProfile.temperature
                )
            )
        )
        loadedSystemPrompt = systemPrompt
        loadedSampler = samplerProfile
    }

    private suspend fun recreateConversationInternal(
        systemPrompt: String,
        samplerProfile: SamplerProfile
    ) {
        val activeEngine = engine ?: return
        while (_status.value.isGenerating) {
            cancelRequested = true
            activeScratchpadConversation?.cancelProcess()
            conversation?.cancelProcess()
            delay(100)
        }
        conversation?.close()
        conversation = null
        createConversationInternal(activeEngine, systemPrompt, samplerProfile)
    }

    fun resetConversation(systemPrompt: String, samplerProfile: SamplerProfile) {
        scope.launch {
            mutex.withLock {
                if (!_status.value.isReady || engine == null) return@launch
                try {
                    recreateConversationInternal(systemPrompt, samplerProfile)
                    _status.update {
                        it.copy(
                            thinkingStage = null,
                            thinkingPreview = "",
                            streamingReply = "",
                            error = null
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error resetting conversation", e)
                    _status.update { it.copy(error = e.localizedMessage ?: "Failed to reset chat.") }
                }
            }
        }
    }

    /**
     * Runs either single-pass fast inference or 2-pass deliberate offline reasoning
     * grounded by local Knowledge Vault articles and deterministic offline calculations.
     */
    fun sendMessage(
        userQuestion: String,
        deepThink: Boolean,
        groundedArticles: List<KnowledgeArticleEntity>,
        verifiedCalculation: String?,
        onComplete: suspend (GenerationMetrics) -> Unit,
        onFailure: suspend (String) -> Unit
    ) {
        scope.launch {
            val activeEngine = engine
            val activeConversation = conversation
            if (!_status.value.isReady || activeEngine == null || activeConversation == null) {
                _status.update { it.copy(isGenerating = false, thinkingStage = null) }
                onFailure("Engine is not initialized.")
                return@launch
            }

            cancelRequested = false
            val overallStartMs = System.currentTimeMillis()
            val knowledgeBlock = buildKnowledgeBlock(groundedArticles, verifiedCalculation)

            try {
                var analysisNotes = ""
                if (deepThink && !cancelRequested) {
                    _status.update {
                        it.copy(
                            isGenerating = true,
                            thinkingStage = "2/3 Deep Offline Reasoning (analyzing facts & steps)…",
                            thinkingPreview = "",
                            streamingReply = "",
                            error = null
                        )
                    }

                    analysisNotes = runIsolatedAnalysisPass(
                        activeEngine = activeEngine,
                        userQuestion = userQuestion,
                        knowledgeBlock = knowledgeBlock
                    )
                }

                if (cancelRequested) {
                    _status.update {
                        it.copy(
                            isGenerating = false,
                            thinkingStage = null,
                            thinkingPreview = "",
                            streamingReply = ""
                        )
                    }
                    return@launch
                }

                val stageLabel = if (deepThink) {
                    "3/3 Synthesizing verified offline answer…"
                } else {
                    "Generating offline response…"
                }
                _status.update {
                    it.copy(
                        isGenerating = true,
                        thinkingStage = stageLabel,
                        streamingReply = ""
                    )
                }

                val synthesisPrompt = buildSynthesisPrompt(
                    userQuestion = userQuestion,
                    knowledgeBlock = knowledgeBlock,
                    analysisNotes = analysisNotes,
                    deepThink = deepThink
                )

                val synthStartMs = System.currentTimeMillis()
                var firstTokenMs: Long? = null
                var chunkCount = 0
                val buffer = StringBuilder()

                activeConversation.sendMessageAsync(synthesisPrompt).collect { message ->
                    val piece = message.toString()
                    if (piece.isNotEmpty()) {
                        if (firstTokenMs == null) {
                            firstTokenMs = (System.currentTimeMillis() - synthStartMs).coerceAtLeast(1L)
                        }
                        chunkCount++
                        buffer.append(piece)
                        val elapsedSec = ((System.currentTimeMillis() - synthStartMs) / 1000f).coerceAtLeast(0.05f)
                        val approxTokens = (buffer.length / 4f).coerceAtLeast(chunkCount.toFloat())
                        val tps = approxTokens / elapsedSec
                        _status.update {
                            it.copy(
                                thinkingStage = if (deepThink) "3/3 Writing comprehensive answer…" else null,
                                streamingReply = buffer.toString(),
                                lastTtftMs = firstTokenMs,
                                lastTokensPerSec = tps
                            )
                        }
                    }
                }

                val totalMs = (System.currentTimeMillis() - overallStartMs).coerceAtLeast(1L)
                val synthTotalMs = (System.currentTimeMillis() - synthStartMs).coerceAtLeast(1L)
                val finalTtft = firstTokenMs ?: synthTotalMs
                val finalTokens = (buffer.length / 4f).coerceAtLeast(chunkCount.toFloat())
                val finalTps = finalTokens / (synthTotalMs / 1000f).coerceAtLeast(0.05f)
                val finalText = buffer.toString().trim()

                _status.update {
                    it.copy(
                        isGenerating = false,
                        thinkingStage = null,
                        thinkingPreview = "",
                        streamingReply = "",
                        lastTtftMs = finalTtft,
                        lastTokensPerSec = finalTps
                    )
                }

                if (finalText.isNotEmpty()) {
                    val stageSummary = if (deepThink) {
                        "Offline Deep Think (2-pass • ${String.format("%.1f", totalMs / 1000f)}s)"
                    } else {
                        "Offline Fast"
                    }
                    onComplete(
                        GenerationMetrics(
                            text = finalText,
                            ttftMs = finalTtft,
                            tokensPerSecond = finalTps,
                            totalElapsedMs = totalMs,
                            stageSummary = stageSummary
                        )
                    )
                } else if (!cancelRequested) {
                    onFailure("Model finished without generating text.")
                }
            } catch (e: CancellationException) {
                _status.update {
                    it.copy(isGenerating = false, thinkingStage = null, thinkingPreview = "", streamingReply = "")
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Inference failed", e)
                val msg = e.localizedMessage ?: "On-device inference failed."
                _status.update {
                    it.copy(
                        isGenerating = false,
                        thinkingStage = null,
                        thinkingPreview = "",
                        streamingReply = "",
                        error = msg
                    )
                }
                onFailure(msg)
            }
        }
    }

    private suspend fun runIsolatedAnalysisPass(
        activeEngine: Engine,
        userQuestion: String,
        knowledgeBlock: String
    ): String {
        val scratchpad = activeEngine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(
                    "You are a careful analytical planner. Given a question and optional reference facts, produce a brief structured reasoning plan: (1) core concepts/formulas, (2) verified facts from references, (3) edge cases or common misconceptions. Keep it under 140 words."
                ),
                samplerConfig = SamplerConfig(
                    topK = 12,
                    topP = 0.90,
                    temperature = 0.35
                )
            )
        )
        activeScratchpadConversation = scratchpad
        val buffer = StringBuilder()
        try {
            val prompt = buildString {
                if (knowledgeBlock.isNotBlank()) {
                    append("Reference Facts:\n")
                    append(knowledgeBlock)
                    append("\n\n")
                }
                append("Question to analyze deeply:\n")
                append(userQuestion)
            }
            scratchpad.sendMessageAsync(prompt).collect { chunk ->
                val piece = chunk.toString()
                if (piece.isNotEmpty()) {
                    buffer.append(piece)
                    _status.update {
                        it.copy(thinkingPreview = buffer.toString().takeLast(240))
                    }
                }
            }
        } finally {
            activeScratchpadConversation = null
            try {
                scratchpad.close()
            } catch (e: Exception) {
                Log.w(TAG, "Scratchpad close warning: ${e.message}")
            }
        }
        return buffer.toString().trim()
    }

    private fun buildKnowledgeBlock(
        articles: List<KnowledgeArticleEntity>,
        verifiedCalculation: String?
    ): String {
        return buildString {
            if (!verifiedCalculation.isNullOrBlank()) {
                append("[Verified Offline Calculation]\n")
                append(verifiedCalculation)
                if (articles.isNotEmpty()) append("\n\n")
            }
            if (articles.isNotEmpty()) {
                append(
                    articles.joinToString("\n\n") { article ->
                        "[${article.title} (${article.category})]\n${article.content.take(900)}"
                    }
                )
            }
        }
    }

    private fun buildSynthesisPrompt(
        userQuestion: String,
        knowledgeBlock: String,
        analysisNotes: String,
        deepThink: Boolean
    ): String {
        if (!deepThink && knowledgeBlock.isBlank()) return userQuestion
        return buildString {
            if (knowledgeBlock.isNotBlank()) {
                append("Verified Reference Context:\n")
                append(knowledgeBlock)
                append("\n\n")
            }
            if (analysisNotes.isNotBlank()) {
                append("Analytical Reasoning Plan:\n")
                append(analysisNotes)
                append("\n\n")
            }
            append("User Question:\n")
            append(userQuestion)
            if (deepThink) {
                append("\n\nProvide a thorough, accurate, well-organized answer covering the reasoning, key details, and any important nuances.")
            }
        }
    }

    /**
     * Runs a standalone one-off prompt in an isolated temporary conversation (immediately freeing its KV cache),
     * ideal for Universal Player 2 turns and Offline Task Agent actions without cluttering chat history.
     */
    suspend fun runIsolatedPrompt(
        systemInstruction: String,
        prompt: String,
        samplerProfile: SamplerProfile
    ): Result<String> = kotlinx.coroutines.withContext(scope.coroutineContext) {
        mutex.withLock {
            val activeEngine = engine
            if (!_status.value.isReady || activeEngine == null) {
                return@withLock Result.failure(IllegalStateException("Load an offline model first."))
            }
            val tempConversation = activeEngine.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(systemInstruction),
                    samplerConfig = SamplerConfig(
                        topK = samplerProfile.topK,
                        topP = samplerProfile.topP,
                        temperature = samplerProfile.temperature
                    )
                )
            )
            activeScratchpadConversation = tempConversation
            val buffer = StringBuilder()
            try {
                tempConversation.sendMessageAsync(prompt).collect { chunk ->
                    val piece = chunk.toString()
                    if (piece.isNotEmpty()) buffer.append(piece)
                }
                val text = buffer.toString().trim()
                if (text.isBlank()) {
                    Result.failure(IllegalStateException("Model returned an empty response."))
                } else {
                    Result.success(text)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                activeScratchpadConversation = null
                try {
                    tempConversation.close()
                } catch (e: Exception) {
                    Log.w(TAG, "Temp conversation close warning: ${e.message}")
                }
            }
        }
    }

    fun cancelGeneration() {
        cancelRequested = true
        scope.launch {
            activeScratchpadConversation?.cancelProcess()
            conversation?.cancelProcess()
        }
    }

    fun unloadModel() {
        scope.launch {
            mutex.withLock {
                releaseInternal()
            }
        }
    }

    private suspend fun releaseInternal() {
        cancelRequested = true
        _status.update { it.copy(isReady = false, isLoading = false, thinkingStage = null) }
        while (_status.value.isGenerating) {
            activeScratchpadConversation?.cancelProcess()
            conversation?.cancelProcess()
            delay(100)
        }
        try {
            activeScratchpadConversation?.close()
        } catch (_: Exception) {
        } finally {
            activeScratchpadConversation = null
        }
        try {
            conversation?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Conversation close warning: ${e.message}")
        } finally {
            conversation = null
        }
        try {
            engine?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Engine close warning: ${e.message}")
        } finally {
            engine = null
        }
        loadedSampler = null
        loadedSystemPrompt = null
        _status.value = EngineStatus()
    }

    fun shutdown() {
        scope.launch {
            mutex.withLock {
                releaseInternal()
            }
            executor.shutdown()
        }.invokeOnCompletion {
            scope.cancel()
        }
    }
}
