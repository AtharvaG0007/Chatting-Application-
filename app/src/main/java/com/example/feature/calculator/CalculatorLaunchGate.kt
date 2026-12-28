package com.example.feature.calculator

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private val CalculatorDarkScheme = darkColorScheme(
    primary = CalculatorPalette.OperatorKey,
    onPrimary = CalculatorPalette.TextPrimary,
    background = CalculatorPalette.Background,
    onBackground = CalculatorPalette.TextPrimary,
    surface = CalculatorPalette.SurfaceElevated,
    onSurface = CalculatorPalette.TextPrimary,
    surfaceVariant = CalculatorPalette.DigitKey,
    onSurfaceVariant = CalculatorPalette.TextSecondary,
    outline = CalculatorPalette.Divider
)

/**
 * In-memory lock controller ensuring every cold start AND every exit/backgrounding
 * immediately resets the app back to the disguised Calculator interface.
 *
 * Call [suppressNextAutoLock] strictly before launching an intentional system UI
 * (such as the Photo Picker, Google Sign-In, or BiometricPrompt) so the user isn't
 * locked out mid-selection.
 */
object CalculatorAutoLock {
    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    @Volatile
    private var suppressNextStop: Boolean = false

    @Volatile
    private var suppressExpiresAtMs: Long = 0L

    fun unlock() {
        suppressNextStop = false
        _isUnlocked.value = true
    }

    fun lockNow() {
        suppressNextStop = false
        _isUnlocked.value = false
    }

    fun suppressNextAutoLock(windowMs: Long = 45_000L) {
        if (!_isUnlocked.value) return
        suppressNextStop = true
        suppressExpiresAtMs = System.currentTimeMillis() + windowMs
    }

    fun onHostStopped(isChangingConfigurations: Boolean) {
        if (isChangingConfigurations) return
        val now = System.currentTimeMillis()
        if (suppressNextStop && now < suppressExpiresAtMs) {
            suppressNextStop = false
            return
        }
        lockNow()
    }

    fun onHostResumed() {
        if (suppressNextStop && System.currentTimeMillis() >= suppressExpiresAtMs) {
            suppressNextStop = false
        }
    }
}

/**
 * In-memory launch gate ensuring every launch and every return from background
 * displays only the offline Calculator. The wrapped [privateContent] (messaging &
 * messaging app) is NOT composed until the exact configured numeric passcode is entered
 * directly and confirmed with '='.
 */
@Composable
fun CalculatorLaunchGate(
    privateContent: @Composable () -> Unit
) {
    val isUnlocked by CalculatorAutoLock.isUnlocked.collectAsStateWithLifecycle()

    if (isUnlocked) {
        privateContent()
    } else {
        val context = LocalContext.current.applicationContext
        val viewModel: CalculatorViewModel = viewModel(
            key = "calculator_entry",
            factory = viewModelFactory {
                initializer {
                    CalculatorViewModel(
                        passcodeStore = AndroidKeystorePasscodeStore(context)
                    )
                }
            }
        )
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()

        MaterialTheme(colorScheme = CalculatorDarkScheme) {
            CalculatorScreen(
                uiState = uiState,
                onDigit = viewModel::onDigit,
                onDecimal = viewModel::onDecimal,
                onOperator = viewModel::onOperator,
                onPercent = viewModel::onPercent,
                onToggleSign = viewModel::onToggleSign,
                onBackspace = viewModel::onBackspace,
                onClear = viewModel::onClear,
                onEquals = { viewModel.onEqualsAsync(onUnlock = { CalculatorAutoLock.unlock() }) },
                onToggleHaptics = viewModel::toggleHaptics,
                onSelectHistoryItem = { item -> viewModel.applyHistoryResult(item.result) },
                onClearHistory = viewModel::clearHistory,
                onSaveNewPasscode = viewModel::saveNewPasscode,
                onChangePasscode = viewModel::changePasscode,
                onResetPasscodeVerified = viewModel::resetPasscodeAfterVerification,
                onAdvancedError = viewModel::showAdvancedError,
                onClearAdvancedFeedback = viewModel::clearAdvancedFeedback
            )
        }
    }
}
