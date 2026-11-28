# E.8.9 Implementation of Remaining Outbox Gaps

Implementation of transactional outbox coverage for Appointments, Expenses, LabOrders, and Media Metadata.

## User Review Required

- **No redesign**: Existing clinical domain models and LedgerEngine semantics will be preserved.
- **Outbox Invariant**: Local mutation and PendingPush intent MUST be committed in the same Room transaction.
- **Sync Boundary**: Network calls (Firebase, Storage) will be explicitly removed from the Room transaction and performed after commit, consistent with existing patterns in `Patient`/`Visit` repositories.
- **No binary Media**: Media metadata will be covered, but binary storage sync remains out of scope for this phase.

## Proposed Changes

### [AppointmentRepositoryImpl](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/repo/AppointmentRepositoryImpl.kt)

- [MODIFY] `upsertAppointment`: Move `syncManager.pushAppointment(a)` outside of `db.withTransaction`.
- [MODIFY] `deleteAppointment`: Move `syncManager.deleteAppointment(id)` outside of `db.withTransaction`.

### [ExpenseRepository](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/repo/ExpenseRepository.kt)

- [MODIFY] `upsertExpense`: Move `syncManager.pushExpense(updated)` outside of `db.withTransaction`.
- [MODIFY] `deleteExpense`: Move `syncManager.deleteExpense(id)` outside of `db.withTransaction`.

### [ClinicalRepository](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/repo/ClinicalRepository.kt)

- [MODIFY] `upsertLabOrder`: Move `syncManager.pushLabOrder(updated)` outside of `db.withTransaction`.
- [MODIFY] `deleteLabOrder`: Move `syncManager.pushLabOrder(updated, null)` outside of `db.withTransaction`.
- [MODIFY] `upsertMedia`: Move `syncManager.pushMedia(m, null)` outside of `db.withTransaction`.
- [MODIFY] `deleteMedia`: Move `syncManager.pushMedia(updated, null)` outside of `db.withTransaction`.

## Verification Plan

### Automated Tests
- Unit/Integration tests for `upsert` and `delete` in all three repositories verifying the `PendingPush` row exists post-transaction and the repository function returns successfully.
- Transaction rollback verification via simulated DAO failures.
- Verify `clinicId` provenance for all new `PendingPush` entries.

### Manual Verification
- Verify that synchronization intents appear in the `PendingPush` table immediately after repository calls, and `SyncManager` consumes them.
