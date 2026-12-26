package com.example.feature.calculator

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

enum class CalcOperator(val symbol: String, val precedence: Int) {
    ADD("+", 1),
    SUBTRACT("−", 1),
    MULTIPLY("×", 2),
    DIVIDE("÷", 2);

    companion object {
        fun fromSymbol(symbol: String): CalcOperator? = entries.firstOrNull { it.symbol == symbol }
    }
}

data class CalculationHistoryItem(
    val id: Long,
    val expression: String,
    val result: String
)

sealed interface CalcEvalResult {
    data class Success(val value: BigDecimal, val formatted: String) : CalcEvalResult
    data object DivisionByZero : CalcEvalResult
    data object InvalidExpression : CalcEvalResult
}

object CalculatorEngine {
    private val MATH_CONTEXT = MathContext(16, RoundingMode.HALF_UP)
    private const val MAX_DECIMAL_PLACES = 10
    private val SCIENTIFIC_UPPER = BigDecimal("1E12")
    private val SCIENTIFIC_LOWER = BigDecimal("1E-7")

    sealed interface Token {
        data class Number(val value: BigDecimal) : Token
        data class Op(val operator: CalcOperator) : Token
    }

    /**
     * Evaluates a list of alternating number and binary operator tokens using standard
     * arithmetic operator precedence (multiply/divide before add/subtract) and BigDecimal
     * precision so decimal math avoids binary floating-point artifacts.
     */
    fun evaluateTokens(tokens: List<Token>): CalcEvalResult {
        if (tokens.isEmpty()) return CalcEvalResult.InvalidExpression

        // Ignore trailing operator if user pressed '=' immediately after an operator
        val normalized = if (tokens.last() is Token.Op) tokens.dropLast(1) else tokens
        if (normalized.isEmpty()) return CalcEvalResult.InvalidExpression
        if (normalized.size == 1) {
            val single = (normalized[0] as? Token.Number)?.value
                ?: return CalcEvalResult.InvalidExpression
            val cleaned = cleanScale(single)
            return CalcEvalResult.Success(cleaned, formatResult(cleaned))
        }

        // Convert infix tokens to Reverse Polish Notation via Shunting-Yard
        val output = mutableListOf<Token>()
        val opStack = ArrayDeque<CalcOperator>()

        for (i in normalized.indices) {
            val token = normalized[i]
            when (token) {
                is Token.Number -> {
                    if (i % 2 != 0) return CalcEvalResult.InvalidExpression
                    output.add(token)
                }
                is Token.Op -> {
                    if (i % 2 == 0) return CalcEvalResult.InvalidExpression
                    while (opStack.isNotEmpty() && opStack.last().precedence >= token.operator.precedence) {
                        output.add(Token.Op(opStack.removeLast()))
                    }
                    opStack.addLast(token.operator)
                }
            }
        }
        while (opStack.isNotEmpty()) {
            output.add(Token.Op(opStack.removeLast()))
        }

        // Evaluate RPN stack
        val evalStack = ArrayDeque<BigDecimal>()
        for (token in output) {
            when (token) {
                is Token.Number -> evalStack.addLast(token.value)
                is Token.Op -> {
                    if (evalStack.size < 2) return CalcEvalResult.InvalidExpression
                    val right = evalStack.removeLast()
                    val left = evalStack.removeLast()
                    val res = try {
                        when (token.operator) {
                            CalcOperator.ADD -> left.add(right, MATH_CONTEXT)
                            CalcOperator.SUBTRACT -> left.subtract(right, MATH_CONTEXT)
                            CalcOperator.MULTIPLY -> left.multiply(right, MATH_CONTEXT)
                            CalcOperator.DIVIDE -> {
                                if (right.compareTo(BigDecimal.ZERO) == 0) {
                                    return CalcEvalResult.DivisionByZero
                                }
                                left.divide(right, MATH_CONTEXT)
                            }
                        }
                    } catch (_: ArithmeticException) {
                        return CalcEvalResult.DivisionByZero
                    }
                    evalStack.addLast(res)
                }
            }
        }

        if (evalStack.size != 1) return CalcEvalResult.InvalidExpression
        val finalValue = cleanScale(evalStack.last())
        return CalcEvalResult.Success(finalValue, formatResult(finalValue))
    }

    /**
     * Evaluates a raw expression string containing numbers and symbols (+, −, ×, ÷).
     * Accepts '-' (ASCII hyphen) or '−' (Unicode minus) as binary subtraction, and
     * leading '-' on numbers as unary negation.
     */
    fun evaluateExpression(expression: String): CalcEvalResult {
        val tokens = parseExpression(expression) ?: return CalcEvalResult.InvalidExpression
        return evaluateTokens(tokens)
    }

    fun applyPercent(rawOperand: String): String {
        val parsed = parseNumber(rawOperand) ?: return rawOperand
        val divided = cleanScale(parsed.divide(BigDecimal(100), MATH_CONTEXT))
        return toPlainInputString(divided)
    }

    fun toggleSign(rawOperand: String): String {
        if (rawOperand.isEmpty() || rawOperand == "0" || rawOperand == "0.") {
            return if (rawOperand.startsWith("-")) rawOperand.drop(1) else "-$rawOperand"
        }
        return if (rawOperand.startsWith("-")) {
            rawOperand.drop(1)
        } else {
            "-$rawOperand"
        }
    }

    fun formatInputForDisplay(rawOperand: String): String {
        if (rawOperand.isEmpty()) return "0"
        if (rawOperand == "-") return "−0"

        val negative = rawOperand.startsWith("-")
        val unsigned = if (negative) rawOperand.drop(1) else rawOperand
        val parts = unsigned.split(".", limit = 2)
        val intPartRaw = parts[0].ifEmpty { "0" }

        val groupedInt = groupIntegerDigits(intPartRaw)
        val prefix = if (negative) "−" else ""
        return if (parts.size == 2) {
            "$prefix$groupedInt.${parts[1]}"
        } else {
            "$prefix$groupedInt"
        }
    }

    fun formatResult(value: BigDecimal): String {
        val cleaned = cleanScale(value)
        if (cleaned.compareTo(BigDecimal.ZERO) == 0) return "0"

        val abs = cleaned.abs()
        val useScientific = abs >= SCIENTIFIC_UPPER || (abs > BigDecimal.ZERO && abs < SCIENTIFIC_LOWER)
        if (useScientific) {
            val symbols = DecimalFormatSymbols(Locale.US)
            val sci = DecimalFormat("0.######E0", symbols).format(cleaned)
            return sci.replace("-", "−")
        }

        val plain = cleaned.toPlainString()
        return formatInputForDisplay(plain)
    }

    fun toPlainInputString(value: BigDecimal): String {
        val cleaned = cleanScale(value)
        if (cleaned.compareTo(BigDecimal.ZERO) == 0) return "0"
        return cleaned.toPlainString()
    }

    fun parseNumber(raw: String): BigDecimal? {
        val normalized = raw
            .replace(",", "")
            .replace("−", "-")
            .trim()
        if (normalized.isEmpty() || normalized == "-" || normalized == "." || normalized == "-.") {
            return null
        }
        return try {
            BigDecimal(normalized)
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun cleanScale(value: BigDecimal): BigDecimal {
        if (value.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO
        val rounded = if (value.scale() > MAX_DECIMAL_PLACES) {
            value.setScale(MAX_DECIMAL_PLACES, RoundingMode.HALF_UP)
        } else {
            value
        }
        val stripped = rounded.stripTrailingZeros()
        return if (stripped.compareTo(BigDecimal.ZERO) == 0) BigDecimal.ZERO else stripped
    }

    private fun groupIntegerDigits(digits: String): String {
        if (digits.length <= 3) return digits
        val stripped = digits.trimStart('0').ifEmpty { "0" }
        val sb = StringBuilder()
        var count = 0
        for (i in stripped.lastIndex downTo 0) {
            if (count > 0 && count % 3 == 0) sb.append(',')
            sb.append(stripped[i])
            count++
        }
        return sb.reverse().toString()
    }

    private fun parseExpression(expression: String): List<Token>? {
        val cleaned = expression
            .replace(" ", "")
            .replace(",", "")
            .replace("*", "×")
            .replace("/", "÷")
            .replace("−", "-")
        if (cleaned.isEmpty()) return null

        val tokens = mutableListOf<Token>()
        val numBuffer = StringBuilder()

        var i = 0
        while (i < cleaned.length) {
            val ch = cleaned[i]
            val expectNumber = tokens.isEmpty() || tokens.last() is Token.Op
            when {
                ch.isDigit() || ch == '.' -> {
                    numBuffer.append(ch)
                }
                ch == '-' && expectNumber && numBuffer.isEmpty() -> {
                    numBuffer.append('-')
                }
                ch == '+' || ch == '-' || ch == '×' || ch == '÷' -> {
                    if (numBuffer.isNotEmpty()) {
                        val number = parseNumber(numBuffer.toString()) ?: return null
                        tokens.add(Token.Number(number))
                        numBuffer.setLength(0)
                    } else if (tokens.isEmpty() || tokens.last() is Token.Op) {
                        return null
                    }
                    val op = when (ch) {
                        '+' -> CalcOperator.ADD
                        '-' -> CalcOperator.SUBTRACT
                        '×' -> CalcOperator.MULTIPLY
                        '÷' -> CalcOperator.DIVIDE
                        else -> return null
                    }
                    tokens.add(Token.Op(op))
                }
                else -> return null
            }
            i++
        }
        if (numBuffer.isNotEmpty()) {
            val number = parseNumber(numBuffer.toString()) ?: return null
            tokens.add(Token.Number(number))
        }
        return tokens
    }
}
