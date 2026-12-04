package com.aoclinic.ui.screens

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LockScreen(
    onUnlocked: () -> Unit,
    onSignOut: () -> Unit = {},
    vm: SecurityVm = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = LocalStrings.current
    val authL = strings.authGroup
    val colors = LocalAppColors.current

    val biometricEnabled by vm.biometricEnabledFlow.collectAsState()
    val lockedUntil by vm.lockedUntilFlow.collectAsState(initial = 0L)

    var pin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lockoutSeconds by remember { mutableIntStateOf(0) }

    val isLocked = System.currentTimeMillis() < lockedUntil

    val canUseBiometrics = remember(context, biometricEnabled) {
        if (!biometricEnabled) false else {
            val manager = BiometricManager.from(context)
            manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
        }
    }

    fun showBiometricPrompt() {
        val activity = (context as? FragmentActivity) ?: return
        val executor = ContextCompat.getMainExecutor(context)

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(strings.app_name)
            .setNegativeButtonText(strings.general.cancel)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()

        val biometricPrompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    scope.launch {
                        vm.resetFailedPinAttempts()
                        onUnlocked()
                    }
                }
            }
        )

        biometricPrompt.authenticate(promptInfo)
    }

    LaunchedEffect(canUseBiometrics) {
        if (canUseBiometrics) {
            showBiometricPrompt()
        }
    }

    LaunchedEffect(lockoutSeconds) {
        if (lockoutSeconds > 0) {
            while (lockoutSeconds > 0) {
                delay(1000L)
                lockoutSeconds--
            }
            errorMessage = null
        }
    }

    fun submitPin(enteredPin: String) {
        scope.launch {
            if (vm.verifyPasscode(enteredPin)) {
                pin = ""
                errorMessage = null
                vm.resetFailedPinAttempts()
                onUnlocked()
            } else {
                vm.recordFailedPinAttempt()
                pin = ""
                errorMessage = authL.wrong_pin
            }
        }
    }

    fun onDigit(digit: String) {
        if (!isLocked && lockoutSeconds <= 0 && pin.length < 4) {
            errorMessage = null
            pin += digit
            if (pin.length == 4) {
                submitPin(pin)
            }
        }
    }

    fun onBackspace() {
        if (!isLocked && lockoutSeconds <= 0 && pin.isNotEmpty()) {
            errorMessage = null
            pin = pin.dropLast(1)
        }
    }

    Column(
        modifier = Modifier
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
            text = authL.unlock_title,
            style = AoTitleStyle,
            color = colors.text
        )

        Spacer(modifier = Modifier.height(24.dp))

        AoPinDots(
            filledCount = pin.length,
            length = 4
        )

        if (errorMessage != null || isLocked || lockoutSeconds > 0) {
            Spacer(modifier = Modifier.height(16.dp))
            val textToDisplay = when {
                lockoutSeconds > 0 -> formatCount(lockoutSeconds, true).let { String.format(authL.locked_wait, it) }
                isLocked -> authL.too_many_attempts
                else -> errorMessage!!
            }
            AoMessage(text = textToDisplay, tone = AoMessageTone.Error)
        }

        Spacer(modifier = Modifier.height(32.dp))

        AoNumPad(
            onDigit = { onDigit(it) },
            onBackspace = { onBackspace() },
            onBiometric = if (canUseBiometrics) { { showBiometricPrompt() } } else null
        )

        Spacer(modifier = Modifier.height(24.dp))

        TextButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = authL.forgot_pin, color = colors.primary, style = AoBodyStyle)
        }
    }
}
