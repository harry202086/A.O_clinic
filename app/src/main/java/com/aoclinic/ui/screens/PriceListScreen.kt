package com.aoclinic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aoclinic.data.db.PriceListEntity
import com.aoclinic.domain.ProcedureType
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import kotlinx.coroutines.delay

@Composable
fun PriceListScreen(
    onBack: () -> Unit
) {
    val L = LocalStrings.current
    val vm: PriceListVm = hiltViewModel()
    val prices by vm.groupedPrices.collectAsState()
    val auth = vm.authManager
    val userProfile by auth.userProfile.collectAsState()
    val clinicId = userProfile?.clinicId ?: ""

    val canManagePrices by vm.canManagePrices.collectAsState()

    LaunchedEffect(clinicId) {
        if (clinicId.isNotEmpty()) vm.setClinic(clinicId)
    }

    var searchQuery by remember { mutableStateOf("") }
    var showAddSheet by remember { mutableStateOf(false) }
    var editingPrice by remember { mutableStateOf<PriceListEntity?>(null) }
    var showEditSheet by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            DetailTopBar(
                title = "Price List",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showAddSheet = true }) {
                        Icon(Icons.Rounded.Add, null, tint = LocalAppColors.current.primary)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            // 2. SEARCH bar
            Box(Modifier.padding(16.dp)) {
                SmartTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = L.search,
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = LocalAppColors.current.primary) }
                )
            }

            // 3. PRICES LIST
            if (prices.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(emoji = "💰", title = "No prices configured")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    prices.forEach { (category, list) ->
                        val filteredList = list.filter { it.label.contains(searchQuery, ignoreCase = true) || it.variant.contains(searchQuery, ignoreCase = true) }
                        if (filteredList.isNotEmpty()) {
                            item {
                                Text(
                                    text = category.name.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalAppColors.current.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                            items(filteredList, key = { it.id }) { price ->
                                PriceCard(
                                    price = price,
                                    isOwner = canManagePrices,
                                    onEdit = { 
                                        editingPrice = price
                                        showEditSheet = true 
                                    },
                                    onDelete = { vm.deleteVariant(price.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditSheet && editingPrice != null) {
        EditPriceSheet(
            priceItem = editingPrice!!,
            onDismiss = { showEditSheet = false; editingPrice = null },
            onSave = { newLabel, newPrice ->
                vm.updatePrice(editingPrice!!, newPrice, newLabel)
                showEditSheet = false
                editingPrice = null
            }
        )
    }

    if (showAddSheet) {
        AddPriceSheet(
            onDismiss = { showAddSheet = false },
            onSave = { type, variantKey, label, price ->
                vm.addVariant(clinicId, type, variantKey, label.ifBlank { variantKey }, price)
                showAddSheet = false
            }
        )
    }
}

@Composable
fun PriceCard(
    price: PriceListEntity,
    isOwner: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    AOClinicCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = price.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )
                if (price.variant != "DEFAULT") {
                    Text(
                        text = price.variant,
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.textMuted
                    )
                }
            }
            
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${price.price.toInt()} EGP",
                    style = MonoStyle.copy(fontSize = 16.sp, color = LocalAppColors.current.success, fontWeight = FontWeight.Bold)
                )
                
                if (isOwner) {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, null, tint = LocalAppColors.current.primary.copy(0.7f), modifier = Modifier.size(18.dp))
                    }
                    
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, null, tint = LocalAppColors.current.danger.copy(0.7f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditPriceSheet(
    priceItem: PriceListEntity,
    onDismiss: () -> Unit,
    onSave: (String, Double) -> Unit
) {
    var label by remember { mutableStateOf(priceItem.label) }
    var price by remember { mutableStateOf(priceItem.price.toString()) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = LocalAppColors.current.surface) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .padding(bottom = 32.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text("Edit Price", style = MaterialTheme.typography.headlineSmall, color = LocalAppColors.current.text, fontWeight = FontWeight.Black)

            SmartTextField(value = label, onValueChange = { label = it }, label = "Label")
            SmartTextField(value = price, onValueChange = { price = it }, label = "Price", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

            AOClinicButton(
                text = "Save Changes",
                variant = ButtonVariant.PRIMARY,
                onClick = { onSave(label, price.toDoubleOrNull() ?: 0.0) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPriceSheet(
    onDismiss: () -> Unit,
    onSave: (ProcedureType, String, String, Double) -> Unit
) {
    val L = LocalStrings.current
    var selectedType by remember { mutableStateOf(ProcedureType.FILLING) }
    var typeExpanded by remember { mutableStateOf(false) }
    var variantKey by remember { mutableStateOf("") }
    var displayLabel by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .padding(bottom = 32.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                "Add Procedure Price",
                style = MaterialTheme.typography.headlineSmall,
                color = LocalAppColors.current.text,
                fontWeight = FontWeight.Black
            )

            ExposedDropdownMenuBox(
                expanded = typeExpanded,
                onExpandedChange = { typeExpanded = !typeExpanded }
            ) {
                OutlinedTextField(
                    value = selectedType.name,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Procedure Type") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExpanded) },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = LocalAppColors.current.text,
                        unfocusedTextColor = LocalAppColors.current.text,
                        focusedBorderColor = LocalAppColors.current.primary,
                        unfocusedBorderColor = LocalAppColors.current.surfaceAlt
                    )
                )

                ExposedDropdownMenu(
                    expanded = typeExpanded,
                    onDismissRequest = { typeExpanded = false },
                    modifier = Modifier.background(LocalAppColors.current.surface)
                ) {
                    ProcedureType.entries.forEach { type ->
                        DropdownMenuItem(
                            text = { Text(type.name, color = LocalAppColors.current.text) },
                            onClick = {
                                selectedType = type
                                typeExpanded = false
                            }
                        )
                    }
                }
            }

            SmartTextField(
                value = variantKey,
                onValueChange = { variantKey = it },
                label = "Technical Variant Key (e.g. ZIRCONIA_PREMIUM)"
            )

            SmartTextField(
                value = displayLabel,
                onValueChange = { displayLabel = it },
                label = "Display Label (e.g. Zirconia Premium)"
            )

            SmartTextField(
                value = price,
                onValueChange = { price = it },
                label = "Price",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )

            AOClinicButton(
                text = L.save,
                variant = ButtonVariant.PRIMARY,
                enabled = price.isNotBlank() && variantKey.isNotBlank(),
                onClick = {
                    onSave(selectedType, variantKey, displayLabel.ifBlank { variantKey }, price.toDoubleOrNull() ?: 0.0)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
