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
    var addingVariantFor by remember { mutableStateOf<ProcedureType?>(null) }
    var editingPrice by remember { mutableStateOf<PriceListEntity?>(null) }
    var showEditSheet by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            DetailTopBar(
                title = "Price List",
                onBack = onBack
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = category.name.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LocalAppColors.current.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                    if (canManagePrices) {
                                        IconButton(onClick = { addingVariantFor = category }) {
                                            Icon(
                                                Icons.Rounded.Add,
                                                null,
                                                tint = LocalAppColors.current.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            items(filteredList, key = { it.id }) { price ->
                                PriceCard(
                                    price = price,
                                    isOwner = canManagePrices,
                                    onEdit = { 
                                        editingPrice = price
                                        showEditSheet = true 
                                    }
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
            onSave = { newPrice ->
                vm.updatePrice(editingPrice!!, newPrice)
                showEditSheet = false
                editingPrice = null
            }
        )
    }

    if (addingVariantFor != null) {
        AddVariantSheet(
            type = addingVariantFor!!,
            onDismiss = { addingVariantFor = null },
            onSave = { name ->
                vm.addCustomVariant(clinicId, addingVariantFor!!, name)
                addingVariantFor = null
            }
        )
    }
}

@Composable
fun PriceCard(
    price: PriceListEntity,
    isOwner: Boolean,
    onEdit: () -> Unit
) {
    AOClinicCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = price.label.ifBlank { price.variant },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = LocalAppColors.current.text,
                modifier = Modifier.weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${price.price.toInt()} EGP",
                    style = MonoStyle.copy(fontSize = 16.sp, color = LocalAppColors.current.success, fontWeight = FontWeight.Bold)
                )
                if (isOwner) {
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Rounded.Edit,
                            null,
                            tint = LocalAppColors.current.primary.copy(0.7f),
                            modifier = Modifier.size(18.dp)
                        )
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
    onSave: (Double) -> Unit
) {
    var price by remember {
        mutableStateOf(if (priceItem.price > 0.0) priceItem.price.toInt().toString() else "")
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = LocalAppColors.current.surface) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .padding(bottom = 32.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = priceItem.label.ifBlank { priceItem.variant },
                style = MaterialTheme.typography.headlineSmall,
                color = LocalAppColors.current.text,
                fontWeight = FontWeight.Black
            )
            SmartTextField(
                value = price,
                onValueChange = { price = it },
                label = "Price in EGP",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            AOClinicButton(
                text = "Save",
                variant = ButtonVariant.PRIMARY,
                onClick = { onSave(price.toDoubleOrNull() ?: 0.0) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddVariantSheet(
    type: ProcedureType,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val L = LocalStrings.current
    var name by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = LocalAppColors.current.surface) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .padding(bottom = 32.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = "New variant · " + type.name,
                style = MaterialTheme.typography.headlineSmall,
                color = LocalAppColors.current.text,
                fontWeight = FontWeight.Black
            )
            SmartTextField(
                value = name,
                onValueChange = { name = it },
                label = "Variant name"
            )
            AOClinicButton(
                text = L.save,
                variant = ButtonVariant.PRIMARY,
                enabled = name.isNotBlank(),
                onClick = { onSave(name.trim()) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
