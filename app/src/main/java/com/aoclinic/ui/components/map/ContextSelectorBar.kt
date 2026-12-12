package com.aoclinic.ui.components.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun ContextSelectorBar(
    selectedCount: Int,
    onSelectUpperArch: () -> Unit = {},
    onSelectLowerArch: () -> Unit = {},
    onClear: () -> Unit,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = LocalAppColors.current.surfaceAlt,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Quick Arch Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("تحديد سريع:", fontSize = 11.sp, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold)
                FilterChip(
                    selected = false,
                    onClick = onSelectUpperArch,
                    label = { Text("الفك العلوي كامل", fontSize = 10.sp) }
                )
                FilterChip(
                    selected = false,
                    onClick = onSelectLowerArch,
                    label = { Text("الفك السفلي كامل", fontSize = 10.sp) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "وضع التحديد المتعدد (Multi-Selection)",
                        fontSize = 10.sp,
                        color = LocalAppColors.current.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "تم تحديد $selectedCount أسنان",
                        fontSize = 13.sp,
                        color = LocalAppColors.current.text,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onClear, enabled = selectedCount > 0) {
                        Text("مسح", color = if (selectedCount > 0) LocalAppColors.current.textMuted else LocalAppColors.current.textMuted.copy(alpha = 0.5f), fontSize = 12.sp)
                    }
                    TextButton(onClick = onCancel) {
                        Text("إلغاء", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                    }
                    Button(
                        onClick = onDone,
                        enabled = selectedCount > 0,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color.Black)
                    ) {
                        Text("تأكيد التحديد", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
