package com.aoclinic.ui.components

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.screens.PendingPushDaoEntryPoint
import com.aoclinic.ui.theme.AOClinicText
import com.aoclinic.ui.theme.Red
import com.aoclinic.ui.theme.v2.LocalAppColors
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun rememberLogoutHandler(
    onLogout: () -> Unit
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showWarning by remember { mutableStateOf(false) }
    var pendingCount by remember { mutableIntStateOf(0) }

    val pendingPushDao = remember {
        try {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                PendingPushDaoEntryPoint::class.java
            ).pendingPushDao()
        } catch (_: Exception) {
            null
        }
    }

    if (showWarning) {
        AlertDialog(
            onDismissRequest = { showWarning = false },
            title = { AOClinicText("تأكيد تسجيل الخروج / Confirm Sign Out", isTitle = true) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AOClinicText("$pendingCount changes are not uploaded yet. Signing out now keeps them on this phone but they will not upload until you sign in again with the same account.")
                    AOClinicText("توجد $pendingCount تغييرات لم يتم رفعها بعد. تسجيل الخروج الآن يبقيها على هذا الهاتف ولكن لن يتم رفعها حتى تسجل الدخول مرة أخرى بنفس الحساب.")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showWarning = false
                        onLogout()
                    }
                ) {
                    AOClinicText("Sign out anyway / تسجيل الخروج على أي حال", color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showWarning = false }
                ) {
                    AOClinicText("Cancel / إلغاء")
                }
            },
            containerColor = LocalAppColors.current.surface
        )
    }

    return {
        scope.launch {
            val count = if (pendingPushDao != null) {
                try { pendingPushDao.countPendingFlow().first() } catch (_: Exception) { 0 }
            } else 0

            if (count > 0) {
                pendingCount = count
                showWarning = true
            } else {
                onLogout()
            }
        }
    }
}
