# Target Responsibility Architecture Design Document
**Project**: A.O Clinic Android Application
**Design Phase**: Target Responsibility Architecture (DESIGN ONLY — Zero Code Modifications Made)
**Date**: October 2023
**Status**: APPROVED ARCHITECTURE DESIGN

---

## A. Target Architecture Executive Summary

1. **Strategic Core**: This design establishes clear responsibility boundaries across Presentation, Application, Domain, Data, and Sync layers for A.O Clinic.
2. **Decomposition Strategy**: Prevents replacing a single `ClinicRepository` God Object with multiple "God ViewModels". ViewModels will inject domain-specific repositories (`ClinicalRepository`, `PatientRepository`, `LedgerEngine`) or lightweight UseCases directly.
3. **Facade Transition**: `ClinicRepository` is designated to be **REDUCED TO A THIN FACADE & GRADUALLY REPLACED**, preventing massive ViewModel churn while allowing progressive migration.
4. **Single Financial Authority**: `LedgerEngine` ([data/repo/LedgerEngine.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/repo/LedgerEngine.kt)) remains the sole authority for all financial mutations. All financial charges, payments, discounts, and refunds route strictly through `LedgerEngine`.
5. **Canonical Session Authority**: `SessionManager` ([system/SessionManager.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/system/SessionManager.kt)) is the single source of truth for active session authorization and `activeClinicId`.
6. **Authorization Authority**: `AccessPolicy` ([system/AccessPolicy.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/system/AccessPolicy.kt)) owns all role-based capability decisions (`hasClinicalAccess()`, `hasFinancialAccess()`, `hasOwnerAccess()`).
7. **Clinical Mutation Canonical Path**: Disentangles procedure creation (`SaveProcedureUseCase` / `ClinicalRepository.saveProcedureWithFinancialConsequence`) from simple diagnosis state updates (`UpsertToothRecordUseCase` / `ClinicalRepository.upsertToothRecord`).
8. **Sync Architecture Separation**: Normal Sync relies strictly on Outbox draining (`pending_pushes` + `SyncWorker`). `forcePushAllLocalDataToFirebase` is isolated strictly as an admin Maintenance & Recovery tool.
9. **Inbound Cloud Boundary**: Inbound cloud documents pass through `ToothRecordFirestoreDto` and `SyncManager.processInboundToothRecordDocument` (Inbound Gate) to validate tenant and clinical integrity before Room insertion.
10. **Zero Regression Guarantee**: All closed bugs (Bug 1, Bug 2 endodontic data, tenant isolation, cloud rejection protection) are preserved as non-negotiable architectural invariants.

---

## B. Current → Target Responsibility Matrix

| Responsibility | Current Owner | Target Owner | Why | Allowed Callers | Forbidden Callers | Source of Truth |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Authentication Identity** | `AuthManager` | `AuthManager` | Manages `FirebaseAuth` tokens & user profile state | `SessionManager`, `AuthVm` | DAOs, ViewModels directly | `FirebaseAuth` + Firestore `/users/{uid}` |
| **Session & Active Clinic** | `SessionManager` | `SessionManager` | Single canonical authority for active tenant session | Repositories, ViewModels, `SyncManager` | DAOs, UI Composables | `SessionManager.session` (`ClinicSession`) |
| **Authorization Decisions** | `AccessPolicy` | `AccessPolicy` | Centralizes role-based capability checks | ViewModels, Repositories | UI Composables directly | `AccessPolicy` + `ClinicSession` |
| **Tenant Isolation** | DAOs / Repositories | DAOs / Repositories | Enforces `WHERE clinicId = :clinicId` SQL boundaries | Repositories, `SyncManager` | ViewModels, UI | Room SQLite + SQLCipher |
| **Patient Domain** | `PatientRepository` | `PatientRepository` | Owns patient CRUD, search, and medical reports | ViewModels, UseCases | DAOs directly | Room `patients` table |
| **Appointment Domain** | `AppointmentRepositoryImpl` | `AppointmentRepositoryImpl` | Owns appointment scheduling & attendance | ViewModels, UseCases | DAOs directly | Room `appointments` table |
| **Visit Domain** | `ClinicalRepository` | `ClinicalRepository` | Manages active visit resolution and visit history | ViewModels, UseCases | DAOs directly | Room `visits` table |
| **Clinical Procedure Domain** | `ClinicalRepository` | `ClinicalRepository` | Manages tooth records, procedures, and details JSON | UseCases, ViewModels | DAOs directly | Room `tooth_records` table |
| **Procedure Charge Creation** | `LedgerEngine` | `LedgerEngine` | Sole financial charge authority for procedures | `ClinicalRepository`, `SaveProcedureUseCase` | ViewModels, DAOs | Room `ledger_entries` (`CHARGE`) |
| **Payment & Wallet** | `LedgerEngine` | `LedgerEngine` | Sole financial authority for payments and wallet | ViewModels (via UseCase/Repo) | DAOs directly | Room `ledger_entries` (`PAYMENT`, `WALLET`) |
| **Debt & Financial Summary** | `LedgerEngine` | `LedgerEngine` | Dynamically derives debt/balance from ledger | ViewModels, Repositories | UI Composables | Calculated over `ledger_entries` |
| **Outbox Queue** | `PendingPushDao` | `PendingPushDao` | Durable work queue written in same Room transaction | Repositories, `LedgerEngine` | ViewModels, UI | Room `pending_pushes` table |
| **Outbox Sync Worker** | `SyncWorker` | `SyncWorker` | Drains pending pushes with backoff on network reconnect | `SyncManager`, WorkManager | ViewModels, UI | `SyncWorker` + WorkManager |
| **Maintenance Recovery Push** | `MaintenanceRepositoryImpl` | `MaintenanceRepositoryImpl` | Manual full-database push tool | Admin/Maintenance screens | Automatic network/session collectors | Room local DAOs |
| **Inbound Cloud Validation** | `SyncManager` | `SyncManager` | Validates cloud DTOs for tenant/clinical integrity | Firestore `addSnapshotListener` | ViewModels, Repositories | `SyncManager.processInboundToothRecordDocument` |
| **Backup & Restore** | `BackupManager` | `BackupManager` | Manages AES-GCM zip archives with tenant re-scoping | `SettingsVm` | DAOs directly | Encrypted Backup Archive |

---

## C. Target Layer Architecture

```
┌──────────────────────────────────────────────────────────────────────────┐
│                           PRESENTATION LAYER                             │
│  (Compose Screens, ViewModels: ProcedureVm, ChartVm, PatientProfileVm)   │
└────────────────────────────────────┬─────────────────────────────────────┘
                                     │ (Observes StateFlows / Triggers Intention)
                                     ▼
┌──────────────────────────────────────────────────────────────────────────┐
│                       APPLICATION / USECASE LAYER                        │
│  (SaveProcedureUseCase, UpsertToothRecordUseCase, RecordPaymentUseCase)  │
└────────────────────────────────────┬─────────────────────────────────────┘
                                     │ (Orchestrates User Intention)
                                     ▼
┌──────────────────────────────────────────────────────────────────────────┐
│                              DOMAIN LAYER                                │
│  (SessionManager, AccessPolicy, LedgerEngine, Domain Invariants, Enums)  │
└────────────────────────────────────┬─────────────────────────────────────┘
                                     │ (Enforces Business & Financial Rules)
                                     ▼
┌──────────────────────────────────────────────────────────────────────────┐
│                         DATA / INFRASTRUCTURE LAYER                      │
│  (ClinicalRepository, PatientRepository, AppointmentRepositoryImpl,      │
│   AppDatabase [Room], SyncWorker, SyncManager [Inbound Gate])            │
└──────────────────────────────────────────────────────────────────────────┘
```

### Layer Rules & Boundaries
1. **Presentation Layer**:
   - *Allowed*: Observing UI state, collecting user input, calling UseCases or Domain Repositories, checking `AccessPolicy`.
   - *Forbidden*: Direct Room/Firestore DAO calls, financial calculations, deciding `activeClinicId`, bypassing `LedgerEngine`.
2. **Application / UseCase Layer**:
   - *Allowed*: Orchestrating multi-repository operations (e.g. Visit Resolution + ToothRecord Save + Ledger Charge).
   - *Forbidden*: Owning persistent data state, executing SQL queries directly.
3. **Domain Layer**:
   - *Allowed*: Enforcing domain invariants, calculating financial debt/balances (`LedgerEngine`), session authorization (`SessionManager`), role capabilities (`AccessPolicy`).
   - *Forbidden*: Importing Android UI/Compose frameworks, direct network calls.
4. **Data / Infrastructure Layer**:
   - *Allowed*: Executing Room SQL queries, atomic transaction commits (`db.withTransaction`), outbox queue writes (`pendingPushDao.insert`), Firestore snapshot listeners, DTO validation.
   - *Forbidden*: Overriding domain financial rules or bypassing session tenant isolation.

---

## D. ClinicRepository Target Decision

* **Current Status**: Facade repository injecting 10 sub-repositories (`PatientRepository`, `ClinicalRepository`, `AppointmentRepository`, `MaintenanceRepository`, `LedgerEngine`, etc.).
* **Target Decision**: **REDUCE TO THIN FACADE, THEN REPLACE GRADUALLY**.
* **Rationale**:
  - Immediate complete removal would cause massive churn across 15+ ViewModels.
  - Step 1: New and refactored ViewModels inject domain-specific repositories (`ClinicalRepository`, `PatientRepository`, `LedgerEngine`) directly.
  - Step 2: `ClinicRepository` is trimmed into a thin facade delegating to specific domain repositories for legacy screens.
  - Step 3: Once all ViewModels migrate to direct domain dependencies, `ClinicRepository` is safely deprecated and removed.

---

## E. ClinicalRepository Target Decision

* **Current Status**: Hybrid Data Repository + Clinical Orchestrator.
* **Target Decision**: **CLINICAL DATA REPOSITORY**.
* **What stays in `ClinicalRepository`**: Data access for visits, tooth records, lab orders, drugs, templates, and media.
* **What moves out conceptually**: Higher-level multi-step orchestration (e.g., combining Visit resolution + Procedure save + Charge creation) is owned by `SaveProcedureUseCase`, which coordinates `ClinicalRepository` for clinical persistence and `LedgerEngine` for financial charges.

---

## F. Clinical Mutation Target Architecture

```
                         [User Action in Procedure Form]
                                        │
                                        ▼
                            [SaveProcedureUseCase]
                                        │
             ┌──────────────────────────┴──────────────────────────┐
             ▼                                                     ▼
 [ClinicalRepository]                                       [LedgerEngine]
  ├── Resolves/Creates Visit Entity                         └── chargeForProcedure()
  ├── Creates ToothRecordEntity                                 ├── Writes LedgerEntry (CHARGE)
  └── Writes PendingPushEntity (Outbox)                         └── Writes PendingPushEntity (Outbox)
             │                                                     │
             └──────────────────────────┬──────────────────────────┘
                                        │ (Atomic Room Transaction)
                                        ▼
                            [AppDatabase Commit]
```

### Mutation Distinctions
1. **Procedure Creation / Activation (`SaveProcedureUseCase`)**:
   - Clinical persistence via `ClinicalRepository.saveProcedureWithFinancialConsequence`.
   - Financial charge creation via `LedgerEngine.chargeForProcedure`.
2. **Diagnosis / Tooth State Update (`UpsertToothRecordUseCase`)**:
   - Clinical persistence via `ClinicalRepository.upsertToothRecord`.
   - No immediate financial charge generated for diagnosis/existing restoration states.
3. **Procedure Deletion / Reversal (`DeleteProcedureUseCase`)**:
   - Soft-delete of `ToothRecordEntity` via `ClinicalRepository.deleteToothRecord`.
   - Financial reversal via `LedgerEngine.reverseEntry("CHG_$id")` and `reverseEntry("DSC_$id")`.

---

## G. Finance Boundary

```
[UI / ViewModel] ──► [RecordPaymentUseCase / ViewModel] ──► [LedgerEngine] ──► [LedgerDao + PendingPushDao]
                                                                  │
                                                        (Sole Financial Authority)
```

1. **Sole Financial Authority**: `LedgerEngine` ([data/repo/LedgerEngine.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/repo/LedgerEngine.kt)).
2. **Invariants**:
   - Zero direct writes to `ledger_entries` outside `LedgerEngine`.
   - Zero financial balance calculations in ViewModels/UI. All balances and debts are derived dynamically on-the-fly via `LedgerEngine.calculate()`.
   - All financial mutations write `LedgerEntry` and `PendingPushEntity` atomically in the same Room transaction.

---

## H. Sync Boundary

### Normal Sync Pipeline (Outbox-Driven)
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
`forcePushAllLocalDataToFirebase` in `MaintenanceRepositoryImpl.kt`. Re-pushes all local DAOs to cloud. Triggered manually via maintenance/admin tools. **0 automatic triggers** in `SyncManager`.

---

## I. Session / Authorization Boundary

```
[FirebaseAuth] ──► [SessionManager] ──► [ClinicSession] ──► [AccessPolicy] ──► [ViewModels / UI]
```

1. **`SessionManager`**: Authoritative owner of active session state and `activeClinicId`.
2. **`AccessPolicy`**: Authoritative decision layer for role-based capabilities (`hasClinicalAccess()`, `hasFinancialAccess()`, `hasOwnerAccess()`).
3. **ViewModels**: Query `AccessPolicy` before performing actions; NEVER decide active clinic ID or override session state.

---

## J. ViewModel Dependency Design

### 1. `ProcedureVm`
- **Dependencies**: `SaveProcedureUseCase`, `DeleteProcedureUseCase`, `ClinicalRepository` (reads), `LedgerEngine` (reads), `MediaStoreManager`, `SessionManager`, `AccessPolicy`.
- **Target Role**: UI state management, form validation, presentation mapping.

### 2. `ChartVm`
- **Dependencies**: `UpsertToothRecordUseCase`, `ClinicalRepository` (reads), `SessionManager`, `AccessPolicy`.
- **Target Role**: Odontogram UI state, tooth selection, diagnosis recording.

### 3. `PatientProfileVm`
- **Dependencies**: `PatientRepository`, `ClinicalRepository`, `LedgerEngine` (reads), `SessionManager`, `AccessPolicy`.
- **Target Role**: Patient profile UI tabs, timeline entry presentation, debt summary display.

### 4. `PatientsVm`
- **Dependencies**: `PatientRepository`, `SessionManager`, `AccessPolicy`.
- **Target Role**: Patient list filtering, search query handling.

---

## K. Repository / UseCase / Domain Service Rules

| Situation | Repository | UseCase | Domain Service | Application Service |
| :--- | :--- | :--- | :--- | :--- |
| **CRUD operations on a single entity** | **YES** | NO | NO | NO |
| **User intention spanning multiple domains** | NO | **YES** | NO | NO |
| **Complex domain calculation / rule evaluation** | NO | NO | **YES** | NO |
| **App-wide orchestration across sub-systems** | NO | NO | NO | **YES** |

---

## L. Legacy / Support Fate

| Component | Target Fate | Prerequisite before Removal |
| :--- | :--- | :--- |
| `TransactionCoordinator` | **REMOVE-LATER** | Confirm zero legacy tests require it. |
| `ClinicalCommandDispatcher` | **REMOVE-LATER** | Unimport from `ProcedureVm.kt`. |
| `ClinicalProcedureEntity` / `ClinicalProcedureDao` | **REMOVE-LATER** | Database schema cleanup in future migration. |
| `CanonicalClinicalProcedureEntity` | **KEEP / MIGRATION-ONLY** | Retained for historical data reconciliation. |

---

## M. Dependency Rules

1. UI / ViewModels MUST NOT call DAOs directly.
2. ViewModels MUST NOT write directly to `ledger_entries` or execute financial calculations.
3. ViewModels MUST NOT determine or override `activeClinicId`.
4. Domain repositories MUST NOT depend on UI or Presentation classes.
5. All financial mutations MUST pass exclusively through `LedgerEngine`.
6. Outbox writes (`PendingPushEntity`) MUST be committed in the same Room transaction as local entity mutations.
7. Cloud sync MUST NOT execute full database scans during normal operations; normal sync relies strictly on Outbox draining via `SyncWorker`.
8. Inbound cloud documents MUST pass through the Inbound Gate (`SyncManager.processInboundToothRecordDocument`) and be validated before touching Room.

---

## N. Full Target Architecture Diagram

```
                 ┌───────────────────────────────────┐
                 │          UI / COMPOSE             │
                 └─────────────────┬─────────────────┘
                                   │
                                   ▼
                 ┌───────────────────────────────────┐
                 │          PRESENTATION             │
                 │ (ProcedureVm, ChartVm, AuthVm)   │
                 └─────────────────┬─────────────────┘
                                   │
                                   ▼
                 ┌───────────────────────────────────┐
                 │       APPLICATION / USECASE       │
                 │ (SaveProcedure, RecordPayment)    │
                 └─────────┬───────────────┬─────────┘
                           │               │
                           ▼               ▼
                 ┌──────────────────┐ ┌──────────────────┐
                 │   DOMAIN LAYER   │ │  FINANCE LAYER   │
                 │ (SessionManager, │ │  (LedgerEngine,  │
                 │   AccessPolicy)  │ │   LedgerDao)     │
                 └─────────┬────────┘ └────────┬─────────┘
                           │                   │
                           ▼                   ▼
                 ┌───────────────────────────────────┐
                 │       DATA / INFRASTRUCTURE       │
                 │ (ClinicalRepo, PatientRepo, DB)   │
                 └─────────┬───────────────┬─────────┘
                           │               │
                           ▼               ▼
                       ┌───────┐      ┌──────────┐
                       │ Room  │      │Firestore │
                       └───────┘      └──────────┘
```

---

## O. Migration Strategy — DESIGN ONLY

### Phase 1: ViewModel Dependency Direct Binding (Low Risk)
- **Goal**: Bind ViewModels (`ChartVm`, `ProcedureVm`, `PatientProfileVm`) to inject domain repositories (`ClinicalRepository`, `PatientRepository`, `LedgerEngine`) directly.
- **Prerequisite**: Current tests passing.
- **Risk**: Low (Pure DI wire-up).

### Phase 2: Application UseCases Formalization (Low Risk)
- **Goal**: Introduce lightweight `SaveProcedureUseCase` and `RecordPaymentUseCase` to encapsulate multi-repository orchestration.
- **Prerequisite**: Phase 1 complete.
- **Risk**: Low.

### Phase 3: ClinicRepository Trimming (Medium Risk)
- **Goal**: Reduce `ClinicRepository` to a thin facade for remaining legacy screens.
- **Prerequisite**: Phase 1 & 2 complete.
- **Risk**: Low-Medium.

### Phase 4: Support Code Cleanup (Low Risk)
- **Goal**: Deprecate and remove unreferenced `ClinicalCommandDispatcher` and `TransactionCoordinator`.
- **Prerequisite**: Phase 1-3 complete and verified.
- **Risk**: Low.

---

## P. Risks & Unknowns

1. **Cloud-Side Firebase Functions Alignment**: Firebase Functions (`functions/index.js`) run in Node.js environment on Google Cloud; audited statically.

---

## Q. Final Recommended Next Implementation Phase

**Recommended Next Phase**: **Phase 1 — Direct ViewModel-to-Domain Repository Binding**.
Refactor ViewModels (`ChartVm`, `ProcedureVm`, `PatientProfileVm`) to inject domain repositories (`ClinicalRepository`, `PatientRepository`, `LedgerEngine`) directly rather than routing through the `ClinicRepository` facade, reducing dependency coupling without altering any underlying business, security, or sync semantics.
