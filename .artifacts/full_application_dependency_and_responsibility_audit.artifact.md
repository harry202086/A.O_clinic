# Full Application Dependency & Responsibility Audit Report
**Project**: A.O Clinic Android Application
**Audit Type**: File-Based Forensic Dependency, Responsibility, and Architecture Map
**Date**: October 2023
**Status**: COMPLETE (Audit Only — Zero Code Modifications Made)

---

## A. Executive Summary

1. **Authentication & Tenant Identity**: `SessionManager` ([system/SessionManager.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/system/SessionManager.kt)) is the single canonical authority for active session authorization and `activeClinicId`.
2. **Financial Authority**: `LedgerEngine` ([data/repo/LedgerEngine.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/repo/LedgerEngine.kt)) is the exclusive authority for all financial charges, payments, discounts, refunds, and wallet transactions. Zero direct writes to `ledger_entries` occur outside `LedgerEngine`.
3. **Local Operational Truth**: Local persistence relies on Room SQLite (`AppDatabase`) with SQLCipher encryption. All business mutations write synchronously to Room within atomic `db.withTransaction` blocks.
4. **Outbox Synchronization**: The Outbox pattern (`PendingPushEntity` in `pending_pushes` table) provides durable offline-first sync. Local mutations write both entity state and `PendingPushEntity` within the same Room transaction.
5. **Background Sync Worker**: `SyncWorker` ([system/SyncWorker.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/system/SyncWorker.kt)) drains `pending_pushes` via WorkManager using `ExistingWorkPolicy.REPLACE` and exponential backoff. Items are deleted from `pending_pushes` ONLY upon confirmed cloud ACK.
6. **Maintenance vs. Normal Sync Separation**: `forcePushAllLocalDataToFirebase()` in `MaintenanceRepositoryImpl` is isolated as a manual/admin maintenance and recovery tool. It has **0 automatic triggers** in `SyncManager`. Normal sync relies strictly on Outbox draining via `SyncWorker`.
7. **Clinical Mutation Canonical Path**: UI ViewModels (`ProcedureVm`, `ChartVm`) execute clinical procedures through `ClinicalRepository.saveProcedureWithFinancialConsequence` and `ClinicalRepository.upsertToothRecord`.
8. **Clinical Inbound Deserialization & Tenant Gate**: Inbound cloud documents for `tooth_records` pass through `ToothRecordFirestoreDto` and `SyncManager.processInboundToothRecordDocument`. Document reference paths (`/clinics/{activeClinicId}/tooth_records/{id}`) and clinical fields (`visitId`, `toothNumber`, `procedureType`, `status`) are strictly validated before touching Room.
9. **Cloud Rejection Protection**: Failed cloud synchronization (`PERMISSION_DENIED` or network timeout) NEVER deletes or corrupts local committed Room data. Outbox-aware `Type.REMOVED` logic ignores remote deletion events while a local write is pending (`isLocalWritePending == true`).
10. **Facade Architecture Debt**: `ClinicRepository` ([data/repo/ClinicRepository.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/repo/ClinicRepository.kt)) serves as a heavy facade injecting 10 sub-repositories. While functional, ViewModels can eventually inject domain repositories directly.
11. **Parallel Support Code**: `ClinicalCommandDispatcher` and `TransactionCoordinator` exist in `data/coordination/` as support/unreferenced components. They do not interfere with runtime execution.
12. **Build and Test Integrity**: The project builds cleanly with `app:assembleDebug` and all security, tenant, and outbox unit tests pass.

---

## B. Canonical Architecture Today

```
[UI Screens / ViewModels]
  (ProcedureVm, ChartVm, PatientProfileVm, PatientsVm, etc.)
       │
       ├───────────────────────────────┐
       ▼                               ▼
[ClinicalRepository]           [PatientRepository / AppointmentRepo]
       │                               │
       ├───────────────────────────────┤
       ▼                               ▼
[LedgerEngine]                  [Room Database (AppDatabase)]
 (Sole Financial Authority)       ├── Local Entities (Patients, Visits, ToothRecords, Ledger)
       │                          └── Outbox Queue (pending_pushes)
       ▼                               │
 [ledger_entries]                      ▼
                                 [SyncWorker] (WorkManager / Outbox Drain)
                                       │
                                       ▼
                                 [SyncManager] ──► [Firestore Cloud]
                                       ▲
                                       │ (Snapshot Listeners)
                             [Inbound Validation Gate]
                             (ToothRecordFirestoreDto)
```

---

## C. Responsibility Matrix

| Responsibility | Current Owner | Other Participants | Duplicate? | Canonical? | Finding / Analysis |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Authentication Identity** | `AuthManager` | `FirebaseAuth` | NO | **YES** | Wraps `FirebaseAuth` and exposes profile StateFlows. |
| **Active Clinic / Session** | `SessionManager` | `ClinicSession` | NO | **YES** | Single source of truth for active clinic authorization (`activeClinicId`). |
| **Membership** | `SessionManager` | `AuthManager` | NO | **YES** | Resolved via Firestore user profile and session readiness. |
| **Authorization** | `AccessPolicy` | `BaseClinicVm` | YES | **YES** | `BaseClinicVm` delegates role checks to `AccessPolicy`. |
| **Tenant Isolation** | `SessionManager` | DAOs, Repos, `SyncManager` | NO | **YES** | Enforced at DAO SQL queries (`WHERE clinicId = :clinicId`) and Repository guards. |
| **Patient Identity** | `PatientRepository` | `PatientDao` | NO | **YES** | Manages patient creation, updates, and soft deletes. |
| **Appointment** | `AppointmentRepositoryImpl` | `AppointmentDao` | NO | **YES** | Scoped by `activeClinicId`. |
| **Attendance** | `AppointmentRepositoryImpl` | `AppointmentDao` | NO | **YES** | Contact status (`ARRIVED`, `COMPLETED`). |
| **Visit** | `ClinicalRepository` | `VisitDao` | NO | **YES** | Handles active visit resolution and soft deletion. |
| **Clinical Procedure** | `ClinicalRepository` | `ToothRecordDao` | YES (support) | **YES** | `saveProcedureWithFinancialConsequence` is canonical; `TransactionCoordinator` is support. |
| **Tooth Clinical State** | `ClinicalRepository` | `ToothRecordDao` | NO | **YES** | Stored in `ToothRecordEntity` (`procedureType`, `status`, `detailsJson`). |
| **Procedure History** | `ClinicalRepository` | `ToothRecordDao` | NO | **YES** | Queried via `allRecordsForPatient` (joins `visits` on `patientId`). |
| **Clinical Pricing** | `ClinicRepository` | `PriceListDao` | NO | **YES** | Resolves price variants per procedure type. |
| **Charge Creation** | `LedgerEngine` | `ClinicalRepository` | NO | **YES** | `LedgerEngine.chargeForProcedure` is sole authority; called inside `saveProcedureWithFinancialConsequence`. |
| **Payment** | `LedgerEngine` | `ClinicRepository` | NO | **YES** | `LedgerEngine.recordPayment` handles payments and wallet deposits/withdrawals. |
| **Debt Calculation** | `LedgerEngine` | `ClinicRepository` | NO | **YES** | Derived on-the-fly via `calculate()` over `ledger_entries`. |
| **Ledger** | `LedgerEngine` | `LedgerDao` | NO | **YES** | Append-only ledger entries (`CHARGE`, `PAYMENT`, `DISCOUNT`, `REFUND`). |
| **Audit** | `AuditRepositoryImpl` | `AuditLogDao` | NO | **YES** | Appends audit entries and queues pending pushes. |
| **Outbox Queue** | `PendingPushDao` | `PendingPushEntity` | NO | **YES** | Durable outbox table written in same Room transaction as local mutations. |
| **Sync Retry** | `SyncWorker` | WorkManager | NO | **YES** | Drains `pending_pushes` with exponential backoff on network connectivity. |
| **Cloud Reconciliation** | `MaintenanceRepositoryImpl` | `ClinicRepository` | NO | **YES** | `forcePushAllLocalDataToFirebase` exists solely as a manual maintenance/recovery tool. |
| **Backup / Restore** | `BackupManager` | `Crypto` (AES-GCM) | NO | **YES** | Export/import zip archives encrypted with password; enforces tenant scoping on restore. |
| **Navigation State** | `AppNavGraph` | Compose Navigation | NO | **YES** | Handles screen transitions and arguments via `Routes`. |
| **Form State** | ViewModels | Compose State | NO | **YES** | StateFlow holders (`ProcedureVm`, `ChartVm`, `PatientProfileVm`). |
| **Search** | `PatientRepository` | `PatientDao` | NO | **YES** | Patient name search scoped by `activeClinicId`. |
| **Statistics / Reporting** | `ReportExporter` | DAOs | NO | **YES** | Generates financial and operational reports. |

---

## D. Dependency Hotspots

1. **`ClinicRepository`** ([data/repo/ClinicRepository.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/repo/ClinicRepository.kt)):
   - **Why overloaded**: Facade repository injecting 10 sub-repositories (`PatientRepository`, `ClinicalRepository`, `AppointmentRepository`, `MaintenanceRepository`, `LedgerEngine`, etc.).
   - **Callers**: 15+ ViewModels (`DashboardVm`, `ChartVm`, `ProcedureVm`, `PatientsVm`, etc.).
   - **Impact**: ViewModels can gradually inject domain repositories directly, reducing reliance on `ClinicRepository`.

2. **`ClinicalRepository`** ([data/repo/ClinicalRepository.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/repo/ClinicalRepository.kt)):
   - **Why overloaded**: Coordinates visits, tooth records, lab orders, drugs, note templates, media, `LedgerEngine`, and `SyncManager`.
   - **Callers**: `ChartVm`, `ProcedureVm`, `PatientProfileVm`, `EditVisitVm`, `NewVisitVm`.

3. **`SyncManager`** ([system/SyncManager.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/system/SyncManager.kt)):
   - **Why overloaded**: Manages 11 realtime snapshot listeners, inbound DTO validation gate, outbound cloud push operations, network monitoring, and cloud data erasure.

4. **`ProcedureVm`** ([ui/screens/ProcedureVm.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/ProcedureVm.kt)):
   - **Why overloaded**: 32KB ViewModel managing procedure state, price variants, treatment sessions, smart suggestions, bulk saves, lab orders, and media.

---

## E. Duplicate / Conflicting Paths

1. **Clinical Mutation Paths**:
   - `ClinicalRepository.saveProcedureWithFinancialConsequence` (LIVE / CANONICAL)
   - `TransactionCoordinator.activateProcedure` (SUPPORT / UNREFERENCED in UI)
   - *Analysis*: UI calls `ClinicalRepository` directly. `TransactionCoordinator` does not interfere with runtime execution.
2. **Sync Triggers**:
   - Outbox Drain (`SyncWorker.enqueue`) (LIVE / CANONICAL NORMAL SYNC)
   - `forcePushAllLocalDataToFirebase` (MAINTENANCE / RECOVERY ONLY)
   - *Analysis*: Fully separated in prior audit step. Normal sync uses Outbox; Maintenance uses Full Push.

---

## F. Clinical Mutation Map

| Class / Component | Role | Runtime Status |
| :--- | :--- | :--- |
| `ClinicalRepository.saveProcedureWithFinancialConsequence` | Primary atomic procedure save + charge creation | **LIVE / CANONICAL** |
| `ClinicalRepository.upsertToothRecord` | Tooth record upsert + charge creation | **LIVE / CANONICAL** |
| `UpsertToothRecordUseCase` | UseCase wrapper over `upsertToothRecord` | **LIVE / CANONICAL** |
| `ProcedureVm` | ViewModel coordinating procedure UI forms | **LIVE / CANONICAL** |
| `TransactionCoordinator` | Command coordination over `clinical_procedures` | **SUPPORT / UNREFERENCED** |
| `ClinicalCommandDispatcher` | Command dispatcher over `TransactionCoordinator` | **SUPPORT / UNREFERENCED** |
| `ClinicalProcedureEntity` / `ClinicalProcedureDao` | Persistence entity for canonical procedure schema | **SUPPORT / PERSISTENCE ONLY** |

---

## G. Financial Mutation Map

| Action | Canonical Owner | Execution Path | Outbox Atomicity |
| :--- | :--- | :--- | :--- |
| **Procedure Charge** | `LedgerEngine.chargeForProcedure` | `ClinicalRepository.saveProcedureWithFinancialConsequence` | **YES** (Same Room transaction) |
| **Payment Recording** | `LedgerEngine.recordPayment` | `ClinicRepository.recordPayment` / `AssistantPaymentVm` | **YES** (Same Room transaction) |
| **Wallet Deposit / Withdrawal** | `LedgerEngine.walletDeposit` / `recordPayment` | `ClinicRepository.adjustPatientWallet` | **YES** (Same Room transaction) |
| **Charge Reversal / Refund** | `LedgerEngine.reverseEntry` / `recordRefund` | `ClinicalRepository.deleteToothRecord` / `ProcedureVm` | **YES** (Same Room transaction) |

*Direct writes to `ledger_entries` outside `LedgerEngine`*: **ZERO (0)**.

---

## H. Sync Map

### Normal Sync Pipeline (Outbox / Incremental)
```
Local Mutation (Room Transaction)
    ├──► Entity Table
    └──► PendingPushEntity (pending_pushes)
            │
            ├──► Optimistic Direct Push (`SyncManager.pushX`) ──► On Cloud ACK ──► `pendingPushDao.delete(id)`
            │
            └──► Background Worker (`SyncWorker` via WorkManager)
                      ├── Reads `pending_pushes`
                      ├── Pushes to Firestore (`SyncManager.pushToCloud`)
                      └── On Cloud ACK ──► `pendingPushDao.delete(id)`
```

### Inbound Realtime Pipeline
```
Firestore Listener (`addSnapshotListener`)
    └──► `doc.toObject(ToothRecordFirestoreDto::class.java)`
              └──► `processInboundToothRecordDocument` (Inbound Gate)
                        ├── Session Authorization Check
                        ├── Path Verification (`/clinics/{activeClinicId}/tooth_records/`)
                        ├── Tenant Validation
                        └── Clinical Integrity Check
                                 └──► `repo.upsertToothRecordLocallyOnly(entity)`
```

### Maintenance / Recovery Pipeline
`forcePushAllLocalDataToFirebase` in `MaintenanceRepositoryImpl.kt`. Re-pushes all local DAOs to cloud. Triggered manually via maintenance/admin tools.

---

## I. Tenant / Security Map

1. **Active Session Authority**: `SessionManager.session` (`ClinicSession`).
2. **Database Queries**: All tenant-scoped DAO queries enforce `WHERE clinicId = :clinicId` or `INNER JOIN visits v ON tr.visitId = v.id WHERE v.clinicId = :clinicId`.
3. **Repository Guards**: `ClinicalRepository`, `PatientRepository`, `AppointmentRepositoryImpl`, and `LedgerEngine` check `session.isAuthorized && session.activeClinicId == clinicId` before database writes.
4. **Inbound Cloud Gate**: `SyncManager.processInboundToothRecordDocument` verifies document reference paths `/clinics/{activeClinicId}/tooth_records/{id}` and rejects mismatched or unauthorized payloads before Room write.

---

## J. Dead / Legacy / Support Inventory

1. `TransactionCoordinator` ([data/coordination/TransactionCoordinator.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/coordination/TransactionCoordinator.kt)): Support / unreferenced in UI runtime paths.
2. `ClinicalCommandDispatcher` ([data/coordination/ClinicalCommandDispatcher.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/coordination/ClinicalCommandDispatcher.kt)): Support / unreferenced in UI runtime paths.
3. `ClinicalProcedureEntity` & `ClinicalProcedureDao`: Support / persistence schema.
4. `CanonicalClinicalProcedureEntity` & `CanonicalMigrationWorker`: Support / migration target.

---

## K. Missing / Unverified Areas

1. **Cloud-Side Firebase Functions Runtime**: Node.js cloud functions in `functions/index.js` were audited statically. Runtime execution requires live Firebase environment or emulator.

---

## L. Architecture Debt Classification

* **P0 Risk (Critical System Boundary)**: **NONE**. Core security boundaries, tenant isolation, financial authority (`LedgerEngine`), and offline-first outbox synchronization are completely locked and passing.
* **P1 Risk (God Objects & Facade Overload)**:
  - `ClinicRepository` acts as a heavy facade injecting 10 sub-repositories. ViewModels can gradually inject specific domain repositories (`ClinicalRepository`, `PatientRepository`, `LedgerEngine`) directly.
  - Large ViewModels (`ProcedureVm`, `PatientProfileVm`) contain complex UI state reduction logic.
* **P2 Risk (Parallel Support Code Maintenance)**:
  - Unreferenced coordination layers (`ClinicalCommandDispatcher` / `TransactionCoordinator`) exist in the codebase without affecting runtime behavior.

---

## M. Recommended Next Architecture Phase

**Phase Target**: **Direct ViewModel-to-Domain Repository Binding**.
- Refactor ViewModels (`ChartVm`, `ProcedureVm`, `PatientProfileVm`, `PatientsVm`) to inject domain-specific repositories (`ClinicalRepository`, `PatientRepository`, `LedgerEngine`) directly rather than routing through the `ClinicRepository` facade, reducing dependency coupling without altering any underlying business, security, or sync semantics.
