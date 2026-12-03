package com.aoclinic.ui.components.v2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.v2.AoCaptionStyle
import com.aoclinic.ui.theme.v2.AoLabelStyle
import com.aoclinic.ui.theme.v2.AoTheme

@Composable
fun AoTextField(
    label: String? = null,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    isPassword: Boolean = false,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = true
) {
    var passwordVisible by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (!label.isNullOrEmpty()) {
            Text(
                text = label,
                style = AoLabelStyle,
                color = AoTheme.colors.muted,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            isError = isError,
            singleLine = singleLine,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                textDirection = TextDirection.Ltr
            ),
            placeholder = if (!placeholder.isNullOrEmpty()) {
                {
                    Text(
                        text = placeholder,
                        style = AoCaptionStyle.copy(textDirection = TextDirection.Ltr),
                        color = AoTheme.colors.muted.copy(alpha = 0.6f)
                    )
                }
            } else null,
            leadingIcon = leadingIcon,
            trailingIcon = if (isPassword) {
                {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = null,
                            tint = AoTheme.colors.muted
                        )
                    }
                }
            } else trailingIcon,
            visualTransformation = if (isPassword && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None,
            shape = AoTheme.shapes.input,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = AoTheme.colors.surface2,
                unfocusedContainerColor = AoTheme.colors.surface2,
                disabledContainerColor = AoTheme.colors.surface2,
                focusedBorderColor = if (isError) AoTheme.colors.danger else AoTheme.colors.primary,
                unfocusedBorderColor = if (isError) AoTheme.colors.danger else AoTheme.colors.outline,
                focusedTextColor = AoTheme.colors.ink,
                unfocusedTextColor = AoTheme.colors.ink
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        )

        if (!supportingText.isNullOrEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) AoTheme.colors.danger else AoTheme.colors.muted
            )
        }
    }
}
