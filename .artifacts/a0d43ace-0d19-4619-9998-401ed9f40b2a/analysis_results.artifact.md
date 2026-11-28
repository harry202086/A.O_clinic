# A.O Clinic 2.0 — Architecture Assessment

## Executive Summary

The A.O Clinic application has successfully implemented a transactional outbox pattern (E.8.9) and canonical clinical representation (E.8.8.2). However, the architectural foundation for multi-tenant synchronization, media binary management, and formal application-level business orchestration remains fragile. The current reliance on repository-orchestrated sync and mutable session state poses risks to data integrity during clinic switching and offline scenarios.

## Critical Architectural Problems Identified (P0/P1)

1.  **Fragile Tenant Isolation:** The `SyncManager` relies on a mutable `currentActiveClinicId` which is updated via a `Flow` collector (`authManager.userProfile`). Race conditions exist where `SyncManager` might associate a queued mutation with an incorrect clinic ID if the user switches clinics while background work is executing.
2.  **Orchestration Logic in Repositories:** `ClinicRepository` is a "God Object," containing not just repository-like data access methods, but orchestration, ledger calculations, and infrastructure management (e.g., `communicationManager`, `mediaManager`). It lacks clear domain boundaries.
3.  **Sync Architecture:** While an outbox exists (`PendingPushEntity`), the sync logic is still too tightly coupled to Firebase listeners and repository methods, rather than being managed by a formal `SyncIntent` subsystem.
4.  **Media Binary Management:** There is no dedicated architecture for media binary persistence or synchronization. Metadata is synchronized via `SyncManager` listeners, but binary blobs are handled implicitly.
5.  **Financial Integrity:** Ledger logic is scattered between `LedgerEngine`, `ClinicRepository`, and direct DAO access. The ledger is authoritative, but bypass paths (e.g., `ClinicRepository` methods like `recordTransaction`) exist, increasing the surface area for bugs.

## Architectural Invariants (Non-negotiable)

1.  **Ledger:** The `LedgerEntry` table is the sole authoritative financial source.
2.  **Tenant:** Data must NEVER cross clinic boundaries. SyncWorkers MUST be explicitly bound to a specific `clinicId` at queue time, never relying on a global "active" clinic ID.
3.  **Sync:** `PendingPush` MUST exist for every mutation that modifies local state, ensuring persistence across process death.
4.  **Transactional Integrity:** Room transactions MUST NOT perform network I/O. Network I/O is restricted to the sync-worker layer.

## Target Architecture Blueprint (Strategic Direction)

The application should transition to an **Application-Domain-Data** split:

*   **Application (Use Cases / Commands):** Explicit commands (e.g., `AddPatientCommand`, `RecordPaymentCommand`) handle business orchestration, transactional boundary management, and outbox intent scheduling.
*   **Domain:** Pure business rules and invariant checks, independent of UI or persistence details.
*   **Data/Persistence:** DAOs and explicit Repository ports, maintaining tenant isolation.

## Next Steps

1.  **Design Gate:** Formalize the `SyncIntent` schema to replace `PendingPush`.
2.  **Boundary Definition:** Split `ClinicRepository` into domain-specific, thin repositories.
3.  **Tenant Context:** Implement a `ClinicContext` that is immutable for any given worker or command, derived from the entity or command itself, not global state.

---
### Verdict: BLOCKED

Important architectural questions remain unresolved, particularly regarding the formalization of the Sync-Intent subsystem and the migration path for the current `ClinicRepository` god object. Implementation cannot begin until these are defined.
