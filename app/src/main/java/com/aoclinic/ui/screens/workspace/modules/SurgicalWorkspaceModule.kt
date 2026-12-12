package com.aoclinic.ui.screens.workspace.modules

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aoclinic.domain.ProcedureDetails
import com.aoclinic.domain.ProcedureType
import com.aoclinic.ui.screens.workspace.components.WorkflowAccordionCard
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun SurgicalWorkspaceModule(
    details: ProcedureDetails,
    procedureType: ProcedureType,
    readOnly: Boolean,
    onDetailsChange: (ProcedureDetails) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // STAGE 1: Surgical Site & Anesthesia
        WorkflowAccordionCard(
            stageNumber = 1,
            title = "Surgical Site & Anesthesia",
            badgeText = procedureType.name,
            defaultExpanded = true
        ) {
            Text(
                text = "Local Anesthesia administered. Verify medical alerts prior to procedure.",
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppColors.current.textMuted
            )
        }

        // STAGE 2: Family-Specific Structured Section
        when (details) {
            is ProcedureDetails.ImpactedSurgeryDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Impacted Surgery Parameters",
                    badgeText = "Structured",
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.surgicalApproach,
                        onValueChange = { onDetailsChange(details.copy(surgicalApproach = it)) },
                        enabled = !readOnly,
                        label = { Text("Surgical Approach / Flap Design") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.complications,
                        onValueChange = { onDetailsChange(details.copy(complications = it)) },
                        enabled = !readOnly,
                        label = { Text("Complications") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.AbscessDrainageDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Drainage Parameters",
                    badgeText = "Structured",
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.drainageSite,
                        onValueChange = { onDetailsChange(details.copy(drainageSite = it)) },
                        enabled = !readOnly,
                        label = { Text("Drainage Site / Incision") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.BoneGraftDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Bone Graft Parameters",
                    badgeText = "Structured",
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.graftMaterial,
                        onValueChange = { onDetailsChange(details.copy(graftMaterial = it)) },
                        enabled = !readOnly,
                        label = { Text("Graft Material / Type") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.graftSource,
                        onValueChange = { onDetailsChange(details.copy(graftSource = it)) },
                        enabled = !readOnly,
                        label = { Text("Graft Source / Donor Site") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.SinusLiftDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Sinus Lift Parameters",
                    badgeText = "Structured",
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.approach,
                        onValueChange = { onDetailsChange(details.copy(approach = it)) },
                        enabled = !readOnly,
                        label = { Text("Approach (e.g. Crestal / Lateral)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.graftMaterial,
                        onValueChange = { onDetailsChange(details.copy(graftMaterial = it)) },
                        enabled = !readOnly,
                        label = { Text("Graft Material") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.ImplantPlacementDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Implant Placement Parameters",
                    badgeText = "Structured",
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.implantSystem,
                        onValueChange = { onDetailsChange(details.copy(implantSystem = it)) },
                        enabled = !readOnly,
                        label = { Text("Implant System / Manufacturer") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = details.diameterMm,
                            onValueChange = { onDetailsChange(details.copy(diameterMm = it)) },
                            enabled = !readOnly,
                            label = { Text("Diameter (mm)") },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = details.lengthMm,
                            onValueChange = { onDetailsChange(details.copy(lengthMm = it)) },
                            enabled = !readOnly,
                            label = { Text("Length (mm)") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = details.insertionTorqueNcm,
                        onValueChange = { onDetailsChange(details.copy(insertionTorqueNcm = it)) },
                        enabled = !readOnly,
                        label = { Text("Insertion Torque (Ncm)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.implantReference,
                        onValueChange = { onDetailsChange(details.copy(implantReference = it)) },
                        enabled = !readOnly,
                        label = { Text("Implant Reference / Serial Number") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.ImplantRestorationDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Implant Restoration Parameters",
                    badgeText = "Structured",
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.implantReferenceRef,
                        onValueChange = { onDetailsChange(details.copy(implantReferenceRef = it)) },
                        enabled = !readOnly,
                        label = { Text("Linked Implant Reference") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.restorationType,
                        onValueChange = { onDetailsChange(details.copy(restorationType = it)) },
                        enabled = !readOnly,
                        label = { Text("Restoration Type (e.g. Crown / Bridge)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            is ProcedureDetails.JawFractureFixDetails -> {
                WorkflowAccordionCard(
                    stageNumber = 2,
                    title = "Jaw Fracture Fix Parameters",
                    badgeText = "Structured",
                    defaultExpanded = true
                ) {
                    OutlinedTextField(
                        value = details.fractureSite,
                        onValueChange = { onDetailsChange(details.copy(fractureSite = it)) },
                        enabled = !readOnly,
                        label = { Text("Fracture Site / Characteristics") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = details.fixationMethod,
                        onValueChange = { onDetailsChange(details.copy(fixationMethod = it)) },
                        enabled = !readOnly,
                        label = { Text("Fixation Method / Hardware") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            else -> {}
        }

        // STAGE 3: Surgical Technique & Operation Notes
        val currentNotes = when (details) {
            is ProcedureDetails.ExtractionDetails -> details.notes
            is ProcedureDetails.ImpactedSurgeryDetails -> details.notes
            is ProcedureDetails.AbscessDrainageDetails -> details.notes
            is ProcedureDetails.BoneGraftDetails -> details.notes
            is ProcedureDetails.SinusLiftDetails -> details.notes
            is ProcedureDetails.ImplantPlacementDetails -> details.notes
            is ProcedureDetails.ImplantRestorationDetails -> details.notes
            is ProcedureDetails.JawFractureFixDetails -> details.notes
            else -> ""
        }
        val notesBadge = if (currentNotes.isNotBlank()) "Notes Recorded" else "Pending"

        WorkflowAccordionCard(
            stageNumber = 3,
            title = "Surgical Technique & Operation Notes",
            badgeText = notesBadge,
            defaultExpanded = true
        ) {
            OutlinedTextField(
                value = currentNotes,
                onValueChange = { newNotes ->
                    val updated = when (details) {
                        is ProcedureDetails.ExtractionDetails -> details.copy(notes = newNotes)
                        is ProcedureDetails.ImpactedSurgeryDetails -> details.copy(notes = newNotes)
                        is ProcedureDetails.AbscessDrainageDetails -> details.copy(notes = newNotes)
                        is ProcedureDetails.BoneGraftDetails -> details.copy(notes = newNotes)
                        is ProcedureDetails.SinusLiftDetails -> details.copy(notes = newNotes)
                        is ProcedureDetails.ImplantPlacementDetails -> details.copy(notes = newNotes)
                        is ProcedureDetails.ImplantRestorationDetails -> details.copy(notes = newNotes)
                        is ProcedureDetails.JawFractureFixDetails -> details.copy(notes = newNotes)
                        else -> details
                    }
                    onDetailsChange(updated)
                },
                enabled = !readOnly,
                label = { Text("Surgical Operation & Technique Notes") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // STAGE 4: Post-Op & Media Attachment
        WorkflowAccordionCard(
            stageNumber = 4,
            title = "Post-Op & Media Attachment",
            badgeText = "Optional",
            defaultExpanded = false
        ) {
            Text(
                text = "Pre-op and Post-op X-rays are optional and can be attached in the Media tab.",
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppColors.current.textMuted
            )
        }
    }
}
