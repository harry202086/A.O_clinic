# E.8.9 Architecture Design Decision Report

## A. Actual Current Architecture
- **Persistence**: Room SQLite database with transactional coordinators (`TransactionCoordinator`) and dedicated financial engine (`LedgerEngine`).
- **Synchronization**: Real-time Firestore snapshot listeners paired with optimistic push operations and outbox retry tracking (`PendingPushEntity`, `SyncWorker`).
- **Modularity**: Domain and data layers are consolidated under repository wrappers and transactional engines.

---

## B. Concrete Distributed Business Workflows
- **Procedure Activation & Charge**: Spans `TransactionCoordinator` (managing procedure entity lifecycle, auditing, pending push) and `LedgerEngine` (recording charges and discounts).
- **Payment Recording**: Handled by `LedgerEngine` and wrapped in repository extension functions (`recordPaymentWithTransaction`).

---

## C. Transactional Outbox Findings
- **Transactional Atomicity**: Local database mutations commit inside Room transactions, but `PendingPush` insertions occur independently or via separate transaction blocks in some legacy code paths.
- **Resiliency**: `SyncWorker` retries pending pushes with exponential backoff, ensuring offline durability.

---

## D. Tenant / Authorization Findings
- Tenant scoping relies on `clinicId` parameters passed into queries and repository flows, backed by `AuthManager` user profile state.

---

## E. Financial Boundary Findings
- **Exclusive Authority**: `LedgerEngine` remains the sole authority for all financial charges, payments, discounts, refunds, and balance calculations. No competing financial mutation pathways exist.

---

## F. Clinical Boundary Findings
- E.8.8.2 canonical clinical boundary remains frozen and fully isolated from legacy visits.

---

## G. Failure Matrix

| Failure Point | Local State | Outbox State | Remote State | Recovery |
|---|---|---|---|---|
| Before Room transaction | Clean | None | None | None needed |
| During Room transaction | Rolled back | None | None | Room transaction rollback |
| After Room commit | Committed | Pending | Unsent | App retry / SyncWorker |
| After PendingPush creation | Committed | Committed | Unsent | SyncWorker retry |
| During Firestore write | Committed | Committed | Failed/Partial | Outbox retry |
| After Firestore success | Committed | Acknowledged/Deleted | Committed | Synchronized |

---

## H. UseCase vs Outbox vs Tenant Risk Comparison

| Criterion | UseCase Extraction | Transactional Outbox Hardening |
|---|---|---|
| Correctness impact | Medium | High |
| Data-loss risk | Low | Medium |
| Crash vulnerability | Low | Medium |
| Offline reliability | Low | High |
| Architectural blast radius | Large | Moderate |
| Minimum safe change | High complexity | Targeted outbox alignment |

---

## I. Selected E.8.9 Option
### **OPTION B — TRANSACTIONAL OUTBOX FIRST**

---

## J. Why This Is the Highest-Value Problem
- Offline durability and bulletproof sync retry guarantees protect clinical and financial data integrity during intermittent connectivity or abrupt process termination.

---

## K. Minimum Architectural Direction
- Ensure every transactional mutation that requires remote synchronization inserts its `PendingPush` record within the exact same Room database transaction as the primary business entity.

---

## L. Required Implementation Sequence
1. Audit outbox insertion sites.
2. Align `TransactionCoordinator` and `LedgerEngine` write paths to guarantee single-transaction outbox enqueuing.
3. Verify offline sync retry and idempotency.

---

## M. Regression Requirements
- Preserve all E.8.8.2 frozen invariants (`UNSPECIFIED_PROSTHO`, `UNSPECIFIED_APPLIANCE`, `UNSPECIFIED_GENERAL`, zero-Visit creation, idempotency, crash recovery, ledger invariance, tenant isolation, and all 47+ unit tests).

---

## N. Explicit Non-Goals
- No UI redesign.
- No schema changes.
- No legacy model modifications.
- No general refactoring of unrelated repositories.

---

## O. FINAL STATUS
**READY FOR E.8.9 IMPLEMENTATION DESIGN**
