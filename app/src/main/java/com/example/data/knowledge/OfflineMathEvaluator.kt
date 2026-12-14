package com.example.data.knowledge

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Deterministic offline math & unit-conversion helper so small 4-bit on-device LLMs
 * get exact numerical ground truth without any internet connection.
 */
object OfflineMathEvaluator {

    private val ARITHMETIC_PATTERN = Regex(
        """(?<![a-zA-Z0-9.])((?:\d+(?:\.\d+)?|\([^()]+\))(?:\s*[+\-*/^]\s*(?:\d+(?:\.\d+)?|\([^()]+\)))+)(?![a-zA-Z0-9.])"""
    )

    private val PERCENT_PATTERN = Regex(
        """(\d+(?:\.\d+)?)\s*%\s*of\s*(\d+(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE
    )

    private val SQRT_PATTERN = Regex(
        """(?:sqrt|square root of)\s*\(?\s*(\d+(?:\.\d+)?)\s*\)?""",
        RegexOption.IGNORE_CASE
    )

    private val TEMP_C_TO_F = Regex("""(-?\d+(?:\.\d+)?)\s*°?\s*(?:c|celsius)\s*(?:to|in)\s*°?\s*(?:f|fahrenheit)""", RegexOption.IGNORE_CASE)
    private val TEMP_F_TO_C = Regex("""(-?\d+(?:\.\d+)?)\s*°?\s*(?:f|fahrenheit)\s*(?:to|in)\s*°?\s*(?:c|celsius)""", RegexOption.IGNORE_CASE)
    private val KM_TO_MI = Regex("""(\d+(?:\.\d+)?)\s*(?:km|kilometers?)\s*(?:to|in)\s*(?:mi|miles?)""", RegexOption.IGNORE_CASE)
    private val MI_TO_KM = Regex("""(\d+(?:\.\d+)?)\s*(?:mi|miles?)\s*(?:to|in)\s*(?:km|kilometers?)""", RegexOption.IGNORE_CASE)
    private val KG_TO_LB = Regex("""(\d+(?:\.\d+)?)\s*(?:kg|kilograms?)\s*(?:to|in)\s*(?:lb|lbs|pounds?)""", RegexOption.IGNORE_CASE)
    private val LB_TO_KG = Regex("""(\d+(?:\.\d+)?)\s*(?:lb|lbs|pounds?)\s*(?:to|in)\s*(?:kg|kilograms?)""", RegexOption.IGNORE_CASE)

    fun evaluateIfApplicable(query: String): String? {
        val results = mutableListOf<String>()

        PERCENT_PATTERN.findAll(query).forEach { m ->
            val pct = m.groupValues[1].toDoubleOrNull()
            val base = m.groupValues[2].toDoubleOrNull()
            if (pct != null && base != null) {
                val ans = (pct / 100.0) * base
                results += "${m.groupValues[1]}% of ${m.groupValues[2]} = ${formatNumber(ans)}"
            }
        }

        SQRT_PATTERN.findAll(query).forEach { m ->
            val v = m.groupValues[1].toDoubleOrNull()
            if (v != null && v >= 0.0) {
                results += "sqrt(${m.groupValues[1]}) = ${formatNumber(sqrt(v))}"
            }
        }

        TEMP_C_TO_F.find(query)?.let { m ->
            m.groupValues[1].toDoubleOrNull()?.let { c ->
                results += "${formatNumber(c)}°C = ${formatNumber(c * 9.0 / 5.0 + 32.0)}°F"
            }
        }
        TEMP_F_TO_C.find(query)?.let { m ->
            m.groupValues[1].toDoubleOrNull()?.let { f ->
                results += "${formatNumber(f)}°F = ${formatNumber((f - 32.0) * 5.0 / 9.0)}°C"
            }
        }
        KM_TO_MI.find(query)?.let { m ->
            m.groupValues[1].toDoubleOrNull()?.let { km ->
                results += "${formatNumber(km)} km = ${formatNumber(km * 0.621371)} miles"
            }
        }
        MI_TO_KM.find(query)?.let { m ->
            m.groupValues[1].toDoubleOrNull()?.let { mi ->
                results += "${formatNumber(mi)} miles = ${formatNumber(mi / 0.621371)} km"
            }
        }
        KG_TO_LB.find(query)?.let { m ->
            m.groupValues[1].toDoubleOrNull()?.let { kg ->
                results += "${formatNumber(kg)} kg = ${formatNumber(kg * 2.20462)} lb"
            }
        }
        LB_TO_KG.find(query)?.let { m ->
            m.groupValues[1].toDoubleOrNull()?.let { lb ->
                results += "${formatNumber(lb)} lb = ${formatNumber(lb / 2.20462)} kg"
            }
        }

        if (results.isEmpty()) {
            ARITHMETIC_PATTERN.findAll(query).forEach { m ->
                val expr = m.groupValues[1]
                val evaluated = evaluateExpression(expr)
                if (evaluated != null && evaluated.isFinite()) {
                    results += "${expr.trim()} = ${formatNumber(evaluated)}"
                }
            }
        }

        return results.distinct().take(3).takeIf { it.isNotEmpty() }?.joinToString("; ")
    }

    fun evaluateExpression(expression: String): Double? {
        return runCatching {
            val parser = object {
                var pos = -1
                var ch = 0

                fun nextChar() {
                    ch = if (++pos < expression.length) expression[pos].code else -1
                }

                fun eat(charToEat: Int): Boolean {
                    while (ch == ' '.code) nextChar()
                    if (ch == charToEat) {
                        nextChar()
                        return true
                    }
                    return false
                }

                fun parse(): Double {
                    nextChar()
                    val x = parseExpression()
                    if (pos < expression.length) {
                        throw IllegalArgumentException("Unexpected char: ${ch.toChar()}")
                    }
                    return x
                }

                fun parseExpression(): Double {
                    var x = parseTerm()
                    while (true) {
                        when {
                            eat('+'.code) -> x += parseTerm()
                            eat('-'.code) -> x -= parseTerm()
                            else -> return x
                        }
                    }
                }

                fun parseTerm(): Double {
                    var x = parseFactor()
                    while (true) {
                        when {
                            eat('*'.code) -> x *= parseFactor()
                            eat('/'.code) -> {
                                val denom = parseFactor()
                                if (denom == 0.0) throw ArithmeticException("Division by zero")
                                x /= denom
                            }
                            else -> return x
                        }
                    }
                }

                fun parseFactor(): Double {
                    if (eat('+'.code)) return parseFactor()
                    if (eat('-'.code)) return -parseFactor()

                    var x: Double
                    val startPos = pos
                    if (eat('('.code)) {
                        x = parseExpression()
                        if (!eat(')'.code)) throw IllegalArgumentException("Missing ')'")
                    } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                        while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                        x = expression.substring(startPos, pos).toDouble()
                    } else if (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code) {
                        while (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code) nextChar()
                        val func = expression.substring(startPos, pos).lowercase()
                        if (func == "pi") {
                            x = PI
                        } else {
                            val arg = parseFactor()
                            x = when (func) {
                                "sqrt" -> sqrt(arg)
                                "sin" -> sin(Math.toRadians(arg))
                                "cos" -> cos(Math.toRadians(arg))
                                "tan" -> tan(Math.toRadians(arg))
                                else -> throw IllegalArgumentException("Unknown function: $func")
                            }
                        }
                    } else {
                        throw IllegalArgumentException("Unexpected: ${ch.toChar()}")
                    }

                    if (eat('^'.code)) x = x.pow(parseFactor())
                    return x
                }
            }
            parser.parse()
        }.getOrNull()
    }

    private fun formatNumber(value: Double): String {
        val roundedLong = value.toLong()
        return if (kotlin.math.abs(value - roundedLong.toDouble()) < 1e-9) {
            roundedLong.toString()
        } else {
            String.format("%.4f", value).trimEnd('0').trimEnd('.')
        }
    }
}
