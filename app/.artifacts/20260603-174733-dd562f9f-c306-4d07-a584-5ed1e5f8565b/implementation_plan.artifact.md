# Update ViewModels and Screens to Simplified Financial API

The goal is to refactor the ViewModels and Screens to use the new `LedgerEngine`-based financial API (`patientFinanceFlow`, `clinicFinanceFlow`) and remove references to obsolete systems like `UnifiedFinancialProvider`, `FinancialIntegrityVm`, `HydrationTracker`, etc., which were removed in the recent database simplification (Migration 89).

## Proposed Changes

### UI ViewModels and Screens

#### [PatientProfileVm.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/PatientProfileVm.kt)

- Replace existing implementation with an updated version based on `restored_zip/PatientProfileVm.kt`.
- Remove obsolete flows from `combine()`: `observePatientFinancialProjection`, `fetchPatientEvents`, `financialSnapshot`, `healthState`.
- Add new `finance` StateFlow using `repo.patientFinanceFlow(it)`.
- Update `PatientProfileUiState` and `combine` output to use `PatientFinance`.
- Update `addPaymentInternal()` and `useWalletInternal()` to use the new `repo` methods that delegate to `LedgerEngine`.
- Remove all references to `narrativeSnapshot`, `HydrationTracker`, `SystemHealthState`, etc.

#### [PatientFinancialCard.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/patient/PatientFinancialCard.kt)

- Change parameter from `FinancialSummary` to `PatientFinance`.
- Replace summary fields with `PatientFinance` fields (`totalCharged`, `totalPaid`, `totalDiscount`, `debt`, `walletBalance`).

#### [DashboardVm.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/DashboardVm.kt)

- Replace `attentionQueue` and `stableFinance` with `debtorsList` StateFlow.
- Use `repo.clinicFinanceFlow()` to fetch debtors.
- Remove references to `SystemHealthState`, `isHydrationComplete`.

#### [DebtDetailsVm.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/DebtDetailsVm.kt)

- Replace `UnifiedFinancialProvider` usage with `repo.clinicFinanceFlow()`.
- Update mapping to `DebtorEntry`.

#### [StatisticsVm.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/StatisticsVm.kt)

- Replace `allTransactionsSinceFlow` with direct transaction queries if needed.
- Remove `SystemHealthState`, `HydrationTracker` references.

#### [ProcedureVm.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/ProcedureVm.kt)

- Update `addSessionInternal` to use `repo.recordAndDistributePayment`.
- Update `updateSessionInternal` to use `repo.recordPaymentWithTransaction`.
- Update `deleteSessionInternal` to use `repo.ledgerEngine.reverseEntry`.

#### [DailySettlementVm.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/DailySettlementVm.kt)

- Replace `allLedgerFlow()` with `repo.patientFinanceFlow(patientId)`.
- Simplify `updateSettlement()` logic.

---

### Navigation and Routes

#### [Routes.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/nav/Routes.kt)

- Remove `FINANCIAL_INTEGRITY` related constants.

#### [NavExtensions.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/nav/NavExtensions.kt)

- Remove navigation routes for `FINANCIAL_INTEGRITY_CONSOLE`.

---

### Deletions

- Delete `FinancialIntegrityConsoleScreen.kt` (if it exists).
- Delete `FinancialIntegrityVm.kt` (if it exists).

## Verification Plan

### Automated Tests
- Run `gradle build` to ensure all changes compile correctly.
- Since this is a UI-heavy refactor, I will focus on checking for any remaining unresolved symbols or type mismatches.

### Manual Verification
- Verify that `PatientFinance` data is correctly displayed in `PatientFinancialCard`.
- Verify that `debtorsList` is correctly populated on the Dashboard.
- Verify that session payments and deletions work as expected in the Procedure screen.
