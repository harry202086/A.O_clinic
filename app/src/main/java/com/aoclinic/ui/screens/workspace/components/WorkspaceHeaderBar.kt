package com.aoclinic.ui.screens.workspace.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.ui.theme.getProcedureColorForType
import com.aoclinic.ui.theme.v2.LocalAppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceHeaderBar(
    patientName: String,
    toothNumber: Int,
    units: List<Int>,
    visitDateStr: String,
    caseId: String?,
    procedureType: ProcedureType,
    recordStatus: RecordStatus?,
    syncStatus: String,
    onBack: () -> Unit
) {
    val typeColor = getProcedureColorForType(procedureType)

    Surface(
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
        color = LocalAppColors.current.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column {
                        Text(
                            text = patientName.ifBlank { "Patient" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Visit: $visitDateStr",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalAppColors.current.textMuted
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Sync Status Badge
                    val (syncColor, syncLabel) = when (syncStatus) {
                        "SYNCED" -> LocalAppColors.current.success to "SYNCED"
                        "PENDING" -> LocalAppColors.current.warning to "PENDING"
                        else -> LocalAppColors.current.danger to "SYNC BLOCKED"
                    }
                    Surface(
                        color = syncColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(syncColor)
                            )
                            Text(
                                text = syncLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = syncColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Record Status Badge
                    if (recordStatus != null) {
                        val statusColor = when (recordStatus) {
                            RecordStatus.COMPLETED -> LocalAppColors.current.success
                            RecordStatus.ACTIVE -> LocalAppColors.current.primary
                            RecordStatus.CANCELLED -> LocalAppColors.current.danger
                            else -> LocalAppColors.current.textMuted
                        }
                        Surface(
                            color = statusColor.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = recordStatus.name,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Sub-header Info Row: Tooth/Site + Procedure Type + Treatment Case
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Tooth / Units Badge
                Surface(
                    color = LocalAppColors.current.surfaceAlt,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (units.size > 1) "Teeth #${units.joinToString(", ")}" else "Tooth #$toothNumber",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = LocalAppColors.current.text
                    )
                }

                // Procedure Type Chip
                Surface(
                    color = typeColor.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = procedureType.name,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = typeColor
                    )
                }

                // Treatment Case Badge
                if (!caseId.isNullOrBlank()) {
                    Surface(
                        color = LocalAppColors.current.primary.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Case #${caseId.takeLast(6)}",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalAppColors.current.primary
                        )
                    }
                }
            }
        }
    }
}
