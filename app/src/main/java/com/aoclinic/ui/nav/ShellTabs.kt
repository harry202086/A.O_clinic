package com.aoclinic.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.aoclinic.system.UserRole

data class ShellTab(
    val route: String,
    val labelKey: String,
    val icon: ImageVector
)

fun shellTabs(role: UserRole): List<ShellTab> {
    return when (role) {
        UserRole.OWNER -> listOf(
            ShellTab(Routes.DASHBOARD, "home", Icons.Rounded.Home),
            ShellTab(Routes.APPOINTMENT_HUB, "appointments", Icons.Rounded.CalendarMonth),
            ShellTab(Routes.PATIENTS, "patients", Icons.Rounded.Group),
            ShellTab(Routes.FINANCIAL_CENTER, "accounts", Icons.Rounded.AccountBalanceWallet),
            ShellTab(Routes.MORE, "more", Icons.Rounded.MoreHoriz)
        )
        UserRole.SPECIALIST -> listOf(
            ShellTab(Routes.DASHBOARD, "home", Icons.Rounded.Home),
            ShellTab(Routes.APPOINTMENT_HUB, "schedule", Icons.Rounded.CalendarMonth),
            ShellTab(Routes.PATIENTS, "my_patients", Icons.Rounded.Group),
            ShellTab(Routes.MORE, "more", Icons.Rounded.MoreHoriz)
        )
        UserRole.ASSISTANT, UserRole.RECEPTION -> listOf(
            ShellTab(Routes.ASSISTANT_DASHBOARD, "home", Icons.Rounded.Home),
            ShellTab(Routes.APPOINTMENT_HUB, "appointments", Icons.Rounded.CalendarMonth),
            ShellTab(Routes.PATIENTS, "patients", Icons.Rounded.Group),
            ShellTab(Routes.DAILY_SETTLEMENT, "collect", Icons.Rounded.AccountBalanceWallet),
            ShellTab(Routes.MORE, "more", Icons.Rounded.MoreHoriz)
        )
        UserRole.NONE -> listOf(
            ShellTab(Routes.DASHBOARD, "home", Icons.Rounded.Home),
            ShellTab(Routes.MORE, "more", Icons.Rounded.MoreHoriz)
        )
    }
}

fun isTabRoute(route: String?, tabRoutes: List<String>): Boolean {
    val cleanRoute = route?.substringBefore("?")
    return cleanRoute != null && cleanRoute in tabRoutes
}
