package com.aoclinic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.data.sync.SyncUiState
import com.aoclinic.system.SyncStatus
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

enum class SyncStateIndicator {
    SAVED_LOCALLY,
    SYNCING,
    SYNCED,
    NEEDS_ATTENTION
}

fun SyncUiState.toIndicator(): SyncStateIndicator? = when {
    status == SyncStatus.NO_INTERNET -> SyncStateIndicator.SAVED_LOCALLY
    pendingCount > 0 -> SyncStateIndicator.SYNCING
    reviewableCount > 0 || status == SyncStatus.FIREBASE_ERROR -> SyncStateIndicator.NEEDS_ATTENTION
    else -> null
}

@Composable
fun SyncStatusBanner(
    state: SyncStateIndicator,
    pendingCount: Int = 0,
    reviewCount: Int = 0,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val syncingText = if (pendingCount > 0) "Syncing changes... ($pendingCount pending)" else "Syncing changes..."
    val needsAttentionText = if (reviewCount > 0) "Sync needs attention ($reviewCount)" else "Sync needs attention"
    val (bgColor, textColor, text, icon) = when (state) {
        SyncStateIndicator.SAVED_LOCALLY -> Quad(LocalAppColors.current.surfaceAlt, LocalAppColors.current.textMuted, "Saved locally", Icons.Rounded.CloudOff)
        SyncStateIndicator.SYNCING -> Quad(LocalAppColors.current.primary.copy(alpha = 0.08f), LocalAppColors.current.primary, syncingText, Icons.Rounded.Sync)
        SyncStateIndicator.SYNCED -> Quad(LocalAppColors.current.success.copy(alpha = 0.12f), LocalAppColors.current.success, "All changes synced", Icons.Rounded.CloudDone)
        SyncStateIndicator.NEEDS_ATTENTION -> Quad(LocalAppColors.current.danger.copy(alpha = 0.08f), LocalAppColors.current.danger, needsAttentionText, Icons.Rounded.Error)
    }

    val surfaceModifier = if (onClick != null) {
        modifier.fillMaxWidth().clickable { onClick() }
    } else {
        modifier.fillMaxWidth()
    }

    Surface(
        modifier = surfaceModifier,
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, null, tint = textColor, modifier = Modifier.size(16.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun OfflineBanner(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = LocalAppColors.current.danger.copy(alpha = 0.08f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.WifiOff, null, tint = LocalAppColors.current.danger, modifier = Modifier.size(16.dp))
            Text(
                text = "Offline Mode — Local changes saved",
                style = MaterialTheme.typography.labelSmall,
                color = LocalAppColors.current.danger,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun GlobalLoadingState(message: String = "Loading...", modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().background(LocalAppColors.current.background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(color = LocalAppColors.current.primary)
            Text(message, color = LocalAppColors.current.textMuted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun GlobalEmptyState(title: String, subtitle: String = "", modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().background(LocalAppColors.current.background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(32.dp)) {
            Text(title, color = LocalAppColors.current.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = LocalAppColors.current.textMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun SessionErrorState(message: String = "Session resolution failed. Please re-authenticate.", onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().background(LocalAppColors.current.background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(32.dp)) {
            Icon(Icons.Rounded.Warning, null, tint = LocalAppColors.current.danger, modifier = Modifier.size(48.dp))
            Text(message, color = LocalAppColors.current.text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = Cyan)) {
                Text("Retry / Re-login", color = Ink)
            }
        }
    }
}

data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

