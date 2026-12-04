package com.aoclinic.ui.screens

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.BuildConfig
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.*
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onNavigateToSignUp: () -> Unit = {},
    onNavigateToForgotPassword: () -> Unit = {}
) {
    val vm: AuthVm = hiltViewModel()
    val uiState by vm.uiState.collectAsState()
    
    val strings = LocalStrings.current
    val authL = strings.authGroup
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val credentialManager = remember { CredentialManager.create(context) }

    var emailOrPhone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    LaunchedEffect(uiState.isSuccess) {
        if (uiState.isSuccess) {
            onLoginSuccess()
        }
    }

    LaunchedEffect(uiState.isProfileIncomplete) {
        if (uiState.isProfileIncomplete) {
            onNavigateToSignUp()
        }
    }

    fun handleGoogleSignIn() {
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isBlank()) {
            Log.e("Auth", "GOOGLE_WEB_CLIENT_ID is blank in local.properties")
            vm.setError("Google Web Client ID is not configured in local.properties")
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
                    vm.setError("Please select a Google account")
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

    val isButtonEnabled = !uiState.isLoading && emailOrPhone.isNotBlank() && password.isNotBlank()

    AoAuthScaffold(
        footer = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = authL.no_account_prompt,
                    style = AoLabelStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal),
                    color = colors.textMuted
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = authL.create_account,
                    style = AoLabelStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.primary,
                    modifier = Modifier.clickable { onNavigateToSignUp() }
                )
            }
        }
    ) {
        Text(
            text = authL.sign_in,
            style = AoTitleStyle,
            color = colors.text
        )
        Spacer(modifier = Modifier.height(18.dp))

        AoTextField(
            label = authL.email,
            value = emailOrPhone,
            onValueChange = {
                emailOrPhone = it
                vm.clearError()
            },
            placeholder = "name@example.com",
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        AoTextField(
            label = authL.password,
            value = password,
            onValueChange = {
                password = it
                vm.clearError()
            },
            isPassword = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (isButtonEnabled) {
                        vm.login(emailOrPhone, password)
                    }
                }
            )
        )

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd
        ) {
            Text(
                text = authL.forgot_password,
                style = AoLabelStyle.copy(fontSize = 14.sp),
                color = colors.primary,
                modifier = Modifier.clickable { onNavigateToForgotPassword() }
            )
        }

        if (uiState.error != null) {
            Spacer(modifier = Modifier.height(12.dp))
            AoMessage(text = uiState.error!!, tone = AoMessageTone.Error)
        }

        Spacer(modifier = Modifier.height(18.dp))

        AoButton(
            text = authL.sign_in,
            onClick = { vm.login(emailOrPhone, password) },
            enabled = isButtonEnabled,
            loading = uiState.isLoading,
            modifier = Modifier.fillMaxWidth()
        )

        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()) {
            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(colors.outline)
                )
                Text(
                    text = authL.or_divider,
                    style = AoCaptionStyle.copy(fontSize = 14.sp),
                    color = colors.textMuted,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(colors.outline)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            AoButton(
                text = authL.continue_with_google,
                onClick = { handleGoogleSignIn() },
                style = AoButtonStyle.Secondary,
                enabled = !uiState.isLoading,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
