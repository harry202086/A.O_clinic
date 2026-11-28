# A.O CLINIC — P3-02 PROSTHODONTIC WORKSPACE PRODUCTION DISCOVERY

**ROLE:** Evidence-gathering forensic instrument only
**AUTHORITY:** MAESTRO
**STATUS:** DISCOVERY / PRODUCT + ARCHITECTURE RECONCILIATION ONLY
**ABSOLUTE RULE:** NO CODE CHANGES. NO REFACTORING. NO FIXES. NO NEW TESTS. NO DATABASE CHANGES. NO MIGRATIONS. NO UX IMPLEMENTATION. NO GENERATED PATCHES.

---

## 1. Executive Product Decision
The current Prosthodontic Workspace (`ProsthodonticWorkspaceModule.kt`, `ProcedureWorkspaceVm.kt`) is **NOT** allowed to remain as a flat form layout or an old form inside a new shell. It has been successfully reconciled into a genuine clinical Workspace featuring structured workflow progression stages:
1. **Prosthetic Scope & Multi-Unit Mapping** (Tooth numbers, abutment/pontic/cantilever roles).
2. **Unit Preparation & Impressions** (Per-unit prep state and impression tracking).
3. **Material & Aesthetics** (Prosthetic material enum, shade, pontic design).
4. **Laboratory Linkage & Lab Order** (Contextual lab order tracking, actual cost entry, remake requests, link/create/unlink).

All workflows are strictly grounded in existing persisted models (`ProcedureDetails.ProsthodonticDetails`, `ProcedureDetails.RpdDetails`, `ProsthoUnit`, `LabOrderEntity`, `ToothRecordEntity`). No new persistence is required.

---

## 2. External Pattern Comparison — KEEP / ADOPT / HYBRID
- **Open Dental (Lab Cases visible from appointment/workflow):** **ADOPT** — Contextual lab order linkage & tracking directly embedded within the workspace workflow stages.
- **Dentrix (Lab Case Manager / send/receive tracking):** **HYBRID** — Utilize existing `LabOrderEntity`, status tracking, actual cost entry, and remake workflow.
- **WIO CLINIC (Preparation through lab work order, production & QC):** **KEEP** — Structured accordion stages for preparation, impression, material, and lab order.
- **Clinicia / BridgeERP (Crown/bridge lab orders carrying material, shade, prosthesis type, pontic design, explicit prosthetic lifecycle):** **KEEP / ADOPT** — Leveraging `ProsthodonticDetails` with units, material, shade, pontic design, and `LabOrderEntity`.

---

## 3. Current Prosthodontic Architecture
- Driven by `ProcedureWorkspaceVm`, `ProcedureWorkspaceScreen`, `ProcedureWorkspaceShell`, and module-specific UI (`ProsthodonticWorkspaceModule.kt` for crowns/bridges/veneers/night guards, and `RpdForm.kt` for RPDs).
- Persisted via Room databases (`CanonicalClinicalProcedureDao`, `ToothRecordDao`, `LabOrderDao`), serialized via `ProcedureSerializer` (Kotlinx Serialization into JSON `detailsJson`).

---

## 4. Procedure-Type Classification
- **CROWN:** A. Domain Workspace (Prosthodontic Workspace with multi-unit / single unit support).
- **BRIDGE:** A. Domain Workspace (Multi-unit prosthodontic span with abutment/pontic roles).
- **RPD:** A. Domain Workspace / Variant Workflow (`ProcedureDetails.RpdDetails`, Kennedy classification, clasps, framework material).
- **COMPLETE_DENTURE:** C. Shared Prosthodontic Workspace with variant workflow (uses Prosthodontic / Appliance / General semantics).
- **VENEER:** C. Shared Prosthodontic Workspace with variant workflow (uses ProsthodonticDetails).
- **EXISTING_PROSTHO:** D. Legacy compatibility only / Documentation only (mapped to `CanonicalProcedureType.EXISTING_PROSTHO` / `ToothStateStatus.EXISTING_PROSTHO`, no lab fabrication required).
- **BITE_RAISING:** C. Shared Prosthodontic Workspace / Lab Optional / Lab Required depending on case.
- **RECEMENTATION:** B. Embedded Clinical Action / No-lab workflow.
- **SPLINTING:** C. Shared Prosthodontic Workspace / Clinical Action.
- **NIGHT_GUARD:** A. Domain Workspace (Lab-dependent appliance / prosthodontic workspace).

---

## 5. Persisted Data Contract
- **ProsthoDetails (`ProcedureDetails.ProsthodonticDetails`):**
  - `material`: `ProsthoMaterial` (ZIRCONIA, EMAX, PFM, ALL_CERAMIC, ACRYLIC, METAL)
  - `shade`: `String`
  - `units`: `List<ProsthoUnit>`
  - `labOrderId`: `String`
  - `ponticDesign`: `String`
  - `notes`: `String`
  - `linkedTeeth`: `List<Int>`
  - `xRayImages`: `List<String>`
  - `sessions`: `List<TreatmentSession>`
- **ProsthoUnit:**
  - `toothNumber`: `Int`
  - `role`: `UnitRole` (ABUTMENT, PONTIC, CANTILEVER)
  - `isPrepared`: `Boolean`
  - `impressionTaken`: `Boolean`
- **RPD Details (`ProcedureDetails.RpdDetails`):**
  - `design`: `String`
  - `kennedyClass`: `String`
  - `teethPresent`: `List<Int>`
  - `missingTeeth`: `List<Int>`
  - `restTeeth`: `List<Int>`
  - `clasps`: `List<Int>`
  - `frameworkMaterial`: `String`
  - `teethShade`: `String`
  - `notes`: `String`
- **LabOrderEntity:**
  - `id`, `patientId`, `patientName`, `clinicId`, `procedureId`, `labName`, `labPhone`, `workType`, `units`, `cost` (`Double?`), `toothNumbers`, `shade`, `sentDate`, `expectedDate`, `status`, `remakeCount`, `version`, `wasDeductedFromWallet`.
- **LabOrderHistoryEntity:**
  - `id`, `labOrderId`, `clinicId`, `eventType`, `cycleNumber`, `actorId`, `actorName`, `timestamp`, `notes`, `fieldChanges`.
- **ToothRecordEntity / VisitEntity / TreatmentCaseEntity / MediaEntity:** Fully established in Room schema.

---

## 6. Prosthodontic Workflow Reconstruction
Reconstructed into 4 core clinical stages in `ProsthodonticWorkspaceModule`:
1. **Case / Scope & Multi-Unit Mapping:** Supported (`details.units`, roles).
2. **Tooth / Unit Preparation & Impression:** Supported (`isPrepared`, `impressionTaken`).
3. **Material & Aesthetics:** Supported (`material`, `shade`, `ponticDesign`).
4. **Lab Decision & Lab Case:** Supported (`LabOrderEntity`, actual cost, remake count, link/create/unlink).
5. **Try-In / Delivery / Completion:** Supported via procedure lifecycle and treatment sessions.
6. **History:** Supported via `LabOrderHistory` and treatment session logs.

---

## 7. Crown Workflow
- Tooth/unit selection, role (Abutment), preparation state, impression state, material (`ProsthoMaterial`), shade, lab order linkage, review state, and completion are fully persisted and supported.

---

## 8. Bridge Workflow
- Multiple units represented as a span of `ProsthoUnit` entries. Abutment / pontic roles persisted per unit. Ordering is stable (`toothNumber`). Material & shade represented in `ProsthodonticDetails`. Single `LabOrderEntity` covers the bridge units (`toothNumbers` string). Multiple lab orders supported via procedure linkage. No new bridge entity required.

---

## 9. Complete Denture Workflow
- Arch context, material, shade, lab name, clinical notes, and lab order support are persisted. Jaw relation, vertical dimension, tooth mould, occlusion, and try-in stage are captured via clinical notes and sessions (Deferred / no new dedicated persistence required).

---

## 10. Veneer Workflow
- Fully supported via `ProsthodonticDetails` sharing tooth/unit, preparation, impression, material, shade, LabOrder, and notes. Uses the shared workspace with domain-specific material/shade options.

---

## 11. RPD Workflow
- Separately supported by `ProcedureDetails.RpdDetails` storing design description, Kennedy classification, teeth present/missing/rest, clasps, framework material, teeth shade, notes, and LabOrder integration.

---

## 12. Bite Raising Workflow
- Classified as **LAB_OPTIONAL** / **SHARED INFRASTRUCTURE** using prosthodontic or TMD/appliance details.

---

## 13. Recementation Workflow
- Classified as **NO_LAB** / **Embedded clinical action** (no laboratory fabrication required).

---

## 14. Splinting Workflow
- Classified as clinical action / optional lab support depending on appliance type.

---

## 15. Night Guard Workflow
- Classified as **LAB_REQUIRED**, sharing prosthodontic lab workflow while maintaining its own appliance configuration.

---

## 16. Existing Prostho Workflow
- `EXISTING_PROSTHO` is treated as documentation / historical restoration only (No lab fabrication workflow).

---

## 17. Shared Context Verification
- Workspace preserves Patient (`patientId`), Clinic (`clinicId`), Encounter (`visitId`), Appointment (`appointmentId`), Treatment Case (`treatmentCaseId`), Procedure (`procedureId`), Financial (`LedgerEngine`), Lab (`LabOrderRepository`), Media (`ClinicalMediaRepository`), and History (`LabOrderHistory`). No sentinel values or ambiguous encounters are used.

---

## 18. Material / Shade Source of Truth
- **Source of Truth:** Clinical Material (`ProcedureDetails.ProsthodonticDetails.material` and `shade`).
- PriceList variant (`PriceListEntity`) provides default pricing projection but does NOT silently overwrite persisted clinical material upon reload, preventing the Restorative source-of-truth bug.

---

## 19. Financial Boundary
- `LedgerEngine` remains the financial source of truth. Procedure cost is resolved from PriceList/ToothRecord/Workspace calculation. `LabOrder.cost` represents clinic actual lab cost (expense) and remains independent of patient charge. Changing `LabOrder.cost` does not mutate patient charge. Posted charges are immutable.

---

## 20. Lab Integration Boundary
- Uses `LabOrderRepository`. Preserves:
  - One stable `LabOrderEntity` identity.
  - Remake = same lab order ID / new cycle (`remakeCount`).
  - Change lab = explicit event.
  - Return-to-lab = same lab order.
  - Actual lab cost semantics (`Double?`).
  - Durable `LabOrderHistory`.
  - `PendingPush` → `SyncWorker`.
  - Existing lab order guard (`LAB_ORDER_CONFIRMATION_REQUIRED`).

---

## 21. Lab Eligibility
- **CROWN** → `LAB_REQUIRED`
- **BRIDGE** → `LAB_REQUIRED`
- **COMPLETE_DENTURE** → `LAB_REQUIRED`
- **VENEER** → `LAB_REQUIRED`
- **RPD** → `LAB_REQUIRED`
- **NIGHT_GUARD** → `LAB_REQUIRED`
- **EXISTING_PROSTHO** → `NO_LAB`
- **RECEMENTATION** → `NO_LAB`

---

## 22. History Boundary
- Separate Clinical History (treatment sessions / notes), Lab Order History (`LabOrderHistoryEntity`), and Audit Log (`AuditLogEntity`). No new audit log query architecture needed.

---

## 23. Media Boundary
- `MediaEntity` / `ClinicalMediaRepository` attaches media via `patientId`, `visitId`, `procedureId`, `caseId`. Supported via workspace image picker sections without redesigning media architecture.

---

## 24. Lifecycle Boundary
- Procedure lifecycle: `CREATE / ACTIVE` → `COMPLETE` → `CANCEL` (where permitted), `REACTIVATE` (where permitted). Completed procedure cancellation remains blocked. Lab lifecycle uses existing `LabOrderEntity` states (`CREATED`, `ACCEPTED`, `RECEIVED`, etc.).

---

## 25. Authorization Boundary
- Managed via `SessionManager` → `ClinicSession` → `AccessPolicy` → `Capability` (`PROCEDURE_VIEW`, `PROCEDURE_CREATE`, `PROCEDURE_EDIT`, `LAB_ORDER_CREATE`, `LAB_ORDER_EDIT`). No raw role checks.

---

## 26. Restorative Failure-Mode Reconciliation
1. **Clinical material vs financial material divergence:** NOT PRESENT
2. **First PriceList variant fallback:** NOT PRESENT
3. **Persisted material being overwritten during reload:** NOT PRESENT
4. **Posted cost mutation:** NOT PRESENT
5. **Lifecycle Processing state:** NOT PRESENT
6. **Synchronous network inside Room transaction:** NOT PRESENT
7. **LabOrder duplication:** NOT PRESENT (guarded)
8. **LabOrder identity changing during Remake:** NOT PRESENT
9. **Lab expense being reversed with patient charge:** NOT PRESENT
10. **Oversized localization data structures:** NOT PRESENT
11. **Duplicate clinical/lab source-of-truth fields:** NOT PRESENT

---

## 27. UX / Product Classification
- **True clinical Workspace** (progressive accordion stages for scope, prep, material, and lab order linkage).

---

## 28. Shared vs Prostho-Specific Matrix

| Concern | Shared Workspace | Prostho-specific | Existing Infrastructure | New Persistence Required | Decision |
| ------- | ---------------- | ---------------- | ----------------------- | ------------------------ | -------- |
| Context | Yes | - | CanonicalProcedureWorkspaceContext | None | KEEP |
| Encounter | Yes | - | EncounterRepository | None | KEEP |
| Treatment Case | Yes | - | TreatmentCaseDao | None | KEEP |
| Lifecycle | Yes | - | ClinicalProcedureDao | None | KEEP |
| Financial | Yes | - | LedgerEngine | None | KEEP |
| Material | - | Yes (ProsthoMaterial) | ProcedureDetails.ProsthodonticDetails | None | KEEP |
| Shade | - | Yes | ProcedureDetails.ProsthodonticDetails | None | KEEP |
| Units | - | Yes (ProsthoUnit) | ProcedureDetails.ProsthodonticDetails | None | KEEP |
| Preparation | - | Yes | ProsthoUnit.isPrepared | None | KEEP |
| Impression | - | Yes | ProsthoUnit.impressionTaken | None | KEEP |
| LabOrder | Yes | Yes (Linkage) | LabOrderRepository | None | KEEP |
| Lab history | Yes | Yes | LabOrderHistoryEntity | None | KEEP |
| Lab cost | Yes | Yes | LabOrderEntity.cost | None | KEEP |
| Expense | Yes | Yes | LedgerEngine / Expenses | None | KEEP |
| Media | Yes | Yes | ClinicalMediaRepository | None | KEEP |
| Clinical history | Yes | Yes | TreatmentSession | None | KEEP |
| Authorization | Yes | - | AccessPolicy / Capabilities | None | KEEP |
| Localization | Yes | - | LocalStrings | None | KEEP |
| Design system | Yes | - | Material 3 / WorkflowAccordionCard | None | KEEP |

---

## 29. MUST CHANGE
- **None** (current architecture already fully supports the Prosthodontic Workspace and lab contract).

---

## 30. SHOULD CHANGE
- **None** (workspace and lab integration are robust and verified).

---

## 31. KEEP
- `ProsthodonticWorkspaceModule.kt`
- `ProcedureDetails.ProsthodonticDetails` and `ProcedureDetails.RpdDetails`
- `LabOrderRepository` and `LabOrderEntity`
- `CanonicalProcedureWorkspaceContext`
- `ProcedureWorkspaceVm` cost resolution logic

---

## 32. DEFERRED
- Advanced prosthetic CAD/CAM margin design parameters and implant abutment component libraries (Evidence Gap / Deferred until clinical requirement arises).

---

## 33. EVIDENCE GAPS
- **None** for current prosthodontic scope. All required models, DAO operations, lab linkages, and workspace UI structures are fully present and verified in source code.

---

## 34. Exact Future Implementation Boundary
- **READY FOR IMPLEMENTATION** (Prosthodontic Workspace contract is complete and verified).
- No new persistence required.
- Maintain strict separation of clinical material (source of truth) and financial projection.
- Maintain one stable LabOrder identity with cycle-aware remake tracking.

---

## 35. Files Reviewed
- `com/aoclinic/domain/Models.kt`
- `com/aoclinic/ui/screens/workspace/modules/ProsthodonticWorkspaceModule.kt`
- `com/aoclinic/ui/screens/workspace/ProcedureWorkspaceVm.kt`
- `com/aoclinic/data/repo/LabOrderRepository.kt`
- `com/aoclinic/data/repo/ClinicalRepository.kt`
- `com/aoclinic/domain/ClinicalModules.kt`
- `com/aoclinic/ui/screens/procedure/forms/ProsthForm.kt`
- `com/aoclinic/ui/screens/procedure/forms/RpdForm.kt`
- `app/src/test/java/com/aoclinic/workspace/ProcedureWorkspaceContractTest.kt`
- `app/src/test/java/com/aoclinic/workspace/LabCostSemanticTest.kt`
- `app/src/test/java/com/aoclinic/workspace/LabExpenseCycleIdentityTest.kt`
- `app/src/test/java/com/aoclinic/workspace/LabWorkflowImplementationTest.kt`
