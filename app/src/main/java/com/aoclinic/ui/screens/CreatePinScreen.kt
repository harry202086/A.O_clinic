package com.aoclinic.ui.screens

import androidx.biometric.BiometricManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.*

@Composable
fun CreatePinScreen(
    onPinCreated: () -> Unit,
    modifier: Modifier = Modifier,
    vm: SecurityVm = hiltViewModel()
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val authL = strings.authGroup
    val colors = LocalAppColors.current

    var isConfirmStep by remember { mutableStateOf(false) }
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var enableBiometric by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val currentPin = if (!isConfirmStep) firstPin else confirmPin

    val canUseBiometrics = remember(context) {
        val manager = BiometricManager.from(context)
        manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun isTrivialPin(p: String): Boolean {
        if (p == "0000" || p == "1111" || p == "2222" || p == "3333" || p == "4444" ||
            p == "5555" || p == "6666" || p == "7777" || p == "8888" || p == "9999" ||
            p == "1234" || p == "4321" || p == "0123" || p == "3210") return true
        return false
    }

    fun onDigit(digit: String) {
        errorMessage = null
        if (!isConfirmStep) {
            if (firstPin.length < 4) {
                firstPin += digit
                if (firstPin.length == 4) {
                    if (isTrivialPin(firstPin)) {
                        errorMessage = authL.pin_too_simple
                        firstPin = ""
                    } else {
                        isConfirmStep = true
                    }
                }
            }
        } else {
            if (confirmPin.length < 4) {
                confirmPin += digit
                if (confirmPin.length == 4) {
                    if (confirmPin != firstPin) {
                        errorMessage = authL.pin_mismatch
                        confirmPin = ""
                    }
                }
            }
        }
    }

    fun onBackspace() {
        errorMessage = null
        if (!isConfirmStep) {
            if (firstPin.isNotEmpty()) {
                firstPin = firstPin.dropLast(1)
            }
        } else {
            if (confirmPin.isNotEmpty()) {
                confirmPin = confirmPin.dropLast(1)
            } else {
                isConfirmStep = false
                firstPin = ""
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = authL.create_pin_title,
            style = AoTitleStyle,
            color = colors.text
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (!isConfirmStep) authL.create_pin_body else authL.confirm_pin,
            style = AoBodyStyle,
            color = colors.textMuted
        )

        Spacer(modifier = Modifier.height(24.dp))

        AoPinDots(
            filledCount = currentPin.length,
            length = 4
        )

        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(16.dp))
            AoMessage(text = errorMessage!!, tone = AoMessageTone.Error)
        }

        Spacer(modifier = Modifier.height(24.dp))

        AoNumPad(
            onDigit = { onDigit(it) },
            onBackspace = { onBackspace() }
        )

        if (canUseBiometrics) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = authL.enable_biometric,
                    style = AoBodyStyle,
                    color = colors.text
                )
                Switch(
                    checked = enableBiometric,
                    onCheckedChange = { enableBiometric = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onPrimary,
                        checkedTrackColor = colors.primary
                    )
                )
            }
        }

        if (isConfirmStep && confirmPin.length == 4 && errorMessage == null) {
            Spacer(modifier = Modifier.height(24.dp))
            AoButton(
                text = authL.save_pin,
                onClick = {
                    vm.setPasscode(firstPin)
                    vm.setBiometricEnabled(enableBiometric && canUseBiometrics)
                    vm.setLockEnabled(true)
                    onPinCreated()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
