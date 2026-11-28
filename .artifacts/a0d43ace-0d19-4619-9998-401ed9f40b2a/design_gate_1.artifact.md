# A.O Clinic 2.0 — Design Gate 1: Foundations

## 1. Tenant Context Architecture

### Authoritative Tenant Identity: Immutable Mutation Context
The current reliance on `currentActiveClinicId` in `SyncManager` (mutable global state) is a **P0 risk**. The target architecture will introduce an immutable `ClinicContext` which must be passed to any repository operation or application command.

*   **Rule:** Every clinic-owned mutation must be bound to a specific `clinicId` at the point of intent creation.
*   **Worker Binding:** Workers will be instantiated with an immutable `clinicId` fetched from the `PendingPushEntity` (or its successor, `SyncIntent`).

## 2. Financial Mutation Boundary

### Financial Authority: LedgerEngine
`LedgerEngine` is established as the sole financial authority.

*   **Current Violation:** `ClinicRepository` contains direct writes to `ledgerDao` and ledger-related methods that bypass `LedgerEngine`.
*   **Target:** All financial writes MUST pass through `LedgerEngine` methods. `ClinicRepository` will be prohibited from direct DAO access for ledger tables.

## 3. SyncIntent Architecture (The "Outbox")

### Evolution: `PendingPush` -> `SyncIntent`
The current `PendingPushEntity` is insufficient. It lacks formal state machine support and clear intent/payload definitions.

*   **Recommendation:** Evolve `PendingPushEntity` into a `SyncIntent` table that acts as a formal transactional outbox.
*   **Idempotency:** Each `SyncIntent` will carry an `idempotencyKey` based on the deterministic record ID (e.g., `PAY_<paymentId>`).

## 4. Architectural Decision Records (ADRs)

| ADR | Decision | Rationale |
| :--- | :--- | :--- |
| **Tenant** | Immutable Mutation Context | Prevents race conditions during clinic switching. |
| **Financial** | LedgerEngine Authority | Prevents partial financial state corruption; guarantees auditability. |
| **Sync** | SyncIntent Subsystem | Replaces fragile `PendingPush`; formalizes mutation intent. |
| **Workers** | Tenant-Bound Workers | Removes dependency on mutable session state. |

---
### Final Verdict: BLOCKED

While the directions are clear, we have not defined:
1. The exact schema for `SyncIntent`.
2. The specific API contract for `ClinicContext` commands (e.g., Command-pattern implementation).
3. The migration path to disentangle `ClinicRepository` from direct DAO/LedgerEngine access.

Implementation cannot begin.
