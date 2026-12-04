package com.aoclinic.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.*

@Composable
fun ForgotPasswordScreen(
    onNavigateToLogin: () -> Unit,
    modifier: Modifier = Modifier,
    vm: AuthVm = hiltViewModel()
) {
    val uiState by vm.uiState.collectAsState()
    val strings = LocalStrings.current
    val authL = strings.authGroup
    val colors = LocalAppColors.current

    var email by remember { mutableStateOf("") }
    var resetSuccessMessage by remember { mutableStateOf<String?>(null) }
    val isButtonEnabled = !uiState.isLoading && email.isNotBlank()

    AoAuthScaffold(
        modifier = modifier,
        footer = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = authL.back_to_login,
                    style = AoLabelStyle.copy(fontSize = 14.sp),
                    color = colors.primary,
                    modifier = Modifier.clickable { onNavigateToLogin() }
                )
            }
        }
    ) {
        Text(
            text = authL.forgot_password_title,
            style = AoTitleStyle,
            color = colors.text
        )
        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = authL.forgot_password_instruction,
            style = AoBodyStyle,
            color = colors.textMuted
        )

        Spacer(modifier = Modifier.height(24.dp))

        AoTextField(
            label = authL.email,
            value = email,
            onValueChange = {
                email = it
                vm.clearError()
                resetSuccessMessage = null
            },
            placeholder = "name@example.com",
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (isButtonEnabled) {
                        vm.sendPasswordResetEmail(email) { msg ->
                            resetSuccessMessage = msg
                        }
                    }
                }
            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (resetSuccessMessage != null) {
            AoMessage(text = resetSuccessMessage!!, tone = AoMessageTone.Success)
            Spacer(modifier = Modifier.height(16.dp))
        } else if (uiState.error != null) {
            AoMessage(text = uiState.error!!, tone = AoMessageTone.Error)
            Spacer(modifier = Modifier.height(16.dp))
        }

        AoButton(
            text = authL.send_reset_link,
            onClick = {
                vm.sendPasswordResetEmail(email) { msg ->
                    resetSuccessMessage = msg
                }
            },
            enabled = isButtonEnabled,
            loading = uiState.isLoading,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
