package com.aoclinic.ui.screens.backup.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.ui.theme.*

@Composable
fun BackupV2Card(
    isAutoBackupEnabled: Boolean,
    hasBackupPassword: Boolean,
    backupFolderDisplay: String,
    onPickFolder: () -> Unit,
    onSetupPassword: () -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onExportV2: () -> Unit,
    onRestoreV2: () -> Unit,
    onRefreshList: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Layer1),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Edge)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = Cyan)
                    Text("النسخ الاحتياطي المشفر V2 (SQLCipher)", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                }
                IconButton(onClick = onRefreshList) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "تحديث", tint = TextSecondary)
                }
            }

            Spacer(Modifier.height(12.dp))

            // Auto-backup toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("النسخ الاحتياطي التلقائي المشفر", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("إنشاء نسخ احتياطية تلقائية مشفرة بـ SQLCipher", color = TextSecondary, fontSize = 11.sp)
                }
                Switch(
                    checked = isAutoBackupEnabled,
                    onCheckedChange = onToggleAutoBackup,
                    colors = SwitchDefaults.colors(checkedThumbColor = Cyan, checkedTrackColor = Cyan.copy(0.3f))
                )
            }

            Spacer(Modifier.height(12.dp))

            // Password & Folder Setup
            OutlinedButton(
                onClick = onSetupPassword,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (hasBackupPassword) Green else Gold)
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = if (hasBackupPassword) Green else Gold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (hasBackupPassword) "مفتاح التشفير مثبت ✓" else "تعيين كلمة سر النسخ الاحتياطي ⚠️",
                    color = if (hasBackupPassword) Green else Gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(8.dp))

            OutlinedButton(
                onClick = onPickFolder,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Edge)
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = Cyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (backupFolderDisplay.isNotBlank()) "المجلد: $backupFolderDisplay" else "تحديد مجلد النسخ الاحتياطي",
                    color = Color.White,
                    fontSize = 12.sp
                )
            }

            Spacer(Modifier.height(16.dp))

            // Export / Import V2 Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onExportV2,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("تصدير نسخة V2", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onRestoreV2,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Cyan)
                ) {
                    Text("استعادة ملف V2", color = Cyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}
