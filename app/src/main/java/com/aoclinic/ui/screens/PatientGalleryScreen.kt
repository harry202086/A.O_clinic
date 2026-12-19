package com.aoclinic.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.aoclinic.data.db.MediaEntity
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun PatientGalleryScreen(
    patientId: String,
    onBack: () -> Unit,
    onOpenMedia: (String) -> Unit
) {
    val L = LocalStrings.current
    val vm: PatientProfileVm = hiltViewModel()
    val context = LocalContext.current
    
    LaunchedEffect(patientId) { vm.init(patientId) }

    val media by vm.allPatientMedia.collectAsState(initial = emptyList())
    val patient by vm.patient.collectAsState()

    // Camera Launcher
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        bitmap?.let { vm.uploadBitmap(it, patientId) }
    }

    // Gallery Launcher
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { vm.uploadUri(it, patientId, context) }
    }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            DetailTopBar(
                title = "Files & Images",
                onBack = onBack,
                badge = patient?.let { p ->
                    {
                        Surface(
                            color = LocalAppColors.current.primary.copy(alpha = 0.1f),
                            shape = CircleShape,
                            border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.primary.copy(alpha = 0.2f))
                        ) {
                            Text(
                                text = p.name,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalAppColors.current.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { cameraLauncher.launch() }) {
                        Icon(Icons.Rounded.PhotoCamera, null, tint = LocalAppColors.current.primary)
                    }
                    IconButton(onClick = { galleryLauncher.launch("image/*") }) {
                        Icon(Icons.Rounded.Collections, null, tint = LocalAppColors.current.primary)
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { galleryLauncher.launch("*/*") },
                containerColor = Cyan,
                contentColor = Color.Black,
                shape = CircleShape,
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text("Upload") }
            )
        }
    ) { padding ->
        if (media.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(emoji = "📷", title = "No files uploaded")
            }
        } else {
            val xrays = media.filter { it.isXRay }
            val photos = media.filter { !it.isXRay && !it.fileName.endsWith(".pdf", true) }
            val docs = media.filter { it.fileName.endsWith(".pdf", true) }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (xrays.isNotEmpty()) {
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                        GallerySectionHeader("X-Rays")
                    }
                    items(xrays, key = { it.id }) { m ->
                        GalleryCell(m, vm, isXray = true, onClick = { onOpenMedia(m.id) })
                    }
                }

                if (photos.isNotEmpty()) {
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                        GallerySectionHeader("Photos")
                    }
                    items(photos, key = { it.id }) { m ->
                        GalleryCell(m, vm, onClick = { onOpenMedia(m.id) })
                    }
                }

                if (docs.isNotEmpty()) {
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                        GallerySectionHeader("Documents")
                    }
                    items(docs, key = { it.id }) { m ->
                        GalleryCell(m, vm, onClick = { onOpenMedia(m.id) })
                    }
                }
            }
        }
    }
}

@Composable
fun GallerySectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = LocalAppColors.current.textMuted,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
    )
}

@Composable
fun GalleryCell(media: MediaEntity, vm: PatientProfileVm, isXray: Boolean = false, onClick: () -> Unit) {
    val L = LocalStrings.current
    val context = LocalContext.current
    val df = remember { SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH) }
    val isPdf = remember(media.fileName) { media.fileName.endsWith(".pdf", true) }
    var viewError by remember { mutableStateOf(false) }
    var notFoundError by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, LocalAppColors.current.outline, RoundedCornerShape(12.dp))
            .clickable {
                if (isPdf) {
                    val file = vm.photoFile(if (media.visitId.isNotBlank()) media.visitId else "PATIENT_${media.patientId}", media.fileName)
                    if (!file.exists()) {
                        notFoundError = true
                    } else {
                        try {
                            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "application/pdf")
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(android.content.Intent.createChooser(intent, "Open Document").apply {
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            })
                        } catch (_: Exception) {
                            viewError = true
                        }
                    }
                } else {
                    onClick()
                }
            }
    ) {
        if (isPdf) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(LocalAppColors.current.surfaceAlt),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.Description,
                        contentDescription = "PDF Document",
                        tint = LocalAppColors.current.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = media.fileName,
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.text,
                        maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    val pdfBadge = when {
                        media.category.contains("Current", true) -> L.procedureGroup.pdf_current_badge
                        media.category.contains("Older", true) -> {
                            val match = Regex("""_v(\d+)\.pdf$""").find(media.fileName)
                            if (match != null) "v${match.groupValues[1]}" else L.procedureGroup.pdf_older_badge
                        }
                        else -> null
                    }
                    if (pdfBadge != null) {
                        Surface(
                            color = if (media.category.contains("Current", true)) LocalAppColors.current.primary else LocalAppColors.current.surfaceAlt,
                            shape = RoundedCornerShape(4.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.outline)
                        ) {
                            Text(
                                text = pdfBadge,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (media.category.contains("Current", true)) LocalAppColors.current.onPrimary else LocalAppColors.current.textMuted
                            )
                        }
                    }
                    if (notFoundError) {
                        Text(
                            text = L.pdf_file_not_found,
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalAppColors.current.danger,
                            fontSize = 9.sp
                        )
                    } else if (viewError) {
                        Text(
                            text = L.pdf_no_viewer,
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalAppColors.current.danger,
                            fontSize = 9.sp
                        )
                    }
                }
            }
        } else {
            AsyncImage(
                model = vm.photoFile(if (media.visitId.isNotBlank()) media.visitId else "PATIENT_${media.patientId}", media.fileName),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        if (isXray && !isPdf) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(LocalAppColors.current.primary.copy(alpha = 0.1f))
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
                color = Cyan,
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    text = "X-RAY",
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black
                )
            }
        }

        // Hover-like overlay (simplified)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(0.4f))
                .padding(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = df.format(Date(media.createdAt)),
                    style = MonoStyle.copy(fontSize = 8.sp, color = Color.White)
                )
                Icon(
                    Icons.Rounded.Delete,
                    null,
                    tint = Color.White.copy(0.7f),
                    modifier = Modifier
                        .size(14.dp)
                        .clickable { vm.deleteMedia(media.id) }
                )
            }
        }
    }
}
