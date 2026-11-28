package com.aoclinic.ui.screens.procedure.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.LabOrderEntity
import com.aoclinic.ui.screens.procedure.CollapsibleSection
import com.aoclinic.ui.theme.*

@Composable
fun LinkedLabOrderSection(
    patientLabOrders: List<LabOrderEntity>,
    selectedLabOrderId: String?,
    totalLabFee: Double,
    onSelectLabOrder: (String) -> Unit,
    onCreateAndLinkLabOrder: () -> Unit
) {
    CollapsibleSection(
        icon = "🧪",
        title = "طلب المعمل المرتبط (Lab Order)",
        badge = if (selectedLabOrderId != null) "Linked ✓" else if (totalLabFee > 0.01) "Required" else "Optional",
        defaultExpanded = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (totalLabFee > 0.01 && selectedLabOrderId.isNullOrBlank()) {
                Surface(
                    color = Red.copy(0.15f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Red.copy(0.5f))
                ) {
                    Text(
                        "⚠️ يلزم اختيار أو إنشاء طلب معمل (Lab Order) لتسجيل رسوم المعمل.",
                        color = Red,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (patientLabOrders.isEmpty()) {
                Text("لا توجد طلبات معمل مسجلة لهذا المريض حالياً.", color = TextSecondary, fontSize = 12.sp)
            } else {
                Text("اختر طلب المعمل المرتبط بهذا الإجراء:", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(patientLabOrders) { order ->
                        val isSelected = order.id == selectedLabOrderId
                        Surface(
                            onClick = { onSelectLabOrder(order.id) },
                            color = if (isSelected) Cyan.copy(0.2f) else Layer1,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (isSelected) Cyan else Edge)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(order.workType, fontWeight = FontWeight.Bold, color = if (isSelected) Cyan else Color.White, fontSize = 13.sp)
                                Text("المعمل: ${order.labName}", fontSize = 11.sp, color = TextSecondary)
                                Text("الأسنان: ${order.toothNumbers}", fontSize = 11.sp, color = TextSecondary)
                                if (isSelected) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("✓ مختار", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onCreateAndLinkLabOrder,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(8.dp))
                Text("إنشاء طلب معمل جديد وربطه (Create & Link Lab Order)")
            }
        }
    }
}
