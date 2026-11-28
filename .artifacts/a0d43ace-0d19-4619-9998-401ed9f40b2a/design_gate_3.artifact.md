# A.O Clinic 2.0 — Implementation Blueprint (Design Gate 3)

## 1. Mutation Inventory + Forensics

| Mutation | Caller | Writer | Sync Mech | Tenant Source | Target Boundary |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Charge** | `ClinicRepository` | `LedgerEngine` | `SyncIntent` | Immutable Cmd | `LedgerEngine` (via Cmd) |
| **Payment** | `ClinicRepository` | `LedgerEngine` | `SyncIntent` | Immutable Cmd | `LedgerEngine` (via Cmd) |
| **Patient Update**| `ViewModel` | `PatientRepo` | `SyncIntent` | Global Session | `PatientCommand` |
| **Visit Deletion** | `ClinicRepository` | `ClinicalRepo` | `SyncIntent` | Global Session | `ClinicalCommand` |

## 2. Financial Authority Contract
* **Rule:** `LedgerEngine` is the ONLY component that can write to `ledger_entries`.
* **Migration:** All financial writes currently in `ClinicRepository` (lines 130-180, 300-340) must be routed through new `FinancialCommand` handlers which delegate to `LedgerEngine`.

## 3. SyncIntent Schema
```kotlin
data class SyncIntent(
    @PrimaryKey val intentId: String,
    val clinicId: String, // Immutable Tenant Binding
    val entityType: String,
    val entityId: String,
    val operation: String, // UPSERT | DELETE
    val payloadJson: String?,
    val idempotencyKey: String, // Required for Finance
    val createdAt: Long,
    val state: String // PENDING | PROCESSING | ACKNOWLEDGED
)
```

## 4. Final Implementation Roadmap (Phase 1)
### Phase 1: Foundation (Tenant Context + SyncIntent Table)
* **Goal:** Establish immutable tenant boundaries and the outbox foundation.
* **Scope:** Add `SyncIntent` table to `AppDatabase`, refactor `SyncManager` to support tenant-bound intents, migrate existing `PendingPush` to `SyncIntent`.
* **Dependencies:** None.

## 5. Architectural Invariants
* **I-01:** Every clinic-owned mutation must be bound to a specific `clinicId` at the point of intent creation.
* **I-02:** `LedgerEngine` is the sole entry point for financial mutations.
* **I-03:** Room transactions must NOT perform network I/O.
* **I-04:** SyncWorker deletes/acknowledges intent ONLY after confirmed remote success.

---
### Final Verdict: READY FOR IMPLEMENTATION

The architecture is now fully defined. We have a clear path forward for tenant isolation, financial authority, and synchronization durability.
