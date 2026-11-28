package com.aoclinic.ui.screens

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.system.UserRole
import com.aoclinic.BuildConfig
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.aoclinic.domain.AuthMode
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Locale

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit
) {
    val vm: AuthVm = hiltViewModel()
    val uiState by vm.uiState.collectAsState()
    
    val L = LocalStrings.current
    val isArabic = L.save == "حفظ"
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val credentialManager = remember { CredentialManager.create(context) }

    var signupRole by remember { mutableStateOf(UserRole.OWNER) }
    var emailOrPhone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var clinicName by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }
    
    var selectedRoleForComplete by remember { mutableStateOf(UserRole.OWNER) }
    var showResetDialog by remember { mutableStateOf(false) }
    var resetEmail by remember { mutableStateOf("") }
    var resetMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.isSuccess) {
        if (uiState.isSuccess) {
            onLoginSuccess()
        }
    }

    LaunchedEffect(uiState.isProfileIncomplete) {
        if (uiState.isProfileIncomplete) {
            fullName = uiState.displayName
            emailOrPhone = uiState.email
            vm.setAuthMode(AuthMode.COMPLETE_PROFILE)
        }
    }

    fun handleGoogleSignIn() {
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) {
            Log.e("Auth", "GOOGLE_WEB_CLIENT_ID is blank in local.properties")
            vm.setError(if (isArabic) "معرف عميل جوجل غير مُعرّف في إعدادات التطبيق" else "Google Web Client ID is not configured in local.properties")
            return
        }

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setAutoSelectEnabled(false)
            .build()

        val passwordOption = androidx.credentials.GetPasswordOption()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .addCredentialOption(passwordOption)
            .setPreferImmediatelyAvailableCredentials(false)
            .build()

        scope.launch {
            try {
                val result = credentialManager.getCredential(
                    context = context,
                    request = request
                )
                
                val credential = result.credential
                
                if (credential is androidx.credentials.PasswordCredential) {
                    vm.setError(if (isArabic) "يرجى اختيار حساب جوجل" else "Please select a Google account")
                    return@launch
                }

                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val idToken = googleIdTokenCredential.idToken
                vm.processGoogleIdToken(idToken)
            } catch (e: Exception) {
                if (e !is NoCredentialException && e !is GetCredentialException) {
                    vm.setError(e.localizedMessage ?: "Google Sign In failed")
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink)
    ) {
        // Background Decorations
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(300.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Cyan.copy(alpha = 0.04f), Color.Transparent),
                        radius = 300f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(60.dp))
            
            // Header
            Text(
                text = "AO",
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    brush = Brush.horizontalGradient(listOf(Cyan, Purple))
                )
            )
            Text(
                text = "CLINIC",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    color = TextSecondary,
                    letterSpacing = 4.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            
            Spacer(Modifier.height(32.dp))
            
            Text(
                text = when(uiState.authMode) {
                    AuthMode.LOGIN -> if (isArabic) "مرحباً بعودتك" else "Welcome back"
                    AuthMode.COMPLETE_PROFILE -> if (isArabic) "أكمل بياناتك" else "Complete Profile"
                    else -> if (isArabic) "إنشاء حساب جديد" else "Create New Account"
                },
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
            )
            
            Spacer(Modifier.height(40.dp))

            // Form
            Column(modifier = Modifier.fillMaxWidth()) {
                if (uiState.authMode == AuthMode.COMPLETE_PROFILE) {
                    Text(
                        text = if (isArabic) "اختر دورك:" else "Select your role:",
                        color = TextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(UserRole.OWNER, UserRole.ASSISTANT).forEach { role ->
                            FilterChip(
                                selected = selectedRoleForComplete == role,
                                onClick = { selectedRoleForComplete = role },
                                label = { 
                                    val label = when(role) {
                                        UserRole.OWNER -> if (isArabic) "مالك" else "Owner"
                                        UserRole.ASSISTANT -> if (isArabic) "مساعد" else "Assistant"
                                        else -> role.name
                                    }
                                    Text(label) 
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryBlue,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                if (uiState.authMode != AuthMode.LOGIN) {
                    SmartTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = if (isArabic) "الاسم بالكامل" else "Full Name",
                        leadingIcon = { Icon(Icons.Rounded.Person, null, tint = PrimaryBlue) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                }

                if ((uiState.authMode == AuthMode.SIGNUP && signupRole == UserRole.OWNER) || (uiState.authMode == AuthMode.COMPLETE_PROFILE && selectedRoleForComplete == UserRole.OWNER)) {
                    SmartTextField(
                        value = clinicName,
                        onValueChange = { clinicName = it },
                        label = if (isArabic) "اسم العيادة" else "Clinic Name",
                        leadingIcon = { Icon(Icons.Rounded.Business, null, tint = PrimaryBlue) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                }

                if (uiState.authMode != AuthMode.COMPLETE_PROFILE) {
                    SmartTextField(
                        value = emailOrPhone,
                        onValueChange = { emailOrPhone = it },
                        label = if (isArabic) "البريد الإلكتروني" else "Email Address",
                        leadingIcon = { Icon(Icons.Rounded.Email, null, tint = PrimaryBlue) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                }

                if (uiState.authMode != AuthMode.COMPLETE_PROFILE) {
                    var passwordVisible by remember { mutableStateOf(false) }
                    SmartTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = if (isArabic) "كلمة المرور" else "Password",
                        leadingIcon = { Icon(Icons.Rounded.Lock, null, tint = PrimaryBlue) },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    null,
                                    tint = TextSecondary
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if ((uiState.authMode == AuthMode.SIGNUP && signupRole != UserRole.OWNER) || 
                    (uiState.authMode == AuthMode.COMPLETE_PROFILE && selectedRoleForComplete != UserRole.OWNER)) {
                    Spacer(Modifier.height(16.dp))
                    SmartTextField(
                        value = inviteCode,
                        onValueChange = { inviteCode = it.trim().uppercase() },
                        label = if (isArabic) "كود دعوة العيادة" else "Clinic Invite Code",
                        leadingIcon = { Icon(Icons.Rounded.Key, null, tint = PrimaryBlue) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (uiState.error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = uiState.error!!,
                        color = Red,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(Modifier.height(24.dp))

                AOClinicButton(
                    text = when(uiState.authMode) {
                        AuthMode.LOGIN -> if (isArabic) "دخول" else "Sign In"
                        AuthMode.COMPLETE_PROFILE -> if (isArabic) "حفظ ومتابعة" else "Save & Continue"
                        else -> if (isArabic) "إنشاء حساب" else "Create Account"
                    },
                    variant = ButtonVariant.PRIMARY,
                    loading = uiState.isLoading,
                    onClick = {
                        when(uiState.authMode) {
                            AuthMode.COMPLETE_PROFILE -> {
                                vm.completeProfile(fullName, selectedRoleForComplete, clinicName, inviteCode)
                            }
                            AuthMode.SIGNUP -> {
                                vm.register(fullName, emailOrPhone, password, signupRole, clinicName, inviteCode)
                            }
                            AuthMode.LOGIN -> {
                                vm.login(emailOrPhone, password)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (uiState.authMode == AuthMode.LOGIN) {
                    TextButton(
                        onClick = {
                            resetEmail = emailOrPhone
                            showResetDialog = true
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(if (isArabic) "نسيت كلمة المرور؟" else "Forgot Password?", color = TextSecondary, fontSize = 13.sp)
                    }

                    Spacer(Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = { handleGoogleSignIn() },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(0.2f))
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Filled.Login, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(if (isArabic) "الدخول بواسطة جوجل" else "Sign in with Google", color = Color.White)
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))

                // Mode Toggles
                if (uiState.authMode == AuthMode.LOGIN) {
                    TextButton(onClick = { 
                        vm.setAuthMode(AuthMode.SIGNUP)
                        signupRole = UserRole.OWNER 
                    }) { 
                        Text(if (isArabic) "إنشاء عيادة جديدة" else "Register New Clinic", color = TextSecondary) 
                    }
                    TextButton(onClick = { 
                        vm.setAuthMode(AuthMode.SIGNUP)
                        signupRole = UserRole.ASSISTANT 
                    }) {
                        Text(if (isArabic) "الانضمام كمساعد" else "Join as Assistant", color = TextSecondary) 
                    }
                }
else if (uiState.authMode != AuthMode.COMPLETE_PROFILE) {
                    TextButton(onClick = { vm.setAuthMode(AuthMode.LOGIN) }) {
                        Text(if (isArabic) "لديك حساب بالفعل؟ سجل دخولك" else "Already have an account? Sign In", color = TextSecondary) 
                    }
                }
            }
            Spacer(Modifier.height(40.dp))
        }

        if (showResetDialog) {
            AlertDialog(
                onDismissRequest = { showResetDialog = false; resetMessage = null },
                title = { Text(if (isArabic) "إعادة تعيين كلمة المرور" else "Reset Password") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = if (isArabic) "أدخل بريدك الإلكتروني لإرسال رابط إعادة التعيين:" else "Enter your email to receive a password reset link:",
                            fontSize = 13.sp,
                            color = TextSecondary
                        )
                        SmartTextField(
                            value = resetEmail,
                            onValueChange = { resetEmail = it },
                            label = if (isArabic) "البريد الإلكتروني" else "Email Address",
                            leadingIcon = { Icon(Icons.Rounded.Email, null, tint = PrimaryBlue) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (resetMessage != null) {
                            Text(
                                text = resetMessage!!,
                                color = Green,
                                fontSize = 12.sp
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.sendPasswordResetEmail(resetEmail) { msg ->
                            resetMessage = msg
                        }
                    }) {
                        Text(if (isArabic) "إرسال" else "Send")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showResetDialog = false; resetMessage = null }) {
                        Text(if (isArabic) "إغلاق" else "Close")
                    }
                }
            )
        }
    }
}
