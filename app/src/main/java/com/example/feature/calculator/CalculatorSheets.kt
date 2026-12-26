package com.example.feature.calculator

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalculatorHistorySheet(
    history: List<CalculationHistoryItem>,
    onSelect: (CalculationHistoryItem) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CalculatorPalette.SurfaceElevated,
        contentColor = CalculatorPalette.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "History",
                    color = CalculatorPalette.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (history.isNotEmpty()) {
                    TextButton(
                        onClick = onClearAll,
                        modifier = Modifier.testTag("calc_history_clear")
                    ) {
                        Text(
                            text = "Clear",
                            color = CalculatorPalette.OperatorKey,
                            fontSize = 14.sp
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            if (history.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Calculate,
                        contentDescription = null,
                        tint = CalculatorPalette.TextSecondary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "No calculations yet",
                        color = CalculatorPalette.TextSecondary,
                        fontSize = 15.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                ) {
                    items(history, key = { it.id }) { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelect(item) }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = item.expression,
                                style = TextStyle(
                                    color = CalculatorPalette.TextSecondary,
                                    fontSize = 15.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                textAlign = TextAlign.End
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "= ${item.result}",
                                style = TextStyle(
                                    color = CalculatorPalette.TextPrimary,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                textAlign = TextAlign.End
                            )
                        }
                        HorizontalDivider(color = CalculatorPalette.Divider)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdvancedSettingsSheet(
    hasPasscode: Boolean,
    message: String?,
    error: String?,
    onSaveNewPasscode: (String, String) -> Boolean,
    onChangePasscode: (String, String, String) -> Boolean,
    onResetPasscodeVerified: () -> Unit,
    onReportError: (String) -> Unit,
    onClearFeedback: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Change, 1 = Reset
    var currentCode by remember { mutableStateOf("") }
    var newCode by remember { mutableStateOf("") }
    var confirmCode by remember { mutableStateOf("") }

    fun clearInputs() {
        currentCode = ""
        newCode = ""
        confirmCode = ""
    }

    ModalBottomSheet(
        onDismissRequest = {
            clearInputs()
            onDismiss()
        },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CalculatorPalette.SurfaceElevated,
        contentColor = CalculatorPalette.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Advanced",
                color = CalculatorPalette.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            )

            if (!hasPasscode) {
                Text(
                    text = "Set a numeric access code (4–12 digits). It is stored encrypted on this device only.",
                    color = CalculatorPalette.TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )

                NumericCodeField(
                    label = "Numeric code",
                    value = newCode,
                    onValueChange = {
                        newCode = it.filter { ch -> ch in '0'..'9' }.take(PasscodeCrypto.MAX_LENGTH)
                        onClearFeedback()
                    },
                    testTag = "calc_setup_code_input"
                )

                NumericCodeField(
                    label = "Confirm code",
                    value = confirmCode,
                    onValueChange = {
                        confirmCode = it.filter { ch -> ch in '0'..'9' }.take(PasscodeCrypto.MAX_LENGTH)
                        onClearFeedback()
                    },
                    testTag = "calc_setup_confirm_input"
                )

                FeedbackBanner(message = message, error = error)

                Button(
                    onClick = {
                        val saved = onSaveNewPasscode(newCode, confirmCode)
                        if (saved) clearInputs()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CalculatorPalette.OperatorKey,
                        contentColor = CalculatorPalette.TextPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("calc_setup_add_button")
                ) {
                    Text(text = "Add", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                // Mode switch tabs: Change / Reset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CalculatorPalette.Surface)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Change", "Reset").forEachIndexed { index, title ->
                        val selected = modeTab == index
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) CalculatorPalette.DigitKey else Color.Transparent
                                )
                                .clickable {
                                    modeTab = index
                                    clearInputs()
                                    onClearFeedback()
                                }
                                .testTag("calc_advanced_tab_${title.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = if (selected) CalculatorPalette.TextPrimary else CalculatorPalette.TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }

                if (modeTab == 0) {
                    NumericCodeField(
                        label = "Current code",
                        value = currentCode,
                        onValueChange = {
                            currentCode = it.filter { ch -> ch in '0'..'9' }.take(PasscodeCrypto.MAX_LENGTH)
                            onClearFeedback()
                        },
                        testTag = "calc_change_current_input"
                    )
                    NumericCodeField(
                        label = "New code (4–12 digits)",
                        value = newCode,
                        onValueChange = {
                            newCode = it.filter { ch -> ch in '0'..'9' }.take(PasscodeCrypto.MAX_LENGTH)
                            onClearFeedback()
                        },
                        testTag = "calc_change_new_input"
                    )
                    NumericCodeField(
                        label = "Confirm new code",
                        value = confirmCode,
                        onValueChange = {
                            confirmCode = it.filter { ch -> ch in '0'..'9' }.take(PasscodeCrypto.MAX_LENGTH)
                            onClearFeedback()
                        },
                        testTag = "calc_change_confirm_input"
                    )

                    FeedbackBanner(message = message, error = error)

                    Button(
                        onClick = {
                            val updated = onChangePasscode(currentCode, newCode, confirmCode)
                            if (updated) clearInputs()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CalculatorPalette.OperatorKey,
                            contentColor = CalculatorPalette.TextPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("calc_change_save_button")
                    ) {
                        Text(text = "Add", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CalculatorPalette.Surface)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LockReset,
                            contentDescription = null,
                            tint = CalculatorPalette.OperatorKey,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Forgot your numeric code?",
                            color = CalculatorPalette.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Verify with your device screen lock or biometric to clear the saved code and set a new one.",
                            color = CalculatorPalette.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }

                    FeedbackBanner(message = message, error = error)

                    OutlinedButton(
                        onClick = {
                            onClearFeedback()
                            DeviceAuthResetHelper.requestResetVerification(
                                context = context,
                                onVerified = {
                                    clearInputs()
                                    onResetPasscodeVerified()
                                },
                                onError = { reason ->
                                    onReportError(reason)
                                }
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("calc_reset_verify_button")
                    ) {
                        Text(
                            text = "Verify device lock & reset",
                            color = CalculatorPalette.OperatorKey,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Note: Clearing app data or reinstalling removes the local numeric code.",
                color = CalculatorPalette.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun NumericCodeField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    testTag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CalculatorPalette.OperatorKey,
            unfocusedBorderColor = CalculatorPalette.Divider,
            focusedLabelColor = CalculatorPalette.OperatorKey,
            unfocusedLabelColor = CalculatorPalette.TextSecondary,
            focusedTextColor = CalculatorPalette.TextPrimary,
            unfocusedTextColor = CalculatorPalette.TextPrimary,
            cursorColor = CalculatorPalette.OperatorKey
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

@Composable
private fun FeedbackBanner(message: String?, error: String?) {
    if (!error.isNullOrBlank()) {
        Text(
            text = error,
            color = CalculatorPalette.ErrorText,
            fontSize = 13.sp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("calc_advanced_error")
        )
    } else if (!message.isNullOrBlank()) {
        Text(
            text = message,
            color = CalculatorPalette.SuccessText,
            fontSize = 13.sp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("calc_advanced_message")
        )
    }
}
