package com.example

import com.example.data.telemetry.ModelCompatibility
import com.example.data.telemetry.ResourceBudgetRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResourceBudgetRulesTest {

    @Test
    fun compactModelFitsInsideOneToTwoGbBudgetOnFourGbPhone() {
        val compatibility = ResourceBudgetRules.assessModelCompatibility(
            modelSizeBytes = 614_000_000L, // Qwen3 0.6B INT4
            totalRamBytes = 4_000_000_000L,
            storageBudgetBytes = 1_800_000_000L
        )
        assertEquals(ModelCompatibility.OPTIMAL_4GB, compatibility)
    }

    @Test
    fun heavyModelTriggersGuardOnFourGbPhoneAndTwoGbCap() {
        val compatibility = ResourceBudgetRules.assessModelCompatibility(
            modelSizeBytes = 2_600_000_000L, // Gemma 4 E2B
            totalRamBytes = 4_000_000_000L,
            storageBudgetBytes = 2_000_000_000L
        )
        assertEquals(ModelCompatibility.EXCEEDS_4GB_OR_BUDGET, compatibility)
    }

    @Test
    fun canFitInBudgetRespectsCapAndFreeStorageHeadroom() {
        assertTrue(
            ResourceBudgetRules.canFitInBudget(
                additionalBytes = 614_000_000L,
                currentAppStorageBytes = 50_000_000L,
                budgetBytes = 1_800_000_000L,
                deviceFreeStorageBytes = 4_000_000_000L
            )
        )

        assertFalse(
            ResourceBudgetRules.canFitInBudget(
                additionalBytes = 1_500_000_000L,
                currentAppStorageBytes = 500_000_000L,
                budgetBytes = 1_800_000_000L,
                deviceFreeStorageBytes = 10_000_000_000L
            )
        )

        assertFalse(
            ResourceBudgetRules.canFitInBudget(
                additionalBytes = 614_000_000L,
                currentAppStorageBytes = 0L,
                budgetBytes = 1_800_000_000L,
                deviceFreeStorageBytes = 800_000_000L // Leaves < 400 MB breathing room
            )
        )
    }

    @Test
    fun knowledgeScoringRanksMostRelevantArticleFirst() {
        val articles = listOf(
            com.example.data.local.KnowledgeArticleEntity(
                id = 1L,
                title = "Laws of Thermodynamics",
                category = "Physics",
                summary = "Conservation of energy and entropy.",
                content = "The second law states entropy increases in isolated systems.",
                sourceUrl = "local://1"
            ),
            com.example.data.local.KnowledgeArticleEntity(
                id = 2L,
                title = "Dijkstra Algorithm",
                category = "Computer Science",
                summary = "Shortest path in weighted graphs.",
                content = "Time complexity with a binary heap is O((V + E) log V).",
                sourceUrl = "local://2"
            )
        )

        val ranked = com.example.data.knowledge.KnowledgeScoring.rankArticles(
            query = "What is the time complexity of Dijkstra shortest path algorithm?",
            articles = articles
        )
        assertEquals(1, ranked.size)
        assertEquals("Dijkstra Algorithm", ranked.first().title)
    }

    @Test
    fun offlineMathEvaluatorSolvesArithmeticAndUnits() {
        val arith = com.example.data.knowledge.OfflineMathEvaluator.evaluateIfApplicable(
            "What is (12 + 8) * 3 / 4?"
        )
        assertTrue(arith != null && arith.contains("= 15"))

        val pct = com.example.data.knowledge.OfflineMathEvaluator.evaluateIfApplicable(
            "Calculate 15% of 240"
        )
        assertTrue(pct != null && pct.contains("= 36"))

        val temp = com.example.data.knowledge.OfflineMathEvaluator.evaluateIfApplicable(
            "Convert 100 C to F"
        )
        assertTrue(temp != null && temp.contains("212°F"))
    }

    @Test
    fun ticTacToePlayerTwoBlocksThreatAndClaimsWin() {
        val threatBoard = listOf(
            1, 0, 0,
            0, 2, 0,
            0, 0, 0
        )
        // Player 1 plays top-center (1), creating immediate threat at top-right (2)
        val after = com.example.ai.GamePlayerTwoEngine.playTicTacToeMove(
            state = com.example.ai.TicTacToeState(board = threatBoard),
            cellIndex = 1,
            skill = com.example.ai.PlayerTwoSkill.SMART
        )
        assertEquals(2, after.board[2]) // AI blocked at index 2

        val winBoard = listOf(
            2, 2, 0,
            1, 1, 0,
            0, 0, 0
        )
        // Player 1 plays bottom-left (6); AI should immediately complete row 0 at index 2
        val won = com.example.ai.GamePlayerTwoEngine.playTicTacToeMove(
            state = com.example.ai.TicTacToeState(board = winBoard),
            cellIndex = 6,
            skill = com.example.ai.PlayerTwoSkill.SMART
        )
        assertEquals(2, won.winner)
        assertEquals(2, won.board[2])
    }

    @Test
    fun connectFourAndNimPlayerTwoPlayOptimally() {
        // Connect Four: grid with P1 threatening 3 in a row on bottom row cols 0,1,2 -> AI must block col 3
        val grid = MutableList(42) { 0 }
        grid[5 * 7 + 0] = 1
        grid[5 * 7 + 1] = 1
        // P1 drops in col 2 (row 5)
        val afterC4 = com.example.ai.GamePlayerTwoEngine.dropConnectFourDisc(
            state = com.example.ai.ConnectFourState(grid = grid),
            col = 2,
            skill = com.example.ai.PlayerTwoSkill.SMART
        )
        assertEquals(2, afterC4.grid[5 * 7 + 3])

        // Nim: piles (3, 5, 7) -> P1 takes 1 from pile 0 -> (2, 5, 7); 2^5^7 = 0!
        // Try piles (3, 5, 7) -> P1 takes 2 from pile 0 -> (1, 5, 7); nim-sum = 1^5^7 = 3 -> AI reduces pile 2 (7) to 7^3=4
        val afterNim = com.example.ai.GamePlayerTwoEngine.playNimMove(
            state = com.example.ai.NimState(piles = listOf(3, 5, 7)),
            pileIndex = 0,
            takeCount = 2,
            skill = com.example.ai.PlayerTwoSkill.SMART
        )
        val resultingNimSum = afterNim.piles.reduce { acc, v -> acc xor v }
        assertEquals(0, resultingNimSum)
    }

    @Test
    fun offlineTaskPlannerSplitsBillsExtractsTimersAndParsesSteps() {
        val split = com.example.ai.OfflineTaskPlanner.evaluateDirectMath(
            "Split $100 bill for 4 people with 20% tip"
        )
        assertTrue(split != null && split.contains("$120.00") && split.contains("$30.00"))

        val mins = com.example.ai.OfflineTaskPlanner.extractTimerMinutes("Start a 15 minute focus timer")
        assertEquals(15, mins)

        val steps = com.example.ai.OfflineTaskPlanner.parseChecklistSteps(
            aiOutput = "1. Gather textbooks\n2. Review chapters 1-3\n- Solve 10 practice questions",
            fallbackTitle = "Study"
        )
        assertEquals(3, steps.size)
        assertEquals("Gather textbooks", steps[0].title)
        assertEquals("Solve 10 practice questions", steps[2].title)
    }

    @Test
    fun topicInterestExtractorIdentifiesFavoriteTopicsAndCategories() {
        val signals = com.example.data.knowledge.TopicInterestExtractor.extractSignals(
            rawText = "Can you please explain Quantum Mechanics and Black Holes in detail?",
            source = com.example.data.knowledge.InterestSource.CHAT
        )
        assertTrue(signals.any { it.topicKey == "quantum mechanics" && it.category == "Science" })
        assertTrue(signals.any { it.topicKey == "black holes" && it.category == "Science" })
        assertFalse(signals.any { it.topicKey == "please" || it.topicKey == "explain" })

        val codingSignals = com.example.data.knowledge.TopicInterestExtractor.extractSignals(
            rawText = "Help me write python coroutines",
            source = com.example.data.knowledge.InterestSource.TASK
        )
        assertTrue(codingSignals.any { it.category == "Tech & Code" })
    }

    @Test
    fun swordDuelVoiceCommandParserAndCombatWorkCorrectly() {
        val initial = com.example.ai.SwordDuelState()
        val (_, tileIdx) = com.example.ai.GamePlayerTwoEngine.parseSwordDuelVoiceCommand(
            spokenText = "walk to tile 7",
            currentState = initial
        )
        assertEquals(6, tileIdx) // 1-based tile 7 -> 0-based index 6

        val (slashAction, _) = com.example.ai.GamePlayerTwoEngine.parseSwordDuelVoiceCommand(
            spokenText = "swing my sword slash now",
            currentState = initial
        )
        assertEquals(com.example.ai.SwordDuelAction.SLASH, slashAction)

        // Adjacent fighters: Player 1 heavy lunge hits Player 2 even through guard
        val close = initial.copy(playerPos = 4, aiPos = 5, aiGuardUp = true)
        val afterLunge = com.example.ai.GamePlayerTwoEngine.playSwordDuelTurn(
            state = close,
            playerAction = com.example.ai.SwordDuelAction.HEAVY_LUNGE,
            skill = com.example.ai.PlayerTwoSkill.SMART
        )
        assertTrue(afterLunge.aiHp < 100)
        assertEquals(76, afterLunge.aiHp)
    }

    @Test
    fun halfStorageIsReservedForRobloxQaAndCustomCommandsExecuteInGame() {
        val snap = com.example.data.telemetry.DeviceResourceSnapshot(
            totalRamBytes = 4_000_000_000L,
            availableRamBytes = 2_000_000_000L,
            lowMemoryWarning = false,
            lowMemoryThresholdBytes = 300_000_000L,
            appNativeHeapBytes = 0L,
            appDalvikHeapBytes = 0L,
            deviceFreeStorageBytes = 5_000_000_000L,
            deviceTotalStorageBytes = 32_000_000_000L,
            modelWeightsBytes = 500_000_000L,
            compiledCacheBytes = 50_000_000L,
            databaseBytes = 100_000_000L,
            storageBudgetBytes = 1_800_000_000L
        )
        assertEquals(900_000_000L, snap.robloxQaBudgetBytes)
        assertEquals(900_000_000L, snap.modelAndCacheBudgetBytes)

        assertTrue(
            ResourceBudgetRules.canFitInRobloxQaHalfBudget(
                additionalBytes = 750_000_000L,
                currentDatabaseBytes = snap.databaseBytes,
                totalBudgetBytes = snap.storageBudgetBytes,
                deviceFreeStorageBytes = snap.deviceFreeStorageBytes
            )
        )
        assertFalse(
            ResourceBudgetRules.canFitInRobloxQaHalfBudget(
                additionalBytes = 850_000_000L,
                currentDatabaseBytes = snap.databaseBytes,
                totalBudgetBytes = snap.storageBudgetBytes,
                deviceFreeStorageBytes = snap.deviceFreeStorageBytes
            )
        )

        val wounded = com.example.ai.SwordDuelState(playerHp = 60, playerStamina = 50, playerPos = 3, aiPos = 5)
        val afterHeal = com.example.ai.GamePlayerTwoEngine.executeCustomInGameCommand(
            state = wounded,
            commandText = "drink heal potion",
            skill = com.example.ai.PlayerTwoSkill.CASUAL
        )
        assertTrue(afterHeal.playerHp >= 72)

        val afterArbitrary = com.example.ai.GamePlayerTwoEngine.executeCustomInGameCommand(
            state = com.example.ai.SwordDuelState(),
            commandText = "do a silly backflip dance",
            skill = com.example.ai.PlayerTwoSkill.CASUAL
        )
        assertTrue(afterArbitrary.lastActionLog.contains("do a silly backflip dance"))
        assertEquals("Basic / Dumb AI", com.example.ai.PlayerTwoSkill.CASUAL.label)
    }

    @Test
    fun coPilotVisionAnalyzerDetectsDangerAndDirectionalThreats() {
        val w = 12
        val h = 9
        val calmColor = (0xFF shl 24) or (40 shl 16) or (80 shl 8) or 120
        val redDangerColor = (0xFF shl 24) or (235 shl 16) or (20 shl 8) or 20
        val brightActionColor = (0xFF shl 24) or (240 shl 16) or (240 shl 8) or 240

        // Frame 1: calm blue-ish scene
        val calmGrid = IntArray(w * h) { calmColor }
        val (calmMetrics, prevGrid) = com.example.ai.GameVisionAnalyzer.analyzePixelGrid(
            pixels = calmGrid,
            width = w,
            height = h,
            previousGrid = null,
            gameTitle = "Roblox Sword Duel"
        )
        assertEquals(com.example.ai.CalloutUrgency.INFO, calmMetrics.urgency)

        // Frame 2: bright clash spike strictly on the LEFT third (x < 4)
        val leftSpikeGrid = IntArray(w * h) { idx ->
            val x = idx % w
            if (x < 4) brightActionColor else calmColor
        }
        val (leftMetrics, _) = com.example.ai.GameVisionAnalyzer.analyzePixelGrid(
            pixels = leftSpikeGrid,
            width = w,
            height = h,
            previousGrid = prevGrid,
            gameTitle = "Roblox Sword Duel"
        )
        assertEquals(com.example.ai.ThreatZone.LEFT, leftMetrics.hotZone)
        assertTrue(leftMetrics.spokenCallout.contains("LEFT", ignoreCase = true))

        // Frame 3: heavy crimson HP/damage vignette across screen -> CRITICAL callout
        val dangerGrid = IntArray(w * h) { redDangerColor }
        val (dangerMetrics, _) = com.example.ai.GameVisionAnalyzer.analyzePixelGrid(
            pixels = dangerGrid,
            width = w,
            height = h,
            previousGrid = prevGrid,
            gameTitle = "Roblox Sword Duel"
        )
        assertEquals(com.example.ai.CalloutUrgency.CRITICAL, dangerMetrics.urgency)
        assertTrue(dangerMetrics.dangerPercent >= 55)
    }

    @Test
    fun coPilotOrbPreferencesAndControlBusHaveSafeDefaults() {
        val prefs = com.example.data.preferences.AppPreferences()
        assertTrue(
            prefs.coPilotOrbSizeDp in
                com.example.data.preferences.AppPreferences.MIN_ORB_SIZE_DP..com.example.data.preferences.AppPreferences.MAX_ORB_SIZE_DP
        )
        assertTrue(
            prefs.coPilotOrbAlpha in
                com.example.data.preferences.AppPreferences.MIN_ORB_ALPHA..com.example.data.preferences.AppPreferences.MAX_ORB_ALPHA
        )
        assertTrue(prefs.coPilotFloatOverApps)
        assertFalse(com.example.ai.CoPilotOrbControlBus.isSystemOverlayShowing.value)
    }
}
