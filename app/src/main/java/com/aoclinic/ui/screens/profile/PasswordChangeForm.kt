package com.aoclinic.ui.screens.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun PasswordChangeForm(
    newPassword: String,
    onNewPasswordChange: (String) -> Unit,
    confirmPassword: String,
    onConfirmPasswordChange: (String) -> Unit,
    isSaving: Boolean,
    onSubmit: () -> Unit
) {
    val L = LocalStrings.current.settingsScreenGroup
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(L.security_title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
        }

        OutlinedTextField(
            value = newPassword,
            onValueChange = onNewPasswordChange,
            label = { Text(L.new_password_label) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            visualTransformation = PasswordVisualTransformation(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = LocalAppColors.current.text,
                unfocusedTextColor = LocalAppColors.current.text,
                focusedBorderColor = LocalAppColors.current.primary,
                unfocusedBorderColor = LocalAppColors.current.outline,
                focusedLabelColor = LocalAppColors.current.primary,
                unfocusedLabelColor = LocalAppColors.current.textMuted
            )
        )

        OutlinedTextField(
            value = confirmPassword,
            onValueChange = onConfirmPasswordChange,
            label = { Text(L.confirm_new_password_label) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            visualTransformation = PasswordVisualTransformation(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = LocalAppColors.current.text,
                unfocusedTextColor = LocalAppColors.current.text,
                focusedBorderColor = LocalAppColors.current.primary,
                unfocusedBorderColor = LocalAppColors.current.outline,
                focusedLabelColor = LocalAppColors.current.primary,
                unfocusedLabelColor = LocalAppColors.current.textMuted
            )
        )

        Button(
            onClick = onSubmit,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            enabled = !isSaving && newPassword.length >= 6,
            colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary, contentColor = LocalAppColors.current.onPrimary)
        ) {
            Text(L.change_password, fontWeight = FontWeight.Bold)
        }
    }
}
