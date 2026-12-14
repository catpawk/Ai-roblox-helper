package com.example.ai

import com.example.data.knowledge.OfflineMathEvaluator
import com.example.data.local.KnowledgeArticleEntity
import com.example.data.local.TaskItemEntity

enum class TaskExecutionType(val label: String) {
    CHECKLIST("Checklist Created"),
    MATH_SOLVED("Calculation Completed"),
    MESSAGE_DRAFTED("Message Drafted"),
    NOTE_SAVED("Saved to Knowledge Vault"),
    TIMER_STARTED("Focus Timer Started")
}

data class ExecutedTaskAction(
    val id: Long = System.currentTimeMillis(),
    val request: String,
    val actionType: TaskExecutionType,
    val summary: String,
    val copyableText: String? = null,
    val timerMinutes: Int? = null
)

object OfflineTaskPlanner {

    private val TIMER_REGEX = Regex("""(\d+)\s*(?:min|minute|minutes|m)\b""", RegexOption.IGNORE_CASE)

    fun extractTimerMinutes(request: String): Int? {
        val lower = request.lowercase()
        val wantsTimer = listOf("timer", "pomodoro", "countdown", "alarm", "remind").any { it in lower }
        if (!wantsTimer) return null
        val match = TIMER_REGEX.find(request)
        return match?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 180) ?: 10
    }

    fun looksLikeMessageDraft(request: String): Boolean {
        val lower = request.lowercase()
        return listOf("write a text", "draft", "reply", "email", "message", "apology", "invite", "text telling")
            .any { it in lower }
    }

    fun looksLikeSaveNote(request: String): Boolean {
        val lower = request.lowercase()
        return listOf("save to", "remember this", "save note", "bookmark", "add note", "store this")
            .any { it in lower }
    }

    fun parseChecklistSteps(aiOutput: String, fallbackTitle: String): List<TaskItemEntity> {
        val lines = aiOutput.lineSequence()
            .map { line ->
                line.trim()
                    .removePrefix("- ")
                    .removePrefix("* ")
                    .replace(Regex("^\\d+[.)]\\s*"), "")
                    .trim()
            }
            .filter { it.length in 3..140 }
            .distinct()
            .take(6)
            .toList()

        val chosen = if (lines.isNotEmpty()) lines else listOf(fallbackTitle.take(80))
        return chosen.map { step ->
            TaskItemEntity(
                title = step,
                details = "Created by GemAI Offline Task Doer",
                category = "AI Executed",
                isCompleted = false,
                createdByAi = true
            )
        }
    }

    fun buildOfflineBillSplit(request: String): String? {
        val lower = request.lowercase()
        if ("split" !in lower && "bill" !in lower && "tip" !in lower) return null
        val numbers = Regex("""\d+(?:\.\d+)?""").findAll(request).mapNotNull { it.value.toDoubleOrNull() }.toList()
        if (numbers.size < 2) return null

        val bill = numbers[0]
        val people = numbers.firstOrNull { it in 2.0..50.0 && it != bill } ?: numbers[1]
        val tipMatch = Regex("""(\d+(?:\.\d+)?)\s*%""").find(request)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0

        val tipAmount = bill * (tipMatch / 100.0)
        val total = bill + tipAmount
        val perPerson = total / people.coerceAtLeast(1.0)
        return "Bill: $${String.format("%.2f", bill)} | Tip (${String.format("%.0f", tipMatch)}%): $${String.format("%.2f", tipAmount)} | Total: $${String.format("%.2f", total)} | Each (${people.toInt()} people): $${String.format("%.2f", perPerson)}"
    }

    fun buildDeterministicFallbackChecklist(request: String): List<TaskItemEntity> {
        val lower = request.lowercase()
        val steps = when {
            "grocery" in lower || "pasta" in lower || "cook" in lower -> listOf(
                "Check pantry for existing staples",
                "List fresh produce and proteins needed",
                "Group items by store aisle",
                "Check off ingredients as you shop"
            )
            "study" in lower || "exam" in lower || "test" in lower -> listOf(
                "List key topics and weak areas (10 min)",
                "Review core concepts and formulas",
                "Solve 5 practice problems without notes",
                "Review mistakes and summarize key takeaways"
            )
            "clean" in lower || "organize" in lower -> listOf(
                "Clear trash and dishes first",
                "Sort clothes and loose items into piles",
                "Wipe desk and flat surfaces",
                "Put sorted items back in their places"
            )
            else -> listOf(
                "Clarify the goal for: ${request.take(45)}",
                "Gather required materials or info",
                "Complete the first 10-minute action step",
                "Review and mark complete"
            )
        }
        return steps.map {
            TaskItemEntity(
                title = it,
                details = "Offline action plan",
                category = "AI Executed",
                createdByAi = true
            )
        }
    }

    fun buildKnowledgeArticleFromTask(request: String, content: String): KnowledgeArticleEntity {
        val title = request
            .replace(Regex("(?i)save to my offline notes|save note|save to vault|remember this|:"), "")
            .trim()
            .take(50)
            .ifBlank { "Saved Offline Reference" }
        return KnowledgeArticleEntity(
            title = title,
            category = "AI Saved Note",
            summary = content.take(180),
            content = content,
            sourceUrl = "local://ai-task-agent",
            isPreseeded = false,
            sizeBytes = (title.length + content.length).toLong() * 2L
        )
    }

    fun evaluateDirectMath(request: String): String? {
        return buildOfflineBillSplit(request) ?: OfflineMathEvaluator.evaluateIfApplicable(request)
    }
}
