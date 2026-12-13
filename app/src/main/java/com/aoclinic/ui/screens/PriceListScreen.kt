package com.aoclinic.ui.screens

import androidx.activity.compose.BackHandler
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
import com.aoclinic.domain.pricing.PriceVariantCatalog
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
    val hiddenPrices by vm.hiddenPrices.collectAsState()
    val auth = vm.authManager
    val userProfile by auth.userProfile.collectAsState()
    val clinicId = userProfile?.clinicId ?: ""
    val canManagePrices by vm.canManagePrices.collectAsState()

    LaunchedEffect(clinicId) {
        if (clinicId.isNotEmpty()) vm.setClinic(clinicId)
    }

    var searchQuery by remember { mutableStateOf("") }
    var openType by remember { mutableStateOf<ProcedureType?>(null) }
    var editingPrice by remember { mutableStateOf<PriceListEntity?>(null) }
    var addingVariantFor by remember { mutableStateOf<ProcedureType?>(null) }
    var showOthers by remember { mutableStateOf(false) }

    BackHandler(enabled = openType != null) {
        openType = null
    }

    val allTypes = remember(prices) { prices.keys.sortedBy { PriceVariantCatalog.displayName(it) } }
    val variantTypes = remember(prices) { allTypes.filter { PriceVariantCatalog.isFixed(it) } }
    val singleTypes = remember(prices) { allTypes.filter { !PriceVariantCatalog.isFixed(it) } }
    val pricedSingle = remember(prices) {
        singleTypes.filter { type -> prices[type].orEmpty().any { it.price > 0.0 } }
    }
    val unpricedSingle = remember(prices) { singleTypes.filter { it !in pricedSingle } }
    val pricedCount = remember(prices) {
        allTypes.count { type -> prices[type].orEmpty().any { it.price > 0.0 } }
    }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            DetailTopBar(
                title = openType?.let { PriceVariantCatalog.displayName(it) } ?: "Price List",
                onBack = { if (openType != null) openType = null else onBack() }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            val selected = openType
            if (selected == null) {
                Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
                    SmartTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = L.search,
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, null, tint = LocalAppColors.current.primary)
                        }
                    )
                }
                Text(
                    text = pricedCount.toString() + " of " + allTypes.size + " procedures priced",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalAppColors.current.textMuted,
                    modifier = Modifier.padding(start = 24.dp, bottom = 10.dp)
                )

                val query = searchQuery.trim()
                val searchResults = if (query.isBlank()) {
                    emptyList()
                } else {
                    allTypes.filter { type ->
                        PriceVariantCatalog.displayName(type).contains(query, ignoreCase = true) ||
                            prices[type].orEmpty().any { it.label.contains(query, ignoreCase = true) }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (query.isNotBlank()) {
                        items(searchResults, key = { "s-" + it.name }) { type ->
                            TypeRow(type = type, rows = prices[type].orEmpty(), onClick = { openType = type })
                        }
                    } else {
                        item { SectionLabel("With variants") }
                        items(variantTypes, key = { "v-" + it.name }) { type ->
                            TypeRow(type = type, rows = prices[type].orEmpty(), onClick = { openType = type })
                        }
                        if (pricedSingle.isNotEmpty()) {
                            item { SectionLabel("Priced procedures") }
                            items(pricedSingle, key = { "p-" + it.name }) { type ->
                                TypeRow(type = type, rows = prices[type].orEmpty(), onClick = { openType = type })
                            }
                        }
                        if (unpricedSingle.isNotEmpty()) {
                            if (showOthers) {
                                item { SectionLabel("Other procedures") }
                                items(unpricedSingle, key = { "o-" + it.name }) { type ->
                                    TypeRow(type = type, rows = prices[type].orEmpty(), onClick = { openType = type })
                                }
                            } else {
                                item {
                                    AOClinicCard {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { showOthers = true },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Other procedures (" + unpricedSingle.size + ")",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = LocalAppColors.current.textMuted
                                            )
                                            Text(
                                                text = ">",
                                                style = MaterialTheme.typography.titleLarge,
                                                color = LocalAppColors.current.textMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val rows = prices[selected].orEmpty()
                var showHidden by remember(selected) { mutableStateOf(false) }
                if (rows.isEmpty() && hiddenPrices[selected].orEmpty().isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(emoji = "💰", title = "No prices configured")
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text(
                                text = typeSummary(rows),
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalAppColors.current.textMuted,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                        items(rows, key = { it.id }) { row ->
                            PriceCard(
                                price = row,
                                isOwner = canManagePrices,
                                onEdit = { editingPrice = row },
                                onHide = { vm.setVariantActive(row, false) }
                            )
                        }
                        if (canManagePrices) {
                            item {
                                AOClinicButton(
                                    text = "Add variant",
                                    variant = ButtonVariant.PRIMARY,
                                    onClick = { addingVariantFor = selected },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        val hidden = hiddenPrices[selected].orEmpty()
                        if (hidden.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showHidden = !showHidden }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Hidden (${hidden.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LocalAppColors.current.textMuted
                                    )
                                    Text(
                                        text = if (showHidden) "v" else ">",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LocalAppColors.current.textMuted
                                    )
                                }
                            }
                            if (showHidden) {
                                items(hidden, key = { "h-" + it.id }) { row ->
                                    HiddenRow(row = row, onRestore = { vm.setVariantActive(row, true) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingPrice != null) {
        EditPriceSheet(
            priceItem = editingPrice!!,
            onDismiss = { editingPrice = null },
            onSave = { newPrice ->
                vm.updatePrice(editingPrice!!, newPrice)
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
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = LocalAppColors.current.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 8.dp, top = 6.dp)
    )
}

@Composable
private fun TypeRow(
    type: ProcedureType,
    rows: List<PriceListEntity>,
    onClick: () -> Unit
) {
    AOClinicCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = PriceVariantCatalog.displayName(type),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )
                Text(
                    text = typeSummary(rows),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalAppColors.current.textMuted
                )
            }
            Text(
                text = ">",
                style = MaterialTheme.typography.titleLarge,
                color = LocalAppColors.current.textMuted
            )
        }
    }
}

private fun typeSummary(rows: List<PriceListEntity>): String {
    if (rows.isEmpty()) return "-"
    if (rows.size == 1) {
        val p = rows.first().price
        return if (p > 0.0) p.toInt().toString() + " EGP" else "Not priced"
    }
    val set = rows.count { it.price > 0.0 }
    return rows.size.toString() + " variants · " + set.toString() + " priced"
}

@Composable
fun PriceCard(
    price: PriceListEntity,
    isOwner: Boolean,
    onEdit: () -> Unit,
    onHide: () -> Unit
) {
    AOClinicCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = price.label.ifBlank { price.variant },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )
                if (isOwner) {
                    Text(
                        text = "Hide",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.textMuted,
                        modifier = Modifier
                            .clickable(onClick = onHide)
                            .padding(top = 4.dp)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (price.price > 0.0) "${price.price.toInt()} EGP" else "Not priced",
                    style = MonoStyle.copy(
                        fontSize = 16.sp,
                        color = if (price.price > 0.0) LocalAppColors.current.success else LocalAppColors.current.textMuted,
                        fontWeight = FontWeight.Bold
                    )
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

@Composable
private fun HiddenRow(
    row: PriceListEntity,
    onRestore: () -> Unit
) {
    AOClinicCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = row.label.ifBlank { row.variant },
                style = MaterialTheme.typography.bodyMedium,
                color = LocalAppColors.current.textMuted,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Restore",
                style = MaterialTheme.typography.labelSmall,
                color = LocalAppColors.current.primary,
                modifier = Modifier
                    .clickable(onClick = onRestore)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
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
                text = "New variant · " + PriceVariantCatalog.displayName(type),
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
