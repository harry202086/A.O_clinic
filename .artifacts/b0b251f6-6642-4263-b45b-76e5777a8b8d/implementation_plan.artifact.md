# Bug Fix: Procedure Save Failure and Authorization Mismatch

The root cause of the "Save" button failure in the Procedure screen is a mismatch between the new session-aware authorization system and the legacy `UserProfile`-based checks in `BaseClinicVm`. Additionally, a missing `patientId` resolution in `ProcedureVm` causes silent failures when navigating from screens that don't pass the patient ID explicitly.

## User Review Required

> [!IMPORTANT]
> This change updates the base authorization logic for all clinical and financial actions to be session-aware. It ensures that roles are fetched from the active clinic membership rather than the global user profile.

## Proposed Changes

### Core Authorization & Context

#### [MODIFY] [BaseClinicVm.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/BaseClinicVm.kt)
- Update `hasClinicalAccess()`, `hasFinancialAccess()`, and `hasOwnerAccess()` to use `hasAccess(UserRole)` which delegates to the session-aware `AuthManager.hasAccess`.
- This ensures that authorization is consistent with the `ClinicSession` established in `MainActivity`.

#### [MODIFY] [ProcedureVm.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/ProcedureVm.kt)
- Fix `onEvent(ProcedureUiEvent.LoadPatient)` to resolve the `patientId` from the `visitId` using the repository. This is critical for cases where `ProcedureScreen` is opened without an explicit `patientId`.
- Update `requestSave()` to provide explicit `validationError` if clinical access is denied, instead of returning silently.

#### [MODIFY] [PatientProfileVm.kt](file:///D:/New folder (4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/PatientProfileVm.kt)
- Remove redundant overrides of `hasClinicalAccess()` and `hasFinancialAccess()` that were still using legacy `UserProfile` checks. They will now inherit the session-aware logic from `BaseClinicVm`.

## Verification Plan

### Automated Tests
- Run `ProcedureSaveAuthorizationTest` (to be created) to verify:
  1. `requestSave` fails when session is not ready.
  2. `requestSave` succeeds when session is ready and role is SPECIALIST.
  3. `requestSave` fails when role is ASSISTANT.
- Run `ProcedurePatientResolutionTest` (to be created) to verify:
  1. `patientId` is correctly resolved from `visitId` when `LoadPatient` is called.

### Manual Verification
1. Open a procedure from the Chart (where `patientId` is passed).
2. Fill data and click Save. Verify it saves and navigates back.
3. Open a procedure via a route that might not have `patientId` (if any).
4. Verify that the Save button is reactive and provide feedback if access is denied.
