package com.aoclinic.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.sync.SyncUiState
import com.aoclinic.system.SyncManager
import com.aoclinic.system.SyncStatus
import com.aoclinic.system.UserRole
import com.aoclinic.system.syncBadgeText
import com.aoclinic.ui.nav.Routes
import com.aoclinic.ui.theme.GlassBorder
import com.aoclinic.ui.theme.GlassWhite
import com.aoclinic.ui.theme.PrimaryBlue
import com.aoclinic.ui.theme.BackgroundDark
import compose.icons.TablerIcons
import compose.icons.tablericons.*
import dagger.hilt.EntryPoint
import dagger.hilt.EntryPoints
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AppDrawerEntryPoint {
    fun syncManager(): SyncManager
}

@Composable
fun AppDrawer(
    userName: String,
    userRole: UserRole,
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    onLogout: () -> Unit,
    customContent: @Composable (ColumnScope.() -> Unit)? = null
) {
    val isArabic = userRole == UserRole.ASSISTANT || userRole == UserRole.RECEPTION
    val layoutDirection = LayoutDirection.Ltr

    val context = LocalContext.current
    val syncManager = remember(context) {
        try {
            EntryPoints.get(context.applicationContext, AppDrawerEntryPoint::class.java).syncManager()
        } catch (_: Exception) {
            null
        }
    }
    val syncUiState by syncManager?.uiState?.collectAsState(initial = SyncUiState(SyncStatus.SYNCED, 0)) ?: remember { mutableStateOf(null) }
    val deniedSet by syncManager?.deniedCollections?.collectAsState(initial = emptySet()) ?: remember { mutableStateOf(emptySet()) }

    val badgeText = syncBadgeText(
        pendingCount = syncUiState?.pendingCount ?: 0,
        reviewableCount = syncUiState?.reviewableCount ?: 0,
        hasDeniedCollections = deniedSet.isNotEmpty()
    )

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        ModalDrawerSheet(
            modifier = Modifier
                .width(300.dp)
                .fillMaxHeight()
                .border(
                    width = 0.5.dp,
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.2f))
                    ),
                    shape = RoundedCornerShape(
                        topEnd = 24.dp,
                        bottomEnd = 24.dp,
                        topStart = 0.dp,
                        bottomStart = 0.dp
                    )
                ),
            drawerContainerColor = Color.Transparent,
            drawerShape = RoundedCornerShape(
                topEnd = 24.dp,
                bottomEnd = 24.dp,
                topStart = 0.dp,
                bottomStart = 0.dp
            ),
            drawerTonalElevation = 0.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(PrimaryBlue.copy(alpha = 0.05f), BackgroundDark),
                                center = androidx.compose.ui.geometry.Offset(0f, 0f),
                                radius = 1000f
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                ) {
                    DrawerHeader(userName, userRole, isArabic)

                    Spacer(modifier = Modifier.height(24.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (customContent != null) {
                            Text(
                                text = if (isArabic) "خيارات المريض" else "Patient Options",
                                style = MaterialTheme.typography.labelMedium,
                                color = PrimaryBlue,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                fontWeight = FontWeight.Bold
                            )
                            customContent()
                        } else {
                            val items = getMenuItems(isArabic)
                            items.forEach { item ->
                                GlassyNavigationItem(
                                    item = item,
                                    isSelected = currentRoute == item.route,
                                    onClick = { onNavigate(item.route) }
                                )
                            }
                        }
                    }

                    if (userRole == UserRole.OWNER) {
                        GlassyNavigationItem(
                            item = DrawerItemData(
                                label = if (isArabic) "حالة المزامنة" else "Sync status",
                                icon = Icons.Rounded.CloudSync,
                                route = Routes.SYNC_REVIEW,
                                badgeText = badgeText
                            ),
                            isSelected = currentRoute == Routes.SYNC_REVIEW,
                            onClick = { onNavigate(Routes.SYNC_REVIEW) }
                        )
                        GlassyNavigationItem(
                            item = DrawerItemData(
                                label = if (isArabic) "المرضى المؤرشفون" else "Archived patients",
                                icon = Icons.Rounded.Archive,
                                route = Routes.ARCHIVED_PATIENTS
                            ),
                            isSelected = currentRoute == Routes.ARCHIVED_PATIENTS,
                            onClick = { onNavigate(Routes.ARCHIVED_PATIENTS) }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    VersionInfo(isArabic)
                    LogoutButton(isArabic, onLogout)
                }
            }
        }
    }
}

@Composable
fun VersionInfo(isArabic: Boolean) {
    val context = LocalContext.current
    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (e: Exception) {
            "1.0.0"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .background(
                    color = Color.White.copy(alpha = 0.05f),
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (isArabic) "الإصدار $versionName" else "Version $versionName",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.4f),
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun DefaultDrawerItems(
    currentRoute: String?,
    userRole: UserRole,
    onNavigate: (String) -> Unit
) {
    val isArabic = userRole == UserRole.ASSISTANT || userRole == UserRole.RECEPTION
    val items = getMenuItems(isArabic)
    items.forEach { item ->
        GlassyNavigationItem(
            item = item,
            isSelected = currentRoute == item.route,
            onClick = { onNavigate(item.route) }
        )
    }
}

@Composable
fun DrawerHeader(userName: String, userRole: UserRole, isArabic: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ClinicLogo(modifier = Modifier.size(100.dp))
        
        Spacer(modifier = Modifier.height(12.dp))
        
        Text(
            text = "AO Clinic",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.sp
        )
        
        Text(
            text = userName,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.7f)
        )
    }
}

@Composable
fun GlassyNavigationItem(
    item: DrawerItemData,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "glow")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .background(
                if (isSelected) PrimaryBlue.copy(alpha = 0.15f) else Color.Transparent
            )
            .then(
                if (isSelected) Modifier.border(
                    width = 1.dp,
                    brush = Brush.radialGradient(
                        colors = listOf(PrimaryBlue.copy(alpha = glowAlpha), Color.Transparent),
                        radius = 300f
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) else Modifier
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = if (isSelected) PrimaryBlue else Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.6f),
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                )
            }
            item.badgeText?.let { badge ->
                Surface(
                    shape = CircleShape,
                    color = if (badge == "!") Color(0xFFFF4D4D) else PrimaryBlue,
                    modifier = Modifier.padding(start = 8.dp)
                ) {
                    Text(
                        text = badge,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun LogoutButton(isArabic: Boolean, onLogout: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp)
    ) {
        Surface(
            onClick = onLogout,
            color = Color.Transparent,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Logout, 
                    null, 
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = if (isArabic) "تسجيل الخروج" else "Logout",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
        }
    }
}

private fun getMenuItems(isArabic: Boolean): List<DrawerItemData> {
    return if (isArabic) {
        listOf(
            DrawerItemData("الرئيسية", TablerIcons.Dashboard, Routes.ASSISTANT_DASHBOARD),
            DrawerItemData("المرضى", TablerIcons.Users, Routes.PATIENTS),
            DrawerItemData("المواعيد", Icons.Rounded.EventNote, Routes.ASSISTANT_APPOINTMENTS),
            DrawerItemData("المعامل", TablerIcons.BuildingStore, Routes.LAB_ORDERS)
        )
    } else {
        listOf(
            DrawerItemData("Dashboard", TablerIcons.Dashboard, Routes.DASHBOARD),
            DrawerItemData("Patients", TablerIcons.Users, Routes.PATIENTS),
            DrawerItemData("Appointments", TablerIcons.CalendarEvent, Routes.CALENDAR),
            DrawerItemData("Financials", TablerIcons.Wallet, Routes.FINANCIAL_CENTER),
            DrawerItemData("Clinical Analytics", TablerIcons.ReportAnalytics, Routes.CLINICAL_ANALYTICS),
            DrawerItemData("Lab Tracker", TablerIcons.BuildingStore, Routes.LAB_ORDERS),
            DrawerItemData("Audit Logs", Icons.Rounded.History, Routes.AUDIT_LOGS),
            DrawerItemData("Settings", Icons.Rounded.Settings, Routes.SETTINGS)
        )
    }
}

data class DrawerItemData(
    val label: String,
    val icon: ImageVector,
    val route: String,
    val badgeText: String? = null
)
