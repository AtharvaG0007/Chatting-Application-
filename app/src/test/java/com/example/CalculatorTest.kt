package com.example

import com.example.feature.calculator.CalcEvalResult
import com.example.feature.calculator.CalcOperator
import com.example.feature.calculator.CalculatorEngine
import com.example.feature.calculator.CalculatorViewModel
import com.example.feature.calculator.PasscodeCrypto
import com.example.feature.calculator.PasscodeStore
import com.example.feature.calculator.PasscodeVerificationResult
import com.example.feature.calculator.StoredPasscodeRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryPasscodeStore : PasscodeStore {
    private var record: StoredPasscodeRecord? = null
    private var haptics: Boolean = true

    override fun hasPasscode(): Boolean = record != null

    override fun savePasscode(passcode: CharArray): Result<Unit> {
        val err = PasscodeCrypto.validatePasscode(passcode)
        if (err != null) return Result.failure(IllegalArgumentException(err))
        val salt = PasscodeCrypto.generateSalt()
        val hash = PasscodeCrypto.deriveHash(passcode, salt, iterations = 1_000)
        record = StoredPasscodeRecord(salt, hash, iterations = 1_000, failedAttempts = 0, lockoutUntilEpochMs = 0L)
        return Result.success(Unit)
    }

    override fun verifyPasscode(passcode: CharArray, nowEpochMs: Long): PasscodeVerificationResult {
        val current = record ?: return PasscodeVerificationResult.NO_PASSCODE_SET
        if (nowEpochMs < current.lockoutUntilEpochMs) return PasscodeVerificationResult.THROTTLED
        return if (PasscodeCrypto.verifyHash(passcode, current)) {
            record = current.copy(failedAttempts = 0, lockoutUntilEpochMs = 0L)
            PasscodeVerificationResult.MATCHED
        } else {
            val attempts = current.failedAttempts + 1
            val cooldown = PasscodeCrypto.cooldownDurationMs(attempts)
            record = current.copy(
                failedAttempts = attempts,
                lockoutUntilEpochMs = if (cooldown > 0L) nowEpochMs + cooldown else 0L
            )
            PasscodeVerificationResult.MISMATCH
        }
    }

    override fun clearPasscode() {
        record?.wipe()
        record = null
    }

    override fun remainingCooldownMs(nowEpochMs: Long): Long {
        val current = record ?: return 0L
        return (current.lockoutUntilEpochMs - nowEpochMs).coerceAtLeast(0L)
    }

    override fun isHapticsEnabled(): Boolean = haptics
    override fun setHapticsEnabled(enabled: Boolean) { haptics = enabled }
}

class CalculatorTest {

    private fun typeDigits(vm: CalculatorViewModel, digits: String) {
        digits.forEach { ch -> vm.onDigit(ch) }
    }

    @Test
    fun arithmetic_precedence_and_decimals() {
        val r1 = CalculatorEngine.evaluateExpression("2+3×4") as CalcEvalResult.Success
        assertEquals("14", r1.formatted)

        val r2 = CalculatorEngine.evaluateExpression("10−6÷2+1") as CalcEvalResult.Success
        assertEquals("8", r2.formatted)

        val r3 = CalculatorEngine.evaluateExpression("0.1+0.2") as CalcEvalResult.Success
        assertEquals("0.3", r3.formatted)

        val r4 = CalculatorEngine.evaluateExpression("1.5×2.4") as CalcEvalResult.Success
        assertEquals("3.6", r4.formatted)

        val r5 = CalculatorEngine.evaluateExpression("1000+234") as CalcEvalResult.Success
        assertEquals("1,234", r5.formatted)
    }

    @Test
    fun division_by_zero_returns_error_and_recovers() {
        assertEquals(CalcEvalResult.DivisionByZero, CalculatorEngine.evaluateExpression("9÷0"))

        val vm = CalculatorViewModel(InMemoryPasscodeStore())
        vm.onDigit('9')
        vm.onOperator(CalcOperator.DIVIDE)
        vm.onDigit('0')
        var unlocked = false
        vm.onEquals { unlocked = true }
        assertFalse(unlocked)
        assertEquals("Error", vm.uiState.value.displayText)
        assertTrue(vm.uiState.value.isError)

        vm.onDigit('5')
        assertFalse(vm.uiState.value.isError)
        assertEquals("5", vm.uiState.value.displayText)
    }

    @Test
    fun percent_sign_toggle_decimal_and_delete() {
        val vm = CalculatorViewModel(InMemoryPasscodeStore())
        typeDigits(vm, "200")
        vm.onOperator(CalcOperator.MULTIPLY)
        typeDigits(vm, "10")
        vm.onPercent()
        assertEquals("0.1", vm.uiState.value.displayText)
        vm.onEquals {}
        assertEquals("20", vm.uiState.value.displayText)

        vm.onToggleSign()
        assertEquals("−20", vm.uiState.value.displayText)
        vm.onToggleSign()
        assertEquals("20", vm.uiState.value.displayText)

        vm.onClear()
        typeDigits(vm, "123")
        vm.onDecimal()
        vm.onDecimal() // duplicate decimal ignored
        vm.onDigit('4')
        vm.onBackspace()
        assertEquals("123.", vm.uiState.value.displayText)
    }

    @Test
    fun passcode_validation_rules() {
        assertNotNull(PasscodeCrypto.validatePasscode("".toCharArray(), "".toCharArray()))
        assertNotNull(PasscodeCrypto.validatePasscode("123".toCharArray(), "123".toCharArray()))
        assertNotNull(PasscodeCrypto.validatePasscode("1234567890123".toCharArray(), "1234567890123".toCharArray()))
        assertNotNull(PasscodeCrypto.validatePasscode("12a4".toCharArray(), "12a4".toCharArray()))
        assertNotNull(PasscodeCrypto.validatePasscode("1234".toCharArray(), "1235".toCharArray()))
        assertNull(PasscodeCrypto.validatePasscode("1234".toCharArray(), "1234".toCharArray()))
        assertNull(PasscodeCrypto.validatePasscode("12345678".toCharArray(), "12345678".toCharArray()))
    }

    @Test
    fun no_passcode_configured_works_normally_without_unlock() {
        val vm = CalculatorViewModel(InMemoryPasscodeStore())
        var unlocked = false
        typeDigits(vm, "1234")
        vm.onEquals { unlocked = true }
        assertFalse(unlocked)
        assertEquals("1,234", vm.uiState.value.displayText)
    }

    @Test
    fun passcode_setup_unlock_and_no_false_unlock_from_calculation() {
        val store = InMemoryPasscodeStore()
        val vm = CalculatorViewModel(store)

        assertFalse(vm.saveNewPasscode("1234", "9999"))
        assertTrue(vm.uiState.value.advancedError != null)

        assertTrue(vm.saveNewPasscode("1234", "1234"))
        assertTrue(vm.uiState.value.hasPasscode)

        // Arithmetic producing 1234 MUST NOT unlock
        var unlocked = false
        typeDigits(vm, "1000")
        vm.onOperator(CalcOperator.ADD)
        typeDigits(vm, "234")
        vm.onEquals { unlocked = true }
        assertFalse(unlocked)
        assertEquals("1,234", vm.uiState.value.displayText)

        // Incorrect direct passcode behaves normally with zero hint
        typeDigits(vm, "5678")
        vm.onEquals { unlocked = true }
        assertFalse(unlocked)
        assertEquals("5,678", vm.uiState.value.displayText)
        assertNull(vm.uiState.value.advancedError)

        // Exact direct passcode unlocks and clears display
        typeDigits(vm, "1234")
        vm.onEquals { unlocked = true }
        assertTrue(unlocked)
        assertEquals("0", vm.uiState.value.displayText)
    }

    @Test
    fun passcode_change_and_reset_flow() {
        val store = InMemoryPasscodeStore()
        val vm = CalculatorViewModel(store)
        assertTrue(vm.saveNewPasscode("2468", "2468"))

        // Wrong current code rejected
        assertFalse(vm.changePasscode("0000", "1357", "1357"))
        assertEquals("Current code is incorrect.", vm.uiState.value.advancedError)

        // Valid change replaces old code
        assertTrue(vm.changePasscode("2468", "1357", "1357"))

        var unlocked = false
        typeDigits(vm, "2468")
        vm.onEquals { unlocked = true }
        assertFalse(unlocked)

        typeDigits(vm, "1357")
        vm.onEquals { unlocked = true }
        assertTrue(unlocked)

        // Reset clears passcode completely
        vm.resetPasscodeAfterVerification()
        assertFalse(vm.uiState.value.hasPasscode)

        unlocked = false
        typeDigits(vm, "1357")
        vm.onEquals { unlocked = true }
        assertFalse(unlocked)
    }

    @Test
    fun silent_throttling_blocks_brute_force_until_cooldown_expires() {
        var fakeTimeMs = 1_000_000L
        val store = InMemoryPasscodeStore()
        val vm = CalculatorViewModel(store, clockMs = { fakeTimeMs })
        assertTrue(vm.saveNewPasscode("9999", "9999"))

        var unlocked = false
        repeat(5) {
            typeDigits(vm, "1111")
            vm.onEquals { unlocked = true }
            assertFalse(unlocked)
        }

        // Right code entered during 30s cooldown silently stays in calculator
        fakeTimeMs += 10_000L
        typeDigits(vm, "9999")
        vm.onEquals { unlocked = true }
        assertFalse(unlocked)
        assertEquals("9,999", vm.uiState.value.displayText)

        // After cooldown expires, right code unlocks cleanly
        fakeTimeMs += 25_000L
        typeDigits(vm, "9999")
        vm.onEquals { unlocked = true }
        assertTrue(unlocked)
    }

    @Test
    fun history_records_and_reloads_result_without_false_unlock() {
        val store = InMemoryPasscodeStore()
        val vm = CalculatorViewModel(store)
        assertTrue(vm.saveNewPasscode("1234", "1234"))

        typeDigits(vm, "1000")
        vm.onOperator(CalcOperator.ADD)
        typeDigits(vm, "234")
        vm.onEquals {}

        assertEquals(1, vm.uiState.value.history.size)
        assertEquals("1,234", vm.uiState.value.history.first().result)

        // Loading a result from history MUST NOT count as raw passcode entry
        var unlocked = false
        vm.applyHistoryResult("1,234")
        vm.onEquals { unlocked = true }
        assertFalse(unlocked)
    }
}
