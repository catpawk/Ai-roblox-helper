package com.example.ai

import kotlin.random.Random

enum class ArenaGameType(val label: String, val subtitle: String) {
    SWORD_DUEL("Sword Duel", "Voice & Tap 1v1 Combat Arena"),
    TIC_TAC_TOE("Tic-Tac-Toe", "3×3 Minimax Player 2"),
    CONNECT_FOUR("Connect Four", "6×7 Tactical Player 2"),
    NIM("Nim Stones", "3-5-7 Optimal Nim-Sum P2"),
    ANY_GAME("Roblox & Any Game", "Voice Co-Pilot & Universal P2")
}

enum class PlayerTwoSkill(val label: String) {
    CASUAL("Basic / Dumb AI"),
    SMART("Smart AI")
}

data class TicTacToeState(
    val board: List<Int> = List(9) { 0 }, // 0=empty, 1=Player 1 (You), 2=Player 2 (AI)
    val winner: Int = 0, // 0=none, 1=You, 2=AI, 3=Draw
    val lastAiReason: String = "Tap any square to start. AI controls Player 2 (O).",
    val youScore: Int = 0,
    val aiScore: Int = 0
)

data class ConnectFourState(
    val grid: List<Int> = List(42) { 0 }, // 6 rows * 7 cols, row 0 = top
    val winner: Int = 0, // 0=none, 1=You, 2=AI, 3=Draw
    val lastAiCol: Int? = null,
    val lastAiReason: String = "Drop a disc in any column. AI controls Player 2.",
    val youScore: Int = 0,
    val aiScore: Int = 0
)

data class NimState(
    val piles: List<Int> = listOf(3, 5, 7),
    val winner: Int = 0, // 0=none, 1=You, 2=AI (last stone wins)
    val lastAiReason: String = "Take 1 or more stones from any single pile. Last stone wins!",
    val youScore: Int = 0,
    val aiScore: Int = 0
)

data class UniversalGameTurn(
    val id: Long = System.currentTimeMillis(),
    val gameTitle: String,
    val playerOneInput: String,
    val playerTwoMove: String,
    val usedLlm: Boolean
)

enum class SwordDuelAction(val label: String) {
    STEP_RIGHT("Walk Right"),
    STEP_LEFT("Walk Left"),
    DASH_TOWARD("Dash Closer"),
    SLASH("Sword Slash"),
    HEAVY_LUNGE("Heavy Lunge"),
    PARRY("Parry / Block"),
    DODGE_BACK("Dodge Back"),
    REST("Recover Stamina")
}

data class SwordDuelState(
    val playerPos: Int = 1, // 0..8 arena tiles
    val aiPos: Int = 6,
    val targetSpot: Int = 7, // Destination marker for voice navigation ("walk to 7")
    val playerHp: Int = 100,
    val aiHp: Int = 100,
    val playerStamina: Int = 100,
    val aiStamina: Int = 100,
    val playerGuardUp: Boolean = false,
    val aiGuardUp: Boolean = false,
    val turnNumber: Int = 0,
    val winner: Int = 0, // 0=active, 1=You/P1 won, 2=AI P2 won
    val autoPilotActive: Boolean = false,
    val lastActionLog: String = "Speak or tap: 'walk forward', 'walk to tile 7', 'slash', 'parry', or 'win duel for me'.",
    val youScore: Int = 0,
    val aiScore: Int = 0
)

object GamePlayerTwoEngine {

    private val TTT_LINES = listOf(
        listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
        listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
        listOf(0, 4, 8), listOf(2, 4, 6)
    )

    // --- TIC-TAC-TOE ---

    fun playTicTacToeMove(
        state: TicTacToeState,
        cellIndex: Int,
        skill: PlayerTwoSkill
    ): TicTacToeState {
        if (state.winner != 0 || cellIndex !in 0..8 || state.board[cellIndex] != 0) return state

        val afterP1 = state.board.toMutableList().apply { this[cellIndex] = 1 }
        val p1Winner = checkTicTacToeWinner(afterP1)
        if (p1Winner != 0) {
            return state.copy(
                board = afterP1,
                winner = p1Winner,
                lastAiReason = if (p1Winner == 1) "You completed 3 in a row!" else "Board full — Draw!",
                youScore = state.youScore + if (p1Winner == 1) 1 else 0
            )
        }

        val (aiMove, reason) = chooseTicTacToeAiMove(afterP1, skill)
        val afterP2 = afterP1.toMutableList().apply { this[aiMove] = 2 }
        val p2Winner = checkTicTacToeWinner(afterP2)

        return state.copy(
            board = afterP2,
            winner = p2Winner,
            lastAiReason = when (p2Winner) {
                2 -> "Player 2 played square ${aiMove + 1} and won!"
                3 -> "Player 2 played square ${aiMove + 1} — Draw!"
                else -> reason
            },
            aiScore = state.aiScore + if (p2Winner == 2) 1 else 0
        )
    }

    fun checkTicTacToeWinner(board: List<Int>): Int {
        for (line in TTT_LINES) {
            val a = board[line[0]]
            if (a != 0 && a == board[line[1]] && a == board[line[2]]) return a
        }
        return if (board.none { it == 0 }) 3 else 0
    }

    private fun chooseTicTacToeAiMove(board: List<Int>, skill: PlayerTwoSkill): Pair<Int, String> {
        val open = board.indices.filter { board[it] == 0 }
        if (skill == PlayerTwoSkill.CASUAL && Random.nextFloat() < 0.72f) {
            val pick = open.random()
            return pick to "Player 2 (Dumb AI) goofed and picked square ${pick + 1}."
        }

        // 1. Win immediately if possible
        for (idx in open) {
            val copy = board.toMutableList().apply { this[idx] = 2 }
            if (checkTicTacToeWinner(copy) == 2) {
                return idx to "Player 2 took square ${idx + 1} to win."
            }
        }
        // 2. Block Player 1 immediate win
        for (idx in open) {
            val copy = board.toMutableList().apply { this[idx] = 1 }
            if (checkTicTacToeWinner(copy) == 1) {
                return idx to "Player 2 blocked your winning threat at square ${idx + 1}."
            }
        }

        var bestScore = Int.MIN_VALUE
        var bestMove = open.first()
        for (idx in open) {
            val copy = board.toMutableList().apply { this[idx] = 2 }
            val score = minimaxTicTacToe(copy, isAiTurn = false, depth = 0)
            if (score > bestScore) {
                bestScore = score
                bestMove = idx
            }
        }
        val reason = when (bestMove) {
            4 -> "Player 2 claimed center square 5 for maximum line control."
            0, 2, 6, 8 -> "Player 2 secured corner square ${bestMove + 1}."
            else -> "Player 2 played square ${bestMove + 1} via minimax search."
        }
        return bestMove to reason
    }

    private fun minimaxTicTacToe(board: List<Int>, isAiTurn: Boolean, depth: Int): Int {
        return when (checkTicTacToeWinner(board)) {
            2 -> 10 - depth
            1 -> depth - 10
            3 -> 0
            else -> {
                val open = board.indices.filter { board[it] == 0 }
                if (isAiTurn) {
                    var best = Int.MIN_VALUE
                    for (idx in open) {
                        val copy = board.toMutableList().apply { this[idx] = 2 }
                        best = maxOf(best, minimaxTicTacToe(copy, false, depth + 1))
                    }
                    best
                } else {
                    var best = Int.MAX_VALUE
                    for (idx in open) {
                        val copy = board.toMutableList().apply { this[idx] = 1 }
                        best = minOf(best, minimaxTicTacToe(copy, true, depth + 1))
                    }
                    best
                }
            }
        }
    }

    // --- CONNECT FOUR (6 rows x 7 cols) ---

    fun dropConnectFourDisc(
        state: ConnectFourState,
        col: Int,
        skill: PlayerTwoSkill
    ): ConnectFourState {
        if (state.winner != 0 || col !in 0..6) return state
        val p1Row = findLowestEmptyRow(state.grid, col) ?: return state

        val afterP1 = state.grid.toMutableList().apply { this[p1Row * 7 + col] = 1 }
        val p1Win = checkConnectFourWinner(afterP1)
        if (p1Win != 0) {
            return state.copy(
                grid = afterP1,
                winner = p1Win,
                lastAiReason = if (p1Win == 1) "You connected 4 in a row!" else "Grid full — Draw!",
                youScore = state.youScore + if (p1Win == 1) 1 else 0
            )
        }

        val (aiCol, reason) = chooseConnectFourAiCol(afterP1, skill)
        val aiRow = findLowestEmptyRow(afterP1, aiCol) ?: return state
        val afterP2 = afterP1.toMutableList().apply { this[aiRow * 7 + aiCol] = 2 }
        val p2Win = checkConnectFourWinner(afterP2)

        return state.copy(
            grid = afterP2,
            winner = p2Win,
            lastAiCol = aiCol,
            lastAiReason = when (p2Win) {
                2 -> "Player 2 dropped in column ${aiCol + 1} and connected 4!"
                3 -> "Player 2 dropped in column ${aiCol + 1} — Draw!"
                else -> reason
            },
            aiScore = state.aiScore + if (p2Win == 2) 1 else 0
        )
    }

    private fun findLowestEmptyRow(grid: List<Int>, col: Int): Int? {
        for (r in 5 downTo 0) {
            if (grid[r * 7 + col] == 0) return r
        }
        return null
    }

    fun checkConnectFourWinner(grid: List<Int>): Int {
        // Horizontal, Vertical, Diagonal checks
        for (r in 0 until 6) {
            for (c in 0 until 7) {
                val p = grid[r * 7 + c]
                if (p == 0) continue
                if (c + 3 < 7 && p == grid[r * 7 + c + 1] && p == grid[r * 7 + c + 2] && p == grid[r * 7 + c + 3]) return p
                if (r + 3 < 6 && p == grid[(r + 1) * 7 + c] && p == grid[(r + 2) * 7 + c] && p == grid[(r + 3) * 7 + c]) return p
                if (r + 3 < 6 && c + 3 < 7 && p == grid[(r + 1) * 7 + c + 1] && p == grid[(r + 2) * 7 + c + 2] && p == grid[(r + 3) * 7 + c + 3]) return p
                if (r + 3 < 6 && c - 3 >= 0 && p == grid[(r + 1) * 7 + c - 1] && p == grid[(r + 2) * 7 + c - 2] && p == grid[(r + 3) * 7 + c - 3]) return p
            }
        }
        return if ((0 until 7).none { findLowestEmptyRow(grid, it) != null }) 3 else 0
    }

    private fun chooseConnectFourAiCol(grid: List<Int>, skill: PlayerTwoSkill): Pair<Int, String> {
        val validCols = (0 until 7).filter { findLowestEmptyRow(grid, it) != null }
        if (skill == PlayerTwoSkill.CASUAL && Random.nextFloat() < 0.72f) {
            val pick = validCols.random()
            return pick to "Player 2 (Dumb AI) dropped randomly into column ${pick + 1}."
        }

        // 1. Immediate win
        for (col in validCols) {
            val r = findLowestEmptyRow(grid, col) ?: continue
            val next = grid.toMutableList().apply { this[r * 7 + col] = 2 }
            if (checkConnectFourWinner(next) == 2) {
                return col to "Player 2 dropped in column ${col + 1} for 4-in-a-row."
            }
        }
        // 2. Immediate block
        for (col in validCols) {
            val r = findLowestEmptyRow(grid, col) ?: continue
            val next = grid.toMutableList().apply { this[r * 7 + col] = 1 }
            if (checkConnectFourWinner(next) == 1) {
                return col to "Player 2 blocked your 4-in-a-row threat in column ${col + 1}."
            }
        }

        // 3. 2-ply lookahead + center control scoring
        var bestScore = Int.MIN_VALUE
        var bestCol = validCols.first()
        val columnOrder = listOf(3, 2, 4, 1, 5, 0, 6).filter { it in validCols }

        for (col in columnOrder) {
            val r = findLowestEmptyRow(grid, col) ?: continue
            val next = grid.toMutableList().apply { this[r * 7 + col] = 2 }
            var score = scoreConnectFourBoard(next)

            // Check whether this move hands Player 1 an immediate win above it
            val p1Valid = (0 until 7).filter { findLowestEmptyRow(next, it) != null }
            val handsWin = p1Valid.any { p1Col ->
                val p1Row = findLowestEmptyRow(next, p1Col) ?: return@any false
                val p1Next = next.toMutableList().apply { this[p1Row * 7 + p1Col] = 1 }
                checkConnectFourWinner(p1Next) == 1
            }
            if (handsWin) score -= 900

            if (score > bestScore) {
                bestScore = score
                bestCol = col
            }
        }

        return bestCol to "Player 2 played column ${bestCol + 1} to build multi-line pressure."
    }

    private fun scoreConnectFourBoard(grid: List<Int>): Int {
        var score = 0
        // Center column bonus
        for (r in 0 until 6) {
            if (grid[r * 7 + 3] == 2) score += 6
            else if (grid[r * 7 + 3] == 1) score -= 4
        }
        // Evaluate all 4-cell windows
        fun evalWindow(cells: List<Int>) {
            val ai = cells.count { it == 2 }
            val p1 = cells.count { it == 1 }
            val empty = cells.count { it == 0 }
            if (ai == 3 && empty == 1) score += 28
            else if (ai == 2 && empty == 2) score += 6
            if (p1 == 3 && empty == 1) score -= 24
            else if (p1 == 2 && empty == 2) score -= 4
        }

        for (r in 0 until 6) {
            for (c in 0 until 7) {
                if (c + 3 < 7) evalWindow((0..3).map { grid[r * 7 + c + it] })
                if (r + 3 < 6) evalWindow((0..3).map { grid[(r + it) * 7 + c] })
                if (r + 3 < 6 && c + 3 < 7) evalWindow((0..3).map { grid[(r + it) * 7 + c + it] })
                if (r + 3 < 6 && c - 3 >= 0) evalWindow((0..3).map { grid[(r + it) * 7 + c - it] })
            }
        }
        return score
    }

    // --- NIM STONES ---

    fun playNimMove(
        state: NimState,
        pileIndex: Int,
        takeCount: Int,
        skill: PlayerTwoSkill
    ): NimState {
        if (state.winner != 0 || pileIndex !in state.piles.indices) return state
        val currentPile = state.piles[pileIndex]
        if (takeCount !in 1..currentPile) return state

        val afterP1 = state.piles.toMutableList().apply { this[pileIndex] = currentPile - takeCount }
        if (afterP1.all { it == 0 }) {
            return state.copy(
                piles = afterP1,
                winner = 1,
                lastAiReason = "You took the final stone and won!",
                youScore = state.youScore + 1
            )
        }

        val (aiPile, aiTake, reason) = chooseNimAiMove(afterP1, skill)
        val afterP2 = afterP1.toMutableList().apply { this[aiPile] = this[aiPile] - aiTake }
        val aiWon = afterP2.all { it == 0 }

        return state.copy(
            piles = afterP2,
            winner = if (aiWon) 2 else 0,
            lastAiReason = if (aiWon) {
                "Player 2 took the last $aiTake stone(s) from Pile ${aiPile + 1} and won!"
            } else {
                reason
            },
            aiScore = state.aiScore + if (aiWon) 1 else 0
        )
    }

    private fun chooseNimAiMove(piles: List<Int>, skill: PlayerTwoSkill): Triple<Int, Int, String> {
        val nonEmpty = piles.indices.filter { piles[it] > 0 }
        if (skill == PlayerTwoSkill.CASUAL && Random.nextFloat() < 0.72f) {
            val p = nonEmpty.random()
            val take = Random.nextInt(1, piles[p] + 1)
            return Triple(p, take, "Player 2 (Dumb AI) randomly took $take stone(s) from Pile ${p + 1}.")
        }

        val nimSum = piles.reduce { acc, i -> acc xor i }
        if (nimSum != 0) {
            for (idx in nonEmpty) {
                val target = piles[idx] xor nimSum
                if (target < piles[idx]) {
                    val take = piles[idx] - target
                    return Triple(
                        idx,
                        take,
                        "Player 2 took $take from Pile ${idx + 1} (leaving Nim-sum 0)."
                    )
                }
            }
        }
        val fallbackPile = nonEmpty.first()
        return Triple(
            fallbackPile,
            1,
            "Player 2 took 1 stone from Pile ${fallbackPile + 1}."
        )
    }

    // --- VOICE-CONTROLLED SWORD DUEL & ARENA NAVIGATION ---

    fun parseSwordDuelVoiceCommand(
        spokenText: String,
        currentState: SwordDuelState
    ): Pair<SwordDuelAction?, Int?> {
        val lower = spokenText.lowercase().trim()
        fun hasAnyWord(vararg terms: String): Boolean =
            terms.any { term -> Regex("""\b${Regex.escape(term)}\b""").containsMatchIn(lower) }

        // Explicit destination spot e.g. "walk to tile 7", "go to spot 4", "walk to 8"
        val spotMatch = Regex("""\b(?:to|tile|spot|place|zone)\s*(\d+)\b""").find(lower)
        val spotNum = spotMatch?.groupValues?.get(1)?.toIntOrNull()?.let { (it - 1).coerceIn(0, 8) }
        if (spotNum != null) {
            return null to spotNum
        }

        // Autonomous win / play-for-me command
        if (hasAnyWord("win", "auto", "autopilot", "play for me", "take over", "beat him", "defeat")) {
            return chooseAutoPilotSwordAction(currentState) to null
        }

        val action = when {
            hasAnyWord("lunge", "heavy", "power", "finish", "stab") -> SwordDuelAction.HEAVY_LUNGE
            hasAnyWord("slash", "sword", "attack", "strike", "swing", "hit", "fight", "duel") -> SwordDuelAction.SLASH
            hasAnyWord("parry", "block", "shield", "defend", "guard") -> SwordDuelAction.PARRY
            hasAnyWord("dodge", "evade", "roll", "jump back") -> SwordDuelAction.DODGE_BACK
            hasAnyWord("dash", "sprint", "charge", "rush", "run toward") -> SwordDuelAction.DASH_TOWARD
            hasAnyWord("back", "left", "retreat", "away") -> SwordDuelAction.STEP_LEFT
            hasAnyWord("walk", "forward", "right", "move", "approach", "go", "step") -> {
                if (currentState.playerPos < currentState.aiPos) SwordDuelAction.STEP_RIGHT
                else SwordDuelAction.STEP_LEFT
            }
            hasAnyWord("rest", "recover", "breathe", "stamina") -> SwordDuelAction.REST
            else -> null
        }
        return action to null
    }

    fun walkPlayerTowardSpot(
        state: SwordDuelState,
        targetTile: Int,
        skill: PlayerTwoSkill
    ): SwordDuelState {
        if (state.winner != 0) return state
        val clamped = targetTile.coerceIn(0, 8)
        val updatedState = state.copy(targetSpot = clamped)
        val action = when {
            clamped > state.playerPos -> if (clamped - state.playerPos >= 2) SwordDuelAction.DASH_TOWARD else SwordDuelAction.STEP_RIGHT
            clamped < state.playerPos -> SwordDuelAction.STEP_LEFT
            else -> SwordDuelAction.REST
        }
        return playSwordDuelTurn(updatedState, action, skill)
    }

    fun chooseAutoPilotSwordAction(state: SwordDuelState): SwordDuelAction {
        val dist = kotlin.math.abs(state.aiPos - state.playerPos)
        return when {
            state.playerStamina < 20 -> SwordDuelAction.REST
            dist > 2 && state.playerStamina >= 25 -> SwordDuelAction.DASH_TOWARD
            dist > 1 -> if (state.playerPos < state.aiPos) SwordDuelAction.STEP_RIGHT else SwordDuelAction.STEP_LEFT
            state.aiGuardUp && state.playerStamina >= 30 -> SwordDuelAction.HEAVY_LUNGE // Heavy lunge breaks guard
            state.aiStamina >= 30 && state.turnNumber % 3 == 2 -> SwordDuelAction.PARRY // Anticipate counter
            state.playerStamina >= 28 && state.aiHp <= 30 -> SwordDuelAction.HEAVY_LUNGE
            else -> SwordDuelAction.SLASH
        }
    }

    /**
     * Executes ANY free-form user command inside the game arena (movement, healing, special attacks,
     * emotes, or custom sandbox actions) so nothing is refused, while Player 2 remains Basic/Dumb by default.
     */
    fun executeCustomInGameCommand(
        state: SwordDuelState,
        commandText: String,
        skill: PlayerTwoSkill
    ): SwordDuelState {
        if (state.winner != 0) return state
        val clean = commandText.trim()
        if (clean.isEmpty()) return state

        val (parsedAction, parsedSpot) = parseSwordDuelVoiceCommand(clean, state)
        if (parsedSpot != null) {
            return walkPlayerTowardSpot(state, parsedSpot, skill)
        }
        if (parsedAction != null) {
            return playSwordDuelTurn(state, parsedAction, skill)
        }

        val lower = clean.lowercase()
        fun hasAnyWord(vararg terms: String): Boolean =
            terms.any { term -> Regex("""\b${Regex.escape(term)}\b""").containsMatchIn(lower) }

        var pPos = state.playerPos
        var aPos = state.aiPos
        var pHp = state.playerHp
        var aHp = state.aiHp
        var pStam = state.playerStamina
        var pGuard = false
        var aGuard = state.aiGuardUp
        val log = mutableListOf<String>()

        when {
            hasAnyWord("heal", "potion", "eat", "drink", "medkit", "bandage", "food", "shield", "armor", "buff") -> {
                pHp = (pHp + 20).coerceAtMost(100)
                pStam = (pStam + 15).coerceAtMost(100)
                pGuard = hasAnyWord("shield", "armor", "buff")
                log += "Action '$clean': +20 HP & +15 Stamina" + if (pGuard) " + Shield up!" else "!"
            }
            hasAnyWord("jump", "climb", "teleport", "tp", "warp", "fly", "hop", "sneak", "parkour", "obby") -> {
                val desired = if (pPos < aPos) (pPos + 2).coerceAtMost(8) else (pPos - 2).coerceAtLeast(0)
                pPos = if (desired == aPos) (if (desired > 0) desired - 1 else desired + 1) else desired
                pStam = (pStam - 6).coerceAtLeast(0)
                log += "Action '$clean': Leaped to tile ${pPos + 1}!"
            }
            hasAnyWord("spin", "fire", "magic", "blast", "ultimate", "ult", "throw", "kick", "push", "freeze", "combo", "nuke") -> {
                val dist = kotlin.math.abs(pPos - aPos)
                if (dist <= 3) {
                    val dmg = if (aGuard) 10 else 16
                    aHp = (aHp - dmg).coerceAtLeast(0)
                    aGuard = false
                    val knockDir = if (aPos >= pPos) 1 else -1
                    val knocked = (aPos + knockDir).coerceIn(0, 8)
                    if (knocked != pPos) aPos = knocked
                    log += "Action '$clean': Hit P2 for $dmg dmg and knocked to tile ${aPos + 1}!"
                } else {
                    pStam = (pStam + 10).coerceAtMost(100)
                    log += "Action '$clean': Unleashed energy across the arena!"
                }
            }
            else -> {
                pStam = (pStam + 10).coerceAtMost(100)
                log += "You did '$clean' in-game! (+10 Stamina)"
            }
        }

        if (aHp <= 0) {
            return state.copy(
                playerPos = pPos,
                aiPos = aPos,
                playerHp = pHp,
                aiHp = 0,
                playerStamina = pStam,
                playerGuardUp = false,
                aiGuardUp = false,
                turnNumber = state.turnNumber + 1,
                winner = 1,
                autoPilotActive = false,
                lastActionLog = log.joinToString(" ") + " You won the duel!",
                youScore = state.youScore + 1
            )
        }

        return applyAiReactionTurn(
            baseState = state,
            pPos = pPos,
            aPosInit = aPos,
            pHpInit = pHp,
            aHp = aHp,
            pStam = pStam,
            aStamInit = state.aiStamina,
            pGuard = pGuard,
            skill = skill,
            log = log
        )
    }

    fun playSwordDuelTurn(
        state: SwordDuelState,
        playerAction: SwordDuelAction,
        skill: PlayerTwoSkill
    ): SwordDuelState {
        if (state.winner != 0) return state

        var pPos = state.playerPos
        var aPos = state.aiPos
        var pHp = state.playerHp
        var aHp = state.aiHp
        var pStam = state.playerStamina
        val aStam = state.aiStamina
        var pGuard = false
        var aGuard = state.aiGuardUp
        val log = mutableListOf<String>()

        // 1. Player 1 executes chosen action
        when (playerAction) {
            SwordDuelAction.STEP_RIGHT -> {
                val next = (pPos + 1).coerceAtMost(8)
                if (next != aPos) pPos = next
                pStam = (pStam + 8).coerceAtMost(100)
                log += "You walked to tile ${pPos + 1}."
            }
            SwordDuelAction.STEP_LEFT -> {
                val next = (pPos - 1).coerceAtLeast(0)
                if (next != aPos) pPos = next
                pStam = (pStam + 8).coerceAtMost(100)
                log += "You stepped back to tile ${pPos + 1}."
            }
            SwordDuelAction.DASH_TOWARD -> {
                if (pStam >= 15) {
                    pStam -= 15
                    val dir = if (aPos > pPos) 1 else -1
                    var dest = pPos
                    repeat(2) {
                        val candidate = (dest + dir).coerceIn(0, 8)
                        if (candidate != aPos) dest = candidate
                    }
                    pPos = dest
                    log += "You dashed to tile ${pPos + 1}."
                } else {
                    log += "Low stamina — couldn't dash."
                }
            }
            SwordDuelAction.SLASH -> {
                if (pStam >= 12) {
                    pStam -= 12
                    if (kotlin.math.abs(pPos - aPos) <= 1) {
                        val dmg = if (aGuard) 7 else 18
                        aHp = (aHp - dmg).coerceAtLeast(0)
                        aGuard = false
                        log += "Sword Slash hit P2 for $dmg dmg!"
                    } else {
                        log += "Sword Slash missed (move closer to reach P2)."
                    }
                } else {
                    log += "Out of stamina to slash."
                }
            }
            SwordDuelAction.HEAVY_LUNGE -> {
                if (pStam >= 25) {
                    pStam -= 25
                    if (kotlin.math.abs(pPos - aPos) <= 2) {
                        val dmg = if (aGuard) 24 else 28 // Pierces guard!
                        aHp = (aHp - dmg).coerceAtLeast(0)
                        aGuard = false
                        log += "Heavy Lunge broke through for $dmg dmg!"
                    } else {
                        log += "Heavy Lunge fell short of P2."
                    }
                } else {
                    log += "Need 25 stamina for Heavy Lunge."
                }
            }
            SwordDuelAction.PARRY -> {
                if (pStam >= 8) {
                    pStam -= 8
                    pGuard = true
                    log += "You raised your sword to parry."
                } else {
                    log += "Too tired to hold guard."
                }
            }
            SwordDuelAction.DODGE_BACK -> {
                if (pStam >= 12) {
                    pStam -= 12
                    val dir = if (pPos <= aPos) -1 else 1
                    pPos = (pPos + dir).coerceIn(0, 8)
                    log += "You dodged back to tile ${pPos + 1}."
                } else {
                    log += "Out of stamina to dodge."
                }
            }
            SwordDuelAction.REST -> {
                pStam = (pStam + 30).coerceAtMost(100)
                log += "You caught your breath (+30 stamina)."
            }
        }

        if (aHp <= 0) {
            return state.copy(
                playerPos = pPos,
                aiPos = aPos,
                playerHp = pHp,
                aiHp = 0,
                playerStamina = pStam,
                aiStamina = aStam,
                playerGuardUp = false,
                aiGuardUp = false,
                turnNumber = state.turnNumber + 1,
                winner = 1,
                autoPilotActive = false,
                lastActionLog = log.joinToString(" ") + " You won the sword duel!",
                youScore = state.youScore + 1
            )
        }

        return applyAiReactionTurn(
            baseState = state,
            pPos = pPos,
            aPosInit = aPos,
            pHpInit = pHp,
            aHp = aHp,
            pStam = pStam,
            aStamInit = aStam,
            pGuard = pGuard,
            skill = skill,
            log = log
        )
    }

    private fun applyAiReactionTurn(
        baseState: SwordDuelState,
        pPos: Int,
        aPosInit: Int,
        pHpInit: Int,
        aHp: Int,
        pStam: Int,
        aStamInit: Int,
        pGuard: Boolean,
        skill: PlayerTwoSkill,
        log: MutableList<String>
    ): SwordDuelState {
        var aPos = aPosInit
        var pHp = pHpInit
        var aStam = aStamInit
        var aGuard = false

        val aiAction = chooseSwordDuelAiReaction(
            pPos = pPos,
            aPos = aPos,
            aStam = aStam,
            pHp = pHp,
            skill = skill
        )
        when (aiAction) {
            SwordDuelAction.STEP_LEFT, SwordDuelAction.STEP_RIGHT -> {
                val dir = if (skill == PlayerTwoSkill.CASUAL && Random.nextFloat() < 0.4f) {
                    if (pPos < aPos) 1 else -1 // Dumb AI sometimes walks the wrong way
                } else {
                    if (pPos < aPos) -1 else 1
                }
                val candidate = (aPos + dir).coerceIn(0, 8)
                if (candidate != pPos) aPos = candidate
                aStam = (aStam + 8).coerceAtMost(100)
                log += "AI P2 moved to tile ${aPos + 1}."
            }
            SwordDuelAction.SLASH -> {
                aStam = (aStam - 12).coerceAtLeast(0)
                if (kotlin.math.abs(pPos - aPos) <= 1) {
                    if (pGuard) {
                        aStam = (aStam - 10).coerceAtLeast(0)
                        log += "You PARRIED AI P2's slash!"
                    } else {
                        val dmg = if (skill == PlayerTwoSkill.SMART) 16 else 8
                        pHp = (pHp - dmg).coerceAtLeast(0)
                        log += "AI P2 slashed you for $dmg dmg."
                    }
                } else {
                    log += "AI P2 swung at thin air."
                }
            }
            SwordDuelAction.HEAVY_LUNGE -> {
                aStam = (aStam - 22).coerceAtLeast(0)
                if (kotlin.math.abs(pPos - aPos) <= 2) {
                    val dmg = if (pGuard) 14 else 24
                    pHp = (pHp - dmg).coerceAtLeast(0)
                    log += "AI P2 lunged for $dmg dmg!"
                } else {
                    log += "AI P2 lunged out of range."
                }
            }
            SwordDuelAction.PARRY -> {
                aStam = (aStam - 8).coerceAtLeast(0)
                aGuard = true
                log += "AI P2 raised sword guard."
            }
            SwordDuelAction.DODGE_BACK -> {
                aStam = (aStam - 10).coerceAtLeast(0)
                val dir = if (aPos >= pPos) 1 else -1
                aPos = (aPos + dir).coerceIn(0, 8)
                log += "AI P2 dodged to tile ${aPos + 1}."
            }
            SwordDuelAction.REST -> {
                aStam = (aStam + 28).coerceAtMost(100)
                log += "AI P2 goofed off and rested."
            }
            SwordDuelAction.DASH_TOWARD -> {
                aStam = (aStam - 15).coerceAtLeast(0)
                val dir = if (pPos < aPos) -1 else 1
                val step1 = (aPos + dir).coerceIn(0, 8)
                if (step1 != pPos) aPos = step1
                val step2 = (aPos + dir).coerceIn(0, 8)
                if (step2 != pPos) aPos = step2
                log += "AI P2 dashed to tile ${aPos + 1}."
            }
        }

        val finalWinner = if (pHp <= 0) 2 else 0
        if (finalWinner == 2) log += " AI Player 2 won the duel!"

        return baseState.copy(
            playerPos = pPos,
            aiPos = aPos,
            playerHp = pHp,
            aiHp = aHp,
            playerStamina = pStam,
            aiStamina = aStam,
            playerGuardUp = pGuard,
            aiGuardUp = aGuard,
            turnNumber = baseState.turnNumber + 1,
            winner = finalWinner,
            autoPilotActive = if (finalWinner != 0) false else baseState.autoPilotActive,
            lastActionLog = log.joinToString(" "),
            aiScore = baseState.aiScore + if (finalWinner == 2) 1 else 0
        )
    }

    private fun chooseSwordDuelAiReaction(
        pPos: Int,
        aPos: Int,
        aStam: Int,
        pHp: Int,
        skill: PlayerTwoSkill
    ): SwordDuelAction {
        val dist = kotlin.math.abs(pPos - aPos)
        if (skill == PlayerTwoSkill.CASUAL && Random.nextFloat() < 0.75f) {
            return when (Random.nextInt(4)) {
                0 -> SwordDuelAction.SLASH // Often whiffs out of range
                1 -> SwordDuelAction.REST // Wastes turns resting
                2 -> SwordDuelAction.DODGE_BACK // Backs away aimlessly
                else -> SwordDuelAction.STEP_LEFT
            }
        }
        return when {
            aStam < 14 -> SwordDuelAction.REST
            dist > 2 && aStam >= 20 -> SwordDuelAction.DASH_TOWARD
            dist > 1 -> SwordDuelAction.STEP_LEFT
            dist == 1 && pHp <= 24 && aStam >= 22 -> SwordDuelAction.HEAVY_LUNGE
            dist == 1 && Random.nextFloat() < 0.28f -> SwordDuelAction.PARRY
            dist == 1 -> SwordDuelAction.SLASH
            else -> SwordDuelAction.STEP_LEFT
        }
    }
}
