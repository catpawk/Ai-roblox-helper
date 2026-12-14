package com.example.data.knowledge

import android.util.Log
import com.example.data.local.KnowledgeArticleEntity
import com.example.data.local.KnowledgeDao
import com.example.data.telemetry.DeviceResourceSnapshot
import com.example.data.telemetry.ResourceBudgetRules
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

private const val TAG = "EncyclopediaRepository"

data class KnowledgePack(
    val id: String,
    val title: String,
    val description: String,
    val topics: List<String>
)

data class OfflineGroundingResult(
    val articles: List<KnowledgeArticleEntity>,
    val verifiedCalculation: String?
)

object KnowledgeScoring {
    private val STOP_WORDS = setOf(
        "the", "is", "are", "was", "were", "a", "an", "and", "or", "of", "in", "on", "to",
        "for", "with", "about", "what", "how", "why", "when", "where", "who", "which",
        "can", "you", "explain", "tell", "me", "give", "does", "do", "did", "it", "this",
        "that", "from", "by", "as", "at", "be", "have", "has", "had", "much", "many"
    )

    fun extractKeywords(query: String): List<String> {
        return query.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .distinct()
    }

    fun rankArticles(
        query: String,
        articles: List<KnowledgeArticleEntity>,
        limit: Int = 3
    ): List<KnowledgeArticleEntity> {
        val keywords = extractKeywords(query)
        if (keywords.isEmpty()) return emptyList()

        return articles.mapNotNull { article ->
            val titleLower = article.title.lowercase()
            val catLower = article.category.lowercase()
            val bodyLower = (article.summary + " " + article.content).lowercase()

            var score = 0
            for (kw in keywords) {
                val stem = if (kw.length > 4) kw.dropLast(1) else kw
                if (titleLower.contains(kw) || titleLower.contains(stem)) score += 14
                if (catLower.contains(kw) || catLower.contains(stem)) score += 5
                if (bodyLower.contains(kw)) score += 4
                else if (bodyLower.contains(stem)) score += 2
            }
            if (score > 0) article to score else null
        }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }
}

class EncyclopediaRepository(private val knowledgeDao: KnowledgeDao) {

    val allArticles: Flow<List<KnowledgeArticleEntity>> = knowledgeDao.observeAllArticles()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun ensureCoreKnowledgeSeeded() = withContext(Dispatchers.IO) {
        // Always upsert core seeds so upgraded offline reference packs are immediately available
        knowledgeDao.insertArticles(CoreReferenceSeeds.articles)
    }

    /**
     * 100% offline retrieval combining deterministic math/unit solving with local Knowledge Vault ranking.
     */
    suspend fun retrieveOfflineGrounding(
        query: String,
        useKnowledgeVault: Boolean
    ): OfflineGroundingResult = withContext(Dispatchers.IO) {
        val calc = OfflineMathEvaluator.evaluateIfApplicable(query)
        if (!useKnowledgeVault) {
            return@withContext OfflineGroundingResult(
                articles = emptyList(),
                verifiedCalculation = calc
            )
        }

        ensureCoreKnowledgeSeeded()
        val matches = KnowledgeScoring.rankArticles(
            query = query,
            articles = knowledgeDao.getAllArticlesOnce(),
            limit = 3
        )
        OfflineGroundingResult(
            articles = matches,
            verifiedCalculation = calc
        )
    }

    suspend fun addCustomOfflineNote(
        title: String,
        category: String,
        content: String,
        snapshot: DeviceResourceSnapshot
    ): Result<KnowledgeArticleEntity> = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        if (cleanTitle.isBlank() || cleanContent.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Title and content cannot be empty."))
        }
        val summary = cleanContent.lineSequence().firstOrNull { it.isNotBlank() }?.take(180) ?: cleanContent.take(180)
        val cleanCat = category.trim().ifBlank { "My Offline Notes" }
        val byteLen = (cleanTitle.length + cleanCat.length + summary.length + cleanContent.length).toLong() * 2L

        if (!ResourceBudgetRules.canFitInRobloxQaHalfBudget(
                additionalBytes = byteLen,
                currentDatabaseBytes = snapshot.databaseBytes,
                totalBudgetBytes = snapshot.storageBudgetBytes,
                deviceFreeStorageBytes = snapshot.deviceFreeStorageBytes
            ) ||
            !ResourceBudgetRules.canFitInBudget(
                additionalBytes = byteLen,
                currentAppStorageBytes = snapshot.totalAppStorageBytes,
                budgetBytes = snapshot.storageBudgetBytes,
                deviceFreeStorageBytes = snapshot.deviceFreeStorageBytes
            )
        ) {
            return@withContext Result.failure(
                IllegalStateException("Roblox Q&A & Knowledge half-budget (50% of cap) reached. Free articles or raise cap in Settings.")
            )
        }

        val entity = KnowledgeArticleEntity(
            title = cleanTitle,
            category = cleanCat,
            summary = summary,
            content = cleanContent,
            sourceUrl = "local://user-note",
            isPreseeded = false,
            sizeBytes = byteLen
        )
        knowledgeDao.insertArticle(entity)
        Result.success(entity)
    }

    suspend fun fetchAndCacheSingleTopic(
        topic: String,
        snapshot: DeviceResourceSnapshot
    ): Result<KnowledgeArticleEntity> = withContext(Dispatchers.IO) {
        val articles = fetchWikipediaArticlesForQuery(topic.trim(), maxResults = 1)
        val first = articles.firstOrNull()
            ?: return@withContext Result.failure(IllegalStateException("No encyclopedia article found for '$topic'."))

        if (!ResourceBudgetRules.canFitInRobloxQaHalfBudget(
                additionalBytes = first.sizeBytes,
                currentDatabaseBytes = snapshot.databaseBytes,
                totalBudgetBytes = snapshot.storageBudgetBytes,
                deviceFreeStorageBytes = snapshot.deviceFreeStorageBytes
            ) ||
            !ResourceBudgetRules.canFitInBudget(
                additionalBytes = first.sizeBytes,
                currentAppStorageBytes = snapshot.totalAppStorageBytes,
                budgetBytes = snapshot.storageBudgetBytes,
                deviceFreeStorageBytes = snapshot.deviceFreeStorageBytes
            )
        ) {
            return@withContext Result.failure(
                IllegalStateException("Roblox Q&A & Knowledge half-budget (50% of cap) reached. Free articles or raise cap in Settings.")
            )
        }

        knowledgeDao.insertArticle(first)
        Result.success(first)
    }

    suspend fun cacheTopicPack(
        pack: KnowledgePack,
        snapshot: DeviceResourceSnapshot
    ): Result<Int> = withContext(Dispatchers.IO) {
        var addedCount = 0
        var runningAppBytes = snapshot.totalAppStorageBytes
        var runningDbBytes = snapshot.databaseBytes

        for (topic in pack.topics) {
            val fetched = fetchWikipediaArticlesForQuery(topic, maxResults = 1).firstOrNull() ?: continue
            val fitsHalf = ResourceBudgetRules.canFitInRobloxQaHalfBudget(
                additionalBytes = fetched.sizeBytes,
                currentDatabaseBytes = runningDbBytes,
                totalBudgetBytes = snapshot.storageBudgetBytes,
                deviceFreeStorageBytes = snapshot.deviceFreeStorageBytes
            )
            val fitsTotal = ResourceBudgetRules.canFitInBudget(
                additionalBytes = fetched.sizeBytes,
                currentAppStorageBytes = runningAppBytes,
                budgetBytes = snapshot.storageBudgetBytes,
                deviceFreeStorageBytes = snapshot.deviceFreeStorageBytes
            )
            if (fitsHalf && fitsTotal) {
                knowledgeDao.insertArticle(fetched.copy(category = pack.title))
                runningAppBytes += fetched.sizeBytes
                runningDbBytes += fetched.sizeBytes
                addedCount++
            } else {
                break
            }
        }

        if (addedCount == 0) {
            Result.failure(IllegalStateException("Could not download pack (check internet or 50% Q&A storage cap)."))
        } else {
            Result.success(addedCount)
        }
    }

    suspend fun deleteArticle(id: Long) = withContext(Dispatchers.IO) {
        knowledgeDao.deleteArticleById(id)
    }

    suspend fun clearCachedWebArticles() = withContext(Dispatchers.IO) {
        knowledgeDao.clearCachedWebArticles()
    }

    private fun fetchWikipediaArticlesForQuery(
        query: String,
        maxResults: Int
    ): List<KnowledgeArticleEntity> {
        if (query.isBlank()) return emptyList()
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val searchUrl =
                "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=$maxResults&format=json&utf8=1"
            val searchJson = executeGet(searchUrl) ?: return emptyList()
            val searchArray = JSONObject(searchJson)
                .optJSONObject("query")
                ?.optJSONArray("search") ?: return emptyList()

            val titles = mutableListOf<String>()
            for (i in 0 until searchArray.length()) {
                val title = searchArray.optJSONObject(i)?.optString("title").orEmpty()
                if (title.isNotBlank()) titles += title
            }
            if (titles.isEmpty()) return emptyList()

            val joinedTitles = URLEncoder.encode(titles.joinToString("|"), "UTF-8")
            val extractUrl =
                "https://en.wikipedia.org/w/api.php?action=query&prop=extracts|info&inprop=url&explaintext=true&exchars=1900&titles=$joinedTitles&format=json&utf8=1"
            val extractJson = executeGet(extractUrl) ?: return emptyList()
            val pagesObj = JSONObject(extractJson)
                .optJSONObject("query")
                ?.optJSONObject("pages") ?: return emptyList()

            val results = mutableListOf<KnowledgeArticleEntity>()
            val keys = pagesObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val page = pagesObj.optJSONObject(key) ?: continue
                val title = page.optString("title")
                val extract = page.optString("extract").trim()
                val fullUrl = page.optString("fullurl").ifBlank {
                    "https://en.wikipedia.org/wiki/${title.replace(' ', '_')}"
                }
                if (title.isNotBlank() && extract.isNotBlank()) {
                    val summary = extract.lineSequence().firstOrNull { it.isNotBlank() }?.take(220) ?: extract.take(220)
                    val byteLen = (title.length + summary.length + extract.length + fullUrl.length).toLong() * 2L
                    results += KnowledgeArticleEntity(
                        title = title,
                        category = "Offline Pack",
                        summary = summary,
                        content = extract,
                        sourceUrl = fullUrl,
                        isPreseeded = false,
                        sizeBytes = byteLen
                    )
                }
            }
            results
        } catch (e: Exception) {
            Log.w(TAG, "Wikipedia lookup failed: ${e.message}")
            emptyList()
        }
    }

    private fun executeGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "GemAI-Android/1.0 (offline game knowledge sync)")
            .build()
        return httpClient.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.string() else null
        }
    }

    companion object {
        val topicPacks: List<KnowledgePack> = listOf(
            KnowledgePack(
                id = "roblox_qa",
                title = "Roblox Q&A & Luau",
                description = "Roblox platform, Luau scripting, Roblox Studio, obbies, and sword fighting guides.",
                topics = listOf("Roblox", "Roblox Studio", "Luau (programming language)", "Sword fighting", "Video game design")
            ),
            KnowledgePack(
                id = "game_strategy",
                title = "Game Strategy & Lore",
                description = "Chess strategy, game theory, Minimax, poker odds, Go, and speedrunning fundamentals.",
                topics = listOf("Chess strategy", "Game theory", "Minimax", "Poker probability", "Go (game)")
            ),
            KnowledgePack(
                id = "stem_physics",
                title = "STEM & Physics",
                description = "Relativity, quantum mechanics, thermodynamics, calculus, and electromagnetism.",
                topics = listOf("Laws of thermodynamics", "Special relativity", "Quantum mechanics", "Calculus", "Electromagnetism")
            ),
            KnowledgePack(
                id = "cs_ai",
                title = "CS & Algorithms",
                description = "Data structures, Big-O complexity, operating systems, cryptography, and neural networks.",
                topics = listOf("Algorithm", "Time complexity", "Transformer (deep learning architecture)", "Public-key cryptography", "Operating system")
            ),
            KnowledgePack(
                id = "world_history",
                title = "History & Geography",
                description = "Industrial Revolution, Renaissance, macroeconomics, and plate tectonics.",
                topics = listOf("Industrial Revolution", "Renaissance", "Macroeconomics", "Plate tectonics", "Scientific Revolution")
            ),
            KnowledgePack(
                id = "bio_health",
                title = "Biology & Medicine",
                description = "Cellular respiration, DNA replication, immune system, and human physiology.",
                topics = listOf("DNA", "Cellular respiration", "Immune system", "Photosynthesis", "Neuron")
            )
        )
    }
}

private object CoreReferenceSeeds {
    val articles: List<KnowledgeArticleEntity> = listOf(
        seed(
            title = "Roblox Sword Fighting, Spacing & Duel Q&A",
            category = "Roblox Q&A",
            summary = "Classic Roblox sword duel mechanics: lunge timing, right-side spacing, jump-slash dodging, and ping compensation.",
            content = "In Roblox sword duels (SFOTH / classic Linked Sword styles): double-tap click/attack triggers a Lunge that extends reach and deals higher burst damage (~30 vs ~10–15). Keep enemies slightly on your left or circle-strafe clockwise to clip their hitbox while dodging head-on lunges. Use jump + diagonal strafe right before impact to break opponent aim, and account for server ping by swinging slightly ahead of where an enemy is moving."
        ),
        seed(
            title = "Roblox Obby, Parkour & Movement Q&A",
            category = "Roblox Q&A",
            summary = "Shift-lock control, camera alignment, truss climbs, wrap-arounds, and head-hitter jump timing in Roblox obbies.",
            content = "Enable Shift-Lock (or camera lock on mobile) for precise wall-hops and wrap-arounds in Roblox obbies. For wrap-arounds, jump slightly past the edge before flicking your camera 90 degrees around the wall. On thin beams, align your camera straight down the beam so forward movement doesn't drift sideways. On kill-brick gauntlets, tap jump lightly at the corner to avoid bouncing into ceiling hazards."
        ),
        seed(
            title = "Roblox Progression, Simulator Builds & Trading Q&A",
            category = "Roblox Q&A",
            summary = "Evaluating multipliers, pet/fruit synergy, rebirth timing, and safe trading checks across Roblox RPG & simulator games.",
            content = "In Roblox RPGs and simulators (like Blox Fruits or progression games), prioritize AoE grinding efficiency and multiplicative damage/drop boosts before PvP setups. Check rebirth thresholds carefully: rebirth only when the permanent multiplier outweighs losing temporary currency. For trading, verify demand tier lists and double-check item names/enchants before confirming the final countdown window."
        ),
        seed(
            title = "Roblox Studio & Luau Scripting Q&A",
            category = "Roblox Q&A",
            summary = "Server vs LocalScript boundaries, RemoteEvents security, Humanoid movement, and Tool activation in Luau.",
            content = "In Roblox Studio Luau: LocalScripts run on the player's client (UI, camera, input via UserInputService) while Scripts run on the server (authoritative HP, inventory, anti-exploit checks). Communicate between them with RemoteEvents, always validating damage/cooldowns on the server. Move characters via Humanoid:MoveTo(targetPosition) or PathfindingService:CreatePath() for obstacle navigation."
        ),
        seed(
            title = "Chess Openings, Tactics & Endgame Strategy",
            category = "Games & Strategy",
            summary = "Opening principles (center control, piece development, castling), tactical motifs (forks, pins, skewers), and key endgames.",
            content = "Opening principles: fight for the center (e4/d4/e5/d5), develop knights before bishops, castle early for king safety, and avoid moving the same piece twice without reason. Tactics: forks attack two pieces at once; pins immobilize a piece shielding a higher-value piece or king; discovered attacks reveal a hidden threat. Endgame rules: activate your king, push passed pawns, and use opposition in king-and-pawn endgames."
        ),
        seed(
            title = "Connect Four, Nim & Minimax Game Theory",
            category = "Games & Strategy",
            summary = "Center-column dominance in Connect Four, XOR Nim-sum strategy, and Minimax alpha-beta pruning.",
            content = "Connect Four: Column 4 (center) participates in the highest number of 4-in-a-row lines; prioritize odd/even row threats (zugzwang) so you control the final forced square. Nim: compute bitwise XOR (Nim-sum) of all pile sizes; a position with Nim-sum = 0 is losing if the opponent plays optimally, so always remove stones from one pile to leave Nim-sum = 0. Minimax evaluates alternating max (AI) and min (opponent) moves across the game tree."
        ),
        seed(
            title = "Video Game Mechanics, RPG Builds & Damage Math",
            category = "Games & Strategy",
            summary = "Multiplicative vs additive damage scaling, critical hit expected value, DPS vs burst, and frame data.",
            content = "Expected damage with critical hits: AvgDamage = Base * (1 + CritChance * (CritMultiplier - 1)). Separate multiplicative multipliers (e.g. Base * Elemental% * Crit * Vulnerability) scale far faster than stacking one additive stat. Effective HP with armor/mitigation: EHP = HP / (1 - DamageReduction). In action/fighting games, startup frames govern move speed, active frames determine hit window, and recovery frames dictate punish vulnerability."
        ),
        seed(
            title = "4-Bit Quantization & Edge LLM Memory",
            category = "Edge AI",
            summary = "INT4 quantization compresses 16-bit weights by ~4x so 0.6B–2B models fit in 1–2 GB storage and 4 GB RAM.",
            content = "Quantization maps FP16/BF16 neural network weights into 4-bit integers (INT4) with group-wise scale factors. A 0.6B parameter model shrinks from ~1.2 GB in FP16 to ~0.4–0.6 GB in INT4, leaving headroom for the KV cache and Android OS inside a 4 GB RAM device. Memory-mapped CPU inference avoids duplicating weights into GPU VRAM."
        ),
        seed(
            title = "Newtonian Mechanics, Relativity & Thermodynamics",
            category = "Physics",
            summary = "Laws of motion (F=ma), relativity (E=mc^2), entropy, electricity (V=IR), and ideal gas law (PV=nRT).",
            content = "Newton's Second Law: F = m * a. Kinetic energy: KE = 0.5 * m * v^2; Potential energy: PE = m * g * h (g = 9.81 m/s^2). Ohm's Law: V = I * R; Power P = V * I. Einstein's mass-energy equivalence: E = m * c^2 (c = 2.998e8 m/s). Thermodynamics: 1st Law (ΔU = Q - W); 2nd Law (total entropy of an isolated system never decreases). Ideal Gas Law: PV = nRT (R = 8.314 J/mol·K)."
        ),
        seed(
            title = "Quantum Mechanics & Atomic Physics",
            category = "Physics",
            summary = "Wave-particle duality, Heisenberg uncertainty, Planck relation E=hf, and quantum entanglement.",
            content = "Planck-Einstein relation: E = h * f (h = 6.626e-34 J·s). De Broglie wavelength: λ = h / p. Heisenberg uncertainty principle: Δx * Δp >= h / (4π). Quantum entanglement occurs when particles share a joint quantum state so measuring one immediately correlates with the other, though no faster-than-light communication occurs."
        ),
        seed(
            title = "Mathematics, Calculus, Linear Algebra & Probability",
            category = "Mathematics",
            summary = "Quadratic formula, derivatives, integrals, matrix multiplication, Bayes' theorem, and Euler's identity.",
            content = "Quadratic formula for ax^2 + bx + c = 0: x = (-b ± sqrt(b^2 - 4ac)) / (2a). Power rule: d/dx(x^n) = n*x^(n-1). Integral of x^n: x^(n+1)/(n+1) + C (n != -1). Bayes' Theorem: P(A|B) = P(B|A)*P(A) / P(B). Standard deviation measures dispersion around the mean. Euler's identity: e^(iπ) + 1 = 0. Dot product: a·b = |a||b|cos(θ)."
        ),
        seed(
            title = "Algorithms, Complexity & Graph Search",
            category = "Computer Science",
            summary = "Big-O complexities for hash maps, binary search, merge sort, BFS/DFS, Dijkstra, and A* search.",
            content = "Hash table average lookup/insert: O(1). Binary search: O(log n) time, O(1) space. Merge sort: O(n log n) worst-case time, O(n) space. Quicksort: O(n log n) average, O(n^2) worst-case. BFS/DFS: O(V + E). Dijkstra finds shortest non-negative weighted paths in O((V + E) log V) without a heuristic. A* uses f(n) = g(n) + h(n) with an admissible heuristic h(n) to explore fewer nodes than Dijkstra."
        ),
        seed(
            title = "Python, Kotlin, SQL & Web Fundamentals",
            category = "Programming",
            summary = "Core idioms across Python, Kotlin coroutines, SQL joins/indexes, and HTTP REST status codes.",
            content = "Python: list comprehensions [x*x for x in items], context managers (with open(...) as f), asyncio async/await. Kotlin: val (immutable), data classes, sealed interfaces, StateFlow, suspend functions on Dispatchers.IO. SQL: INNER JOIN matches rows in both tables; LEFT JOIN keeps all left rows; B-tree indexes speed WHERE/JOIN lookups. HTTP: 200 OK, 201 Created, 400 Bad Request, 401 Unauthorized, 403 Forbidden, 404 Not Found, 429 Too Many Requests, 500 Server Error."
        ),
        seed(
            title = "Chemistry, Stoichiometry, Acids & Periodic Trends",
            category = "Chemistry",
            summary = "Avogadro's constant, molarity, pH scale, electronegativity, ionic/covalent bonding, and redox.",
            content = "Avogadro's constant: 6.022e23 mol^-1. Molarity M = moles of solute / liters of solution. pH = -log10[H+]; pH 7 is neutral, <7 acidic, >7 basic. Electronegativity increases across a period (left to right) and up a group (Fluorine is highest). Oxidation is loss of electrons (OIL); reduction is gain of electrons (RIG)."
        ),
        seed(
            title = "Cellular Biology, DNA & Human Physiology",
            category = "Biology",
            summary = "Central dogma (DNA->RNA->Protein), cellular respiration ATP yield, photosynthesis, and immune system.",
            content = "DNA pairs A-T and C-G; RNA uses U instead of T. Transcription makes mRNA; ribosomes translate codons into amino acids. Cellular respiration: C6H12O6 + 6O2 -> 6CO2 + 6H2O + ~30-32 ATP (glycolysis, citric acid cycle, oxidative phosphorylation). Photosynthesis: 6CO2 + 6H2O + light -> C6H12O6 + 6O2. Adaptive immunity uses B-cells (antibodies) and T-cells."
        ),
        seed(
            title = "Earth Science, Climate & Astronomy",
            category = "Earth & Space",
            summary = "Plate tectonics, atmospheric layers, greenhouse effect, solar system distances, and stellar lifecycle.",
            content = "Earth's atmosphere layers from surface up: Troposphere, Stratosphere (ozone layer), Mesosphere, Thermosphere, Exosphere. Plate boundaries: divergent (rift/mid-ocean ridges), convergent (subduction/mountains), transform (earthquakes). 1 Astronomical Unit (AU) ≈ 149.6 million km. Stars fuse hydrogen to helium on the main sequence before becoming red giants, white dwarfs, or supernovae/neutron stars/black holes."
        ),
        seed(
            title = "Economics, Finance & Compound Interest",
            category = "Economics",
            summary = "Supply and demand, inflation, GDP, compound interest formula, and opportunity cost.",
            content = "Compound interest: A = P * (1 + r/n)^(n*t). Rule of 72 estimates doubling time in years ≈ 72 / annual_rate_percent. Inflation reduces purchasing power over time. GDP = C + I + G + (X - M). Opportunity cost is the value of the next best alternative forgone when making a decision."
        ),
        seed(
            title = "World History & Scientific Revolutions",
            category = "History",
            summary = "Key eras from Agricultural Revolution, Classical Antiquity, Renaissance, and Industrial Revolutions.",
            content = "Printing press (Gutenberg, ~1440) accelerated the Renaissance and Scientific Revolution (Copernicus, Galileo, Newton). The 1st Industrial Revolution (late 1700s Britain) introduced steam power and mechanization; the 2nd (late 1800s) brought electricity, steel, and internal combustion; the Digital Revolution (late 20th century) introduced transistors, microprocessors, and the internet."
        ),
        seed(
            title = "English Grammar, Rhetoric & Clear Writing",
            category = "Writing",
            summary = "Active vs passive voice, punctuation rules, thesis structure, and concise technical writing.",
            content = "Active voice puts the actor first ('The engine parsed the file') for clarity. Use a semicolon to join two independent clauses; use a colon before a list or explanation after a complete sentence. Strong explanations state the core answer first, support it with structured reasoning or examples, and note edge cases."
        ),
        seed(
            title = "First Aid & Everyday Safety Basics",
            category = "Practical",
            summary = "Emergency triage steps (ABC: Airway, Breathing, Circulation), burns, bleeding control, and dehydration.",
            content = "For life-threatening emergencies, call local emergency services immediately. Control severe external bleeding with firm, direct pressure using a clean cloth. Cool minor thermal burns under cool (not ice-cold) running water for 10-20 minutes; do not pop blisters. For heat exhaustion, move to shade, loosen clothing, and sip water or oral rehydration solution."
        ),
        seed(
            title = "Unit Conversions, Cooking & Everyday Ratios",
            category = "Practical",
            summary = "Metric/imperial conversions, temperature formula, data storage units, and kitchen measurements.",
            content = "1 inch = 2.54 cm; 1 foot = 30.48 cm; 1 mile = 1.609 km; 1 kg = 2.205 lb; 1 liter = 33.814 US fl oz. Temperature: °F = (°C * 9/5) + 32. Kitchen volume: 1 US cup = 236.6 ml = 16 tablespoons = 48 teaspoons. Data: 1 GB (decimal) = 1,000 MB; 1 GiB (binary) = 1,024 MiB."
        ),
        seed(
            title = "Structured Reasoning & Critical Thinking",
            category = "Logic",
            summary = "First-principles decomposition, Fermi estimation, falsifiability, and sanity-checking conclusions.",
            content = "For hard questions: (1) Clarify definitions and constraints; (2) Break the problem into smaller verifiable parts; (3) Check units, orders of magnitude, and boundary cases; (4) Distinguish verified facts from assumptions; (5) Summarize clearly without overclaiming."
        ),
        seed(
            title = "Android & Kotlin Architecture Best Practices",
            category = "Software",
            summary = "MVVM, StateFlow, Room offline persistence, Coroutines Dispatchers, and Jetpack Compose state.",
            content = "Use ViewModel + StateFlow with collectAsStateWithLifecycle() in Jetpack Compose. Run disk and compute work on Dispatchers.IO or dedicated single-thread executors for native engines, never blocking the main UI thread. Persist structured local data with Room and preferences with DataStore."
        )
    )

    private fun seed(
        title: String,
        category: String,
        summary: String,
        content: String
    ): KnowledgeArticleEntity {
        val bytes = (title.length + category.length + summary.length + content.length).toLong() * 2L
        return KnowledgeArticleEntity(
            title = title,
            category = category,
            summary = summary,
            content = content,
            sourceUrl = "local://pocketlm-core-pack",
            isPreseeded = true,
            sizeBytes = bytes
        )
    }
}
