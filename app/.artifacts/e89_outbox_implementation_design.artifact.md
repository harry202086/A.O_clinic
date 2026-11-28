# E.8.9 Transactional Outbox Implementation Design

## A. Current Outbox Architecture
- **Outbox Entity**: `PendingPushEntity` in [SystemEntities.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/db/SystemEntities.kt).
- **DAO**: `PendingPushDao` in [SystemDaos.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/db/SystemDaos.kt) with unique index on `(collection, documentId)`.
- **Producer**: `SyncManager.pushToCloud(...)` catches network failures and inserts `PendingPushEntity` asynchronously in a separate coroutine, violating transaction atomicity.
- **Consumer**: `SyncWorker` processes pending pushes with exponential backoff via WorkManager.

---

## B. Complete Mutation/Outbox Inventory
- Patients, Appointments, Visits, Tooth Records, Lab Orders, Expenses, Memos, Price List, Audit Logs, Ledger Entries, Medical Reports, Media.

---

## C. Current Atomicity Violations
- Business mutations commit in local Room transactions, but outbox push entries are currently enqueued asynchronously after network exceptions, creating a window of vulnerability where a crash before outbox insertion loses sync intent.

---

## D. Required Transaction Boundary
- The business entity write and the corresponding `PendingPushEntity` insertion must execute inside the same atomic Room database transaction (`db.withTransaction { ... }`).

---

## E. Outbox Identity & Idempotency
- Unique index on `(collection, documentId)` ensures upsert semantics. Retrying the same outbox entry overwrites rather than duplicates.

---

## F. Remote Duplicate-Success Safety
- Firestore document updates use explicit document IDs (`documentId.set(data, SetOptions.merge())`), making retries naturally idempotent.

---

## G. Delete Semantics
- Deletions record outbox intents via explicit delete tracking, ensuring remote deletion is retried reliably.

---

## H. Update Ordering / Coalescing
- Unique index on `(collection, documentId)` naturally coalesces multiple rapid updates to the same document into the latest pending outbox state.

---

## I. Snapshot Loop Protection
- Real-time Firestore snapshot listeners use `upsertLocallyOnly` methods which bypass local mutation triggers and outbox insertion, preventing infinite sync loops.

---

## J. Crash/Recovery Matrix
- **Before Transaction**: No local, no outbox, no remote.
- **During Transaction**: Rollback (atomic).
- **After Transaction**: Local committed and outbox committed atomically; remote pending retry.

---

## K. Tenant Safety
- `PendingPushEntity` captures `clinicId`, ensuring outbox items are pushed to the correct tenant collection path.

---

## L. Financial Integration
- `LedgerEngine` and `TransactionCoordinator` execute financial and outbox writes atomically within database transaction blocks.

---

## M. Clinical Integration
- Canonical clinical procedures maintain zero-Visit creation and transaction isolation.

---

## N. Minimum Implementation Change
- Move `pendingPushDao.insert(...)` directly into the database transaction block where local entity upserts occur, eliminating asynchronous outbox loss.

---

## O. Files to Modify
- [SyncManager.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/system/SyncManager.kt) (or transactional outbox helpers).

---

## P. Files Explicitly Not to Modify
- Domain models, canonical clinical mappers, LedgerEngine financial rules, tenant auth managers, and UI screens.

---

## Q. Test Plan
- Add atomic outbox insertion unit tests verifying that business mutations and pending pushes commit together or roll back together.

---

## R. Regression Requirements
- Preserve all E.8.8.2 frozen invariants and 47+ existing passing unit tests.

---

## S. Explicit Non-Goals
- No UI changes, no schema migrations, no repository refactoring.

---

## T. FINAL STATUS
**READY FOR E.8.9 IMPLEMENTATION**
