package com.aoclinic.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.LocalAppLanguage
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.screens.pin.*
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@Composable
fun ChangePinScreen(
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    vm: SecurityVm = hiltViewModel()
) {
    val strings = LocalStrings.current
    val authL = strings.authGroup
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()

    val isArabic = resolveIsArabic(LocalAppLanguage.current, LocalConfiguration.current.locales[0].language)

    val lockedUntil by vm.lockedUntilFlow.collectAsState(initial = 0L)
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

    var flowState by remember { mutableStateOf(startPinFlow(hasPasscode = true)) }

    BackHandler {
        if (flowState.step == PinStep.CONFIRM) {
            flowState = flowState.copy(step = PinStep.NEW, entered = "", newPin = "", error = null)
        } else if (flowState.step == PinStep.NEW) {
            flowState = flowState.copy(step = PinStep.CURRENT, entered = "", currentPin = "", error = null)
        } else {
            onExit()
        }
    }

    fun onDigitEntered(digit: String) {
        if (isLocked || flowState.isVerifying || flowState.entered.length >= 4) return
        val nextState = flowState.onDigit(digit)
        flowState = nextState

        if (nextState.entered.length == 4) {
            when (nextState.step) {
                PinStep.CURRENT -> {
                    if (isLocked) return
                    flowState = nextState.withVerify()
                    scope.launch {
                        flowState = nextState.verifyCurrent(
                            verify = { vm.verifyPasscode(it) },
                            recordFailure = { vm.recordFailedPinAttempt() }
                        )
                    }
                }
                PinStep.NEW -> {
                    if (isTrivialPin(nextState.entered)) {
                        flowState = nextState.refusedAsTooSimple()
                    } else {
                        flowState = nextState.copy(
                            step = PinStep.CONFIRM,
                            newPin = nextState.entered,
                            entered = "",
                            error = null
                        )
                    }
                }
                PinStep.CONFIRM -> {
                    if (nextState.entered == nextState.currentPin) {
                        flowState = nextState.refusedAsSame()
                    } else if (nextState.entered != nextState.newPin) {
                        flowState = nextState.confirmMismatch()
                    } else {
                        flowState = nextState.withVerify()
                        scope.launch {
                            flowState = nextState.saveWith { passcode ->
                                vm.setPasscode(passcode)
                            }
                        }
                    }
                }
                PinStep.SUCCESS -> {}
            }
        }
    }

    fun onBackspacePressed() {
        if (flowState.isVerifying) return
        flowState = flowState.onBackspace()
    }

    val (title, subtitle) = when (flowState.step) {
        PinStep.CURRENT -> authL.pin_current_title to authL.pin_current_subtitle
        PinStep.NEW -> authL.pin_new_title to authL.pin_new_subtitle
        PinStep.CONFIRM -> authL.pin_confirm_title to authL.pin_confirm_subtitle
        PinStep.SUCCESS -> authL.pin_success_title to authL.pin_success_body
    }

    val stepIndex = when (flowState.step) {
        PinStep.CURRENT -> 1
        PinStep.NEW -> 2
        PinStep.CONFIRM -> 3
        PinStep.SUCCESS -> 3
    }

    Column(
        modifier = modifier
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
                .background(
                    if (flowState.step == PinStep.SUCCESS) colors.success.copy(alpha = 0.12f)
                    else colors.primary.copy(alpha = 0.12f)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (flowState.step == PinStep.SUCCESS) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                contentDescription = null,
                tint = if (flowState.step == PinStep.SUCCESS) colors.success else colors.primary,
                modifier = Modifier.size(32.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Title
        Text(
            text = title,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.text
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Subtitle
        Text(
            text = subtitle,
            style = AoLabelStyle,
            color = colors.textMuted
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Step Label & Segments
        if (flowState.step != PinStep.SUCCESS) {
            val stepFormatted = formatCount(stepIndex, isArabic)
            val totalFormatted = formatCount(flowState.stepCount, isArabic)
            val stepText = String.format(authL.pin_step_format, stepFormatted, totalFormatted)

            Text(
                text = stepText,
                style = AoCaptionStyle,
                color = colors.textMuted
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (s in 1..flowState.stepCount) {
                    val isDoneOrActive = s <= stepIndex
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (isDoneOrActive) colors.primary else colors.outline)
                    )
                }
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (s in 1..flowState.stepCount) {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(colors.primary)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(45.dp))

        // Dots
        AoPinDots(
            filledCount = if (flowState.step == PinStep.SUCCESS) 4 else flowState.entered.length,
            length = 4,
            isError = flowState.error != null || isLocked
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Reserved Error / Verification Slot (Fixed 18dp Box)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp),
            contentAlignment = Alignment.Center
        ) {
            if (flowState.isVerifying) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary
                )
            } else if (isLocked || flowState.error != null) {
                val textToDisplay = when {
                    isLocked -> {
                        val secFormatted = formatCount(lockoutSeconds, isArabic)
                        String.format(authL.locked_wait, secFormatted)
                    }
                    else -> {
                        when (flowState.error) {
                            PinError.WRONG_CURRENT -> authL.wrong_pin
                            PinError.MISMATCH -> authL.pin_error_mismatch
                            PinError.SAME_AS_CURRENT -> authL.pin_error_same
                            PinError.TOO_SIMPLE -> authL.pin_too_simple
                            PinError.SAVE_FAILED -> authL.pin_save_failed
                            null -> ""
                        }
                    }
                }
                Text(
                    text = textToDisplay,
                    style = AoCaptionStyle,
                    color = colors.danger
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Keypad or Done Button
        if (flowState.step != PinStep.SUCCESS) {
            AoNumPad(
                onDigit = { onDigitEntered(it) },
                onBackspace = { onBackspacePressed() },
                enabled = !isLocked && !flowState.isVerifying,
                onBiometric = null
            )
        } else {
            Spacer(modifier = Modifier.height(32.dp))
            AoButton(
                text = authL.pin_done,
                onClick = onExit,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
