package com.aoclinic.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aoclinic.data.db.PendingPushDao
import com.aoclinic.data.db.SyncConflictDao
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SyncWorker
import com.aoclinic.ui.components.AOClinicCard
import com.aoclinic.ui.components.DetailTopBar
import com.aoclinic.ui.theme.AOClinicText
import com.aoclinic.ui.theme.PrimaryBlue
import com.aoclinic.ui.theme.Red
import com.aoclinic.ui.theme.TextSecondary
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PendingPushDaoEntryPoint {
    fun pendingPushDao(): PendingPushDao
    fun syncConflictDao(): SyncConflictDao
    fun sessionManager(): SessionManager
    fun syncManager(): com.aoclinic.system.SyncManager
}

@Composable
fun SyncReviewScreen(
    onBack: () -> Unit,
    onNavigateToConflicts: () -> Unit = {},
    viewModel: SyncReviewViewModel = run {
        val context = LocalContext.current
        val entryPoint = remember {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                PendingPushDaoEntryPoint::class.java
            )
        }
        viewModel {
            SyncReviewViewModel(
                pendingPushDao = entryPoint.pendingPushDao(),
                syncConflictDao = entryPoint.syncConflictDao(),
                sessionManager = entryPoint.sessionManager(),
                syncManager = entryPoint.syncManager()
            ) {
                SyncWorker.enqueue(context)
            }
        }
    }
) {
    val items by viewModel.reviewableItems.collectAsState()
    val conflictsCount by viewModel.unresolvedConflictsCount.collectAsState()
    val deniedMsg by viewModel.deniedMessage.collectAsState()
    var itemToDiscard by remember { mutableStateOf<String?>(null) }

    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }

    Scaffold(
        topBar = {
            DetailTopBar(
                title = "Sync Review",
                onBack = onBack
            )
        },
        containerColor = Color.Transparent
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (deniedMsg != null) {
                    AOClinicCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AOClinicText(
                                text = deniedMsg ?: "",
                                isTitle = true,
                                fontSize = 16,
                                color = Color.White
                            )
                            AOClinicText(
                                text = "غير مسموح بقراءة بعض البيانات لهذا الدور. أبلغ المالك.",
                                color = Red,
                                fontSize = 14,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Conflicts Row with badge
                AOClinicCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToConflicts() }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AOClinicText(
                            text = "Conflicts",
                            isTitle = true,
                            fontSize = 16,
                            color = Color.White
                        )

                        if (conflictsCount > 0) {
                            Surface(
                                shape = CircleShape,
                                color = Red
                            ) {
                                AOClinicText(
                                    text = "$conflictsCount",
                                    color = Color.White,
                                    fontSize = 12,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                if (items.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        AOClinicText(
                            text = "No items need review",
                            color = TextSecondary,
                            fontSize = 16
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(items, key = { it.id }) { push ->
                            AOClinicCard(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AOClinicText(
                                        text = "Collection: ${push.collection}",
                                        isTitle = true,
                                        fontSize = 16,
                                        color = Color.White
                                    )
                                    AOClinicText(
                                        text = "Document ID: ${push.documentId}",
                                        color = TextSecondary,
                                        fontSize = 14
                                    )
                                    AOClinicText(
                                        text = "Status: ${push.status}",
                                        color = Red,
                                        fontSize = 13,
                                        fontWeight = FontWeight.Bold
                                    )
                                    AOClinicText(
                                        text = "Created: ${dateFormat.format(Date(push.createdAt))}",
                                        color = TextSecondary,
                                        fontSize = 12
                                    )

                                    Spacer(Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { viewModel.retry(push.id) },
                                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            AOClinicText("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { itemToDiscard = push.id },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Red),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            AOClinicText("Discard", color = Red, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (itemToDiscard != null) {
                AlertDialog(
                    onDismissRequest = { itemToDiscard = null },
                    title = { AOClinicText("Discard Item", isTitle = true) },
                    text = { AOClinicText("Are you sure you want to discard this pending push item? This cannot be undone.") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                itemToDiscard?.let { viewModel.discard(it) }
                                itemToDiscard = null
                            }
                        ) {
                            AOClinicText("Discard", color = Red, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { itemToDiscard = null }
                        ) {
                            AOClinicText("Cancel", color = Color.White)
                        }
                    }
                )
            }
        }
    }
}
