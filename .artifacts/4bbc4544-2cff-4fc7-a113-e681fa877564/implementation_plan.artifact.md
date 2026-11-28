# P3-02 Procedure Workspace UX Implementation Plan

Implementation of the new parallel Procedure Workspace system in accordance with the locked P3-02 Product Contract and UX Contract.

## User Review Required

> [!IMPORTANT]
> - The new Procedure Workspace system operates alongside existing forms without modifying any legacy code or legacy routes.
> - All 14 legacy procedure forms remain untouched.
> - Encounter resolution strictly preserves P2-02 semantics: multiple `ARRIVED` appointments surface a conflict state that requires explicit user appointment selection.
> - Completed procedures cannot be cancelled directly in the Workspace.
> - Posted charges are immutable.

## Proposed Changes

### New Workspace Architecture Package (`com.aoclinic.ui.screens.workspace`)

#### [NEW] [ProcedureWorkspaceUiState.kt](file:///D:/New%20folder%20(4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/workspace/ProcedureWorkspaceUiState.kt)
State data models representing canonical context, encounter conflict state, capability states, clinical details, financial posting, lab orders, and sync state.

#### [NEW] [ProcedureWorkspaceVm.kt](file:///D:/New%20folder%20(4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/workspace/ProcedureWorkspaceVm.kt)
ViewModel managing workspace lifecycle (`CREATE`, `EDIT`, `SAVE`, `COMPLETE`, `CANCEL`, `REACTIVATE`), canonical context resolution, P2-02 appointment conflict resolution, capability-based authorization, and cost immutability checks.

#### [NEW] [ProcedureWorkspaceScreen.kt](file:///D:/New%20folder%20(4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/workspace/ProcedureWorkspaceScreen.kt)
Top-level Composable Host for the unified Procedure Workspace.

#### [NEW] [ProcedureWorkspaceShell.kt](file:///D:/New%20folder%20(4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/workspace/components/ProcedureWorkspaceShell.kt)
Shared frame UI hosting header, context bar, tabs, clinical module forms, financial card, and action bar.

#### [NEW] [WorkspaceHeaderBar.kt](file:///D:/New%20folder%20(4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/workspace/components/WorkspaceHeaderBar.kt)
Header component displaying patient info, tooth/site, visit ID, treatment case badge, procedure type chip, and sync state badge.

#### [NEW] [WorkspaceContextBar.kt](file:///D:/New%20folder%20(4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/workspace/components/WorkspaceContextBar.kt)
Context bar displaying financial posting warning banner, read-only capability warning, and P2-02 appointment conflict prompt.

#### [NEW] [FinancialPostingSummaryCard.kt](file:///D:/New%20folder%20(4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/workspace/components/FinancialPostingSummaryCard.kt)
Financial summary component rendering price variant selector, base cost, lab fee summary, net charge calculation, and posting lock badge.

#### [NEW] [WorkspaceActionBar.kt](file:///D:/New%20folder%20(4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/workspace/components/WorkspaceActionBar.kt)
Action bar rendering primary CTAs (`Save Active`, `Complete Procedure`, `Cancel Procedure` [with COMPLETED block], `Reactivate Procedure`).

#### [NEW] 10 Clinical Workspace Modules (`com.aoclinic.ui.screens.workspace.modules`)
- `RestorativeWorkspaceModule.kt`
- `EndodonticWorkspaceModule.kt`
- `ProsthodonticWorkspaceModule.kt`
- `SurgicalWorkspaceModule.kt`
- `PeriodontalWorkspaceModule.kt`
- `AppliancePediatricWorkspaceModule.kt`
- `TmdWorkspaceModule.kt`
- `GenericDiagnosticWorkspaceModule.kt`
- `PrescriptionWorkspaceModule.kt`
- `ReferralWorkspaceModule.kt`

### Minimal Integration & Navigation

#### [MODIFY] [Routes.kt](file:///D:/New%20folder%20(4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/nav/Routes.kt)
Add `PROCEDURE_WORKSPACE` route constant and helper function.

#### [MODIFY] [AppNavGraph.kt](file:///D:/New%20folder%20(4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/nav/AppNavGraph.kt)
Add composable destination for `PROCEDURE_WORKSPACE`.

### Unit Tests

#### [NEW] [ProcedureWorkspaceContractTest.kt](file:///D:/New%20folder%20(4)/AO_clinic_UI2_fixedChart_Gradle9/app/src/test/java/com/aoclinic/workspace/ProcedureWorkspaceContractTest.kt)
Unit tests for canonical context validation, encounter conflict handling, capability checks, cost lock, and cancellation rules.

---

## Verification Plan

### Automated Tests
- Run `app:assembleDebug` to verify project compilation.
- Run `ProcedureWorkspaceContractTest` and existing clinical unit tests.

### Manual Verification
- Code analysis and static verification against contract invariants.
