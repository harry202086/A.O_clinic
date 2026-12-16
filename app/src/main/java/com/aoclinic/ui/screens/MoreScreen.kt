package com.aoclinic.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.v2.AoCard
import com.aoclinic.ui.components.v2.AoScreenContainer
import com.aoclinic.ui.nav.Routes
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.AoTheme

data class MoreItem(
    val title: String,
    val icon: ImageVector,
    val route: String
)

@Composable
fun MoreScreen(
    userRole: UserRole,
    onNavigate: (String) -> Unit
) {
    val strings = LocalStrings.current
    val m = strings.moreV2

    val items = when (userRole) {
        UserRole.OWNER -> listOf(
            MoreItem(m.clinical_analytics, Icons.Rounded.Analytics, Routes.CLINICAL_ANALYTICS),
            MoreItem(m.audit_logs, Icons.Rounded.History, Routes.AUDIT_LOGS),
            MoreItem(m.archived_patients, Icons.Rounded.Archive, Routes.ARCHIVED_PATIENTS),
            MoreItem(m.labs, Icons.Rounded.Science, Routes.LAB_ORDERS),
            MoreItem(m.price_list, Icons.Rounded.PriceChange, Routes.PRICE_LIST),
            MoreItem(m.expenses, Icons.Rounded.Receipt, Routes.EXPENSES),
            MoreItem(m.manage_doctors, Icons.Rounded.MedicalServices, Routes.MANAGE_DOCTORS),
            MoreItem(m.sync_status, Icons.Rounded.CloudSync, Routes.SYNC_REVIEW),
            MoreItem("Sync Health", Icons.Rounded.HealthAndSafety, Routes.SYNC_HEALTH),
            MoreItem(m.settings, Icons.Rounded.Settings, Routes.SETTINGS),
            MoreItem(m.backup, Icons.Rounded.Backup, Routes.SETTINGS_BACKUP)
        )
        UserRole.SPECIALIST, UserRole.ASSISTANT, UserRole.RECEPTION -> listOf(
            MoreItem(m.labs, Icons.Rounded.Science, Routes.LAB_ORDERS),
            MoreItem("Sync Health", Icons.Rounded.HealthAndSafety, Routes.SYNC_HEALTH),
            MoreItem(m.settings, Icons.Rounded.Settings, Routes.SETTINGS),
            MoreItem(m.backup, Icons.Rounded.Backup, Routes.SETTINGS_BACKUP)
        )
        UserRole.NONE -> listOf(
            MoreItem(m.settings, Icons.Rounded.Settings, Routes.SETTINGS)
        )
    }

    AoScreenContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = m.tab_more,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = AoTheme.colors.ink
            )

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items) { item ->
                    AoCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigate(item.route) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = AoTheme.colors.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = AoTheme.colors.ink
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = AoTheme.colors.muted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
