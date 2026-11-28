package com.aoclinic.ui.screens

import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.BadgeStyle
import com.aoclinic.ui.components.StatusBadge
import com.aoclinic.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.interaction.collectIsPressedAsState

@Composable
fun LockScreen(
    onUnlocked: () -> Unit,
    vm: SecurityVm = hiltViewModel()
) {
    val userProfile by vm.userProfile.collectAsState()
    val isArabic = userProfile?.role == UserRole.ASSISTANT || userProfile?.role == UserRole.RECEPTION
    
    val biometricEnabled by vm.biometricEnabledFlow.collectAsState()
    
    var inputPasscode by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    val failedAttempts by vm.failedAttemptsFlow.collectAsState(initial = 0)
    val lockedUntil by vm.lockedUntilFlow.collectAsState(initial = 0L)
    val isLocked = System.currentTimeMillis() < lockedUntil
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    
    val context = LocalContext.current

    // Shake animation for error
    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(isError) {
        if (isError) {
            repeat(3) {
                shakeOffset.animateTo(10f, tween(50))
                shakeOffset.animateTo(-10f, tween(50))
            }
            shakeOffset.animateTo(0f, tween(50))
            isError = false
        }
    }

    fun launchBiometric() {
        val activity = context as? FragmentActivity ?: return
        val executor = ContextCompat.getMainExecutor(activity)
        
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(if (isArabic) "أمان العيادة" else "Clinic Security")
            .setSubtitle(if (isArabic) "فتح القفل باستخدام البصمة" else "Unlock using biometric")
            .setNegativeButtonText(if (isArabic) "استخدام الكود" else "Use Passcode")
            .build()

        val biometricPrompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onUnlocked()
            }
        })
        biometricPrompt.authenticate(promptInfo)
    }

    LaunchedEffect(biometricEnabled) {
        if (biometricEnabled) {
            launchBiometric()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            // SECTION 1 - Header
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                userProfile?.let { profile ->
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .shadow(8.dp, CircleShape, ambientColor = Cyan, spotColor = Cyan)
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(Cyan, Purple))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            profile.name.take(1).uppercase(),
                            color = Color.Black,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(profile.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                    StatusBadge(
                        style = when(profile.role) {
                            UserRole.OWNER -> BadgeStyle.VIP
                            UserRole.SPECIALIST -> BadgeStyle.INSIDE
                            UserRole.ASSISTANT -> BadgeStyle.PRESENT
                            else -> BadgeStyle.PLANNED
                        },
                        label = profile.role.name
                    )
                }
                
                Spacer(Modifier.height(24.dp))
                
                Text(
                    text = if (isArabic) "أدخل رمز PIN" else "Enter PIN",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    fontWeight = FontWeight.Medium
                )
            }

            // SECTION 2 - PIN Display
            Row(
                modifier = Modifier.offset(x = shakeOffset.value.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) { index ->
                    val filled = index < inputPasscode.length
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (filled) Cyan else Layer2)
                            .then(
                                if (filled) Modifier.shadow(4.dp, CircleShape, ambientColor = Cyan, spotColor = Cyan)
                                else Modifier.border(1.dp, Edge2, CircleShape)
                            )
                    )
                }
            }

            // SECTION 3 - Numpad
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val numbers = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "BIO", "0", "DEL")
                numbers.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        row.forEach { item ->
                            NumpadButton(
                                item = item,
                                isLocked = isLocked,
                                biometricEnabled = biometricEnabled,
                                onNumber = {
                                    if (inputPasscode.length < 4) {
                                        inputPasscode += it
                                        if (inputPasscode.length == 4) {
                                            scope.launch {
                                                if (vm.verifyPasscode(inputPasscode)) {
                                                    vm.resetFailedPinAttempts()
                                                    onUnlocked()
                                                } else {
                                                    isError = true
                                                    inputPasscode = ""
                                                    vm.recordFailedPinAttempt()
                                                }
                                            }
                                        }
                                    }
                                },
                                onDel = { if (inputPasscode.isNotEmpty()) inputPasscode = inputPasscode.dropLast(1) },
                                onBio = { launchBiometric() }
                            )
                        }
                    }
                }
            }

            // SECTION 4 - Status
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.height(20.dp)) {
                if (isLocked) {
                    Text(
                        text = if (isArabic) "محاولات كثيرة — انتظر..." else "Too many attempts — wait...",
                        color = Red,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp
                    )
                }
            }

            // Biometric / Key icon at bottom
            IconButton(onClick = { /* Biometric available trigger if needed */ }) {
                Icon(Icons.Rounded.Key, null, tint = TextSecondary.copy(0.4f), modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun NumpadButton(
    item: String,
    isLocked: Boolean,
    biometricEnabled: Boolean,
    onNumber: (String) -> Unit,
    onDel: () -> Unit,
    onBio: () -> Unit
) {
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.9f else 1.0f, label = "scale")

    if (item == "BIO") {
        if (biometricEnabled) {
            IconButton(
                onClick = onBio,
                modifier = Modifier.size(68.dp).scale(scale)
            ) {
                Icon(Icons.Rounded.Fingerprint, null, tint = TextPrimary, modifier = Modifier.size(32.dp))
            }
        } else {
            Spacer(Modifier.size(68.dp))
        }
    } else if (item == "DEL") {
        IconButton(
            onClick = onDel,
            modifier = Modifier.size(68.dp).scale(scale),
            enabled = !isLocked
        ) {
            Icon(Icons.AutoMirrored.Rounded.Backspace, null, tint = TextPrimary, modifier = Modifier.size(28.dp))
        }
    } else {
        Box(
            modifier = Modifier
                .size(68.dp)
                .scale(scale)
                .clip(CircleShape)
                .background(if (isPressed) Layer2 else Layer1)
                .border(1.dp, Edge, CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = !isLocked,
                    onClick = { onNumber(item) }
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = item,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isLocked) Color.Gray else TextPrimary
                )
            )
        }
    }
}
