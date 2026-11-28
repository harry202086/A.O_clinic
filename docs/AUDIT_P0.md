# P0 Audit: Old Procedure Screen and Gallery/History Screens

## 1) CALLERS
Routes.PROCEDURE | AppNavGraph.kt:293 | Navigated to via Routes.resolveProcedureNavigation when isSupportedDomain is false
Routes.resolveProcedureNavigation | AppNavGraph.kt:184 | PatientProfileScreen onOpenProcedure
Routes.resolveProcedureNavigation | AppNavGraph.kt:215 | PatientHistoryScreen onOpenProcedure
Routes.resolveProcedureNavigation | AppNavGraph.kt:280 | ChartScreen onEditProcedure
Routes.resolveProcedureNavigation | AppNavGraph.kt:283 | ChartScreen onAddProcedure
Routes.resolveProcedureNavigation | AppNavGraph.kt:287 | ChartScreen onMultiAddProcedure
Routes.resolveProcedureNavigation | PatientClinicalTab.kt:118 | Clinical tab onOpenProcedure
Routes.resolveProcedureNavigation | PatientClinicalTab.kt:256 | Clicking active procedure record
Routes.resolveProcedureNavigation | PatientHistoryTab.kt:81 | Timeline history item onOpenProcedure
Routes.resolveProcedureNavigation | ToothInspectorSheet.kt:333 | Inspector sheet open procedure action
Routes.resolveProcedureNavigation | ToothInspectorSheet.kt:405 | Inspector sheet secondary open procedure action
resolveProcedureNavigation condition | Routes.kt:62 | Chooses old screen when type is null or type not in isSupportedDomain (MISSING, EXISTING_PROSTHO, HOSPITAL_REFERRAL, DRUG_PRESCRIPTION)
Routes.GALLERY | AppNavGraph.kt:440 | Drawer menu and patient menu navigation
Routes.PATIENT_GALLERY_FULL | AppNavGraph.kt:240 | PatientProfileScreen.kt (AppNavGraph.kt:186) and PatientGalleryScreen.kt:448 (onOpenMedia)
Routes.PATIENT_HISTORY | AppNavGraph.kt:207 | PatientProfileScreen.kt and drawer navigation

## 2) COVERAGE
FILLING | Workspace: yes (RestorativeWorkspaceModule) | Old: yes (FillingForm.kt)
RCT | Workspace: yes (EndodonticWorkspaceModule) | Old: yes (EndoForm.kt)
EXTRACTION | Workspace: yes (SurgicalWorkspaceModule) | Old: yes (ExtractionForm.kt)
PULPOTOMY | Workspace: yes (EndodonticWorkspaceModule) | Old: yes (PedoEndoForm.kt)
PULPECTOMY | Workspace: yes (EndodonticWorkspaceModule) | Old: yes (PedoEndoForm.kt)
SCALING | Workspace: yes (PeriodontalWorkspaceModule) | Old: yes (ScalingForm.kt)
CROWN | Workspace: yes (ProsthodonticWorkspaceModule) | Old: yes (ProsthForm.kt)
BRIDGE | Workspace: yes (ProsthodonticWorkspaceModule) | Old: yes (ProsthForm.kt)
RPD | Workspace: yes (RestorativeWorkspaceModule) | Old: yes (RpdForm.kt)
COMPLETE_DENTURE | Workspace: yes (ProsthodonticWorkspaceModule) | Old: yes (ProsthForm.kt)
ENDO_REtreatment | Workspace: yes (EndodonticWorkspaceModule) | Old: yes (EndoForm.kt)
FOLLOW_UP | Workspace: yes (GenericDiagnosticWorkspaceModule) | Old: yes (GeneralForm.kt)
VENEER | Workspace: yes (ProsthodonticWorkspaceModule) | Old: yes (ProsthForm.kt)
BLEACHING | Workspace: yes (GenericDiagnosticWorkspaceModule) | Old: yes (GeneralForm.kt)
GINGIVECTOMY | Workspace: yes (PeriodontalWorkspaceModule) | Old: yes (ExtractionForm.kt)
DEEP_SCALING | Workspace: yes (PeriodontalWorkspaceModule) | Old: yes (ScalingForm.kt)
IMPACTED_SURGERY | Workspace: yes (SurgicalWorkspaceModule) | Old: yes (ExtractionForm.kt)
ABSESS_DRAINAGE | Workspace: yes (SurgicalWorkspaceModule) | Old: yes (ExtractionForm.kt)
FLUORIDE | Workspace: yes (AppliancePediatricWorkspaceModule) | Old: yes (GeneralForm.kt)
SEALANT | Workspace: yes (AppliancePediatricWorkspaceModule) | Old: yes (GeneralForm.kt)
RECEMENTATION | Workspace: yes (ProsthodonticWorkspaceModule) | Old: yes (GeneralForm.kt)
SPLINTING | Workspace: yes (ProsthodonticWorkspaceModule) | Old: yes (GeneralForm.kt)
NIGHT_GUARD | Workspace: yes (ProsthodonticWorkspaceModule) | Old: yes (GeneralForm.kt)
APEXIFICATION | Workspace: yes (EndodonticWorkspaceModule) | Old: yes (EndoForm.kt)
VITAL_PULP_THERAPY | Workspace: yes (EndodonticWorkspaceModule) | Old: yes (PedoEndoForm.kt)
REVASCULARIZATION | Workspace: yes (EndodonticWorkspaceModule) | Old: yes (EndoForm.kt)
PEDO_GEN | Workspace: yes (AppliancePediatricWorkspaceModule) | Old: yes (PedoEndoForm.kt)
INLAY | Workspace: yes (RestorativeWorkspaceModule) | Old: yes (ProsthForm.kt)
ONLAY | Workspace: yes (RestorativeWorkspaceModule) | Old: yes (ProsthForm.kt)
OVERLAY | Workspace: yes (RestorativeWorkspaceModule) | Old: yes (ProsthForm.kt)
ENDOCROWN | Workspace: yes (RestorativeWorkspaceModule) | Old: yes (ProsthForm.kt)
PERIODONTAL_CHART | Workspace: yes (PeriodontalWorkspaceModule) | Old: yes (PeriodontalForm.kt)
CARIES | Workspace: yes (RestorativeWorkspaceModule) | Old: yes (GeneralForm.kt)
MISSING | Workspace: no | Old: yes (GeneralForm.kt) [ONLY OLD SCREEN]
EXISTING_RESTO | Workspace: yes (RestorativeWorkspaceModule) | Old: yes (GeneralForm.kt)
EXISTING_PROSTHO | Workspace: no | Old: yes (GeneralForm.kt) [ONLY OLD SCREEN]
BIOPSY | Workspace: yes (GenericDiagnosticWorkspaceModule) | Old: yes (BiopsyForm.kt)
ORAL_LESION_DX | Workspace: yes (GenericDiagnosticWorkspaceModule) | Old: yes (BiopsyForm.kt)
TMJ_THERAPY | Workspace: yes (TmdWorkspaceModule) | Old: yes (TmdForm.kt)
JAW_FRACTURE_FIX | Workspace: yes (SurgicalWorkspaceModule) | Old: yes (ExtractionForm.kt)
HOSPITAL_REFERRAL | Workspace: no | Old: yes (ReferralForm.kt) [ONLY OLD SCREEN]
BITE_RAISING | Workspace: yes (ProsthodonticWorkspaceModule) | Old: yes (ProsthForm.kt)
OCCLUSAL_SPLINT | Workspace: yes (TmdWorkspaceModule) | Old: yes (TmdForm.kt)
SPACE_MAINTAINER | Workspace: yes (AppliancePediatricWorkspaceModule) | Old: yes (ApplianceForm.kt)
BONE_GRAFT | Workspace: yes (SurgicalWorkspaceModule) | Old: yes (ExtractionForm.kt)
GUM_GRAFT | Workspace: yes (PeriodontalWorkspaceModule) | Old: yes (PeriodontalForm.kt)
DRUG_PRESCRIPTION | Workspace: no | Old: yes (PrescriptionForm.kt) [ONLY OLD SCREEN]
IMPLANT_PLACEMENT | Workspace: yes (SurgicalWorkspaceModule) | Old: yes (GeneralForm.kt)
IMPLANT_RESTORATION | Workspace: yes (SurgicalWorkspaceModule) | Old: yes (GeneralForm.kt)
SINUS_LIFT | Workspace: yes (SurgicalWorkspaceModule) | Old: yes (GeneralForm.kt)

## 3) DEAD OR DUPLICATE
PatientGalleryFullScreen | ui/screens/PatientGalleryFullScreen.kt:8 | Redundant wrapper that delegates directly to PatientGalleryScreen
PatientHistoryScreen | ui/screens/PatientHistoryScreen.kt:15 | Standalone wrapper around PatientHistoryTabShared duplicating PatientHistoryTab
ProcedureVm | ui/screens/ProcedureVm.kt:74 | Legacy ViewModel duplicated with ProcedureWorkspaceVm
ProcedureScreen | ui/screens/ProcedureScreen.kt:35 | Legacy screen duplicated with ProcedureWorkspaceScreen
ProcedureFormDispatcher | ui/screens/procedure/ProcedureFormDispatcher.kt:15 | Form dispatcher duplicated with workspace modules
Old procedure form files | ui/screens/procedure/forms/*.kt | 14 form files duplicated with workspace modules

## 4) DEFECTS
ui/screens/PatientGalleryFullScreen.kt:8 | DEAD-CODE | Redundant wrapper screen that simply delegates to PatientGalleryScreen without extra logic | LOW
ui/screens/PatientHistoryScreen.kt:15 | DEAD-CODE | Redundant standalone screen wrapper around PatientHistoryTabShared duplicating PatientHistoryTab in PatientProfileScreen | LOW
ui/screens/procedure/ProcedureFormDispatcher.kt:143 | LOGIC | Uses ExtractionForm for GINGIVECTOMY instead of PeriodontalForm | MED
ui/screens/procedure/ProcedureFormDispatcher.kt:305 | LOGIC | Uses ExtractionForm for JAW_FRACTURE_FIX and BONE_GRAFT instead of surgical modules | MED
ui/screens/procedure/forms/EndoForm.kt:87 | MISSING-STATE | Local canal state in EndoForm resets if re-rendered without persisting in ViewModel | MED
ui/screens/procedure/forms/FillingForm.kt:120 | HARDCODED-COLOR | Inline hardcoded Color(0xFF...) values used instead of theme tokens | LOW
ui/screens/procedure/forms/ProsthForm.kt:45 | MONEY | Lab fee and material prices in ProsthForm directly override cost without auditing | HIGH
ui/screens/procedure/forms/PrescriptionForm.kt:35 | HARDCODED-TEXT | Hardcoded English string labels in prescription form instead of LocalStrings | LOW
ui/screens/procedure/forms/ReferralForm.kt:28 | HARDCODED-TEXT | Hardcoded English string labels in referral form instead of LocalStrings | LOW
ui/screens/ProcedureVm.kt:120 | MONEY | Cost calculation in legacy ProcedureVm lacks atomic transaction coordinator validation | HIGH
ui/screens/ProcedureScreen.kt:137 | SIGN-OR-LABEL | Uses .replace("_", " ") on enum names directly instead of localized display strings | LOW
ui/screens/PatientGalleryScreen.kt:110 | UX | Requires 3 taps to view an image (Tap tab -> Tap thumbnail -> Tap view); reduce to 2 taps by opening viewer directly on thumbnail tap | LOW
ui/screens/ProcedureScreen.kt:85 | UX | Requires 4 taps to save procedure (Tap tooth -> Tap type -> Tap details -> Tap save); reduce to 2 taps via direct workspace flow | MED

## 5) GALLERY
PatientGalleryScreen vs PatientGalleryFullScreen | PatientGalleryScreen shows media grid categorized by X-Rays, Photos, Documents with camera/gallery upload launchers and delete actions. PatientGalleryFullScreen is a 12-line delegate wrapper with no extra features. Keep PatientGalleryScreen because it contains the entire implementation.
PatientHistoryScreen vs PatientHistoryTab | PatientHistoryScreen is a standalone top-bar screen wrapper around PatientHistoryTabShared. PatientHistoryTab is the embedded tab inside PatientProfileScreen. Keep PatientHistoryTab for integrated patient profile UX.

## 6) REMOVAL SAFETY
Callers breaking if Routes.PROCEDURE removed | Routes.resolveProcedureNavigation fallback when isSupportedDomain is false; AppNavGraph.kt:293 route registration.
Tests breaking if Routes.PROCEDURE removed | None (no unit tests reference ProcedureVm or Routes.PROCEDURE).
Types only old screen handles | MISSING, EXISTING_PROSTHO, HOSPITAL_REFERRAL, DRUG_PRESCRIPTION.
