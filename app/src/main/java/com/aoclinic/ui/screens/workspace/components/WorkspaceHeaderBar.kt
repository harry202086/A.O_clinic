package com.aoclinic.ui.screens.workspace.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.aoclinic.domain.*
import com.aoclinic.ui.theme.*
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
    val typeColor = procedureType.toChartCategory().resolvedColor()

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
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = LocalStrings.current.general.back)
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
                        text = if (toothNumber == 0) "عام" else if (units.size > 1) "Teeth #${units.joinToString(", ")}" else "Tooth #$toothNumber",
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

@Composable
fun WorkspaceFrameHeader(
    patientName: String,
    visitDateStr: String,
    syncStatus: String,
    onBack: () -> Unit
) {
    val colors = LocalAppColors.current
    val generalStrings = LocalStrings.current.general
    val endoStrings = LocalStrings.current.endoGroup

    Surface(
        color = colors.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(BorderStroke(0.5.dp, colors.outline))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Row One
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = patientName.ifBlank { "" },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp),
                    color = colors.text
                )
                IconButton(onClick = onBack, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = generalStrings.back,
                        tint = colors.text,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Row Two
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val formattedVisitDate = visitDateStr.ifBlank { "" }
                Text(
                    text = String.format(java.util.Locale.getDefault(), endoStrings.visit_with_date, formattedVisitDate),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = colors.textMuted
                )

                if (syncStatus == "SYNCED") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.primary.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(colors.success, CircleShape)
                            )
                            Text(
                                text = generalStrings.synced,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = colors.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
