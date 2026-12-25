package com.aoclinic.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.components.TopBar
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecuritySettingsScreen(
    onBack: () -> Unit,
    onNavigateToChangePin: () -> Unit = {},
    vm: SecurityVm = hiltViewModel()
) {
    val hasPasscode by vm.hasPasscodeFlow.collectAsState(initial = false)
    val lockEnabledSetting by vm.lockEnabledFlow.collectAsState()
    val biometricEnabled by vm.biometricEnabledFlow.collectAsState()

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopBar(
                title = "App Security",
                subtitle = "Passcode & Biometrics",
                onBack = onBack
            )
        }
    ) { pad ->
        GlassBackground {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Spacer(Modifier.height(8.dp))
                AOClinicText(
                    "Access Control",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                AOClinicRow(
                    onClick = onNavigateToChangePin,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        if (hasPasscode) Icons.Rounded.CheckCircle else Icons.Rounded.Pin,
                        null,
                        tint = if (hasPasscode) LocalAppColors.current.success else LocalAppColors.current.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        AOClinicText(
                            if (hasPasscode) "Passcode Active" else "Set Passcode",
                            fontWeight = FontWeight.ExtraBold
                        )
                        AOClinicText(
                            if (hasPasscode) "Tap to change your code" else "Required to enable lock features",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalAppColors.current.textMuted
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        null,
                        tint = LocalAppColors.current.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }

                SecurityToggleItem(
                    title = "Enable App Lock",
                    subtitle = "Require code or biometric on startup",
                    icon = Icons.Rounded.Lock,
                    checked = lockEnabledSetting,
                    onCheckedChange = {
                        vm.setLockEnabled(it)
                    },
                    enabled = hasPasscode
                )

                SecurityToggleItem(
                    title = "Biometric Unlock",
                    subtitle = "Use Fingerprint or Face ID",
                    icon = Icons.Rounded.Fingerprint,
                    checked = biometricEnabled,
                    onCheckedChange = {
                        vm.setBiometricEnabled(it)
                    },
                    enabled = lockEnabledSetting
                )
            }
        }
    }
}

@Composable
fun SecurityToggleItem(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean
) {
    AOClinicRow(
        modifier = Modifier.alpha(if (enabled) 1f else 0.4f),
        onClick = { if (enabled) onCheckedChange(!checked) }
    ) {
        Icon(
            icon,
            null,
            tint = if (enabled) LocalAppColors.current.primary else LocalAppColors.current.textMuted,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            AOClinicText(
                title,
                fontWeight = FontWeight.Bold,
                color = if (enabled) LocalAppColors.current.text else LocalAppColors.current.textMuted
            )
            AOClinicText(subtitle, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LocalAppColors.current.primary,
                checkedTrackColor = LocalAppColors.current.primary.copy(0.3f)
            )
        )
    }
}
