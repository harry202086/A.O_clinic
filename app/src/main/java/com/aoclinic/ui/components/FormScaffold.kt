package com.aoclinic.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.GlassBackground
import com.aoclinic.ui.theme.AOColors
import com.aoclinic.ui.theme.v2.LocalAppColors

/**
 * A standardized Scaffold for forms to eliminate redundant BackHandler and background boilerplate.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormScaffold(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    hasUnsavedChanges: Boolean,
    actions: @Composable RowScope.() -> Unit = {},
    overlays: @Composable BoxScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val L = LocalStrings.current
    var showExitConfirmation by remember { mutableStateOf(false) }

    BackHandler(enabled = hasUnsavedChanges) {
        showExitConfirmation = true
    }

    if (showExitConfirmation) {
        AlertDialog(
            onDismissRequest = { showExitConfirmation = false },
            title = { Text(L.unsaved_changes) },
            text = { Text(L.unsaved_changes_confirm) },
            confirmButton = {
                TextButton(onClick = { 
                    showExitConfirmation = false
                    onBack() 
                }) {
                    Text(L.discard, color = LocalAppColors.current.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirmation = false }) {
                    Text(L.keep_editing)
                }
            },
            containerColor = LocalAppColors.current.surface,
            titleContentColor = LocalAppColors.current.text,
            textContentColor = LocalAppColors.current.textMuted
        )
    }

    GlassBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopBar(
                    title = title,
                    subtitle = subtitle,
                    onBack = {
                        if (hasUnsavedChanges) showExitConfirmation = true
                        else onBack()
                    },
                    actions = actions
                )
            }
        ) { pad ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                content()
            }

            overlays()
        }
    }
}
