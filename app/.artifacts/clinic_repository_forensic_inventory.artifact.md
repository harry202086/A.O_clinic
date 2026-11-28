# A.O Clinic Architecture — Phase 1 / Step 6: ClinicRepository Forensic Inventory

This document provides a comprehensive forensic inventory and analysis of `ClinicRepository` (`ClinicRepository.kt`) following the decoupling of major ViewModels (such as `ProcedureVm` and `PatientProfileVm`) in Steps 1–5.

---

## A. ClinicRepository Overview
- **File Path:** `D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/repo/ClinicRepository.kt`
- **Size:** ~17.7 KB (~540 lines)
- **Role in Legacy Architecture:** `ClinicRepository` acted as a "God Facade" / service locator container injecting 11 sub-repositories, engines, and managers (`PatientRepository`, `ClinicalRepository`, `AppointmentRepository`, `MemoRepository`, `PriceListRepository`, `ExpenseRepository`, `MaintenanceRepository`, `AuditRepository`, `AuthManager`, `CommunicationManager`, `MediaStoreManager`, `SyncManager`, `ClockProvider`, `AppDatabase`, `LedgerEngine`).
- **Current Status:** Following Steps 1–5, direct ViewModel usage of `ClinicRepository` has been significantly reduced, but it still serves as a legacy pass-through facade for several ViewModels, background workers (`SyncManager`, `SyncWorker`, `AutoBackupWorker`), and base classes (`BaseClinicVm`).

---

## B. Complete Public API Inventory

Every public property and method in `ClinicRepository` is classified into categories:
- **A — REMOVEABLE / THIN FACADE:** Pure delegate to a canonical source without added behavior or business logic.
- **B — EXTRACTABLE:** Contains some specific logic or requires migration to its canonical domain repository/use-case.
- **C — ORCHESTRATION:** Multi-domain workflow, transaction coordination, or composite operations.
- **D — LEGACY / DEAD:** Unused by any production callers.
- **E — UNCERTAIN:** Requires further investigation.

| Member Name | Return Type / Signature | Classification | Underlying Implementation / Delegate |
| :--- | :--- | :--- | :--- |
| `clinicId` | `String` | A | `authManager.userProfile.value?.clinicId ?: ""` |
| `mediaManager()` | `MediaStoreManager` | A | Returns `mediaManager` instance |
| `getCurrentUserUid()` | `String` | A | `syncManager.getCurrentUserUid()` |
| `patientsFlow(clinicId)` | `Flow<List<PatientEntity>>` | A | `patientRepo.patientsFlow(clinicId)` |
| `getAllPatientNamesFlow()` | Flow | A | `patientRepo.getAllNamesFlow()` |
| `searchPatientsFlow(query)` | Flow | A | `patientRepo.searchPatientsFlow(query, clinicId)` |
| `allAppointmentsFlow()` | Flow | A | `appointmentRepo.allAppointmentsFlow()` |
| `upcomingAppointmentsFlow()` | Flow | A | `appointmentRepo.upcomingAppointmentsFlow()` |
| `appointmentsForPatientFlow(patientId)` | Flow | A | `db.appointmentDao().forPatientFlow(patientId)` |
| `allMemosFlow()` / upsert / delete | Flow / Suspend | A | `memoRepo` |
| `priceListFlow(clinicId)` | Flow | A | `db.priceListDao().priceListFlow(clinicId)` |
| `allExpensesFlow()` / upsert / delete | Flow / Suspend | A | `expenseRepo` / `db.expenseDao()` |
| `allToothRecordsFlow(...)` | Flow | A | `clinicalRepo` |
| `allVisitsFlow(...)` | Flow | A | `clinicalRepo` |
| `allLabOrdersFlow(...)` | Flow | A | `clinicalRepo` |
| `allAuditLogsFlow()` | Flow | A | `auditRepo.allAuditLogsFlow()` |
| `getAllPriceListOnce(...)` | Suspend | A | `priceRepo` |
| `getPricesForProcedure(...)` | Suspend | A | `priceRepo` |
| `getDefaultPrice(...)` | Suspend | A | `priceRepo` |
| `getAllPatientsOnce()` / get / flow | Suspend / Flow | A | `patientRepo` |
| `getAllVisitsOnce()` / get / flow | Suspend / Flow | A | `clinicalRepo` |
| `getAllToothRecordsOnce()` / get | Suspend / Flow | A | `clinicalRepo` |
| `getAllMediaOnce()` | Suspend | A | `db.mediaDao().getAllOnce()` |
| `allPatientMediaFlow(...)` | Flow | A | `patientRepo.allMediaForPatientFlow(...)` |
| `mediaForVisitFlow(...)` | Flow | A | `clinicalRepo.visitMediaFlow(...)` |
| `getAllAppointmentsOnce()` / get | Suspend | A | `appointmentRepo` |
| `getAllDrugsOnce()` / LabOrders / Notes | Suspend / Flow | A | `clinicalRepo` / `db.noteTemplateDao()` |
| `getExpenseByIdOnce(...)` etc. | Suspend | A | respective repository |
| `logAction(...)` | Suspend | A | `auditRepo.logAction(...)` |
| `upsertVisit(...)` / delete | Suspend | A | `clinicalRepo` |
| `resolveOrCreateActiveVisit(...)` | Suspend | A | `clinicalRepo.resolveOrCreateActiveVisit(...)` |
| `upsertLabOrder(...)` / delete | Suspend | A | `clinicalRepo` |
| `recordPaymentWithTransaction(...)` | Suspend | A | `ledgerEngine.recordPayment(...)` |
| `recordAndDistributePayment(...)` | Suspend | A | `ledgerEngine.recordPayment(...)` |
| `getLedgerByRecordIdOnce(...)` | Suspend | A | `db.ledgerDao().forRecordOnce(...)` |
| `getToothRecordByVisitToothAndType(...)` | Suspend | A | `clinicalRepo` |
| `adjustPatientWallet(...)` | Suspend | A | `ledgerEngine.recordPayment(...)` / `walletDeposit(...)` |
| `patientLedgerFlow` / `clinicLedgerFlow` / `patientFinanceFlow` | Flow | A | `ledgerEngine` |
| `upsertAppointment(...)` / delete | Suspend | A | `appointmentRepo` |
| `upsertMedia(...)` / delete / photoFile | Suspend / Method | A | `clinicalRepo` / `mediaManager` |
| LocallOnly upserts/deletes | Suspend | A | respective repositories |
| `forcePushAllLocalDataToFirebase` etc. | Suspend | A | `maintenanceRepo` / `priceRepo` |
| `calculateDoctorShare(...)` | Pure function | B | Domain calculation logic |
| `replaceAll(...)` | Suspend | C | `maintenanceRepo.replaceAll(...)` (Bulk DB replacement) |
| Financial summary / stats DAO queries | Flow / Suspend | B | Direct DAO queries against `db.ledgerDao()`, `db.toothRecordDao()`, etc. |
| `recordTransaction(...)` | Suspend | C | Conditional router to `ledgerEngine` methods (`recordPayment`, `chargeForProcedure`, `recordRefund`) |
| `autoReconcilePatient(...)` | Suspend | D | No-op stub |

---

## C. Production Callers
Production callers (`app/src/main`) holding a reference to `ClinicRepository` include:
1. **System Workers / Managers:**
   - `SyncManager`, `SyncWorker`, `AutoBackupWorker`
2. **Base ViewModel:**
   - `BaseClinicVm` (injects `ClinicRepository repo`)
3. **Feature ViewModels:**
   - `AssistantAppointmentsVm`, `AssistantPaymentVm`, `AuditVm`, `ChartVm`, `DailySettlementVm`, `DashboardVm`, `DebtDetailsVm`, `DoctorRevenueVm`, `EditVisitVm`, `ExpensesVm`, `LabVm`, `NewVisitVm`, `PathologyVm`, `PriceListVm`, `ProcedureVm`, `SettingsVm`, `StatisticsVm`, `WalletVm`

---

## D. Thin Facade Candidates (Phase A)
The vast majority of `ClinicRepository` methods (~85%) are thin delegates (`ClinicRepository.foo() → canonicalRepo.foo()`). These are prime candidates for complete removal in future phases once ViewModels are fully decoupled to inject canonical repositories and use-cases directly.

---

## E. Business / Orchestration Methods (Phase C)
- `recordTransaction(...)`: Acts as a transaction router checking `TransactionType` and invoking appropriate `LedgerEngine` methods.
- `replaceAll(...)`: Coordinates bulk data replacement across multiple repositories via `MaintenanceRepository`.
- `recordPaymentWithTransaction(...)` / `adjustPatientWallet(...)`: Thin financial wrappers around `LedgerEngine`.

---

## F. Financial Responsibility Map
- **Canonical Owner:** `LedgerEngine`
- **ClinicRepository Methods:** `recordPaymentWithTransaction`, `recordAndDistributePayment`, `adjustPatientWallet`, `recordTransaction`, `getLedgerByRecordIdOnce`, `patientLedgerFlow`, `clinicLedgerFlow`, `patientFinanceFlow`, `clinicFinanceFlow`, and financial summary/stat DAO queries.
- **Status:** Financial writes already route through `LedgerEngine`. `ClinicRepository` only provides thin pass-through delegates.

---

## G. Clinical Responsibility Map
- **Canonical Owner:** `ClinicalRepository`
- **ClinicRepository Methods:** `allToothRecordsFlow`, `allVisitsFlow`, `allLabOrdersFlow`, `getVisitById`, `upsertVisit`, `deleteVisit`, `resolveOrCreateActiveVisit`, `upsertToothRecord`, `deleteToothRecord`, etc.
- **Status:** Fully owned by `ClinicalRepository`.

---

## H. Patient Responsibility Map
- **Canonical Owner:** `PatientRepository`
- **ClinicRepository Methods:** `patientsFlow`, `getAllNamesFlow`, `searchPatientsFlow`, `patientFlow`, `familyMembersFlow`, `getAllPatientsOnce`, `getPatientOnce`, `upsertPatient`, `deletePatient`.
- **Status:** Fully owned by `PatientRepository`.

---

## I. Appointment Responsibility Map
- **Canonical Owner:** `AppointmentRepository` (`AppointmentRepositoryImpl`)
- **ClinicRepository Methods:** `allAppointmentsFlow`, `upcomingAppointmentsFlow`, `appointmentsForPatientFlow`, `upsertAppointment`, `deleteAppointment`.
- **Status:** Fully owned by `AppointmentRepository`.

---

## J. Session / Tenant Responsibility Map
- **Canonical Owner:** `SessionManager` & `AuthManager`
- **ClinicRepository Methods / Properties:** `clinicId`, `getCurrentUserUid()`, `authManager`.
- **Status:** Delegated to `AuthManager` and `SessionManager`. No business logic resides in `ClinicRepository` for session management.

---

## K. BaseClinicVm Analysis
1. **Why is ClinicRepository still injected into BaseClinicVm?**
   - Historically, all ViewModels extended `BaseClinicVm(repo, authManager)`, which stored `val repo: ClinicRepository`.
2. **Which ViewModels still receive it only due to inheritance?**
   - `AssistantAppointmentsVm`, `AssistantPaymentVm`, `ChartVm`, `DailySettlementVm`, `DoctorRevenueVm`, `ExpensesVm`, `NewVisitVm`, `PriceListVm`, `ProcedureVm`, `SettingsVm`, `StatisticsVm`, etc.
3. **Does BaseClinicVm actually use ClinicRepository?**
   - No. `BaseClinicVm` stores `repo: ClinicRepository` as a property, but never calls any methods on it.
4. **Can this dependency be removed from the Base class later?**
   - Yes. Once all feature ViewModels are decoupled from `ClinicRepository`, `BaseClinicVm` can be refactored to extend `ViewModel()` directly or take only `SessionManager` and `AuthManager`.
5. **What is the minimum safe change required?**
   - Step-by-step ViewModel decoupling (similar to Steps 1–5 for `ProcedureVm` and `PatientProfileVm`), followed by removing `repo` from `BaseClinicVm`.

---

## L. Duplicate / Legacy Paths
- Direct DAO queries in `ClinicRepository` for financial statistics (e.g., `getStatSummary`, `getDoctorShares`, `getSourceBreakdown`, etc.) duplicate capabilities that belong in `LedgerEngine` or dedicated query classes.

---

## M. Target Dependency Graph
```
ViewModel / Worker
    ↓ (injects canonical repo / use case directly)
Canonical Owner (PatientRepository, ClinicalRepository, AppointmentRepository, LedgerEngine, AuditRepository, MediaStoreManager)
    ↓
AppDatabase / Firebase / SyncManager
```

---

## N. Recommended Extraction Order
- **Phase A:** Remove thin facade delegation methods from `ClinicRepository` as feature ViewModels are migrated to inject canonical repositories/use-cases.
- **Phase B:** Extract remaining composite query methods (financial stats) into `LedgerEngine` or dedicated query handlers.
- **Phase C:** Deprecate and remove `ClinicRepository` entirely once all callers are migrated to canonical domain components.
- **Phase D:** Clean up `BaseClinicVm` and remove legacy stub methods.

---

## O. Risks & Uncertainties
- **Broad Ripple Effect:** Because 20+ ViewModels and system workers (`SyncManager`, `SyncWorker`) reference `ClinicRepository`, removing `ClinicRepository` abruptly would cause massive compile errors across the application. Therefore, incremental ViewModel decoupling (Phase 1 Steps 1–5 and beyond) is the correct, safe strategy.
- **No Production Changes Made:** In accordance with Step 6 instructions, zero production code or test files were modified.

---

## Final Verdict
`STEP 6 FORENSIC INVENTORY COMPLETE — NO CODE CHANGED`
