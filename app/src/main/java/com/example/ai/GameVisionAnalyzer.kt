package com.example.ai

import android.graphics.Bitmap
import kotlin.math.abs

enum class CalloutUrgency(val label: String) {
    CRITICAL("CRITICAL"),
    TACTICAL("TACTICAL"),
    INFO("OBSERVING")
}

enum class ThreatZone(val label: String) {
    LEFT("Left Flank"),
    CENTER("Center Clash"),
    RIGHT("Right Flank"),
    BALANCED("All Clear / Scanning")
}

data class GameVisionMetrics(
    val dangerPercent: Int = 0,
    val motionPercent: Int = 0,
    val sceneShiftPercent: Int = 0,
    val hotZone: ThreatZone = ThreatZone.BALANCED,
    val urgency: CalloutUrgency = CalloutUrgency.INFO,
    val spokenCallout: String = "",
    val tacticalDetail: String = "",
    val telemetrySummary: String = ""
)

data class CoPilotCalloutEntry(
    val id: Long = System.currentTimeMillis(),
    val timestampMs: Long = System.currentTimeMillis(),
    val urgency: CalloutUrgency,
    val source: String,
    val headline: String,
    val detail: String
)

data class CoPilotVisionUiState(
    val isWatchingScreen: Boolean = false,
    val autoSpeakCallouts: Boolean = true,
    val useLlmRefinement: Boolean = true,
    val lastSourceLabel: String = "Idle",
    val framesAnalyzed: Int = 0,
    val latestMetrics: GameVisionMetrics = GameVisionMetrics(),
    val latestCallout: CoPilotCalloutEntry? = null,
    val calloutHistory: List<CoPilotCalloutEntry> = emptyList(),
    val statusNote: String? = null
)

/**
 * Lightweight, 100% offline visual frame analyzer tuned for 4 GB RAM devices.
 * Samples frames down to a tiny grid (~48x27) to detect HUD danger/damage flashes,
 * left/center/right combat motion, hazard zones, and scene transitions in < 10 ms.
 */
object GameVisionAnalyzer {

    private const val SAMPLE_W = 48
    private const val SAMPLE_H = 27

    fun analyzeBitmap(
        bitmap: Bitmap,
        previousGrid: IntArray?,
        gameTitle: String
    ): Pair<GameVisionMetrics, IntArray> {
        val scaled = if (bitmap.width == SAMPLE_W && bitmap.height == SAMPLE_H) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, SAMPLE_W, SAMPLE_H, false)
        }
        val pixels = IntArray(SAMPLE_W * SAMPLE_H)
        scaled.getPixels(pixels, 0, SAMPLE_W, 0, 0, SAMPLE_W, SAMPLE_H)
        if (scaled !== bitmap) {
            scaled.recycle()
        }
        return analyzePixelGrid(
            pixels = pixels,
            width = SAMPLE_W,
            height = SAMPLE_H,
            previousGrid = previousGrid,
            gameTitle = gameTitle
        )
    }

    fun analyzePixelGrid(
        pixels: IntArray,
        width: Int,
        height: Int,
        previousGrid: IntArray?,
        gameTitle: String
    ): Pair<GameVisionMetrics, IntArray> {
        val total = (width * height).coerceAtLeast(1)
        if (pixels.isEmpty()) {
            return GameVisionMetrics() to IntArray(0)
        }

        var redDangerCount = 0
        var hazardWarmCount = 0
        var motionSum = 0L
        var leftEnergy = 0L
        var centerEnergy = 0L
        var rightEnergy = 0L
        var luminanceSum = 0L
        var prevLuminanceSum = 0L

        val hasPrev = previousGrid != null && previousGrid.size == pixels.size
        val thirdW = (width / 3).coerceAtLeast(1)

        for (y in 0 until height) {
            val isEdgeOrHud = y <= height / 5 || y >= (height * 4) / 5
            for (x in 0 until width) {
                val idx = y * width + x
                val c = pixels[idx]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val lum = (r * 3 + g * 6 + b) / 10
                luminanceSum += lum

                // Crimson / low-HP flash / red enemy highlight detection
                val isCrimson = r >= 155 && r > g + 55 && r > b + 55
                if (isCrimson) {
                    redDangerCount += if (isEdgeOrHud) 2 else 1
                }
                // Bright orange/lava/hazard glow in lower arena corridor
                val isHazard = y > height / 2 && r >= 190 && g in 80..175 && b < 85
                if (isHazard) {
                    hazardWarmCount++
                }

                var pixelDelta = 0
                if (hasPrev) {
                    val pc = previousGrid!![idx]
                    val pr = (pc shr 16) and 0xFF
                    val pg = (pc shr 8) and 0xFF
                    val pb = pc and 0xFF
                    prevLuminanceSum += (pr * 3 + pg * 6 + pb) / 10
                    pixelDelta = (abs(r - pr) + abs(g - pg) + abs(b - pb)) / 3
                    if (pixelDelta > 18) {
                        motionSum += pixelDelta
                    }
                } else if (isCrimson || isHazard) {
                    pixelDelta = 60
                }

                val zoneWeight = pixelDelta + if (isCrimson) 36 else 0
                when {
                    x < thirdW -> leftEnergy += zoneWeight
                    x < thirdW * 2 -> centerEnergy += zoneWeight
                    else -> rightEnergy += zoneWeight
                }
            }
        }

        val dangerPercent = ((redDangerCount * 100f) / (total * 0.45f)).toInt().coerceIn(0, 100)
        val hazardPercent = ((hazardWarmCount * 100f) / (total * 0.25f)).toInt().coerceIn(0, 100)
        val effectiveDanger = maxOf(dangerPercent, hazardPercent)

        val motionPercent = if (hasPrev) {
            ((motionSum * 100f) / (total * 45f)).toInt().coerceIn(0, 100)
        } else {
            0
        }

        val sceneShiftPercent = if (hasPrev) {
            val avgLum = luminanceSum / total
            val prevLum = prevLuminanceSum / total
            ((abs(avgLum - prevLum) * 100f) / 110f).toInt().coerceIn(0, 100)
        } else {
            0
        }

        val maxZoneEnergy = maxOf(leftEnergy, centerEnergy, rightEnergy)
        val hotZone = when {
            maxZoneEnergy < total * 3 -> ThreatZone.BALANCED
            centerEnergy >= leftEnergy && centerEnergy >= rightEnergy -> ThreatZone.CENTER
            leftEnergy >= rightEnergy -> ThreatZone.LEFT
            else -> ThreatZone.RIGHT
        }

        val isSwordOrCombat = gameTitle.contains("sword", ignoreCase = true) ||
            gameTitle.contains("duel", ignoreCase = true) ||
            gameTitle.contains("fight", ignoreCase = true) ||
            gameTitle.contains("roblox", ignoreCase = true)

        val isObbyOrParkour = gameTitle.contains("obby", ignoreCase = true) ||
            gameTitle.contains("parkour", ignoreCase = true) ||
            gameTitle.contains("quest", ignoreCase = true)

        val (urgency, spoken, detail) = buildSmartCallout(
            effectiveDanger = effectiveDanger,
            dangerCrimson = dangerPercent,
            hazardWarm = hazardPercent,
            motionPercent = motionPercent,
            sceneShiftPercent = sceneShiftPercent,
            hotZone = hotZone,
            isSwordOrCombat = isSwordOrCombat,
            isObbyOrParkour = isObbyOrParkour,
            gameTitle = gameTitle
        )

        val summary = "Game='$gameTitle', Danger=$effectiveDanger%, Motion=$motionPercent%, SceneShift=$sceneShiftPercent%, HotZone=${hotZone.label}"

        val metrics = GameVisionMetrics(
            dangerPercent = effectiveDanger,
            motionPercent = motionPercent,
            sceneShiftPercent = sceneShiftPercent,
            hotZone = hotZone,
            urgency = urgency,
            spokenCallout = spoken,
            tacticalDetail = detail,
            telemetrySummary = summary
        )
        return metrics to pixels.copyOf()
    }

    private fun buildSmartCallout(
        effectiveDanger: Int,
        dangerCrimson: Int,
        hazardWarm: Int,
        motionPercent: Int,
        sceneShiftPercent: Int,
        hotZone: ThreatZone,
        isSwordOrCombat: Boolean,
        isObbyOrParkour: Boolean,
        gameTitle: String
    ): Triple<CalloutUrgency, String, String> {
        return when {
            dangerCrimson >= 55 -> Triple(
                CalloutUrgency.CRITICAL,
                "Low HP warning! Back off and heal or parry!",
                "High crimson/damage flash ($dangerCrimson%) on screen edges or HP bar. Disengage from ${hotZone.label}, recover stamina, and guard before re-engaging."
            )
            hazardWarm >= 55 && isObbyOrParkour -> Triple(
                CalloutUrgency.CRITICAL,
                "Kill-brick hazard ahead! Shift-lock and jump clean!",
                "Bright hazard glow detected in the lower path ($hazardWarm%). Align camera straight and tap jump smoothly."
            )
            motionPercent >= 45 -> when (hotZone) {
                ThreatZone.LEFT -> Triple(
                    CalloutUrgency.TACTICAL,
                    if (isSwordOrCombat) "Threat on LEFT! Strafe right and counter-lunge!" else "Heavy movement on LEFT! Shift right!",
                    "High action spike ($motionPercent%) concentrated on your left flank. Circle clockwise to protect your hitbox."
                )
                ThreatZone.RIGHT -> Triple(
                    CalloutUrgency.TACTICAL,
                    if (isSwordOrCombat) "Threat on RIGHT! Guard left and swing wide!" else "Heavy movement on RIGHT! Evade left!",
                    "High action spike ($motionPercent%) on your right flank. Angle your camera and strike across the gap."
                )
                ThreatZone.CENTER -> Triple(
                    CalloutUrgency.TACTICAL,
                    if (isSwordOrCombat) "Center clash! Jump-strafe and time your lunge!" else "Action dead ahead! Dodge or time your jump!",
                    "Fast center-screen clash ($motionPercent% motion). Avoid walking straight into a head-on lunge."
                )
                ThreatZone.BALANCED -> Triple(
                    CalloutUrgency.TACTICAL,
                    "Fast scene action! Stay mobile and watch cooldowns!",
                    "Screen-wide motion burst ($motionPercent%). Keep moving and scan for flanking players."
                )
            }
            sceneShiftPercent >= 38 -> Triple(
                CalloutUrgency.INFO,
                "New zone detected in $gameTitle — reset camera!",
                "Major visual transition ($sceneShiftPercent% shift). Check spawn/checkpoint safety and align Shift-Lock."
            )
            effectiveDanger >= 28 -> Triple(
                CalloutUrgency.TACTICAL,
                "Watch ${hotZone.label.lowercase()} — danger nearby!",
                "Moderate red/hazard cue ($effectiveDanger%) around ${hotZone.label}. Keep spacing wide."
            )
            else -> Triple(
                CalloutUrgency.INFO,
                "Path looks clear — hold spacing and advance.",
                "Watching $gameTitle: low threat ($effectiveDanger%), steady motion ($motionPercent%). Ready for sudden clashes."
            )
        }
    }
}
