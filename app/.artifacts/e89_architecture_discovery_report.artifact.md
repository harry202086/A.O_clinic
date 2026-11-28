# E.8.9 Architecture Forensic Discovery Report

## A. Current Architecture
- **Framework & Language**: Android native (Kotlin, Jetpack Compose, Room, Dagger/Hilt, Coroutines, Firebase Firestore / Auth).
- **Persistence**: Room SQLite database (`AppDatabase`) with cryptographic support and structured DAOs.
- **Sync & Coordination**: Real-time Firebase Firestore snapshot listeners (`SyncManager`) paired with local transactional coordination (`TransactionCoordinator`, `LedgerEngine`).
- **Clinical & Financial**: Decoupled canonical clinical procedures (`CanonicalClinicalProcedure`) and centralized financial truth authority (`LedgerEngine`).

---

## B. E.8.8.2 Frozen Baseline (Stable Invariants)
- Zero-Visit canonical clinical creation.
- Semantic integrity of ambiguous legacy migration (`UNSPECIFIED_PROSTHO`, `UNSPECIFIED_APPLIANCE`, `UNSPECIFIED_GENERAL`).
- Canonical identity stability and idempotent upserts.
- Crash recovery and transaction isolation (`withTransaction`).
- Ledger invariance (zero unintended financial modifications).
- Tenant isolation.
- 47/47 unit tests passing successfully.

---

## C. Previous Findings Reconciliation
1. **Business Logic in Repositories**: **STILL PRESENT** (Repositories and ViewModels coordinate domain logic; introduction of `LedgerEngine` and `TransactionCoordinator` began domain consolidation).
2. **Persistence Tenant Isolation**: **PARTIALLY RESOLVED** (DAOs query by patient/clinic, but strict database-level query interception for multi-tenancy remains improvable).
3. **Synchronization Outbox (`PendingPush`)**: **PARTIALLY RESOLVED** (Basic pending push recording exists, but robust transaction-outbox delivery guarantees can be hardened).
4. **Financial Authority**: **RESOLVED** (`LedgerEngine` is the single source of financial calculation and mutation truth).
5. **Clinical Canonical Boundary**: **RESOLVED** (E.8.8.2 established strict canonical separation from legacy visits).

---

## D. Current Architectural Risks (Ranked by Severity)
1. **Repository-Level Business Orchestration**: Repositories directly execute complex state transitions without dedicated UseCase/Domain services.
2. **Synchronization Outbox Resiliency**: Network push failures record pending pushes, but background retry/reconciliation execution can be strengthened.
3. **Client-Side Authorization Enforcement**: Role checks are primarily client-side UI/Manager driven rather than enforced at the Room/DAO query layer.

---

## E. Source-of-Truth Map

| Concern | Current Source of Truth | Writers | Readers | Risk |
|---|---|---|---|---|
| Clinical procedures | `canonical_clinical_procedures` / `tooth_records` | `TransactionCoordinator`, `CanonicalMigrationWorker` | Repositories, ViewModels | Low (Canonicalized in E.8.8) |
| Visits | `visits` table | `VisitDao`, legacy UI | ViewModels | Low (Deprecated for canonical clinical) |
| Financial transactions | `ledger_entries` table | `LedgerEngine`, `TransactionCoordinator` | `LedgerEngine`, ViewModels | None (Centralized) |
| Balances | Derived via `LedgerEngine.calculate()` | `LedgerEngine` | ViewModels, UI | None (Computed single source) |
| Patient identity | `patients` table | `PatientRepository` | ViewModels, UI | Low |
| Authentication | `FirebaseAuth` | `AuthManager` | App components | Low |
| Authorization | `AuthManager` (Roles) | `AuthManager` | UI / Screens | Medium (Client-side) |
| Tenant identity | `UserProfile.clinicId` / Firestore `clinics/{id}` | `AuthManager`, `SyncManager` | All repos & Sync | Low |
| Sync state | `PendingPush` / Firestore listeners | `SyncManager` | App state | Medium |

---

## F. Write-Path Findings
- Writes are initiated in ViewModels or UI components, routed through repositories or specialized engines (`LedgerEngine`, `TransactionCoordinator`), committed via Room transactions, and pushed to Firebase via `SyncManager`.

---

## G. Read-Path Findings
- Reads flow from Room DAOs through repositories into StateFlows consumed by Jetpack Compose UI. No leaking legacy records in canonical flows.

---

## H. Multi-Tenancy Findings
- Tenant scoping relies on `clinicId` filters passed to queries and Firestore document paths (`clinics/{clinicId}`).

---

## I. Synchronization Findings
- Real-time snapshot listeners populate local Room tables locally only (`upsertLocallyOnly`), while outgoing mutations push to Firestore with fallback `PendingPush` logging.

---

## J. Clinical Boundary Findings
- Canonical clinical entities operate independently of legacy visits, satisfying all E.8.8.2 invariants.

---

## K. Financial Authority Findings
- `LedgerEngine` remains the exclusive authority for all financial charges, payments, discounts, refunds, and balance calculations.

---

## L. Failure/Recovery Findings
- Database transactions protect local atomicity, but outbox push recovery upon app restart relies on pending push monitoring.

---

## M. E.8.9 Recommended Scope
- **Domain UseCase Layer Extraction**: Encapsulate complex clinical and financial mutations into dedicated UseCase interactors.
- **Persistent Outbox Hardening**: Ensure bulletproof transactional outbox dispatch for offline-first sync resilience.

---

## N. Highest-Priority Problem
- **Decoupling Business Orchestration into Domain UseCases**: Moving state coordination out of ViewModels and repositories into explicit UseCase boundaries to improve testability and maintainability.

---

## O. Proposed Minimum Architectural Direction
- Introduce lightweight UseCase classes (e.g., `ChargeProcedureUseCase`, `RecordPaymentUseCase`, `MigrateClinicalDataUseCase`) that invoke `TransactionCoordinator` and `LedgerEngine` atomically.

---

## P. Regression Requirements
- Zero-Visit canonical creation.
- Semantic integrity of ambiguous legacy migration (`UNSPECIFIED_PROSTHO`, `UNSPECIFIED_APPLIANCE`, `UNSPECIFIED_GENERAL`).
- Canonical identity stability and idempotency.
- Crash recovery and transaction isolation.
- Ledger invariance.
- Tenant isolation.
- 47+ unit tests passing successfully.

---

## Q. FINAL STATUS
**READY FOR E.8.9 DESIGN**
