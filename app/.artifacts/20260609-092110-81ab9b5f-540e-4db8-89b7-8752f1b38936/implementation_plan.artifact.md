# Redesign ProcedureScreen and Forms Wrapper

Redesign the `ProcedureScreen.kt` and its wrapper around forms to match a new design system with specific colors (`Ink`, `Cyan`, `Green`, `Red`) and components (`AOClinicCard`, `AOClinicButton`, `StatusBadge`, `MoneyText`).

## Proposed Changes

### ViewModel

#### [ProcedureVm.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/ProcedureVm.kt)

- Add `onSave(status: RecordStatus)` to handle the save action from the screen.
- Add `debt: StateFlow<Double>` to observe the patient's outstanding debt.
- Ensure `isLoading`, `resolvedCost`, and `availableVariants` are correctly exposed.

```kotlin
// In ProcedureVm.kt
val debt = _uiState.flatMapLatest { state ->
    state.patient?.id?.let { repo.patientFinanceFlow(it) } ?: flowOf(null)
}.map { it?.outstandingDebt ?: 0.0 }
    .stateIn(viewModelScope, SharingStarted.Eagerly, 0.0)

fun onSave(status: RecordStatus) {
    viewModelScope.launch {
        _uiState.update { it.copy(isLoading = true) }
        try {
            saveRecord(
                existingId = _uiState.value.currentRecord?.id,
                visitId = _currentVisitId.value ?: "",
                toothNumber = currentToothNumber,
                procedureType = _uiState.value.currentRecord?.procedureType ?: ProcedureType.FOLLOW_UP,
                status = status,
                details = _uiState.value.procedureDetails,
                cost = _uiState.value.resolvedCost,
                discount = 0.0, // Managed by forms internally
                refund = 0.0
            )
        } finally {
            _uiState.update { it.copy(isLoading = false) }
        }
    }
}
```

---

### UI Components & Screen

#### [ProcedureScreen.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/ui/screens/ProcedureScreen.kt)

- Set `Scaffold` background to `Ink`.
- Implement `DetailTopBar` with `StatusBadge` and delete action.
- Add **PATIENT STRIP**: Avatar + Name + Debt (if > 0).
- Add **FORM AREA**: `ProcedureFormDispatcher` wrapped in `AOClinicCard`.
- Add **COST DISPLAY**: Strip with `resolvedCost` and price variants chips.
- Add **STATUS BUTTONS**: 3 toggle buttons (Planned, In Progress, Completed).
- Add **SAVE BUTTON**: Primary button with loading state.
- Add **SESSIONS SECTION**: Card with session list and add session button.
- Add **ADD SESSION BOTTOM SHEET**: Modal for adding treatment sessions.

```kotlin
// Layout Structure
Scaffold(containerColor = Ink) {
    Column {
        PatientStrip()
        AOClinicCard { ProcedureFormDispatcher() }
        CostDisplayStrip()
        StatusSelectionRow()
        SaveButton()
        SessionsSection()
    }
}
```

## Verification Plan

### Automated Tests
- N/A (UI-heavy redesign)

### Manual Verification
1. Open any procedure for a patient.
2. Verify the new layout matches the requested styles (Ink background, Green/Cyan accents).
3. Verify the Patient Strip shows debt if applicable.
4. Interact with the Status Buttons and verify they toggle correctly.
5. Click "Add Session" and verify the bottom sheet appears with description, amount, and method.
6. Save a procedure and verify it updates correctly in the system.
7. Verify the Cost Display shows variants if the procedure has multiple pricing options.
