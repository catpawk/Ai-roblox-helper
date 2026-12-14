package com.example.data.knowledge

import com.example.data.local.UserInterestDao
import com.example.data.local.UserInterestEntity
import com.example.data.telemetry.DeviceResourceSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

enum class InterestSource(val weight: Int) {
    CHAT(3),
    TASK(2),
    GAME(3),
    SAVED_NOTE(5),
    MANUAL_PIN(6)
}

data class ExtractedInterestSignal(
    val topicKey: String,
    val displayTopic: String,
    val category: String,
    val weight: Int
)

object TopicInterestExtractor {

    private val NOISE_WORDS = setOf(
        "the", "and", "for", "with", "that", "this", "from", "what", "when", "where", "which",
        "who", "whom", "whose", "why", "how", "about", "into", "through", "during", "before",
        "after", "above", "below", "between", "under", "again", "further", "then", "once",
        "here", "there", "all", "any", "both", "each", "few", "more", "most", "other", "some",
        "such", "only", "own", "same", "than", "too", "very", "can", "will", "just", "should",
        "now", "could", "would", "might", "must", "shall", "have", "has", "had", "does", "did",
        "doing", "make", "made", "give", "gave", "tell", "told", "explain", "describe", "help",
        "need", "want", "like", "know", "think", "really", "actually", "please", "thanks",
        "hello", "hey", "hi", "something", "anything", "everything", "nothing", "someone",
        "people", "person", "thing", "things", "good", "best", "better", "great", "simple",
        "task", "tasks", "checklist", "plan", "draft", "write", "text", "reply", "email",
        "message", "timer", "minute", "minutes", "focus", "countdown", "split", "bill", "tip",
        "convert", "calculate", "save", "note", "notes", "bookmark", "remember", "offline",
        "model", "models", "pocketlm", "player", "move", "turn", "game", "custom", "today",
        "tomorrow", "step", "steps", "quick", "easy", "hard", "very", "much", "many"
    )

    fun extractSignals(
        rawText: String,
        source: InterestSource
    ): List<ExtractedInterestSignal> {
        val cleaned = rawText
            .replace(Regex("""https?://\S+"""), " ")
            .replace(Regex("""\$\d+(?:\.\d+)?"""), " ")
            .trim()
        if (cleaned.length < 3) return emptyList()

        // 1. Prefer capitalized / proper topic spans (e.g., "Quantum Mechanics", "World War II", "Python")
        val properCandidates = Regex("""\b([A-Z][a-zA-Z0-9]{1,}(?:\s+[A-Z0-9][a-zA-Z0-9]*){0,2})\b""")
            .findAll(cleaned)
            .map { it.value.trim() }
            .filter { phrase ->
                val words = phrase.lowercase().split(Regex("\\s+"))
                words.any { it.length >= 3 && it !in NOISE_WORDS } &&
                    words.first() !in setOf("what", "how", "why", "when", "where", "who", "tell", "explain", "can", "please", "start", "split", "draft", "write", "save", "plan")
            }
            .toList()

        // 2. Meaningful normalized tokens and bigrams
        val words = cleaned
            .lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 && !it.all { ch -> ch.isDigit() } }

        val contentWords = words.filter { it !in NOISE_WORDS && it.length >= 4 }

        val bigrams = mutableListOf<String>()
        for (i in 0 until words.size - 1) {
            val w1 = words[i]
            val w2 = words[i + 1]
            if (w1 !in NOISE_WORDS && w2 !in NOISE_WORDS && w1.length >= 3 && w2.length >= 3) {
                bigrams += "$w1 $w2"
            }
        }

        val chosenLabels = linkedMapOf<String, String>() // topicKey -> displayTopic

        for (proper in properCandidates) {
            val key = normalizeKey(proper)
            if (key.length >= 3 && chosenLabels.size < 3) {
                chosenLabels.putIfAbsent(key, proper)
            }
        }

        for (bg in bigrams) {
            val key = normalizeKey(bg)
            if (chosenLabels.size < 3 && chosenLabels.keys.none { it.contains(key) || key.contains(it) }) {
                chosenLabels.putIfAbsent(key, toTitleCase(bg))
            }
        }

        if (chosenLabels.isEmpty()) {
            for (word in contentWords.sortedByDescending { it.length }) {
                val key = normalizeKey(word)
                if (chosenLabels.size < 2) {
                    chosenLabels.putIfAbsent(key, toTitleCase(word))
                }
            }
        }

        return chosenLabels.entries.map { (key, label) ->
            ExtractedInterestSignal(
                topicKey = key,
                displayTopic = label,
                category = inferCategory(label),
                weight = source.weight
            )
        }
    }

    fun normalizeKey(topic: String): String {
        return topic.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    fun inferCategory(topic: String): String {
        val lower = topic.lowercase()
        return when {
            listOf("quantum", "physics", "relativity", "gravity", "space", "black hole", "nasa", "atom", "chemistry", "biology", "dna", "cell", "neuron").any { it in lower } ->
                "Science"
            listOf("python", "kotlin", "java", "sql", "code", "algorithm", "ai", "machine learning", "neural", "linux", "android", "software", "web").any { it in lower } ->
                "Tech & Code"
            listOf("chess", "checkers", "game", "poker", "uno", "nim", "tic-tac-toe", "connect four", "trivia", "puzzle", "strategy").any { it in lower } ->
                "Games & Strategy"
            listOf("math", "calculus", "algebra", "geometry", "finance", "stock", "economics", "inflation", "tax", "crypto").any { it in lower } ->
                "Math & Finance"
            listOf("history", "war", "renaissance", "rome", "egypt", "geography", "climate", "earth").any { it in lower } ->
                "History & World"
            listOf("cook", "pasta", "recipe", "workout", "fitness", "sleep", "diet", "health", "study", "exam").any { it in lower } ->
                "Lifestyle & Study"
            else -> "General Interest"
        }
    }

    private fun toTitleCase(input: String): String {
        return input.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
    }
}

class UserInterestRepository(
    private val interestDao: UserInterestDao,
    private val encyclopediaRepository: EncyclopediaRepository
) {
    val topInterests: Flow<List<UserInterestEntity>> = interestDao.observeTopInterests()

    suspend fun recordInteraction(
        text: String,
        source: InterestSource
    ) = withContext(Dispatchers.IO) {
        val signals = TopicInterestExtractor.extractSignals(text, source)
        val now = System.currentTimeMillis()
        for (signal in signals) {
            val existing = interestDao.findByTopicKey(signal.topicKey)
            if (existing != null) {
                interestDao.upsertInterest(
                    existing.copy(
                        affinityScore = existing.affinityScore + signal.weight,
                        interactionCount = existing.interactionCount + 1,
                        lastInteractedAt = now
                    )
                )
            } else {
                interestDao.upsertInterest(
                    UserInterestEntity(
                        topicKey = signal.topicKey,
                        displayTopic = signal.displayTopic,
                        category = signal.category,
                        affinityScore = signal.weight,
                        interactionCount = 1,
                        lastInteractedAt = now
                    )
                )
            }
        }
    }

    suspend fun recordExplicitInterest(
        topic: String,
        category: String? = null
    ) = withContext(Dispatchers.IO) {
        val clean = topic.trim()
        if (clean.length < 2) return@withContext
        val key = TopicInterestExtractor.normalizeKey(clean)
        if (key.length < 2) return@withContext
        val now = System.currentTimeMillis()
        val resolvedCat = category?.takeIf { it.isNotBlank() } ?: TopicInterestExtractor.inferCategory(clean)
        val existing = interestDao.findByTopicKey(key)
        if (existing != null) {
            interestDao.upsertInterest(
                existing.copy(
                    affinityScore = existing.affinityScore + InterestSource.MANUAL_PIN.weight,
                    interactionCount = existing.interactionCount + 1,
                    lastInteractedAt = now
                )
            )
        } else {
            interestDao.upsertInterest(
                UserInterestEntity(
                    topicKey = key,
                    displayTopic = clean,
                    category = resolvedCat,
                    affinityScore = InterestSource.MANUAL_PIN.weight,
                    interactionCount = 1,
                    lastInteractedAt = now
                )
            )
        }
    }

    /**
     * Downloads offline encyclopedia reference articles for the user's highest-ranked interests
     * while staying strictly inside the app's 1-2 GB storage cap.
     */
    suspend fun syncTopInterestsFromInternet(
        snapshot: DeviceResourceSnapshot,
        onlyStrongFavorites: Boolean,
        maxDownloads: Int = 3
    ): Result<Int> = withContext(Dispatchers.IO) {
        val ranked = interestDao.getTopInterestsOnce(limit = 20)
        val candidates = ranked.filter { item ->
            !item.isDownloaded && (!onlyStrongFavorites || item.affinityScore >= 4 || item.interactionCount >= 2)
        }.take(maxDownloads)

        if (candidates.isEmpty()) {
            return@withContext Result.success(0)
        }

        var downloadedCount = 0
        var runningSnapshot = snapshot
        val now = System.currentTimeMillis()

        for (interest in candidates) {
            val fetchRes = encyclopediaRepository.fetchAndCacheSingleTopic(
                topic = interest.displayTopic,
                snapshot = runningSnapshot
            )
            fetchRes.onSuccess { article ->
                interestDao.markDownloaded(
                    id = interest.id,
                    articleTitle = article.title,
                    syncedAt = now
                )
                runningSnapshot = runningSnapshot.copy(
                    databaseBytes = runningSnapshot.databaseBytes + article.sizeBytes,
                    deviceFreeStorageBytes = (runningSnapshot.deviceFreeStorageBytes - article.sizeBytes).coerceAtLeast(0L)
                )
                downloadedCount++
            }
        }

        if (downloadedCount == 0 && !onlyStrongFavorites) {
            Result.failure(IllegalStateException("Could not download favorite topics (check internet or 1–2 GB storage cap)."))
        } else {
            Result.success(downloadedCount)
        }
    }

    suspend fun deleteInterest(id: Long) = withContext(Dispatchers.IO) {
        interestDao.deleteInterest(id)
    }

    suspend fun clearAllInterests() = withContext(Dispatchers.IO) {
        interestDao.clearAllInterests()
    }
}
