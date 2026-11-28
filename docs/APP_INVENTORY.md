# Application Inventory

## 1) ROUTES
splash | SplashScreen | ui/screens/SplashScreen.kt | none | AppNavGraph.kt:47 | OWNER, SPECIALIST, ASSISTANT, RECEPTION
login | LoginScreen | ui/screens/LoginScreen.kt | AuthVm | AppNavGraph.kt:58 | All (unauthenticated)
dashboard | DashboardScreen | ui/screens/DashboardScreen.kt | DashboardVm | AppNavGraph.kt:70 | OWNER, SPECIALIST
daily_settlement | DailySettlementScreen | ui/screens/DailySettlementScreen.kt | DailySettlementVm | AppNavGraph.kt:82 | OWNER
today_schedule | AppointmentHubScreen | ui/screens/AppointmentHubScreen.kt | none | AppNavGraph.kt:94 | OWNER, SPECIALIST, ASSISTANT, RECEPTION
assistant_dashboard | AssistantDashboardScreen | ui/screens/AssistantDashboardScreen.kt | none | AppNavGraph.kt:105 | ASSISTANT, RECEPTION
assistant_appointments | AppointmentHubScreen | ui/screens/AppointmentHubScreen.kt | none | AppNavGraph.kt:119 | ASSISTANT, RECEPTION
all_appointments | AppointmentHubScreen | ui/screens/AppointmentHubScreen.kt | none | AppNavGraph.kt:131 | OWNER, SPECIALIST, ASSISTANT, RECEPTION
patients?walletsOnly={walletsOnly} | PatientsScreen | ui/screens/PatientsScreen.kt | PatientsVm | AppNavGraph.kt:143 | OWNER, SPECIALIST, ASSISTANT, RECEPTION
add_patient | PatientFormScreen | ui/screens/PatientFormScreen.kt | none | AppNavGraph.kt:156 | OWNER, SPECIALIST, ASSISTANT, RECEPTION
edit_patient/{patientId} | PatientFormScreen | ui/screens/PatientFormScreen.kt | none | AppNavGraph.kt:168 | OWNER, SPECIALIST, ASSISTANT, RECEPTION
patient_profile/{patientId}?appointmentId={appointmentId} | PatientProfileScreen | ui/screens/patient/PatientProfileScreen.kt | PatientProfileVm | AppNavGraph.kt:179 | OWNER, SPECIALIST, ASSISTANT, RECEPTION
patient_history/{patientId} | PatientHistoryScreen | ui/screens/PatientHistoryScreen.kt | none | AppNavGraph.kt:216 | OWNER, SPECIALIST
patient_finance_full/{patientId} | PatientFinanceScreen | ui/screens/PatientFinanceScreen.kt | none | AppNavGraph.kt:228 | OWNER, SPECIALIST
patient_gallery_full/{patientId} | PatientGalleryFullScreen | ui/screens/PatientGalleryFullScreen.kt | none | AppNavGraph.kt:239 | OWNER, SPECIALIST
wallet_statement/{patientId} | WalletStatementScreen | ui/screens/WalletStatementScreen.kt | WalletVm | AppNavGraph.kt:250 | OWNER, SPECIALIST
new_visit/{patientId} | NewVisitScreen | ui/screens/NewVisitScreen.kt | NewVisitVm | AppNavGraph.kt:259 | OWNER, SPECIALIST
chart/{patientId}/{visitId}?procedures={procedures}&appointmentId={appointmentId} | ChartScreen | ui/screens/ChartScreen.kt | ChartVm | AppNavGraph.kt:272 | OWNER, SPECIALIST
procedure/{visitId}/{toothNumber}/{procedureType}?units={units}&patientId={patientId}&appointmentId={appointmentId} | ProcedureScreen | ui/screens/ProcedureScreen.kt | ProcedureVm | AppNavGraph.kt:294 | OWNER, SPECIALIST
procedure_workspace/{visitId}/{toothNumber}/{procedureType}?units={units}&patientId={patientId}&appointmentId={appointmentId}&recordId={recordId}&contextId={contextId} | ProcedureWorkspaceScreen | ui/screens/workspace/ProcedureWorkspaceScreen.kt | ProcedureWorkspaceVm | AppNavGraph.kt:320 | OWNER, SPECIALIST
calendar | AppointmentHubScreen | ui/screens/AppointmentHubScreen.kt | none | AppNavGraph.kt:351 | OWNER, SPECIALIST, ASSISTANT, RECEPTION
appointment_hub | AppointmentHubScreen | ui/screens/AppointmentHubScreen.kt | none | AppNavGraph.kt:361 | OWNER, SPECIALIST, ASSISTANT, RECEPTION
financial_center | FinancialCenterScreen | ui/screens/FinancialCenterScreen.kt | none | AppNavGraph.kt:371 | OWNER
statistics | FinancialCenterScreen | ui/screens/FinancialCenterScreen.kt | none | AppNavGraph.kt:387 | OWNER
debt_details | DebtDetailsScreen | ui/screens/DebtDetailsScreen.kt | DebtDetailsVm | AppNavGraph.kt:403 | OWNER
expenses | ExpensesScreen | ui/screens/ExpensesScreen.kt | ExpensesVm | AppNavGraph.kt:413 | OWNER
doctor_revenue_details/{doctorUid} | DoctorRevenueDetailsScreen | ui/screens/DoctorRevenueDetailsScreen.kt | DoctorRevenueVm | AppNavGraph.kt:418 | OWNER
lab_orders?patientId={patientId}&labOrderId={labOrderId} | LabTrackerScreen | ui/screens/LabTrackerScreen.kt | LabVm | AppNavGraph.kt:426 | OWNER, SPECIALIST, ASSISTANT
pathology_tracker | PathologyTrackerScreen | ui/screens/PathologyTrackerScreen.kt | PathologyVm | AppNavGraph.kt:438 | OWNER, SPECIALIST
clinical_analytics | ClinicalAnalyticsScreen | ui/screens/ClinicalAnalyticsScreen.kt | ClinicalAnalyticsVm | AppNavGraph.kt:440 | OWNER, SPECIALIST
gallery/{patientId} | PatientGalleryScreen | ui/screens/PatientGalleryScreen.kt | none | AppNavGraph.kt:447 | OWNER, SPECIALIST
settings | SettingsScreen | ui/screens/SettingsScreen.kt | SettingsVm | AppNavGraph.kt:457 | OWNER, SPECIALIST
edit_profile | EditProfileScreen | ui/screens/EditProfileScreen.kt | none | AppNavGraph.kt:465 | OWNER, SPECIALIST
manage_clinics | ManageClinicsScreen | ui/screens/ManageClinicsScreen.kt | ManageClinicsVm | AppNavGraph.kt:466 | OWNER
manage_doctors | ManageDoctorsScreen | ui/screens/ManageDoctorsScreen.kt | ManageDoctorsVm | AppNavGraph.kt:467 | OWNER
add_assistant | AddAssistantScreen | ui/screens/AddAssistantScreen.kt | none | AppNavGraph.kt:468 | OWNER
settings_security | SecuritySettingsScreen | ui/screens/SecuritySettingsScreen.kt | SecurityVm | AppNavGraph.kt:469 | OWNER
settings_backup | BackupSettingsScreen | ui/screens/BackupSettingsScreen.kt | none | AppNavGraph.kt:470 | OWNER
audit_logs | AuditScreen | ui/screens/AuditScreen.kt | AuditVm | AppNavGraph.kt:472 | OWNER
price_list | PriceListScreen | ui/screens/PriceListScreen.kt | PriceListVm | AppNavGraph.kt:477 | OWNER

## 2) SCREENS NOT IN THE NAV GRAPH
BackupV2Card | ui/screens/backup/components/BackupV2Card.kt | 141 | BackupSettingsScreen.kt
ExistingLabOrderDialog | ui/screens/lab/ExistingLabOrderDialog.kt | 93 | ProcedureWorkspaceScreen.kt
LabComponents | ui/screens/lab/LabComponents.kt | 983 | LabTrackerScreen.kt
DigitalConsentDialog | ui/screens/patient/DigitalConsentDialog.kt | 236 | PatientProfileScreen.kt
PatientClinicalTab | ui/screens/patient/PatientClinicalTab.kt | 1477 | PatientProfileScreen.kt
PatientCommandCenterHeader | ui/screens/patient/PatientCommandCenterHeader.kt | 173 | PatientProfileScreen.kt
PatientDialogs | ui/screens/patient/PatientDialogs.kt | 146 | PatientProfileScreen.kt
PatientFinancialCard | ui/screens/patient/PatientFinancialCard.kt | 215 | PatientProfileScreen.kt
PatientHistoryTab | ui/screens/patient/PatientHistoryTab.kt | 222 | PatientProfileScreen.kt
PatientInfoCard | ui/screens/patient/PatientInfoCard.kt | 157 | PatientProfileScreen.kt
PatientLongitudinalDialogs | ui/screens/patient/PatientLongitudinalDialogs.kt | 279 | PatientProfileScreen.kt
PatientLongitudinalSummaryCard | ui/screens/patient/PatientLongitudinalSummaryCard.kt | 430 | PatientProfileScreen.kt
LegacyIntakeCard | ui/screens/patient/components/LegacyIntakeCard.kt | 73 | PatientProfileScreen.kt
AppointmentDialogs | ui/screens/procedure/AppointmentDialogs.kt | 140 | AppointmentHubScreen.kt
ProcedureComponents | ui/screens/procedure/ProcedureComponents.kt | 613 | ProcedureScreen.kt
ProcedureFormDispatcher | ui/screens/procedure/ProcedureFormDispatcher.kt | 573 | ProcedureScreen.kt
SessionComponents | ui/screens/procedure/SessionComponents.kt | 361 | ProcedureScreen.kt
LinkedLabOrderSection | ui/screens/procedure/components/LinkedLabOrderSection.kt | 93 | ProcedureWorkspaceScreen.kt
ApplianceForm | ui/screens/procedure/forms/ApplianceForm.kt | 120 | ProcedureFormDispatcher.kt
BiopsyForm | ui/screens/procedure/forms/BiopsyForm.kt | 162 | ProcedureFormDispatcher.kt
EndoForm | ui/screens/procedure/forms/EndoForm.kt | 626 | ProcedureFormDispatcher.kt
ExtractionForm | ui/screens/procedure/forms/ExtractionForm.kt | 146 | ProcedureFormDispatcher.kt
FillingForm | ui/screens/procedure/forms/FillingForm.kt | 350 | ProcedureFormDispatcher.kt
GeneralForm | ui/screens/procedure/forms/GeneralForm.kt | 171 | ProcedureFormDispatcher.kt
PedoEndoForm | ui/screens/procedure/forms/PedoEndoForm.kt | 166 | ProcedureFormDispatcher.kt
PeriodontalForm | ui/screens/procedure/forms/PeriodontalForm.kt | 198 | ProcedureFormDispatcher.kt
PrescriptionForm | ui/screens/procedure/forms/PrescriptionForm.kt | 166 | ProcedureFormDispatcher.kt
ProsthForm | ui/screens/procedure/forms/ProsthForm.kt | 304 | ProcedureFormDispatcher.kt
ReferralForm | ui/screens/procedure/forms/ReferralForm.kt | 116 | ProcedureFormDispatcher.kt
RpdForm | ui/screens/procedure/forms/RpdForm.kt | 216 | ProcedureFormDispatcher.kt
ScalingForm | ui/screens/procedure/forms/ScalingForm.kt | 114 | ProcedureFormDispatcher.kt
TmdForm | ui/screens/procedure/forms/TmdForm.kt | 126 | ProcedureFormDispatcher.kt
FinancialPostingSummaryCard | ui/screens/workspace/components/FinancialPostingSummaryCard.kt | 166 | ProcedureWorkspaceScreen.kt
ProcedureWorkspaceShell | ui/screens/workspace/components/ProcedureWorkspaceShell.kt | 238 | ProcedureWorkspaceScreen.kt
WorkflowAccordionCard | ui/screens/workspace/components/WorkflowAccordionCard.kt | 129 | ProcedureWorkspaceScreen.kt
WorkspaceActionBar | ui/screens/workspace/components/WorkspaceActionBar.kt | 156 | ProcedureWorkspaceScreen.kt
WorkspaceContextBar | ui/screens/workspace/components/WorkspaceContextBar.kt | 183 | ProcedureWorkspaceScreen.kt
WorkspaceHeaderBar | ui/screens/workspace/components/WorkspaceHeaderBar.kt | 186 | ProcedureWorkspaceScreen.kt

## 3) VIEWMODELS
AssistantAppointmentsVm | ui/screens/AssistantAppointmentsVm.kt | AppointmentRepository, PatientRepository | appointments, isLoading, error
AssistantPaymentVm | ui/screens/AssistantPaymentVm.kt | LedgerEngine | amount, source
AuditVm | ui/screens/AuditVm.kt | AuditRepository, SessionManager, AccessPolicy | session, canViewAudit, searchQuery, logs
AuthVm | ui/screens/AuthVm.kt | AuthManager, ClinicBootstrapRepository | authState, isLoading, error
ChartVm | ui/screens/ChartVm.kt | ClinicalRepository, ToothRecordRepository | records, selectedTooth
ClinicOnboardingVm | ui/screens/ClinicOnboardingVm.kt | ClinicBootstrapRepository | clinicName, isLoading
ClinicalAnalyticsVm | ui/screens/ClinicalAnalyticsVm.kt | ClinicalRepository, PatientRepository | analytics, isLoading
DailySettlementVm | ui/screens/DailySettlementVm.kt | LedgerEngine, ClinicBootstrapRepository | settlement, entries, isLoading
DashboardVm | ui/screens/DashboardVm.kt | PatientRepository, AppointmentRepository, LedgerEngine | stats, recentPatients, appointments
DebtDetailsVm | ui/screens/DebtDetailsVm.kt | LedgerEngine, PatientRepository | debtors, totalDebt
DoctorRevenueVm | ui/screens/DoctorRevenueVm.kt | LedgerEngine, ClinicBootstrapRepository | revenueList, totalRevenue
ExpensesVm | ui/screens/ExpensesVm.kt | ExpenseRepository | expenses, totalExpenses
FinancialAnalyticsVm | ui/screens/FinancialAnalyticsVm.kt | LedgerEngine | summary, incomeList, discounts
LabVm | ui/screens/LabVm.kt | LabOrderRepository, PatientRepository | labOrders, selectedOrder
ManageClinicsVm | ui/screens/ManageClinicsVm.kt | ClinicBootstrapRepository | clinics, activeClinic
ManageDoctorsVm | ui/screens/ManageDoctorsVm.kt | ClinicBootstrapRepository, AuthManager | doctors, invites
NewVisitVm | ui/screens/NewVisitVm.kt | EncounterRepository, PatientRepository | visit, procedures, isLoading
PathologyVm | ui/screens/PathologyVm.kt | ClinicalRepository | pathologies, filter
PatientProfileVm | ui/screens/patient/PatientProfileVm.kt | PatientRepository, ClinicalRepository, ToothRecordRepository, TemplateRepo, PriceRepo, LedgerEngine, TransactionCoordinator | uiState, patient, finance, session, searchQuery, timeline, familyMembers, treatmentCases, syncStatus, records, error
PatientsVm | ui/screens/PatientsVm.kt | PatientRepository, LedgerEngine | patients, searchQuery, walletsOnly
PriceListVm | ui/screens/PriceListVm.kt | PriceListRepository | prices, isLoading
ProcedureVm | ui/screens/ProcedureVm.kt | ClinicalRepository, ToothRecordRepository, LedgerEngine, TransactionCoordinator | procedure, cost, materials, isLocked
ProcedureWorkspaceVm | ui/screens/workspace/ProcedureWorkspaceVm.kt | PatientRepository, ClinicalRepository, ToothRecordRepository, TemplateRepo, PriceRepo, LedgerEngine, TransactionCoordinator | uiState, procedureDetails, availableVariants, selectedVariant, resolvedCost, manualCostOverride, isCostLocked, currentRecord, validationError
SecurityVm | ui/screens/SecurityVm.kt | SecurityManager | securityState, isLocked
SettingsVm | ui/screens/SettingsVm.kt | ClinicBootstrapRepository, AuthManager, SecurityManager, BackupManager | settings, userProfile, clinicInfo
StatisticsVm | ui/screens/StatisticsVm.kt | PatientRepository, LedgerEngine, AppointmentRepository | stats, chartData
WalletVm | ui/screens/WalletVm.kt | LedgerEngine | wallet, statements

## 4) DATA
patients | PatientEntity | id, name, phone, clinicId | PatientDaos.kt | PatientRepository | yes, patients
visits | VisitEntity | id, patientId, clinicId, date | ClinicalDaos.kt | EncounterRepository | yes, visits
tooth_records | ToothRecordEntity | id, patientId, visitId, toothNumber, status | ClinicalDaos.kt | ToothRecordRepository | yes, tooth_records
clinical_procedures | ClinicalProcedureEntity | id, visitId, toothNumber, procedureType, lifecycle | ClinicalDaos.kt | ClinicalRepository | yes, clinical_procedures
ledger_entries | LedgerEntry | id, patientId, clinicId, type, amount | FinancialDaos.kt | LedgerEngine | yes, ledger_entries
lab_orders | LabOrderEntity | id, patientId, clinicId, procedureId, status | ClinicalDaos.kt | LabOrderRepository | yes, lab_orders
expenses | ExpenseEntity | id, clinicId, amount, category, date | FinancialDaos.kt | ExpenseRepository | yes, expenses
price_list | PriceListEntity | id, clinicId, procedureType, variant, price | FinancialDaos.kt | PriceListRepository | yes, price_list
appointments | AppointmentEntity | id, clinicId, patientId, date, status | SystemDaos.kt | AppointmentRepository | yes, appointments
audit_logs | AuditLogEntity | id, clinicId, doctorId, action, timestamp | SystemDaos.kt | AuditRepository | yes, audit_logs
patient_allergies | PatientAllergyEntity | id, patientId, allergen, severity | PatientAllergyPersistence.kt | PatientAllergyRepository | yes, patient_allergies
patient_conditions | PatientConditionEntity | id, patientId, conditionName, status | PatientConditionPersistence.kt | PatientConditionRepository | yes, patient_conditions
patient_medications | PatientMedicationEntity | id, patientId, medicationName, dosage | PatientMedicationPersistence.kt | PatientMedicationRepository | yes, patient_medications
patient_risks | PatientRiskEntity | id, patientId, riskType, description | PatientRiskPersistence.kt | PatientRiskRepository | yes, patient_risks
patient_surgical_histories | PatientSurgicalHistoryEntity | id, patientId, procedureName, date | PatientSurgicalHistoryPersistence.kt | PatientSurgicalHistoryRepository | yes, patient_surgical_histories
clinic_settings | ClinicSettingsEntity | id, clinicId, settingKey, settingValue | SystemDaos.kt | ClinicBootstrapRepository | yes, clinic_settings
note_templates | NoteTemplateEntity | id, clinicId, title, content | ClinicalDaos.kt | ClinicalTemplateRepository | yes, note_templates
memos | MemoEntity | id, clinicId, title, body | ClinicalDaos.kt | MemoRepository | yes, memos
clinic_policies | ClinicPolicyEntity | id, clinicId, policyName, enabled | SystemDaos.kt | ClinicBootstrapRepository | yes, clinic_policies
media_files | MediaEntity | id, clinicId, patientId, filePath, mediaType | ClinicalDaos.kt | ClinicalMediaRepository | yes, media_files

## 5) RELATIONS
(a) PriceListRepositoryImpl fetches price list items; ProcedureWorkspaceVm resolves variant prices; ProcedureWorkspaceScreen displays costs; LedgerEngine records procedure charges in ledger_entries.
(b) NewVisitScreen creates VisitEntity; ChartScreen/ProcedureWorkspaceScreen creates ToothRecordEntity and ClinicalProcedureEntity linked to visit; AppointmentHubScreen schedules AppointmentEntity linked to patient and visit.
(c) PatientClinicalTab and PatientHistoryTab show medical history; PatientAllergyPersistence, PatientConditionPersistence, PatientMedicationPersistence, PatientRiskPersistence, PatientSurgicalHistoryPersistence store respective records wrapped by respective repositories.
(d) SettingsScreen, SecuritySettingsScreen, BackupSettingsScreen manage settings stored in ClinicSettingsEntity/SharedPreferences; AccessPolicy and SessionManager manage user profile and roles.
(e) DashboardScreen displays summary cards (patients count, revenue, appointments, tasks) fed by DashboardVm queries over PatientRepository, AppointmentRepository, and LedgerEngine.
(f) PatientsScreen shows patient list rows with name, phone, balance; search query filters patient name/phone and walletsOnly filter restricts to patients with positive wallet balance via PatientsVm.

## 6) DESIGN SYSTEM
Theme files: Theme.kt, Color.kt, Type.kt, Shapes.kt, DesignSystem.kt, ProcedurePresentation.kt, Strings.kt under ui/theme/.
Color object names: Primary, Secondary, Background, Surface, Error, Layer1, Layer2, Layer3, Cyan, TextPrimary, TextSecondary, BorderColor.
Typography: Material3 typography defined in Type.kt.
Shared components: AOClinicButton.kt (AOClinicButton), AOClinicCard.kt (AOClinicCard), AppDrawer.kt (AppDrawer), Dialogs.kt (AODialog), FormScaffold.kt (FormScaffold), TopBar.kt (AOClinicTopBar).
Hard-coded colors and font sizes summary: Screens with hardcoded Color(0x: AddAssistantScreen(16), DoctorRevenueDetailsScreen(23), EditProfileScreen(19), PatientsScreen(6), TodayScheduleScreen(5), FillingForm(20), etc. Screens with fontSize: LabComponents(71), PatientClinicalTab(36), ClinicalAnalyticsScreen(24), ChartScreen(27), FinancialCenterScreen(36), etc.

## 7) SIZE
PatientClinicalTab.kt: 1405 lines
AppDatabase.kt: 1350 lines
Models.kt: 1309 lines
ClinicalRepository.kt: 1284 lines
LabOrderRepository.kt: 1094 lines
SyncManager.kt: 1001 lines
PatientProfileVm.kt: 952 lines
LabComponents.kt: 934 lines
PatientProfileScreen.kt: 903 lines
BackupV2Manager.kt: 886 lines
PatientRiskRepository.kt: 881 lines
Strings.kt: 878 lines
ProcedureWorkspaceVm.kt: 868 lines
BackupSettingsScreen.kt: 861 lines
LedgerEngine.kt: 847 lines

## 8) ISSUES
Hard-coded Arabic/English strings present in various UI screens instead of fully relying on Strings.kt (e.g., PatientProfileScreen.kt:515, AddAssistantScreen.kt:40).
Some screen files contain inline Color(0x...) definitions instead of theme tokens (e.g., EditProfileScreen.kt:120, AddAssistantScreen.kt:45).
Several legacy screens in ui/screens lack dedicated back navigation handling or rely solely on default popBackStack.
Duplicate appointment hub and schedule screens (`AppointmentHubScreen.kt`, `TodayScheduleScreen.kt`, `AllAppointmentsScreen.kt`).
Extremely large monolithic screen and repository files exceeding 1000 lines (e.g. PatientClinicalTab.kt, AppDatabase.kt, ClinicalRepository.kt) making maintenance complex.
