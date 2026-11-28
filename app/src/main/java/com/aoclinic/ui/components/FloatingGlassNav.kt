package com.aoclinic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.system.UserRole
import com.aoclinic.ui.nav.Routes

@Composable
fun FloatingGlassNav(
    currentRoute: String?,
    userRole: UserRole,
    onNavigate: (String) -> Unit
) {
    val isAssistant = userRole == UserRole.ASSISTANT || userRole == UserRole.RECEPTION
    
    val items = listOf(
        NavItem(
            route = if (isAssistant) Routes.ASSISTANT_DASHBOARD else Routes.DASHBOARD,
            icon = Icons.Rounded.GridView,
            label = if (!isAssistant) "Home" else "الرئيسية"
        ),
        NavItem(
            route = Routes.PATIENTS,
            icon = Icons.Rounded.Group,
            label = if (!isAssistant) "Patients" else "المرضى"
        ),
        NavItem(
            route = Routes.DAILY_SETTLEMENT,
            icon = Icons.Rounded.AccountBalanceWallet,
            label = if (!isAssistant) "Finance" else "الحسابات"
        ),
        NavItem(
            route = Routes.SETTINGS,
            icon = Icons.Rounded.Settings,
            label = if (!isAssistant) "Settings" else "الإعدادات"
        )
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp, start = 20.dp, end = 20.dp), // توسيع بسيط للشريط
        contentAlignment = Alignment.BottomCenter
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)) 
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val isSelected = currentRoute == item.route || 
                                (item.route == Routes.DASHBOARD && currentRoute == Routes.ASSISTANT_DASHBOARD)
                
                val iconColor by animateColorAsState(if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface.copy(0.6f))
                
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary 
                            else Color.Transparent
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onNavigate(item.route) }
                        .padding(horizontal = if (isSelected) 14.dp else 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = iconColor,
                            modifier = Modifier.size(20.dp)
                        )
                        if (isSelected) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = item.label,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

data class NavItem(val route: String, val icon: ImageVector, val label: String)
