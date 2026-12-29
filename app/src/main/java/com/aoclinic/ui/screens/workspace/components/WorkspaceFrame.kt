package com.aoclinic.ui.screens.workspace.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.ui.screens.appointments.ClosePreviousVisitBottomSheet
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors

data class WorkspaceClosePrompt(
    val openVisitId: String,
    val olderPatientName: String,
    val appointmentId: String,
    val isOlderDay: Boolean = false,
    val visitDateStr: String? = null
)

@Composable
fun WorkspaceFrame(
    patientName: String,
    visitDateStr: String,
    toothLabel: String,
    procedureLabel: String,
    errorText: String? = null,
    onDismissError: () -> Unit = {},
    canFinish: Boolean,
    finishLabel: String,
    onBack: () -> Unit = {},
    onCancel: () -> Unit = {},
    onFinish: () -> Unit = {},
    onSave: () -> Unit = {},
    closePrompt: WorkspaceClosePrompt? = null,
    onCloseIt: () -> Unit = {},
    onLeaveOpen: () -> Unit = {},
    onDismissPrompt: () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    val colors = LocalAppColors.current
    val strings = LocalStrings.current.procedureGroup
    val restorativeStrings = LocalStrings.current.restorativeGroup

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                Column {
                    // Header strip: back button, patient name on first line, date • tooth • procedure under it
                    Surface(
                        color = colors.surface,
                        tonalElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = colors.text
                                )
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = patientName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.text
                                )
                                Text(
                                    text = "$visitDateStr • $toothLabel • $procedureLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }

                    // Error banner directly under header, shown only when errorText is not null
                    if (!errorText.isNullOrBlank()) {
                        Surface(
                            color = colors.danger.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = colors.danger)
                                    Text(
                                        text = errorText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.danger
                                    )
                                }
                                TextButton(onClick = onDismissError) {
                                    Text("Dismiss", color = colors.danger)
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = {
                // Bottom action bar: Row with 16dp horizontal padding, 12dp vertical, 8dp between buttons, 90dp tall including padding
                Surface(
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp,
                    color = colors.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Cancel: OutlinedButton, 84dp wide, danger text colour
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .width(84.dp)
                                .fillMaxHeight(),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.danger),
                            border = BorderStroke(1.dp, colors.danger),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = strings.cancel_procedure,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        // Finish: OutlinedButton, 155dp wide, label finish string, enabled only when canFinish
                        OutlinedButton(
                            onClick = onFinish,
                            enabled = canFinish,
                            modifier = Modifier
                                .width(155.dp)
                                .fillMaxHeight(),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = colors.success,
                                disabledContentColor = colors.textMuted
                            ),
                            border = BorderStroke(1.dp, if (canFinish) colors.success else colors.outline),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = finishLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        // Save: Button, weight 1 filling remaining width, primary fill, two lines (save string and keep-open string at 11sp)
                        Button(
                            onClick = onSave,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = strings.save_active,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onPrimary,
                                    maxLines = 1
                                )
                                Text(
                                    text = restorativeStrings.keep_open,
                                    fontSize = 11.sp,
                                    color = colors.onPrimary.copy(alpha = 0.8f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            content(innerPadding)
        }

        // Close-previous-visit sheet driven by nullable prompt and three callbacks
        closePrompt?.let { prompt ->
            ClosePreviousVisitBottomSheet(
                olderPatientName = prompt.olderPatientName,
                visitDateStr = prompt.visitDateStr,
                isOlderDay = prompt.isOlderDay,
                appointmentStrings = LocalStrings.current.appointmentGroup,
                onCloseIt = onCloseIt,
                onLeaveOpen = onLeaveOpen,
                onDismiss = onDismissPrompt
            )
        }
    }
}
