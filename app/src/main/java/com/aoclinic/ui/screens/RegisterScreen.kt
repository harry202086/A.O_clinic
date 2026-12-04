package com.aoclinic.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.domain.AuthMode
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.*

@Composable
fun RegisterScreen(
    onNavigateToLogin: () -> Unit,
    onSuccess: () -> Unit,
    modifier: Modifier = Modifier,
    vm: AuthVm = hiltViewModel()
) {
    val uiState by vm.uiState.collectAsState()
    val strings = LocalStrings.current
    val authL = strings.authGroup
    val colors = LocalAppColors.current

    var signupRole by remember { mutableStateOf(UserRole.OWNER) }
    var selectedRoleForComplete by remember { mutableStateOf(UserRole.OWNER) }
    var fullName by remember { mutableStateOf("") }
    var clinicName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }

    LaunchedEffect(uiState.isSuccess) {
        if (uiState.isSuccess) {
            onSuccess()
        }
    }

    LaunchedEffect(uiState.isProfileIncomplete) {
        if (uiState.isProfileIncomplete) {
            fullName = uiState.displayName
            email = uiState.email
            vm.setAuthMode(AuthMode.COMPLETE_PROFILE)
        }
    }

    val isCompleteProfile = uiState.authMode == AuthMode.COMPLETE_PROFILE
    val currentRole = if (isCompleteProfile) selectedRoleForComplete else signupRole

    val isButtonEnabled = !uiState.isLoading && fullName.isNotBlank() && (
        if (isCompleteProfile) {
            if (currentRole == UserRole.OWNER) clinicName.isNotBlank() else inviteCode.isNotBlank()
        } else {
            email.isNotBlank() && password.length >= 6 && (if (currentRole == UserRole.OWNER) clinicName.isNotBlank() else inviteCode.isNotBlank())
        }
    )

    AoAuthScaffold(
        modifier = modifier,
        footer = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = authL.have_account_prompt,
                    style = AoLabelStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal),
                    color = colors.textMuted
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = authL.sign_in,
                    style = AoLabelStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.primary,
                    modifier = Modifier.clickable { onNavigateToLogin() }
                )
            }
        }
    ) {
        Text(
            text = if (isCompleteProfile) authL.complete_profile else authL.sign_up,
            style = AoTitleStyle,
            color = colors.text
        )
        Spacer(modifier = Modifier.height(18.dp))

        // Role Selection Chips
        Text(
            text = "Role",
            style = AoLabelStyle,
            color = colors.textMuted,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = currentRole == UserRole.OWNER,
                onClick = {
                    if (isCompleteProfile) selectedRoleForComplete = UserRole.OWNER else signupRole = UserRole.OWNER
                },
                label = { Text(authL.role_owner) }
            )
            FilterChip(
                selected = currentRole == UserRole.ASSISTANT,
                onClick = {
                    if (isCompleteProfile) selectedRoleForComplete = UserRole.ASSISTANT else signupRole = UserRole.ASSISTANT
                },
                label = { Text(authL.role_assistant) }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        AoTextField(
            label = authL.full_name,
            value = fullName,
            onValueChange = {
                fullName = it
                vm.clearError()
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (currentRole == UserRole.OWNER) {
            AoTextField(
                label = authL.clinic_name,
                value = clinicName,
                onValueChange = {
                    clinicName = it
                    vm.clearError()
                },
                keyboardOptions = KeyboardOptions(imeAction = if (isCompleteProfile) ImeAction.Done else ImeAction.Next)
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        if (!isCompleteProfile) {
            AoTextField(
                label = authL.email,
                value = email,
                onValueChange = {
                    email = it
                    vm.clearError()
                },
                placeholder = "name@example.com",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)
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
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (currentRole == UserRole.ASSISTANT) ImeAction.Next else ImeAction.Done)
            )

            Spacer(modifier = Modifier.height(16.dp))
        }

        if (currentRole == UserRole.ASSISTANT) {
            AoTextField(
                label = authL.invite_code,
                value = inviteCode,
                onValueChange = {
                    inviteCode = it.trim().uppercase()
                    vm.clearError()
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        if (uiState.error != null) {
            AoMessage(text = uiState.error!!, tone = AoMessageTone.Error)
            Spacer(modifier = Modifier.height(16.dp))
        }

        AoButton(
            text = if (isCompleteProfile) strings.general.save else authL.create_account,
            onClick = {
                if (isCompleteProfile) {
                    vm.completeProfile(fullName, selectedRoleForComplete, clinicName, inviteCode)
                } else {
                    vm.register(fullName, email, password, signupRole, clinicName, inviteCode)
                }
            },
            enabled = isButtonEnabled,
            loading = uiState.isLoading,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
