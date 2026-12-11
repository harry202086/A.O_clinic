package com.aoclinic.ui.screens.workspace.modules

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.ui.screens.workspace.components.WorkflowAccordionCard
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun EndodonticWorkspaceModule(
    details: ProcedureDetails,
    procedureType: ProcedureType,
    readOnly: Boolean,
    onDetailsChange: (ProcedureDetails) -> Unit
) {
    var pendingDeleteCanalInfo by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (details) {
            is ProcedureDetails.RctDetails -> {
                val rootCanals = details.effectiveRootCanals

                pendingDeleteCanalInfo?.let { (rIdx, cIdx) ->
                    val targetRoot = rootCanals.getOrNull(rIdx)
                    val targetCanal = targetRoot?.canals?.getOrNull(cIdx)
                    if (targetRoot != null && targetCanal != null) {
                        AlertDialog(
                            onDismissRequest = { pendingDeleteCanalInfo = null },
                            containerColor = LocalAppColors.current.surface,
                            title = { Text("Remove Canal ${targetCanal.name}?", fontWeight = FontWeight.Bold) },
                            text = { Text("This canal (${targetCanal.name} in ${targetRoot.rootName}) contains recorded clinical data. Removing it will delete those canal values.") },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        val updatedRoots = rootCanals.toMutableList()
                                        val updatedCanals = targetRoot.canals.toMutableList()
                                        if (cIdx in updatedCanals.indices) {
                                            updatedCanals.removeAt(cIdx)
                                            updatedRoots[rIdx] = targetRoot.copy(canals = updatedCanals)
                                            onDetailsChange(details.copy(rootCanals = updatedRoots))
                                        }
                                        pendingDeleteCanalInfo = null
                                    }
                                ) {
                                    Text("Remove", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingDeleteCanalInfo = null }) {
                                    Text("Cancel")
                                }
                            }
                        )
                    } else {
                        pendingDeleteCanalInfo = null
                    }
                }

                // STAGE 1: Root & Canal Anatomy Hierarchy
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Root & Canal Anatomy",
                    badgeText = "${rootCanals.sumOf { it.canals.size }} Canals across ${rootCanals.size} Roots",
                    defaultExpanded = true
                ) {
                    rootCanals.forEachIndexed { rootIndex, root ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Root: ${root.rootName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                root.canals.forEachIndexed { canalIndex, canal ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (canal.isCustom) {
                                                    OutlinedTextField(
                                                        value = canal.name,
                                                        onValueChange = { newName ->
                                                            val updatedRoots = rootCanals.toMutableList()
                                                            val updatedCanals = root.canals.toMutableList()
                                                            updatedCanals[canalIndex] = canal.copy(name = newName)
                                                            updatedRoots[rootIndex] = root.copy(canals = updatedCanals)
                                                            onDetailsChange(details.copy(rootCanals = updatedRoots))
                                                        },
                                                        enabled = !readOnly,
                                                        label = { Text("Canal Label") },
                                                        modifier = Modifier.width(160.dp),
                                                        singleLine = true
                                                    )
                                                } else {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Text(
                                                            text = canal.name,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                        )
                                                    }
                                                }

                                                if (!readOnly && root.canals.size > 1) {
                                                    IconButton(onClick = {
                                                        val isPopulated = canal.workingLengthMm.trim().isNotBlank() ||
                                                                canal.refPoint.trim().isNotBlank() ||
                                                                canal.maf.trim().isNotBlank() ||
                                                                canal.masterCone.trim().isNotBlank() ||
                                                                canal.coneSize.trim().isNotBlank() ||
                                                                canal.obturated

                                                        if (isPopulated) {
                                                            pendingDeleteCanalInfo = Pair(rootIndex, canalIndex)
                                                        } else {
                                                            val updatedRoots = rootCanals.toMutableList()
                                                            val updatedCanals = root.canals.toMutableList()
                                                            updatedCanals.removeAt(canalIndex)
                                                            updatedRoots[rootIndex] = root.copy(canals = updatedCanals)
                                                            onDetailsChange(details.copy(rootCanals = updatedRoots))
                                                        }
                                                    }) {
                                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove Canal", tint = MaterialTheme.colorScheme.error)
                                                    }
                                                }
                                            }

                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                OutlinedTextField(
                                                    value = canal.workingLengthMm,
                                                    onValueChange = { newWl ->
                                                        val updatedRoots = rootCanals.toMutableList()
                                                        val updatedCanals = root.canals.toMutableList()
                                                        updatedCanals[canalIndex] = canal.copy(workingLengthMm = newWl)
                                                        updatedRoots[rootIndex] = root.copy(canals = updatedCanals)
                                                        onDetailsChange(details.copy(rootCanals = updatedRoots))
                                                    },
                                                    enabled = !readOnly,
                                                    label = { Text("WL (mm)") },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = canal.refPoint,
                                                    onValueChange = { newRef ->
                                                        val updatedRoots = rootCanals.toMutableList()
                                                        val updatedCanals = root.canals.toMutableList()
                                                        updatedCanals[canalIndex] = canal.copy(refPoint = newRef)
                                                        updatedRoots[rootIndex] = root.copy(canals = updatedCanals)
                                                        onDetailsChange(details.copy(rootCanals = updatedRoots))
                                                    },
                                                    enabled = !readOnly,
                                                    label = { Text("Ref Point") },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }

                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                OutlinedTextField(
                                                    value = canal.maf,
                                                    onValueChange = { newMaf ->
                                                        val updatedRoots = rootCanals.toMutableList()
                                                        val updatedCanals = root.canals.toMutableList()
                                                        updatedCanals[canalIndex] = canal.copy(maf = newMaf)
                                                        updatedRoots[rootIndex] = root.copy(canals = updatedCanals)
                                                        onDetailsChange(details.copy(rootCanals = updatedRoots))
                                                    },
                                                    enabled = !readOnly,
                                                    label = { Text("MAF") },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = canal.masterCone,
                                                    onValueChange = { newCone ->
                                                        val updatedRoots = rootCanals.toMutableList()
                                                        val updatedCanals = root.canals.toMutableList()
                                                        updatedCanals[canalIndex] = canal.copy(masterCone = newCone)
                                                        updatedRoots[rootIndex] = root.copy(canals = updatedCanals)
                                                        onDetailsChange(details.copy(rootCanals = updatedRoots))
                                                    },
                                                    enabled = !readOnly,
                                                    label = { Text("Master Cone") },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }

                                if (!readOnly) {
                                    OutlinedButton(
                                        onClick = {
                                            val updatedRoots = rootCanals.toMutableList()
                                            val updatedCanals = root.canals.toMutableList() + ProcedureDetails.RctDetails.Canal(name = "Additional Canal", isCustom = true)
                                            updatedRoots[rootIndex] = root.copy(canals = updatedCanals)
                                            onDetailsChange(details.copy(rootCanals = updatedRoots))
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add Canal to ${root.rootName}")
                                    }
                                }
                            }
                        }
                    }
                }

                // STAGE 2: Working Length & Instrumentation
                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Working Length & Instrumentation",
                    badgeText = if (details.rotarySystem.isNotBlank()) details.rotarySystem else "Manual",
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.rotarySystem,
                        onValueChange = { onDetailsChange(details.copy(rotarySystem = it)) },
                        enabled = !readOnly,
                        label = { Text("Rotary System / Files (e.g. ProTaper Gold)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = details.apexLocator,
                        onValueChange = { onDetailsChange(details.copy(apexLocator = it)) },
                        enabled = !readOnly,
                        label = { Text("Apex Locator Reading / Unit") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // STAGE 3: Irrigation & Disinfection
                WorkflowAccordionCard(
                    stageNumber = 3,
                    title = "Irrigation & Disinfection",
                    badgeText = if (details.irrigation.isNotBlank()) "Protocol Set" else "Pending",
                    defaultExpanded = false
                ) {
                    OutlinedTextField(
                        value = details.irrigation,
                        onValueChange = { onDetailsChange(details.copy(irrigation = it)) },
                        enabled = !readOnly,
                        label = { Text("Irrigation Protocol (e.g. NaOCl 5.25% + EDTA 17%)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // STAGE 4: Obturation & Sealing
                WorkflowAccordionCard(
                    stageNumber = 4,
                    title = "Obturation & Sealing",
                    badgeText = if (details.obturationType.isNotBlank()) details.obturationType else "Pending",
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.obturationType,
                        onValueChange = { onDetailsChange(details.copy(obturationType = it)) },
                        enabled = !readOnly,
                        label = { Text("Obturation Technique (e.g. Warm Vertical)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    rootCanals.forEach { root ->
                        root.canals.forEach { canal ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Obturate Canal (${root.rootName}): ${canal.name}", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = canal.obturated,
                                    enabled = !readOnly,
                                    onCheckedChange = { isObturated ->
                                        val updatedRoots = rootCanals.toMutableList()
                                        val rIdx = updatedRoots.indexOf(root)
                                        if (rIdx != -1) {
                                            val cList = root.canals.toMutableList()
                                            val cIdx = cList.indexOf(canal)
                                            if (cIdx != -1) {
                                                cList[cIdx] = canal.copy(obturated = isObturated)
                                                updatedRoots[rIdx] = root.copy(canals = cList)
                                                onDetailsChange(details.copy(rootCanals = updatedRoots))
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // STAGE 5: Post-Endodontic Restoration
                WorkflowAccordionCard(
                    stageNumber = 5,
                    title = "Post-Endodontic Restoration",
                    badgeText = if (details.postAndCore?.done == true) "Post Done" else "Pending",
                    defaultExpanded = false
                ) {
                    val pc = details.postAndCore ?: ProcedureDetails.RctDetails.PostCoreData()
                    OutlinedTextField(
                        value = pc.postType,
                        onValueChange = { newType -> onDetailsChange(details.copy(postAndCore = pc.copy(postType = newType))) },
                        enabled = !readOnly,
                        label = { Text("Post Type (e.g. Fiber Post)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pc.coreMaterial,
                        onValueChange = { newCore -> onDetailsChange(details.copy(postAndCore = pc.copy(coreMaterial = newCore))) },
                        enabled = !readOnly,
                        label = { Text("Core Material") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // STAGE 6: Complications & Notes
                WorkflowAccordionCard(
                    stageNumber = 6,
                    title = "Complications & Notes",
                    badgeText = if (details.notes.isNotBlank()) "Recorded" else "Optional",
                    defaultExpanded = false
                ) {
                    OutlinedTextField(
                        value = details.notes,
                        onValueChange = { onDetailsChange(details.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Clinical Observations & Complications Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.PulpotomyDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Pulpotomy Details",
                    badgeText = procedureType.name,
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.material,
                        onValueChange = { onDetailsChange(details.copy(material = it)) },
                        enabled = !readOnly,
                        label = { Text("Medicament / Material (e.g. Formocresol, MTA)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.notes,
                        onValueChange = { onDetailsChange(details.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Clinical Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.PulpectomyDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Pulpectomy Details",
                    badgeText = procedureType.name,
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.material,
                        onValueChange = { onDetailsChange(details.copy(material = it)) },
                        enabled = !readOnly,
                        label = { Text("Root Filling Material (e.g. ZOE, Vitapex)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.notes,
                        onValueChange = { onDetailsChange(details.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Clinical Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.VitalPulpDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 1,
                    title = "Vital Pulp Therapy Details",
                    badgeText = procedureType.name,
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.material,
                        onValueChange = { onDetailsChange(details.copy(material = it)) },
                        enabled = !readOnly,
                        label = { Text("VPT Material (e.g. Biodentine, MTA)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.notes,
                        onValueChange = { onDetailsChange(details.copy(notes = it)) },
                        enabled = !readOnly,
                        label = { Text("Clinical Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            else -> {}
        }
    }
}
