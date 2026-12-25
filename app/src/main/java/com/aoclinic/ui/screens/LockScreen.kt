package com.aoclinic.ui.screens

import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.LocalAppLanguage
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

    val isArabic = resolveIsArabic(LocalAppLanguage.current, LocalConfiguration.current.locales[0].language)

    val biometricEnabled: Boolean by vm.biometricEnabledFlow.collectAsState(initial = false)
    val lockedUntil by vm.lockedUntilFlow.collectAsState(initial = 0L)

    var pin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    var lockoutSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(lockedUntil) {
        while (true) {
            val now = System.currentTimeMillis()
            val remMs = lockedUntil - now
            lockoutSeconds = if (remMs > 0) ((remMs + 999L) / 1000L).toInt() else 0
            if (remMs <= 0) break
            delay(1000L)
        }
    }

    val isLocked = lockoutSeconds > 0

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

    BackHandler {
        onSignOut()
    }

    fun submitPin(enteredPin: String) {
        isVerifying = true
        scope.launch {
            if (vm.verifyPasscode(enteredPin)) {
                pin = ""
                errorMessage = null
                isVerifying = false
                vm.resetFailedPinAttempts()
                onUnlocked()
            } else {
                vm.recordFailedPinAttempt()
                pin = ""
                isVerifying = false
                errorMessage = authL.wrong_pin
            }
        }
    }

    fun onDigit(digit: String) {
        if (!isLocked && !isVerifying && pin.length < 4) {
            errorMessage = null
            pin += digit
            if (pin.length == 4) {
                submitPin(pin)
            }
        }
    }

    fun onBackspace() {
        if (!isLocked && !isVerifying && pin.isNotEmpty()) {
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
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Badge
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(colors.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(32.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Title
        Text(
            text = authL.unlock_title,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.text
        )

        Spacer(modifier = Modifier.height(45.dp))

        // Dots
        AoPinDots(
            filledCount = pin.length,
            length = 4,
            isError = errorMessage != null || isLocked
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Reserved Error / Verification Slot (Fixed 18dp Box)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isVerifying) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary
                )
            } else if (isLocked || errorMessage != null) {
                val textToDisplay = when {
                    lockoutSeconds > 0 -> {
                        val secFormatted = formatCount(lockoutSeconds, isArabic)
                        String.format(authL.locked_wait, secFormatted)
                    }
                    else -> errorMessage!!
                }
                Text(
                    text = textToDisplay,
                    style = AoCaptionStyle,
                    color = colors.danger
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Keypad
        AoNumPad(
            onDigit = { onDigit(it) },
            onBackspace = { onBackspace() },
            enabled = !isLocked && !isVerifying,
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
