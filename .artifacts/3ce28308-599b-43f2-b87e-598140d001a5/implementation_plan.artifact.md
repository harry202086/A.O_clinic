# Implementation Plan - Patch 10: Remote Push Boundary / Ledger Remote Isolation

## Proposed Changes

### [MODIFY] [LedgerEngine.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/repo/LedgerEngine.kt)
- Update `push(entry: LedgerEntry)` to be a no-op or non-blocking safety wrapper that does not compromise local transaction atomicity or fail local writes if remote push fails.
- Ensure all ledger mutations write synchronously to `ledgerDao` and `pendingPushDao` inside `db.withTransaction`.

### [NEW] [LedgerRemotePushBoundaryTest.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/test/java/com/aoclinic/security/LedgerRemotePushBoundaryTest.kt)
- Add focused test verifying local ledger mutation + PendingPush insertion persist successfully even when remote push fails or throws an exception.
