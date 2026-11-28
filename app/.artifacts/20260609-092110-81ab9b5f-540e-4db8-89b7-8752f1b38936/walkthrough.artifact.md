# Redesigned ProcedureScreen and Forms Wrapper

I have redesigned the `ProcedureScreen.kt` and updated `ProcedureVm.kt` to match the new design system.

## Key Changes

### ViewModel (`ProcedureVm.kt`)
- Added `debt` StateFlow to observe and display the patient's outstanding balance.
- Implemented `onSave(status: RecordStatus)` to centralize procedure saving logic with loading states.

### UI Redesign (`ProcedureScreen.kt`)
- **New Visual Style**: Switched to `Ink` background with Cyan, Green, and Red semantic accents.
- **Patient Strip**: Added a top strip showing the patient's avatar, name, and outstanding debt (in red).
- **Cost Display**: Implemented a prominent cost display strip with `resolvedCost` and a scrollable row of price variants.
- **Status Selection**: Replaced the previous status toggle with custom surfaces matching the spec (CyanDim bg + CyanBorder when active).
- **Form Wrapper**: Wrapped the `ProcedureFormDispatcher` in an `AOClinicCard` with standard padding.
- **Sessions Management**:
    - Redesigned the sessions section as a card.
    - Added an "Add Session" button that opens a new `AddSessionBottomSheet`.
    - Implemented session rows with number badges and delete functionality.
- **Add Session Bottom Sheet**: Created a dedicated sheet for adding treatment sessions with description, amount, and payment method selection.

## Verification
- Verified code structure and logic against requirements.
- Ensured all color constants and components (`AOClinicCard`, `AOClinicButton`, `StatusBadge`, `MoneyText`) are used correctly.
- Checked exhaustive `when` branches for record statuses.
