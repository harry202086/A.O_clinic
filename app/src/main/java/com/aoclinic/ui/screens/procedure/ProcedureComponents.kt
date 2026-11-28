@file:OptIn(ExperimentalMaterial3Api::class)

package com.aoclinic.ui.screens.procedure

import androidx.compose.material3.ExperimentalMaterial3Api
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.MonoStyle
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import java.util.Locale

@Composable
fun AutoTag(label: String, color: Color = Color.White.copy(.4f)) {
    Box(
        Modifier
            .background(color.copy(.1f), RoundedCornerShape(6.dp))
            .border(1.dp, color.copy(.2f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(label, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun CollapsibleSection(
    icon: String,
    title: String,
    badge: String = "",
    badgeColor: Color = Color.Gray,
    defaultExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(defaultExpanded) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White.copy(.03f), RoundedCornerShape(16.dp))
            .border(1.dp, Color.White.copy(.07f), RoundedCornerShape(16.dp))
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(icon, fontSize = 14.sp)
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
            if (badge.isNotBlank()) {
                Text(badge, color = badgeColor, fontSize = 10.sp)
            }
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                null,
                tint = Color(0xFF3A5070),
                modifier = Modifier.size(16.dp)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
            ) {
                HorizontalDivider(
                    Modifier.padding(bottom = 12.dp).alpha(.15f),
                    color = Color.White
                )
                content()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChoiceToggleGroup(
    items: List<String>,
    selectedItem: String,
    onItemSelected: (String) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items.forEach { item ->
            val isSelected = item == selectedItem
            FilterChip(
                selected = isSelected,
                onClick = { onItemSelected(item) },
                label = { Text(item, fontSize = 11.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                    labelColor = Color.Gray
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = Color.White.copy(alpha = 0.1f),
                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                ),
                shape = RoundedCornerShape(10.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateSelector(
    templates: List<NoteTemplateEntity>,
    category: String = "General",
    onAddTemplate: (String, String) -> Unit = { _, _ -> },
    onDeleteTemplate: (String) -> Unit = {},
    onSelect: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    val filteredTemplates = remember(templates, category) {
        templates.filter { it.category == category || it.category == "General" }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Templates", style = MaterialTheme.typography.labelMedium, color = Color.Gray)
            IconButton(onClick = { showAddDialog = true }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            }
        }
        
        if (filteredTemplates.isEmpty()) {
            Text(
                "No templates yet. Click + to add.",
                style = MaterialTheme.typography.labelSmall,
                color = Color.Gray.copy(alpha = 0.5f),
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filteredTemplates) { t ->
                    var showOptions by remember { mutableStateOf(false) }
                    
                    FilterChip(
                        selected = false,
                        onClick = { onSelect(t.content) },
                        label = { Text(t.title) },
                        trailingIcon = {
                            Icon(
                                Icons.Rounded.MoreVert,
                                null,
                                modifier = Modifier.size(14.dp).clickable { showOptions = true }
                            )
                        }
                    )

                    if (showOptions) {
                        DropdownMenu(expanded = showOptions, onDismissRequest = { showOptions = false }) {
                            DropdownMenuItem(
                                text = { Text("Delete") },
                                onClick = { onDeleteTemplate(t.id); showOptions = false },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = Color.Red) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("New Template") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Template Title (e.g. Caries Removal)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Full Text") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank() && content.isNotBlank()) {
                            onAddTemplate(title, content)
                            showAddDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}


@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NoteShortcuts(shortcuts: List<String>, currentText: String, onSelect: (String) -> Unit) {
    if (shortcuts.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.FlashOn, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("Quick Notes", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            shortcuts.forEach { s ->
                val isSelected = currentText.contains(s)
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(s) },
                    label = { Text(s) },
                    leadingIcon = if (isSelected) {
                        { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }
    }
}

@Composable
fun SaveActions(onAction: (RecordStatus) -> Unit, onDelete: (() -> Unit)? = null) {
    val L = LocalStrings.current
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        OutlinedButton(
            onClick = { onAction(RecordStatus.PROPOSED) },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF00D4FF)),
            border = BorderStroke(1.dp, Color(0x2E00D4FF))
        ) {
            Icon(Icons.Rounded.Event, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(L.plan_next_visit, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onDelete != null) {
                Surface(
                    onClick = onDelete,
                    modifier = Modifier.size(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Red.copy(0.1f),
                    border = BorderStroke(1.dp, Color.Red.copy(0.2f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Delete, null, tint = Color.Red, modifier = Modifier.size(22.dp))
                    }
                }
            }

            Button(
                onClick = { onAction(RecordStatus.ACTIVE) },
                modifier = Modifier.weight(1f).height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Rounded.Save, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = L.save_open,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Button(
                onClick = { onAction(RecordStatus.COMPLETED) },
                modifier = Modifier.weight(1f).height(56.dp),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = L.completed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ProcedureFinanceSection(
    vm: com.aoclinic.ui.screens.ProcedureVm,
    cost: Double,
    sessions: List<TreatmentSession>,
    onUpdate: (Double) -> Unit
) {
    val availableVariants by vm.availableVariants.collectAsState()
    val manualCostOverride by vm.manualCostOverride.collectAsState()
    val resolvedCost by vm.resolvedCost.collectAsState()
    
    val hasVariants = availableVariants.isNotEmpty()
    val isOverride = manualCostOverride != null
    
    // Sync external cost with VM resolved cost if not manually overridden
    LaunchedEffect(resolvedCost) {
        if (!isOverride) {
            onUpdate(resolvedCost)
        }
    }

    Surface(
        color = Color.White.copy(alpha = 0.05f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AccountBalanceWallet, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Procedure Price", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            }
            
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Total Cost", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        if (hasVariants && !isOverride) {
                            Icon(
                                Icons.Rounded.Lock, 
                                null, 
                                modifier = Modifier.size(10.dp).padding(start = 4.dp), 
                                tint = Color.Gray.copy(0.5f)
                            )
                        }
                    }
                    
                    OutlinedTextField(
                        value = if(cost == 0.0) "" else cost.toString(),
                        onValueChange = { 
                            val newCost = it.toDoubleOrNull() ?: 0.0
                            if (hasVariants && !isOverride) vm.overrideCost(newCost)
                            else if (isOverride) vm.overrideCost(newCost)
                            onUpdate(newCost)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        prefix = { Text("EGP ", fontSize = 12.sp) },
                        trailingIcon = if (isOverride) {
                            {
                                IconButton(onClick = { vm.clearCostOverride() }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Rounded.Close, null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = if(isOverride) Color(0xFFF59E0B) else MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = if(isOverride) Color(0xFFF59E0B).copy(0.3f) else Color.White.copy(alpha = 0.1f),
                            focusedContainerColor = Color.White.copy(alpha = 0.02f),
                            unfocusedContainerColor = Color.White.copy(alpha = 0.02f)
                        )
                    )
                    
                    if (isOverride) {
                        Text(
                            "سعر مخصص — مختلف عن القايمة",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFF59E0B),
                            fontSize = 9.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        }
    }
}


@Composable
fun ImagePickerSection(
    label: String,
    images: List<String>,
    onImagePicked: (Uri) -> Unit,
    onDelete: (String) -> Unit,
    onImageClick: (String) -> Unit,
    imageMapper: (String) -> java.io.File
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { onImagePicked(it) }
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (label.contains("X-Ray", ignoreCase = true)) Icons.Rounded.Layers else Icons.Rounded.Image,
                null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Card(
                onClick = { picker.launch("image/*") },
                modifier = Modifier.size(80.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f))
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        if (label.contains("X-Ray", true)) Icons.Rounded.Layers else Icons.Rounded.AddAPhoto,
                        null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(images) { img ->
                    val thumbFile = remember(img) {
                        val originalFile = imageMapper(img)
                        val thumb = java.io.File(originalFile.parentFile, "thumb_$img")
                        if (thumb.exists()) thumb else originalFile
                    }
                    Box {
                        AsyncImage(
                            model = thumbFile,
                            contentDescription = null,
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onImageClick(img) },
                            contentScale = ContentScale.Crop
                        )
                        IconButton(
                            onClick = { onDelete(img) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(24.dp)
                                .background(Color.Black.copy(0.4f), CircleShape)
                        ) {
                            Icon(Icons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExtraCanalToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        color = if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.03f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.1f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (checked) Color.White else Color.White.copy(alpha = 0.7f),
                fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.scale(0.8f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CorrectionSheet(
    currentTooth: Int,
    currentType: ProcedureType,
    onDismiss: () -> Unit,
    onUpdate: (Int, ProcedureType) -> Unit
) {
    var selectedTooth by remember { mutableIntStateOf(currentTooth) }
    var selectedType by remember { mutableStateOf(currentType) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .padding(24.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Settings, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Correct Procedure Data", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            
            Column {
                Text("Tooth/Unit Number", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                OutlinedTextField(
                    value = selectedTooth.toString(),
                    onValueChange = { selectedTooth = it.toIntOrNull() ?: selectedTooth },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                        focusedContainerColor = Color.White.copy(alpha = 0.02f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.02f)
                    )
                )
            }

            Column {
                Text("Procedure Category", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                // Simplified type selector for correction
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ProcedureType.entries) { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.name.replace("_", " ").lowercase().capitalize()) }
                        )
                    }
                }
            }

            Button(
                onClick = { onUpdate(selectedTooth, selectedType) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Update Record")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
