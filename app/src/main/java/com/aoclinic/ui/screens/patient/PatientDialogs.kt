package com.aoclinic.ui.screens.patient

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.aoclinic.system.UserProfile
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferCaseDialog(doctors: List<UserProfile>, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val L = LocalStrings.current
    Dialog(onDismissRequest = onDismiss) {
        AOClinicCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AOClinicText(L.transfer_case, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                AOClinicText(L.select_doctor, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(0.5f))
                
                if (doctors.isEmpty()) {
                    AOClinicText("No other doctors found in this clinic.", color = ErrorRose, style = MaterialTheme.typography.labelSmall)
                }
                
                doctors.forEach { doc ->
                    AOClinicRow(
                        onClick = { onConfirm(doc.uid) }
                    ) {
                        Icon(Icons.Rounded.Person, null, tint = PrimaryBlue)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            AOClinicText(doc.name, fontWeight = FontWeight.Bold)
                            AOClinicText(doc.role.name, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(0.5f))
                        }
                    }
                }
                
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text(L.cancel, color = Color.White.copy(0.6f)) }
            }
        }
    }
}

@Composable
fun QuickSessionDialog(
    onDismiss: () -> Unit,
    onConfirm: (Double, Double) -> Unit
) {
    val L = LocalStrings.current
    var amount by remember { mutableStateOf("") }
    var labFee by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        AOClinicCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AOClinicText(L.quick_session, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                
                AOClinicTextField(
                    value = amount,
                    onValueChange = { if (it.isEmpty() || it.toDoubleOrNull() != null) amount = it },
                    label = L.paid_now,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                AOClinicTextField(
                    value = labFee,
                    onValueChange = { if (it.isEmpty() || it.toDoubleOrNull() != null) labFee = it },
                    label = L.total_lab_fees,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AOClinicButton(
                        onClick = onDismiss,
                        text = L.cancel,
                        variant = ButtonVariant.GHOST,
                        modifier = Modifier.weight(1f)
                    )
                    AOClinicButton(
                        onClick = { 
                            onConfirm(amount.toDoubleOrNull() ?: 0.0, labFee.toDoubleOrNull() ?: 0.0)
                        },
                        text = L.confirm,
                        variant = ButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun ProfileAssistantPaymentDialog(patientName: String, onDismiss: () -> Unit, onConfirm: (Double) -> Unit) {
    val L = LocalStrings.current
    var amount by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        AOClinicCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AOClinicText(L.add_payment, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicText("Recording payment for $patientName", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(0.7f))
                
                AOClinicTextField(
                    value = amount,
                    onValueChange = { if (it.isEmpty() || it.toDoubleOrNull() != null) amount = it },
                    label = L.amount_paid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AOClinicButton(
                        onClick = onDismiss,
                        text = L.cancel,
                        variant = ButtonVariant.GHOST,
                        modifier = Modifier.weight(1f)
                    )
                    AOClinicButton(
                        onClick = { 
                            val value = amount.toDoubleOrNull() ?: 0.0
                            if (value > 0) onConfirm(value) 
                        },
                        text = L.save_payment,
                        variant = ButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
