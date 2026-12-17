package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun EmailVerificationScreen(
    onCheckVerification: suspend () -> Unit,
    onLogout: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val auth = FirebaseAuth.getInstance()
    val user = auth.currentUser
    val email = user?.email ?: ""
    val L = LocalStrings.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isArabic = com.aoclinic.ui.theme.v2.resolveIsArabic(com.aoclinic.LocalAppLanguage.current, configuration.locales[0].language)

    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var isResending by remember { mutableStateOf(false) }
    var isChecking by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf(0) }

    suspend fun performVerificationCheck() {
        if (isChecking) return
        isChecking = true
        message = null
        try {
            val currentUser = FirebaseAuth.getInstance().currentUser
            currentUser?.reload()?.await()
            currentUser?.getIdToken(true)?.await()
            if (currentUser?.isEmailVerified == true) {
                onCheckVerification()
            } else {
                message = if (isArabic) "البريد الإلكتروني لم يتم التحقق منه بعد" else "Email not verified yet"
                isError = true
            }
        } catch (e: Exception) {
            message = e.localizedMessage ?: "Verification check failed"
            isError = true
        } finally {
            isChecking = false
        }
    }

    // Auto-check on ON_RESUME when returning from email client/browser
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    performVerificationCheck()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1000L)
            countdown -= 1
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalAppColors.current.background),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, LocalAppColors.current.outline)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MarkEmailUnread,
                    contentDescription = null,
                    tint = LocalAppColors.current.warning,
                    modifier = Modifier.size(64.dp)
                )

                Text(
                    text = if (isArabic) "تحقق من بريدك الإلكتروني" else "Verify Your Email",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )

                Text(
                    text = if (isArabic)
                        "تم إرسال رسالة تفعيل إلى البريد الإلكتروني:\n$email\nيرجى التحقق من صندوق الوارد والضغط على رابط التفعيل."
                    else
                        "A verification email has been sent to:\n$email\nPlease check your inbox and click the verification link.",
                    color = LocalAppColors.current.textMuted,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )

                if (message != null) {
                    Text(
                        text = message!!,
                        color = if (isError) LocalAppColors.current.danger else LocalAppColors.current.success,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(8.dp))

                // 1. Resend Button
                AOClinicButton(
                    text = if (countdown > 0) {
                        if (isArabic) "إعادة الإرسال بعد ($countdown ثانية)" else "Resend in (${countdown}s)"
                    } else {
                        if (isArabic) "أرسل الرسالة مرة أخرى" else "Resend Email"
                    },
                    variant = ButtonVariant.GHOST,
                    enabled = countdown == 0 && !isResending,
                    loading = isResending,
                    onClick = {
                        scope.launch {
                            isResending = true
                            message = null
                            try {
                                user?.sendEmailVerification()?.await()
                                countdown = 60
                                message = if (isArabic) "تم إرسال رسالة التفعيل بنجاح" else "Verification email sent successfully"
                                isError = false
                            } catch (e: Exception) {
                                message = e.localizedMessage ?: "Failed to send email"
                                isError = true
                            } finally {
                                isResending = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                // 2. I've verified button
                AOClinicButton(
                    text = if (isArabic) "تحققت من الإيميل" else "I've Verified My Email",
                    variant = ButtonVariant.PRIMARY,
                    loading = isChecking,
                    onClick = {
                        scope.launch {
                            performVerificationCheck()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                // 3. Sign out
                TextButton(onClick = onLogout) {
                    Text(if (isArabic) "تسجيل الخروج" else "Sign Out", color = LocalAppColors.current.danger)
                }
            }
        }
    }
}
