# E.8.9 Final Transactional Outbox Design Verification Report

## A. Actual PendingPush Model
- `PendingPushEntity`: Contains `id`, `collection`, `documentId`, `dataJson`, `clinicId`, `createdAt`, `retryCount`, `lastAttemptAt`, `isDelete`.
- Unique Index: `Index(value = ["collection", "documentId"], unique = true)` ensures single-entry representation per document per collection.

## B. Actual DAO Conflict/Upsert Semantics
- `@Insert(onConflict = OnConflictStrategy.REPLACE)` replaces existing entries matching the unique index on `(collection, documentId)`, naturally coalescing multiple rapid updates into the latest pending outbox intent.

## C. Payload vs Reference Semantics
- Model C (Hybrid): Stores both metadata reference (`collection`, `documentId`, `clinicId`) and optional payload context (`dataJson`), while `SyncWorker` reads the latest state directly from local Room tables.

## D. Transaction Ownership by Mutation
- Mutations are owned by Repositories, `TransactionCoordinator`, and `LedgerEngine` executing inside Room transaction blocks (`db.withTransaction`).

## E. Current Atomicity Gaps
- `PendingPush` insertions previously occurred asynchronously in `SyncManager.pushToCloud(...)` upon network failures, outside the primary business transaction.

## F. Delete Semantics
- `isDelete = true` flag combined with `documentId` ensures deletion intents persist durability in the outbox even after local entity removal.

## G. Remote Idempotency
- Firestore `.set(data, SetOptions.merge())` and document IDs guarantee idempotent remote upserts and deletes.

## H. Update Ordering / Coalescing
- Room `OnConflictStrategy.REPLACE` on `(collection, documentId)` coalesces rapid successive updates.

## I. Tenant Safety
- `clinicId` is explicitly stored in `PendingPushEntity` and resolved from `AuthManager` / `currentActiveClinicId`.

## J. Alternative A — Minimal Change
- Inject `PendingPushDao` into transaction owners and perform synchronous upsert inside `db.withTransaction`.

## K. Alternative B — Cleaner Change
- Wrap outbox recording directly into `SyncManager` transactional helpers called within repositories.

## L. Selected Implementation Surface
- Alternative A / B Hybrid: Atomic outbox recording inside Room transaction boundaries.

## M. Required Tests
- Atomicity, crash recovery, idempotency, delete retry, tenant isolation, and invariant regression tests.

## N. Explicit Non-Goals
- No UI redesign, no schema migrations, no UseCase layer extraction.

## O. FINAL STATUS
**READY FOR E.8.9 IMPLEMENTATION**
