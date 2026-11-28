package com.aoclinic.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.PrimaryBlue
import com.aoclinic.ui.theme.AOColors

@Composable
fun AOClinicDeleteDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val L = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AOColors.DialogBackground,
        title = { Text(title, color = Color.White, fontWeight = FontWeight.Bold) },
        text = { Text(message, color = Color.White.copy(0.7f)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = AOColors.Error),
                shape = RoundedCornerShape(12.dp)
            ) { Text(L.delete, color = Color.White) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { 
                Text(L.cancel, color = Color.White.copy(0.6f)) 
            }
        }
    )
}

@Composable
fun AOClinicConfirmDialog(
    title: String,
    message: String,
    confirmColor: Color = PrimaryBlue,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val L = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AOColors.DialogBackground,
        title = { Text(title, color = Color.White, fontWeight = FontWeight.Bold) },
        text = { Text(message, color = Color.White.copy(0.7f)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = confirmColor),
                shape = RoundedCornerShape(12.dp)
            ) { Text(L.confirm, color = Color.White) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { 
                Text(L.cancel, color = Color.White.copy(0.6f)) 
            }
        }
    )
}
