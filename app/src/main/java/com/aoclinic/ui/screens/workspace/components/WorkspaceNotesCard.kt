package com.aoclinic.ui.screens.workspace.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.ui.screens.workspace.restorative.TextEditDialog
import com.aoclinic.ui.theme.RestorativeStrings
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun WorkspaceNotesCard(
    title: String,
    sharedBadge: String,
    editLabel: String,
    footnote: String,
    noNotesLabel: String,
    notes: String,
    readOnly: Boolean = false,
    strings: RestorativeStrings,
    onNotesChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    var showEditor by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(0.5.dp, colors.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !readOnly) { showEditor = true }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { showEditor = true },
                        enabled = !readOnly,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.height(24.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(12.dp), tint = colors.primary)
                        Spacer(Modifier.width(4.dp))
                        Text(editLabel, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = colors.primary)
                    }

                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = colors.primary.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = sharedBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = notes.ifBlank { noNotesLabel },
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = if (notes.isNotBlank()) colors.text else colors.textMuted,
                    maxLines = 4
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HorizontalDivider(color = colors.outline, thickness = 0.5.dp)
                Text(
                    text = footnote,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = colors.textMuted
                )
            }
        }
    }

    if (showEditor) {
        TextEditDialog(
            title = title,
            initialValue = notes,
            singleLine = false,
            maxLines = 8,
            strings = strings,
            colors = colors,
            onDismiss = { showEditor = false },
            onSave = { newNotes ->
                onNotesChange(newNotes)
                showEditor = false
            }
        )
    }
}
