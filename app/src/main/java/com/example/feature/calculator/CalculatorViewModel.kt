package com.example.feature.calculator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal

data class CalculatorUiState(
    val displayText: String = "0",
    val expressionLine: String = "",
    val activeOperator: CalcOperator? = null,
    val hasActiveInput: Boolean = false,
    val isError: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val hasPasscode: Boolean = false,
    val history: List<CalculationHistoryItem> = emptyList(),
    val advancedMessage: String? = null,
    val advancedError: String? = null
)

class CalculatorViewModel(
    private val passcodeStore: PasscodeStore,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private val tokens = mutableListOf<CalculatorEngine.Token>()
    private var currentInput = StringBuilder("0")
    private var isStartingNewOperand = true
    private var justEvaluated = false

    /**
     * Unambiguous passcode entry flag:
     * Stays true ONLY when the user has entered raw digits (0–9, with optional backspace)
     * since app launch, AC, or the previous '='. Any operator, decimal point, percent,
     * or sign toggle immediately clears this flag so ordinary arithmetic producing the
     * same numeric value never causes a false unlock.
     */
    private var isPureDigitEntry = false
    private val rawDigitBuffer = StringBuilder()

    private var nextHistoryId = 1L

    private val _uiState = MutableStateFlow(
        CalculatorUiState(
            hapticsEnabled = passcodeStore.isHapticsEnabled(),
            hasPasscode = passcodeStore.hasPasscode()
        )
    )
    val uiState: StateFlow<CalculatorUiState> = _uiState.asStateFlow()

    fun onDigit(digit: Char) {
        if (digit !in '0'..'9') return

        if (justEvaluated || _uiState.value.isError) {
            resetInternalState()
            isPureDigitEntry = true
            rawDigitBuffer.clear()
        } else if (tokens.isEmpty() && isStartingNewOperand && currentInput.toString() == "0") {
            isPureDigitEntry = true
            rawDigitBuffer.clear()
        }

        if (isStartingNewOperand) {
            currentInput.setLength(0)
            currentInput.append(digit)
            isStartingNewOperand = false
        } else {
            val digitCount = currentInput.count { it.isDigit() }
            if (digitCount >= MAX_INPUT_DIGITS) return
            if (currentInput.toString() == "0") {
                currentInput.setLength(0)
                currentInput.append(digit)
            } else if (currentInput.toString() == "-0") {
                currentInput.setLength(0)
                currentInput.append('-').append(digit)
            } else {
                currentInput.append(digit)
            }
        }

        if (isPureDigitEntry && tokens.isEmpty() && rawDigitBuffer.length < MAX_INPUT_DIGITS) {
            rawDigitBuffer.append(digit)
        } else if (tokens.isNotEmpty()) {
            isPureDigitEntry = false
            rawDigitBuffer.clear()
        }

        publishState(activeOperator = null, justClearedError = true)
    }

    fun onDecimal() {
        isPureDigitEntry = false
        rawDigitBuffer.clear()

        if (justEvaluated || _uiState.value.isError) {
            resetInternalState()
        }
        if (isStartingNewOperand) {
            currentInput.setLength(0)
            currentInput.append("0.")
            isStartingNewOperand = false
        } else if (!currentInput.contains('.')) {
            currentInput.append('.')
        }
        publishState(activeOperator = null, justClearedError = true)
    }

    fun onOperator(operator: CalcOperator) {
        isPureDigitEntry = false
        rawDigitBuffer.clear()

        if (_uiState.value.isError) {
            resetInternalState()
            publishState(activeOperator = null, justClearedError = true)
            return
        }

        justEvaluated = false

        if (isStartingNewOperand && tokens.isNotEmpty() && tokens.last() is CalculatorEngine.Token.Op) {
            // Replace consecutive operator cleanly
            tokens[tokens.lastIndex] = CalculatorEngine.Token.Op(operator)
        } else {
            val operand = CalculatorEngine.parseNumber(currentInput.toString()) ?: BigDecimal.ZERO
            tokens.add(CalculatorEngine.Token.Number(operand))
            tokens.add(CalculatorEngine.Token.Op(operator))
            isStartingNewOperand = true
        }
        publishState(activeOperator = operator, justClearedError = true)
    }

    fun onPercent() {
        isPureDigitEntry = false
        rawDigitBuffer.clear()
        if (_uiState.value.isError) return

        val updated = CalculatorEngine.applyPercent(currentInput.toString())
        currentInput.setLength(0)
        currentInput.append(updated)
        isStartingNewOperand = false
        justEvaluated = false
        publishState(activeOperator = null, justClearedError = true)
    }

    fun onToggleSign() {
        isPureDigitEntry = false
        rawDigitBuffer.clear()
        if (_uiState.value.isError) return

        val updated = CalculatorEngine.toggleSign(currentInput.toString())
        currentInput.setLength(0)
        currentInput.append(updated)
        if (isStartingNewOperand && tokens.isEmpty()) {
            isStartingNewOperand = false
        }
        justEvaluated = false
        publishState(activeOperator = null, justClearedError = true)
    }

    fun onBackspace() {
        if (_uiState.value.isError || justEvaluated) {
            onClear()
            return
        }
        if (isStartingNewOperand) {
            if (tokens.isNotEmpty() && tokens.last() is CalculatorEngine.Token.Op) {
                tokens.removeAt(tokens.lastIndex)
                val prevNum = (tokens.removeLastOrNull() as? CalculatorEngine.Token.Number)?.value
                if (prevNum != null) {
                    currentInput.setLength(0)
                    currentInput.append(CalculatorEngine.toPlainInputString(prevNum))
                    isStartingNewOperand = false
                }
            }
            publishState(activeOperator = null, justClearedError = true)
            return
        }

        if (currentInput.length > 1) {
            currentInput.deleteCharAt(currentInput.lastIndex)
            if (currentInput.toString() == "-") {
                currentInput.setLength(0)
                currentInput.append("0")
                isStartingNewOperand = true
            }
        } else {
            currentInput.setLength(0)
            currentInput.append("0")
            isStartingNewOperand = true
        }

        if (isPureDigitEntry && rawDigitBuffer.isNotEmpty()) {
            rawDigitBuffer.deleteCharAt(rawDigitBuffer.lastIndex)
            if (rawDigitBuffer.isEmpty()) isPureDigitEntry = false
        }

        publishState(activeOperator = null, justClearedError = true)
    }

    fun onClear() {
        resetInternalState()
        publishState(activeOperator = null, justClearedError = true)
    }

    /**
     * Evaluates the expression and checks the configured access code ONLY for pure
     * direct digit sequences with no arithmetic operators, decimals, percent, or sign toggle.
     * Never exposes any hint when the code is wrong or throttled.
     */
    fun onEquals(onUnlock: () -> Unit) {
        if (_uiState.value.isError) {
            onClear()
            return
        }

        // Check pure-digit entry against encrypted passcode store before resetting buffers
        val shouldCheckPasscode = isPureDigitEntry &&
            tokens.isEmpty() &&
            rawDigitBuffer.isNotEmpty() &&
            passcodeStore.hasPasscode()

        if (shouldCheckPasscode) {
            val candidateChars = CharArray(rawDigitBuffer.length) { rawDigitBuffer[it] }
            rawDigitBuffer.clear()
            isPureDigitEntry = false
            val verification = try {
                passcodeStore.verifyPasscode(candidateChars, clockMs())
            } finally {
                PasscodeCrypto.wipe(candidateChars)
            }
            if (verification == PasscodeVerificationResult.MATCHED) {
                resetInternalState()
                publishState(activeOperator = null, justClearedError = true)
                onUnlock()
                return
            }
            // MISMATCH or THROTTLED: fall through silently and display the normal number
        } else {
            rawDigitBuffer.clear()
            isPureDigitEntry = false
        }

        evaluateCurrentExpression()
    }

    /**
     * Offloads salted PBKDF2-HMAC-SHA256 verification (120,000 iterations) to
     * Dispatchers.Default so pressing '=' never drops frames or causes ANRs on
     * budget Android devices. Wipes candidate characters unconditionally.
     */
    fun onEqualsAsync(onUnlock: () -> Unit) {
        if (_uiState.value.isError) {
            onClear()
            return
        }

        val shouldCheckPasscode = isPureDigitEntry &&
            tokens.isEmpty() &&
            rawDigitBuffer.isNotEmpty() &&
            passcodeStore.hasPasscode()

        if (!shouldCheckPasscode) {
            rawDigitBuffer.clear()
            isPureDigitEntry = false
            evaluateCurrentExpression()
            return
        }

        val candidateChars = CharArray(rawDigitBuffer.length) { rawDigitBuffer[it] }
        rawDigitBuffer.clear()
        isPureDigitEntry = false
        val nowMs = clockMs()

        viewModelScope.launch {
            val verification = withContext(Dispatchers.Default) {
                try {
                    passcodeStore.verifyPasscode(candidateChars, nowMs)
                } finally {
                    PasscodeCrypto.wipe(candidateChars)
                }
            }
            if (verification == PasscodeVerificationResult.MATCHED) {
                resetInternalState()
                publishState(activeOperator = null, justClearedError = true)
                onUnlock()
            } else {
                // MISMATCH or THROTTLED: fall through silently and display the normal number
                evaluateCurrentExpression()
            }
        }
    }

    private fun evaluateCurrentExpression() {

        if (tokens.isEmpty()) {
            val single = CalculatorEngine.parseNumber(currentInput.toString()) ?: BigDecimal.ZERO
            val formatted = CalculatorEngine.formatResult(single)
            currentInput.setLength(0)
            currentInput.append(CalculatorEngine.toPlainInputString(single))
            justEvaluated = true
            isStartingNewOperand = true
            _uiState.update {
                it.copy(
                    displayText = formatted,
                    expressionLine = "",
                    activeOperator = null,
                    hasActiveInput = false,
                    isError = false
                )
            }
            return
        }

        val fullTokens = tokens.toMutableList()
        if (!isStartingNewOperand) {
            val lastOperand = CalculatorEngine.parseNumber(currentInput.toString()) ?: BigDecimal.ZERO
            fullTokens.add(CalculatorEngine.Token.Number(lastOperand))
        } else if (fullTokens.lastOrNull() is CalculatorEngine.Token.Op) {
            fullTokens.removeAt(fullTokens.lastIndex)
        }

        val exprText = formatTokens(fullTokens)
        when (val result = CalculatorEngine.evaluateTokens(fullTokens)) {
            is CalcEvalResult.Success -> {
                tokens.clear()
                currentInput.setLength(0)
                currentInput.append(CalculatorEngine.toPlainInputString(result.value))
                isStartingNewOperand = true
                justEvaluated = true

                val item = CalculationHistoryItem(
                    id = nextHistoryId++,
                    expression = exprText,
                    result = result.formatted
                )
                _uiState.update { state ->
                    state.copy(
                        displayText = result.formatted,
                        expressionLine = "$exprText =",
                        activeOperator = null,
                        hasActiveInput = false,
                        isError = false,
                        history = (listOf(item) + state.history).take(MAX_HISTORY_ITEMS)
                    )
                }
            }
            is CalcEvalResult.DivisionByZero, is CalcEvalResult.InvalidExpression -> {
                tokens.clear()
                currentInput.setLength(0)
                currentInput.append("0")
                isStartingNewOperand = true
                justEvaluated = true
                _uiState.update {
                    it.copy(
                        displayText = "Error",
                        expressionLine = exprText,
                        activeOperator = null,
                        hasActiveInput = false,
                        isError = true
                    )
                }
            }
        }
    }

    fun applyHistoryResult(resultFormatted: String) {
        val parsed = CalculatorEngine.parseNumber(resultFormatted) ?: return
        resetInternalState()
        currentInput.setLength(0)
        currentInput.append(CalculatorEngine.toPlainInputString(parsed))
        isStartingNewOperand = false
        justEvaluated = false
        isPureDigitEntry = false
        publishState(activeOperator = null, justClearedError = true)
    }

    fun clearHistory() {
        _uiState.update { it.copy(history = emptyList()) }
    }

    fun toggleHaptics() {
        val next = !_uiState.value.hapticsEnabled
        passcodeStore.setHapticsEnabled(next)
        _uiState.update { it.copy(hapticsEnabled = next) }
    }

    fun saveNewPasscode(passcode: String, confirmation: String): Boolean {
        val pChars = passcode.toCharArray()
        val cChars = confirmation.toCharArray()
        return try {
            val validationError = PasscodeCrypto.validatePasscode(pChars, cChars)
            if (validationError != null) {
                _uiState.update { it.copy(advancedError = validationError, advancedMessage = null) }
                return false
            }
            val result = passcodeStore.savePasscode(pChars)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        hasPasscode = true,
                        advancedError = null,
                        advancedMessage = "Code saved."
                    )
                }
                true
            } else {
                _uiState.update {
                    it.copy(
                        advancedError = result.exceptionOrNull()?.localizedMessage ?: "Could not save code.",
                        advancedMessage = null
                    )
                }
                false
            }
        } finally {
            PasscodeCrypto.wipe(pChars)
            PasscodeCrypto.wipe(cChars)
        }
    }

    fun changePasscode(currentPasscode: String, newPasscode: String, confirmation: String): Boolean {
        val curChars = currentPasscode.toCharArray()
        val newChars = newPasscode.toCharArray()
        val confChars = confirmation.toCharArray()
        return try {
            val verification = passcodeStore.verifyPasscode(curChars, clockMs())
            when (verification) {
                PasscodeVerificationResult.THROTTLED -> {
                    val waitSec = ((passcodeStore.remainingCooldownMs(clockMs()) + 999L) / 1000L).coerceAtLeast(1L)
                    _uiState.update {
                        it.copy(
                            advancedError = "Too many attempts. Try again in ${waitSec}s.",
                            advancedMessage = null
                        )
                    }
                    return false
                }
                PasscodeVerificationResult.MISMATCH -> {
                    _uiState.update {
                        it.copy(advancedError = "Current code is incorrect.", advancedMessage = null)
                    }
                    return false
                }
                PasscodeVerificationResult.NO_PASSCODE_SET, PasscodeVerificationResult.MATCHED -> Unit
            }

            val validationError = PasscodeCrypto.validatePasscode(newChars, confChars)
            if (validationError != null) {
                _uiState.update { it.copy(advancedError = validationError, advancedMessage = null) }
                return false
            }

            val saveResult = passcodeStore.savePasscode(newChars)
            if (saveResult.isSuccess) {
                _uiState.update {
                    it.copy(
                        hasPasscode = true,
                        advancedError = null,
                        advancedMessage = "Code updated."
                    )
                }
                true
            } else {
                _uiState.update {
                    it.copy(
                        advancedError = saveResult.exceptionOrNull()?.localizedMessage ?: "Could not update code.",
                        advancedMessage = null
                    )
                }
                false
            }
        } finally {
            PasscodeCrypto.wipe(curChars)
            PasscodeCrypto.wipe(newChars)
            PasscodeCrypto.wipe(confChars)
        }
    }

    fun resetPasscodeAfterVerification() {
        passcodeStore.clearPasscode()
        _uiState.update {
            it.copy(
                hasPasscode = false,
                advancedError = null,
                advancedMessage = "Code cleared. You can add a new one."
            )
        }
    }

    fun showAdvancedError(message: String) {
        _uiState.update { it.copy(advancedError = message, advancedMessage = null) }
    }

    fun clearAdvancedFeedback() {
        _uiState.update { it.copy(advancedError = null, advancedMessage = null) }
    }

    override fun onCleared() {
        rawDigitBuffer.clear()
        currentInput.setLength(0)
        tokens.clear()
        super.onCleared()
    }

    private fun resetInternalState() {
        tokens.clear()
        currentInput.setLength(0)
        currentInput.append("0")
        isStartingNewOperand = true
        justEvaluated = false
        isPureDigitEntry = false
        rawDigitBuffer.clear()
    }

    private fun publishState(activeOperator: CalcOperator?, justClearedError: Boolean) {
        val display = CalculatorEngine.formatInputForDisplay(currentInput.toString())
        val exprLine = formatTokens(tokens)
        val hasActive = tokens.isNotEmpty() || (!isStartingNewOperand && currentInput.toString() != "0")
        _uiState.update { state ->
            state.copy(
                displayText = display,
                expressionLine = exprLine,
                activeOperator = activeOperator,
                hasActiveInput = hasActive,
                isError = if (justClearedError) false else state.isError
            )
        }
    }

    private fun formatTokens(list: List<CalculatorEngine.Token>): String = buildString {
        list.forEachIndexed { index, token ->
            if (index > 0) append(' ')
            when (token) {
                is CalculatorEngine.Token.Number -> append(CalculatorEngine.formatResult(token.value))
                is CalculatorEngine.Token.Op -> append(token.operator.symbol)
            }
        }
    }

    private companion object {
        const val MAX_INPUT_DIGITS = 15
        const val MAX_HISTORY_ITEMS = 40
    }
}
