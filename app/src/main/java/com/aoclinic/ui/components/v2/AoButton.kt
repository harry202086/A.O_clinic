package com.aoclinic.ui.components.v2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.v2.AoTheme

enum class AoButtonStyle {
    Primary,
    Secondary,
    Text,
    Danger
}

@Composable
fun AoButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: AoButtonStyle = AoButtonStyle.Primary,
    loading: Boolean = false,
    enabled: Boolean = true
) {
    val buttonModifier = modifier.height(52.dp)
    val isClickable = enabled && !loading
    val padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)

    when (style) {
        AoButtonStyle.Primary -> {
            Button(
                onClick = { if (isClickable) onClick() },
                enabled = enabled,
                shape = AoTheme.shapes.button,
                contentPadding = padding,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AoTheme.colors.primary,
                    contentColor = AoTheme.colors.onPrimary,
                    disabledContainerColor = AoTheme.colors.primary.copy(alpha = 0.40f),
                    disabledContentColor = AoTheme.colors.onPrimary
                ),
                modifier = buttonModifier
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = AoTheme.colors.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        AoButtonStyle.Secondary -> {
            OutlinedButton(
                onClick = { if (isClickable) onClick() },
                enabled = enabled,
                shape = AoTheme.shapes.button,
                contentPadding = padding,
                border = BorderStroke(
                    width = 1.5.dp,
                    color = if (enabled) AoTheme.colors.outline else AoTheme.colors.outline.copy(alpha = 0.4f)
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = AoTheme.colors.primaryDark,
                    disabledContentColor = AoTheme.colors.primaryDark.copy(alpha = 0.4f)
                ),
                modifier = buttonModifier
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = AoTheme.colors.primary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        AoButtonStyle.Text -> {
            TextButton(
                onClick = { if (isClickable) onClick() },
                enabled = enabled,
                shape = AoTheme.shapes.button,
                contentPadding = padding,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = AoTheme.colors.primary,
                    disabledContentColor = AoTheme.colors.primary.copy(alpha = 0.4f)
                ),
                modifier = buttonModifier
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = AoTheme.colors.primary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        AoButtonStyle.Danger -> {
            Button(
                onClick = { if (isClickable) onClick() },
                enabled = enabled,
                shape = AoTheme.shapes.button,
                contentPadding = padding,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AoTheme.colors.dangerButton,
                    contentColor = AoTheme.colors.onPrimary,
                    disabledContainerColor = AoTheme.colors.dangerButton.copy(alpha = 0.40f),
                    disabledContentColor = AoTheme.colors.onPrimary
                ),
                modifier = buttonModifier
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = AoTheme.colors.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
