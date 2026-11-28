# Implementation Plan — Gate 7.0: Security, Authentication & Multi-Tenancy Hardening

This plan outlines the hardening of authentication, authorization, tenant isolation, clinic switching, session lifecycle, Room/Firestore security, and sync outbox integrity for A.O. Clinic 2.0.

## User Review Required

> [!IMPORTANT]
> **Zero Empty Tenant Fallback & Strict Isolation**: All tenant-scoped operations, Daos, Repositories, Sync Intents, and Firestore paths will enforce strict `clinicId` boundaries and fail closed (`IllegalArgumentException` / `SecurityException`) when tenant context or authorization is missing or invalid.

> [!IMPORTANT]
> **Attack Simulations & Test Matrix**: Comprehensive automated security tests will simulate multi-tenant attacks (cross-tenant ID substitution, `clinicId` tampering, sync worker tenant preservation across clinic switches and logouts, role revocation, and stale session cleanup).

## Proposed Changes

### 1. Domain & Security Core Infrastructure
- **[MODIFY]** [AuthManager.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/auth/AuthManager.kt) (or equivalent auth session manager):
  - Ensure strict authoritative source for User Identity, UserProfile, `clinicId`, and `role`.
  - Enforce fail-closed behavior on disabled/deleted users, expired sessions, or revoked roles.
  - Clear sensitive local state, stop sync workers, cancel Firestore listeners, and purge/lock SQLCipher / encrypted local cache on logout.

### 2. Authorization & Permission Matrix Enforcement
- **[MODIFY]** [AuthorizationManager.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/security/AuthorizationManager.kt) (or create/harden permission checker):
  - Implement explicit permission matrix checks for Patient, Clinical, Financial, Appointments, Lab, Media, and Administration domains across roles (`OWNER`, `SPECIALIST`, `ASSISTANT`, `NONE`).
  - Enforce authoritative backend/domain checks on all sensitive mutations.

### 3. Room & DAO Tenant Isolation Auditing & Hardening
- **[MODIFY]** All Entity DAOs (`PatientDao`, `ProcedureDao`, `SessionDao`, `ToothDao`, `AppointmentDao`, `LabOrderDao`, `ExpenseDao`, `LedgerDao`, `MediaDao`, `SyncIntentDao`, etc.):
  - Verify every query requires `clinicId = :clinicId`.
  - Verify all child entity ownership chains (Clinic -> Patient -> Procedure/Session/Tooth/Media/Lab/Ledger) prevent cross-tenant substitution.
  - Eliminate any empty `clinicId` fallbacks (`?: ""`, `""` defaults).

### 4. Sync & Outbox Tenant Safety
- **[MODIFY]** [SyncManager.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/sync/SyncManager.kt) and [SyncWorker.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/sync/SyncWorker.kt):
  - Ensure every `SyncIntent` carries immutable `clinicId` assigned at creation time.
  - Ensure switching clinics or logging out while sync is pending preserves original mutation tenant ownership and prevents cross-tenant execution.

### 5. Clinic Switching & Race Condition Hardening
- **[MODIFY]** Clinic switching controller / repository layer:
  - Guarantee deterministic state on rapid switching (`A -> B -> A`), concurrent syncs, and in-flight mutations.
  - Stop active Firestore listeners and clear stale Flow emitters immediately upon clinic switch or logout.

### 6. Automated & Security Attack-Style Tests
- **[NEW]** [Gate7SecurityTest.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/test/java/com/aoclinic/security/Gate7SecurityTest.kt):
  - Attack 01: Replace `clinicId` in request -> DENIED.
  - Attack 02: Use another clinic's `patientId` -> DENIED.
  - Attack 03: Use another clinic's `procedureId` -> DENIED.
  - Attack 04: Change entity `clinicId` locally -> Rejected / corrected.
  - Attack 05: Switch clinic during pending sync -> Original tenant preserved.
  - Attack 06: Logout during pending sync -> No unauthorized execution.
  - Attack 07: Downgrade role while app is open -> Privileged mutation denied.
  - Attack 08: Replay old financial `SyncIntent` -> Idempotent & authorized.
  - Attack 09: Replay old clinical `SyncIntent` under another clinic -> DENIED.
  - Attack 10: Attempt direct DAO query without tenant scope -> Impossible / safely rejected.

## Verification Plan

### Automated Tests
- Run `gradle_build("app:testDebugUnitTest")` covering `Gate7SecurityTest` and existing domain/ledger tests.

### Human Acceptance Tests
- HAT-01 through HAT-10 covering tenant isolation, clinic switching, sync during switch, logout, re-login, role revocation, and cross-tenant access attempts.
