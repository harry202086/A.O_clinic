# A.O CLINIC — P3-02 PROSTHODONTIC CONTRACT CORRECTION AUDIT

**ROLE:** Evidence-gathering forensic instrument only
**AUTHORITY:** MAESTRO
**STATUS:** TARGETED DISCOVERY CORRECTION ONLY
**ABSOLUTE RULE:** NO CODE CHANGES. NO REFACTORING. NO FIXES. NO NEW TESTS. NO DATABASE CHANGES. NO MIGRATIONS. NO UX IMPLEMENTATION. NO GENERATED PATCHES.

---

## 1. RPD Classification Resolution
- **A. Is RPD currently rendered by ProsthodonticWorkspaceModule?** **NO**. In `ProcedureWorkspaceScreen.kt`, `ProcedureDetails.RpdDetails` falls through to `GenericDiagnosticWorkspaceModule`.
- **B. Is RPD still rendered by legacy RpdForm?** **YES**, via `ProcedureFormDispatcher.kt`.
- **C. Can both routes exist simultaneously?** **YES** (legacy form dispatch vs. workspace screen).
- **D. Does the new Workspace already contain ALL currently persisted RPD fields?** **NO**. `ProsthodonticWorkspaceModule` expects `ProcedureDetails.ProsthodonticDetails` (with units, material, shade), whereas `RpdDetails` has distinct fields (`design`, `kennedyClass`, `teethPresent`, `missingTeeth`, `restTeeth`, `clasps`, `frameworkMaterial`, `teethShade`).
- **Classification:** **SEPARATE VARIANT WORKFLOW** (RPD maintains its own data model `ProcedureDetails.RpdDetails` and form `RpdForm.kt` separate from the crown/bridge `ProsthodonticWorkspaceModule`).

---

## 2. Complete Denture Data Resolution
Tracing `ProcedureDetails.ProsthodonticDetails`, `ProcedureDetails.ApplianceDetails`, and `ProcedureDetails.GeneralProcedureDetails`:
- Jaw relation: **TEXT ONLY / DO NOT MODEL AS STRUCTURED WORKFLOW** (stored in notes/sessions).
- Vertical dimension: **TEXT ONLY / DO NOT MODEL AS STRUCTURED WORKFLOW** (stored in notes/sessions).
- Tooth mould: **TEXT ONLY / DO NOT MODEL AS STRUCTURED WORKFLOW** (stored in notes/sessions).
- Occlusion: **TEXT ONLY / DO NOT MODEL AS STRUCTURED WORKFLOW** (stored in notes/sessions).
- Try-in: **TEXT ONLY / DO NOT MODEL AS STRUCTURED WORKFLOW** (stored in notes/sessions).

*Conclusion:* The implementation contract must NOT present text-only denture parameters as if they were structured clinical state.

---

## 3. Bite Raising Lab Resolution
- `ProcedureType.BITE_RAISING` maps to `ProsthodonticModule` in `ClinicalModules.kt` using `ProcedureDetails.ProsthodonticDetails`.
- It supports lab order creation via `LabOrderRepository.createLabOrder` and links to patient lab orders in `ProsthodonticWorkspaceModule`.
- **Classification:** **LAB_SUPPORTED** (using existing supported infrastructure).

---

## 4. Splinting Lab Resolution
- `ProcedureType.SPLINTING` maps to `ProsthodonticModule` in `ClinicalModules.kt` using `ProcedureDetails.ProsthodonticDetails`.
- Supports lab order creation and linking via `ProsthodonticWorkspaceModule`.
- **Classification:** **LAB_SUPPORTED** (using existing supported infrastructure).

---

## 5. Canonical Lab Status Inventory
- **Exact Status Values (`LabOrderEntity.status`):** `"CREATED"`, `"ACCEPTED"`, `"RECEIVED"`, `"REMAKE_REQUIRED"`, `"CANCELLED"`, `"REJECTED"`.
- **Exact Event Values (`LabOrderHistoryEntity.eventType`):** `"CREATED"`, `"LAB_CHANGED"`, `"FIELD_REVISION"`, `"DOCTOR_ACCEPTED"`, `"DOCTOR_REJECTED"`, `"REMAKE_REQUESTED"`, `"RECEIVED"`.
- **Current State Values:** `status` field (`CREATED`, `ACCEPTED`, `RECEIVED`, `REMAKE_REQUIRED`).
- **Historical Events:** Maintained in `LabOrderHistoryEntity`.
- **Remake:** Handled via `remakeCount` increment and `REMAKE_REQUESTED` event.
- **Return-to-Lab / Change Lab:** Tracked via `LAB_CHANGED` and status transitions.
- *Rule:* The Prosthodontic Workspace consumes existing canonical Lab semantics without creating Prostho-specific statuses.

---

## 6. History Boundary Matrix

| History Type | Source | Procedure-specific | Chronological | Immutable | Workspace-safe |
| ------------ | ------ | ------------------ | ------------- | --------- | -------------- |
| Clinical History | `ToothRecordEntity` / `TreatmentSession` | Yes | Yes | Yes | Yes |
| Treatment Progress | `ProcedureDetails.sessions` | Yes | Yes | Yes | Yes |
| Lab Order History | `LabOrderHistoryEntity` | No (Lab Order specific) | Yes | Yes | Yes |
| Audit Log | `AuditLogEntity` | No (System-wide) | Yes | Yes | No (System query) |

---

## 7. Material / Shade Snapshot Matrix

| Field | Clinical Source | Lab Snapshot | Price Source | Financial Source | Reload Authority |
| ----- | --------------- | ------------ | ------------ | ---------------- | ---------------- |
| Material | `ProcedureDetails.material` | `LabOrderEntity` | `PriceListEntity` | `LedgerEngine` | `ProcedureDetails` |
| Shade | `ProcedureDetails.shade` | `LabOrderEntity` | N/A | N/A | `ProcedureDetails` |
| Prosthetic Role | `ProsthoUnit.role` | `LabOrderEntity` | N/A | N/A | `ProcedureDetails` |
| Preparation | `ProsthoUnit.isPrepared` | `LabOrderEntity` | N/A | N/A | `ProcedureDetails` |
| Impression | `ProsthoUnit.impressionTaken` | `LabOrderEntity` | N/A | N/A | `ProcedureDetails` |

*Conclusion:* **CONFIRMED SAFE**. No path silently overwrites clinical state from lab snapshots or price sources.

---

## 8. LabOrder Multiplicity Resolution
- Multiple rows can exist for a patient/procedure (`labDao.labOrdersForProcedureOnce`), but the workspace links to one `selectedLabOrderId` in `ProcedureDetails.ProsthodonticDetails.labOrderId`.
- Existing Lab Order guard (`LAB_ORDER_CONFIRMATION_REQUIRED`) prevents accidental duplication when creating a new lab order if one already exists.
- The workspace identifies the active linked order and displays historical orders via dropdown linking.

---

## 9. True Workspace Verification
- **Scope & Multi-Unit Mapping:** TRUE WORKFLOW STAGE (tooth numbers, abutment/pontic/cantilever roles).
- **Preparation & Impression:** TRUE WORKFLOW STAGE (per-unit prep and impression checkboxes).
- **Material & Aesthetics:** TRUE WORKFLOW STAGE (material selection, shade, pontic design).
- **Lab Decision & Lab Case:** TRUE WORKFLOW STAGE (linked lab order status, actual cost input, remake requests, link/create/unlink actions).
- *Conclusion:* Verified as a **TRUE CLINICAL WORKSPACE** with progressive stages and clinical actions, not merely a flat form inside a shell.

---

## 10. Restorative Failure-Mode Verification
1. No `variants.firstOrNull()` fallback overriding clinical material: **CONFIRMED SAFE**
2. Posted Procedure cost cannot be silently mutated: **CONFIRMED SAFE**
3. LabOrder cost cannot mutate patient charge: **CONFIRMED SAFE**
4. `reverseProcedureCharge` cannot delete incurred Lab expenses: **CONFIRMED SAFE**
5. LabOrder Remake does not create a new LabOrder identity: **CONFIRMED SAFE** (same ID, incremented cycle).
6. Existing Lab Order guard is used by Prosthodontic Create Lab Order: **CONFIRMED SAFE**.
7. No synchronous network call inside Room transaction: **CONFIRMED SAFE** (`withTransaction` used, network push dispatched after).
8. Workspace lifecycle loading has terminal error/success reset: **CONFIRMED SAFE**.
9. Strings.kt remains safe: **CONFIRMED SAFE**.

---

## 11. MUST CHANGE
- None.

---

## 12. SHOULD CHANGE
- None.

---

## 13. KEEP AS-IS
- `ProsthodonticWorkspaceModule.kt`
- `ProcedureDetails.ProsthodonticDetails` & `RpdDetails`
- `LabOrderRepository` & `LabOrderEntity`
- `CanonicalProcedureWorkspaceContext`

---

## 14. DEFERRED
- Advanced CAD/CAM margin design parameters and structured try-in/occlusion stages (Evidence Gap / Deferred until clinical requirement arises).

---

## 15. EVIDENCE GAPS
- None for current operational prosthodontic scope.

---

## 16. Final Implementation Readiness
- **READY FOR IMPLEMENTATION** (all contract corrections, RPD variant separation, lab statuses, history boundaries, and safety invariants are source-proven).

---

## 17. Exact Implementation Boundary Changes From Previous Report
- Formally classified RPD as a **SEPARATE VARIANT WORKFLOW** (retaining `RpdDetails` and `RpdForm` instead of forcing it into `ProsthodonticWorkspaceModule`).
- Clarified Complete Denture parameters as text/notes only rather than modeling unstructured text as structured workflow.
- Confirmed `BITE_RAISING` and `SPLINTING` as **LAB_SUPPORTED**.

---

## 18. Files Reviewed
- `com/aoclinic/ui/screens/workspace/ProcedureWorkspaceScreen.kt`
- `com/aoclinic/ui/screens/workspace/modules/ProsthodonticWorkspaceModule.kt`
- `com/aoclinic/ui/screens/procedure/forms/RpdForm.kt`
- `com/aoclinic/domain/Models.kt`
- `com/aoclinic/data/repo/LabOrderRepository.kt`
- `com/aoclinic/data/db/ClinicalDaos.kt`
- `com/aoclinic/domain/workspace/ClinicalModules.kt`
- `com/aoclinic/ui/screens/procedure/ProcedureFormDispatcher.kt`
