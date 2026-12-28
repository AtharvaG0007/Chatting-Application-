package com.example.feature.calculator

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val CALC_ROW_TOP = listOf('7', '8', '9')
private val CALC_ROW_MID = listOf('4', '5', '6')
private val CALC_ROW_BOTTOM = listOf('1', '2', '3')

internal object CalculatorPalette {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF141416)
    val SurfaceElevated = Color(0xFF1C1C1E)
    val DigitKey = Color(0xFF2A2A2C)
    val UtilityKey = Color(0xFFA5A5A5)
    val OperatorKey = Color(0xFFFF9F0A)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFF8E8E93)
    val TextOnUtility = Color(0xFF0A0A0A)
    val Divider = Color(0xFF2C2C2E)
    val ErrorText = Color(0xFFFF6961)
    val SuccessText = Color(0xFF32D74B)
}

@Composable
fun CalculatorScreen(
    uiState: CalculatorUiState,
    onDigit: (Char) -> Unit,
    onDecimal: () -> Unit,
    onOperator: (CalcOperator) -> Unit,
    onPercent: () -> Unit,
    onToggleSign: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onEquals: () -> Unit,
    onToggleHaptics: () -> Unit,
    onSelectHistoryItem: (CalculationHistoryItem) -> Unit,
    onClearHistory: () -> Unit,
    onSaveNewPasscode: (String, String) -> Boolean,
    onChangePasscode: (String, String, String) -> Boolean,
    onResetPasscodeVerified: () -> Unit,
    onAdvancedError: (String) -> Unit,
    onClearAdvancedFeedback: () -> Unit
) {
    val view = LocalView.current
    var menuExpanded by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showAdvancedSheet by remember { mutableStateOf(false) }

    fun performKeyHaptic() {
        if (uiState.hapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CalculatorPalette.Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 480.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Minimal top bar with upper-right three-dot menu (zero chat branding)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("calc_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options",
                            tint = CalculatorPalette.TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(CalculatorPalette.SurfaceElevated),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "History",
                                    color = CalculatorPalette.TextPrimary,
                                    fontSize = 15.sp
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                showHistorySheet = true
                            },
                            modifier = Modifier.testTag("calc_menu_history")
                        )
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Haptic feedback",
                                        color = CalculatorPalette.TextPrimary,
                                        fontSize = 15.sp
                                    )
                                    if (uiState.hapticsEnabled) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Enabled",
                                            tint = CalculatorPalette.OperatorKey,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleHaptics()
                            },
                            modifier = Modifier.testTag("calc_menu_haptics")
                        )
                        HorizontalDivider(color = CalculatorPalette.Divider)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Advanced",
                                    color = CalculatorPalette.TextPrimary,
                                    fontSize = 15.sp
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onClearAdvancedFeedback()
                                showAdvancedSheet = true
                            },
                            modifier = Modifier.testTag("calc_menu_advanced")
                        )
                    }
                }
            }

            // Display area (expression line + large tabular numerals)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.End
            ) {
                if (uiState.expressionLine.isNotEmpty()) {
                    Text(
                        text = uiState.expressionLine,
                        style = TextStyle(
                            color = CalculatorPalette.TextSecondary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Normal,
                            fontFeatureSettings = "tnum"
                        ),
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calc_expression_line")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                val displayFontSize = remember(uiState.displayText) {
                    when {
                        uiState.displayText.length <= 7 -> 76.sp
                        uiState.displayText.length <= 10 -> 60.sp
                        uiState.displayText.length <= 13 -> 46.sp
                        else -> 34.sp
                    }
                }
                Text(
                    text = uiState.displayText,
                    style = TextStyle(
                        color = if (uiState.isError) CalculatorPalette.ErrorText else CalculatorPalette.TextPrimary,
                        fontSize = displayFontSize,
                        fontWeight = FontWeight.Light,
                        fontFeatureSettings = "tnum",
                        letterSpacing = (-1).sp
                    ),
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calc_display")
                )
            }

            // Responsive 5x4 classic dark matte keypad
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                val gap = 12.dp
                val keyFromWidth = (maxWidth - gap * 3) / 4
                val keySize = keyFromWidth.coerceIn(56.dp, 92.dp)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(gap),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Row 1: AC, Backspace, %, ÷
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalcKeyButton(
                            label = if (uiState.hasActiveInput && !uiState.isError) "C" else "AC",
                            size = keySize,
                            backgroundColor = CalculatorPalette.UtilityKey,
                            contentColor = CalculatorPalette.TextOnUtility,
                            fontSize = 26.sp,
                            contentDescription = "Clear",
                            testTag = "calc_key_clear",
                            onClick = { performKeyHaptic(); onClear() }
                        )
                        CalcIconKeyButton(
                            icon = Icons.AutoMirrored.Outlined.Backspace,
                            size = keySize,
                            backgroundColor = CalculatorPalette.UtilityKey,
                            contentColor = CalculatorPalette.TextOnUtility,
                            contentDescription = "Delete",
                            testTag = "calc_key_delete",
                            onClick = { performKeyHaptic(); onBackspace() }
                        )
                        CalcKeyButton(
                            label = "%",
                            size = keySize,
                            backgroundColor = CalculatorPalette.UtilityKey,
                            contentColor = CalculatorPalette.TextOnUtility,
                            fontSize = 28.sp,
                            contentDescription = "Percent",
                            testTag = "calc_key_percent",
                            onClick = { performKeyHaptic(); onPercent() }
                        )
                        CalcOperatorKeyButton(
                            operator = CalcOperator.DIVIDE,
                            selected = uiState.activeOperator == CalcOperator.DIVIDE,
                            size = keySize,
                            onClick = { performKeyHaptic(); onOperator(CalcOperator.DIVIDE) }
                        )
                    }

                    // Row 2: 7, 8, 9, ×
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CALC_ROW_TOP.forEach { digit ->
                            CalcDigitKey(digit = digit, size = keySize) {
                                performKeyHaptic()
                                onDigit(digit)
                            }
                        }
                        CalcOperatorKeyButton(
                            operator = CalcOperator.MULTIPLY,
                            selected = uiState.activeOperator == CalcOperator.MULTIPLY,
                            size = keySize,
                            onClick = { performKeyHaptic(); onOperator(CalcOperator.MULTIPLY) }
                        )
                    }

                    // Row 3: 4, 5, 6, −
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CALC_ROW_MID.forEach { digit ->
                            CalcDigitKey(digit = digit, size = keySize) {
                                performKeyHaptic()
                                onDigit(digit)
                            }
                        }
                        CalcOperatorKeyButton(
                            operator = CalcOperator.SUBTRACT,
                            selected = uiState.activeOperator == CalcOperator.SUBTRACT,
                            size = keySize,
                            onClick = { performKeyHaptic(); onOperator(CalcOperator.SUBTRACT) }
                        )
                    }

                    // Row 4: 1, 2, 3, +
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CALC_ROW_BOTTOM.forEach { digit ->
                            CalcDigitKey(digit = digit, size = keySize) {
                                performKeyHaptic()
                                onDigit(digit)
                            }
                        }
                        CalcOperatorKeyButton(
                            operator = CalcOperator.ADD,
                            selected = uiState.activeOperator == CalcOperator.ADD,
                            size = keySize,
                            onClick = { performKeyHaptic(); onOperator(CalcOperator.ADD) }
                        )
                    }

                    // Row 5: ±, 0, ., =
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalcKeyButton(
                            label = "±",
                            size = keySize,
                            backgroundColor = CalculatorPalette.DigitKey,
                            contentColor = CalculatorPalette.TextPrimary,
                            fontSize = 30.sp,
                            contentDescription = "Toggle sign",
                            testTag = "calc_key_sign",
                            onClick = { performKeyHaptic(); onToggleSign() }
                        )
                        CalcDigitKey(digit = '0', size = keySize) {
                            performKeyHaptic()
                            onDigit('0')
                        }
                        CalcKeyButton(
                            label = ".",
                            size = keySize,
                            backgroundColor = CalculatorPalette.DigitKey,
                            contentColor = CalculatorPalette.TextPrimary,
                            fontSize = 34.sp,
                            contentDescription = "Decimal point",
                            testTag = "calc_key_decimal",
                            onClick = { performKeyHaptic(); onDecimal() }
                        )
                        CalcKeyButton(
                            label = "=",
                            size = keySize,
                            backgroundColor = CalculatorPalette.OperatorKey,
                            contentColor = CalculatorPalette.TextPrimary,
                            fontSize = 36.sp,
                            contentDescription = "Equals",
                            testTag = "calc_key_equals",
                            onClick = { performKeyHaptic(); onEquals() }
                        )
                    }
                }
            }
        }
    }

    if (showHistorySheet) {
        CalculatorHistorySheet(
            history = uiState.history,
            onSelect = { item ->
                onSelectHistoryItem(item)
                showHistorySheet = false
            },
            onClearAll = onClearHistory,
            onDismiss = { showHistorySheet = false }
        )
    }

    if (showAdvancedSheet) {
        AdvancedSettingsSheet(
            hasPasscode = uiState.hasPasscode,
            message = uiState.advancedMessage,
            error = uiState.advancedError,
            onSaveNewPasscode = onSaveNewPasscode,
            onChangePasscode = onChangePasscode,
            onResetPasscodeVerified = onResetPasscodeVerified,
            onReportError = onAdvancedError,
            onClearFeedback = onClearAdvancedFeedback,
            onDismiss = {
                onClearAdvancedFeedback()
                showAdvancedSheet = false
            }
        )
    }
}

@Composable
private fun CalcDigitKey(digit: Char, size: Dp, onClick: () -> Unit) {
    CalcKeyButton(
        label = digit.toString(),
        size = size,
        backgroundColor = CalculatorPalette.DigitKey,
        contentColor = CalculatorPalette.TextPrimary,
        fontSize = 32.sp,
        contentDescription = digit.toString(),
        testTag = "calc_key_$digit",
        onClick = onClick
    )
}

@Composable
private fun CalcOperatorKeyButton(
    operator: CalcOperator,
    selected: Boolean,
    size: Dp,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) CalculatorPalette.TextPrimary else CalculatorPalette.OperatorKey,
        label = "opBg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) CalculatorPalette.OperatorKey else CalculatorPalette.TextPrimary,
        label = "opFg"
    )
    val tag = when (operator) {
        CalcOperator.ADD -> "calc_key_add"
        CalcOperator.SUBTRACT -> "calc_key_sub"
        CalcOperator.MULTIPLY -> "calc_key_mul"
        CalcOperator.DIVIDE -> "calc_key_div"
    }
    val desc = when (operator) {
        CalcOperator.ADD -> "Add"
        CalcOperator.SUBTRACT -> "Subtract"
        CalcOperator.MULTIPLY -> "Multiply"
        CalcOperator.DIVIDE -> "Divide"
    }
    CalcKeyButton(
        label = operator.symbol,
        size = size,
        backgroundColor = bgColor,
        contentColor = fgColor,
        fontSize = 36.sp,
        contentDescription = desc,
        testTag = tag,
        onClick = onClick
    )
}

@Composable
private fun CalcKeyButton(
    label: String,
    size: Dp,
    backgroundColor: Color,
    contentColor: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(stiffness = 700f),
        label = "keyScale"
    )

    Box(
        modifier = Modifier
            .size(size)
            .scale(scale)
            .clip(CircleShape)
            .background(backgroundColor)
            .testTag(testTag)
            .semantics { this.contentDescription = contentDescription }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.25f)),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = contentColor,
                fontSize = fontSize,
                fontWeight = FontWeight.Normal,
                fontFeatureSettings = "tnum"
            )
        )
    }
}

@Composable
private fun CalcIconKeyButton(
    icon: ImageVector,
    size: Dp,
    backgroundColor: Color,
    contentColor: Color,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(stiffness = 700f),
        label = "iconKeyScale"
    )

    Box(
        modifier = Modifier
            .size(size)
            .scale(scale)
            .clip(CircleShape)
            .background(backgroundColor)
            .testTag(testTag)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.25f)),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(26.dp)
        )
    }
}
