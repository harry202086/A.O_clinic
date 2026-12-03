package com.aoclinic.ui.theme

data class GeneralStrings(
    val app_name: String,
    val save: String,
    val cancel: String,
    val delete: String,
    val edit: String,
    val confirm: String,
    val back: String,
    val search: String,
    val search_placeholder: String,
    val loading: String,
    val retry: String,
    val view_all: String,
    val add: String,
    val close: String,
    val synced: String,
    val syncing: String,
    val currency: String
)

data class DashboardStrings(
    val today: String,
    val yesterday: String,
    val today_patients: String,
    val remaining: String,
    val today_revenue: String,
    val pending: String,
    val today_schedule: String,
    val week_revenue: String,
    val needs_followup: String,
    val reception: String,
    val all_today: String,
    val attended: String,
    val upcoming: String,
    val new_patient: String,
    val book_appointment: String,
    val day_summary: String,
    val all_appointments: String,
    val present: String,
    val inside: String,
    val coming: String,
    val finished: String,
    val revenue_today: String,
    val see_all: String,
    val no_apps_today: String,
    val hello_doc: String,
    val lab_work: String,
    val daily_summary: String,
    val daily_summary_desc: String,
    val calendar: String,
    val registry: String,
    val registry_title: String,
    val today_appointments: String,
    val patients_count: String,
    val directory: String
)

data class PatientStrings(
    val patients: String,
    val patient: String,
    val patients_count: String,
    val search_patient: String,
    val all_patients: String,
    val with_debt: String,
    val not_visited: String,
    val wallet: String,
    val debt: String,
    val paid: String,
    val settled: String,
    val balance: String,
    val no_patients: String,
    val no_patients_action: String,
    val last_visit: String,
    val full_name: String,
    val phone: String,
    val age: String,
    val gender: String,
    val male: String,
    val female: String,
    val address: String,
    val family_id: String,
    val search_hint: String,
    val call_patient: String,
    val all: String,
    val profile: String,
    val digital_ledger: String,
    val clinical_tab: String,
    val finance_tab: String,
    val media_tab: String,
    val family_members: String,
    val filter_all: String,
    val filter_balance: String,
    val filter_new: String,
    val filter_children: String,
    val filters_button: String,
    val archived_patients: String,
    val empty_patients_v3: String,
    val no_search_v3: String,
    val add: String,
    val call: String,
    val whatsapp: String,
    val new_appointment: String,
    val archive: String,
    val archive_confirm: String,
    val cancel: String,
    val confirm: String
)

data class PatientProfileStrings(
    val patient_profile: String,
    val clinical_record: String,
    val finance: String,
    val history: String,
    val new_payment: String,
    val new_procedure: String,
    val new_visit: String,
    val open_chart: String,
    val procedures: String,
    val no_procedures: String,
    val no_procedures_action: String,
    val total_charged: String,
    val total_paid: String,
    val total_discount: String,
    val total_refund: String,
    val discount: String,
    val wallet_balance: String,
    val debt_remaining: String,
    val transactions: String,
    val no_transactions: String,
    val transfer_case: String,
    val select_doctor: String,
    val delete_patient: String,
    val files: String,
    val medical_alerts: String,
    val visit_history: String,
    val general_visit: String,
    val open_gallery: String,
    val delete_profile_confirm: String,
    val delete_procedure_confirm: String
)

data class ProcedureStrings(
    val tooth_number: String,
    val sessions: String,
    val add_session: String,
    val session_desc: String,
    val session_amount: String,
    val procedure_cost: String,
    val diagnosis: String,
    val notes: String,
    val in_progress: String,
    val completed: String,
    val planned: String,
    val save_procedure: String,
    val cash: String,
    val card: String,
    val wallet_pay: String,
    val confirm_payment: String,
    val payment_for: String,
    val amount: String,
    val session_added: String,
    val payment_recorded: String,
    val work_done: String,
    val amount_paid: String,
    val save_active: String,
    val save_completed: String,
    val total_billed: String,
    val total_due: String,
    val edit_chart: String,
    val no_visits: String,
    val add_payment: String,
    val save_payment: String,
    val session_entry: String,
    val chief_complaint: String,
    val treatment_plan_hint: String,
    val prescription_hint: String,
    val prescription: String,
    val paid_now: String,
    val confirm_session: String,
    val clinical_entry: String,
    val forbidden_drugs_label: String,
    val quick_session: String
)

data class ChartStrings(
    val dental_chart: String,
    val upper_jaw: String,
    val lower_jaw: String,
    val permanent: String,
    val deciduous: String,
    val filling: String,
    val root_canal: String,
    val crown: String,
    val missing: String,
    val selected: String,
    val current_clinical_state: String,
    val historical_procedures: String,
    val edit_procedure: String,
    val add_procedure: String
)

data class AppointmentStrings(
    val appointments: String,
    val no_appointments: String,
    val next_step: String,
    val conflict_msg: String
)

data class LabStrings(
    val lab: String,
    val total_lab_fees: String,
    val existing_lab_order_title: String,
    val existing_lab_order_message: String,
    val open_existing_lab_order: String,
    val create_independent_lab_order: String,
    val lab_order_id: String,
    val lab_order_status: String,
    val due_date: String,
    val lab_material: String,
    val shade: String,
    val remake_cycle: String
)

data class FinanceStrings(
    val statistics: String,
    val settlement: String,
    val expenses: String,
    val doctor_revenue: String,
    val wallet_statement: String,
    val current_balance: String,
    val transaction_history: String,
    val deposit: String,
    val withdrawal: String,
    val financial_analytics: String,
    val patient_wallet: String,
    val clinic_performance: String,
    val daily_comparison: String,
    val total_debt: String,
    val total_expenses: String,
    val income_logs: String,
    val net_income: String,
    val revenue: String,
    val lab_costs: String,
    val period_income: String,
    val revenue_overview: String,
    val this_month: String,
    val apply_filter: String,
    val reset_filter: String,
    val select_range: String,
    val total_income: String
)

data class SettingStrings(
    val settings: String,
    val logout: String,
    val general_settings: String,
    val security_lock: String,
    val backup_cloud: String,
    val quick_alerts: String,
    val conditions_history: String,
    val clinical_notes: String,
    val other_materials: String,
    val settings_title: String,
    val treatment_plan: String,
    val plan_tab: String,
    val management: String,
    val total: String,
    val open: String,
    val updated: String,
    val cleared: String,
    val live: String,
    val offline: String,
    val preferences: String,
    val no_upcoming: String
)

data class MedicalStrings(
    val heart: String,
    val diabetes: String,
    val allergy: String,
    val thinners: String,
    val hepatitis: String,
    val pregnancy: String
)

data class AuthStrings(
    val enter_pin: String,
    val wrong_pin: String,
    val too_many_attempts: String
)

data class FormStrings(
    val unsaved_changes: String,
    val unsaved_changes_confirm: String,
    val discard: String,
    val keep_editing: String
)

data class ValidationStrings(
    val phone_required: String,
    val invalid_phone_format: String,
    val name_required: String,
    val name_too_short: String,
    val amount_required: String,
    val invalid_amount: String,
    val amount_negative: String
)

data class FinalizeStrings(
    val finalize_visit: String,
    val finalize_visit_confirm: String,
    val finalize: String
)

data class EmptyStrings(
    val empty_default: String,
    val empty_default_sub: String
)

data class WhatsAppStrings(
    val whatsapp_appt_reminder: String,
    val whatsapp_debt_reminder: String,
    val whatsapp_post_op: String
)

data class AdditionalStrings(
    val timeline: String,
    val time: String,
    val reason: String,
    val next_patient: String,
    val plan_next_visit: String,
    val save_open: String
)

data class HomeV2Strings(
    val collected_today: String,
    val still_owed: String,
    val appointments_today: String,
    val remaining: String,
    val done: String,
    val coming_next: String,
    val see_all: String,
    val needs_followup: String,
    val nothing_followup: String,
    val new_visit: String,
    val book_appointment: String,
    val online: String,
    val offline: String,
    val arrived: String,
    val coming: String,
    val currency_short: String,
    val backup_warning_title: String,
    val backup_warning_body: String,
    val backup_now: String,
    val greeting_morning: String,
    val greeting_evening: String
)

data class MoreV2Strings(
    val tab_home: String,
    val tab_appointments: String,
    val tab_patients: String,
    val tab_accounts: String,
    val tab_more: String,
    val clinical_analytics: String,
    val audit_logs: String,
    val archived_patients: String,
    val labs: String,
    val price_list: String,
    val expenses: String,
    val manage_doctors: String,
    val sync_status: String,
    val settings: String,
    val backup: String
)

class AppStrings(
    val general: GeneralStrings,
    val dashboard: DashboardStrings,
    val patientGroup: PatientStrings,
    val profileGroup: PatientProfileStrings,
    val procedureGroup: ProcedureStrings,
    val chartGroup: ChartStrings,
    val appointmentGroup: AppointmentStrings,
    val labGroup: LabStrings,
    val financeGroup: FinanceStrings,
    val settingGroup: SettingStrings,
    val medicalGroup: MedicalStrings,
    val authGroup: AuthStrings,
    val formGroup: FormStrings,
    val validationGroup: ValidationStrings,
    val finalizeGroup: FinalizeStrings,
    val emptyGroup: EmptyStrings,
    val whatsappGroup: WhatsAppStrings,
    val additionalGroup: AdditionalStrings,
    val homeV2: HomeV2Strings,
    val moreV2: MoreV2Strings
) {
    // General
    val app_name: String get() = general.app_name
    val save: String get() = general.save
    val cancel: String get() = general.cancel
    val delete: String get() = general.delete
    val edit: String get() = general.edit
    val confirm: String get() = general.confirm
    val back: String get() = general.back
    val search: String get() = general.search
    val search_placeholder: String get() = general.search_placeholder
    val loading: String get() = general.loading
    val retry: String get() = general.retry
    val view_all: String get() = general.view_all
    val add: String get() = general.add
    val close: String get() = general.close
    val synced: String get() = general.synced
    val syncing: String get() = general.syncing
    val currency: String get() = general.currency

    // Dashboard
    val today: String get() = dashboard.today
    val yesterday: String get() = dashboard.yesterday
    val today_patients: String get() = dashboard.today_patients
    val remaining: String get() = dashboard.remaining
    val today_revenue: String get() = dashboard.today_revenue
    val pending: String get() = dashboard.pending
    val today_schedule: String get() = dashboard.today_schedule
    val week_revenue: String get() = dashboard.week_revenue
    val needs_followup: String get() = dashboard.needs_followup
    val reception: String get() = dashboard.reception
    val all_today: String get() = dashboard.all_today
    val attended: String get() = dashboard.attended
    val upcoming: String get() = dashboard.upcoming
    val new_patient: String get() = dashboard.new_patient
    val book_appointment: String get() = dashboard.book_appointment
    val day_summary: String get() = dashboard.day_summary
    val all_appointments: String get() = dashboard.all_appointments
    val present: String get() = dashboard.present
    val inside: String get() = dashboard.inside
    val coming: String get() = dashboard.coming
    val finished: String get() = dashboard.finished
    val revenue_today: String get() = dashboard.revenue_today
    val see_all: String get() = dashboard.see_all
    val no_apps_today: String get() = dashboard.no_apps_today
    val hello_doc: String get() = dashboard.hello_doc
    val lab_work: String get() = dashboard.lab_work
    val daily_summary: String get() = dashboard.daily_summary
    val daily_summary_desc: String get() = dashboard.daily_summary_desc
    val calendar: String get() = dashboard.calendar
    val registry: String get() = dashboard.registry
    val registry_title: String get() = dashboard.registry_title
    val today_appointments: String get() = dashboard.today_appointments
    val patients_count: String get() = dashboard.patients_count
    val directory: String get() = dashboard.directory

    // Patients
    val patients: String get() = patientGroup.patients
    val patient: String get() = patientGroup.patient
    val search_patient: String get() = patientGroup.search_patient
    val all_patients: String get() = patientGroup.all_patients
    val with_debt: String get() = patientGroup.with_debt
    val not_visited: String get() = patientGroup.not_visited
    val wallet: String get() = patientGroup.wallet
    val debt: String get() = patientGroup.debt
    val paid: String get() = patientGroup.paid
    val settled: String get() = patientGroup.settled
    val balance: String get() = patientGroup.balance
    val no_patients: String get() = patientGroup.no_patients
    val no_patients_action: String get() = patientGroup.no_patients_action
    val last_visit: String get() = patientGroup.last_visit
    val full_name: String get() = patientGroup.full_name
    val phone: String get() = patientGroup.phone
    val age: String get() = patientGroup.age
    val gender: String get() = patientGroup.gender
    val male: String get() = patientGroup.male
    val female: String get() = patientGroup.female
    val address: String get() = patientGroup.address
    val family_id: String get() = patientGroup.family_id
    val search_hint: String get() = patientGroup.search_hint
    val call_patient: String get() = patientGroup.call_patient
    val all: String get() = patientGroup.all
    val profile: String get() = patientGroup.profile
    val digital_ledger: String get() = patientGroup.digital_ledger
    val clinical_tab: String get() = patientGroup.clinical_tab
    val finance_tab: String get() = patientGroup.finance_tab
    val media_tab: String get() = patientGroup.media_tab
    val family_members: String get() = patientGroup.family_members

    // Patient Profile
    val patient_profile: String get() = profileGroup.patient_profile
    val clinical_record: String get() = profileGroup.clinical_record
    val finance: String get() = profileGroup.finance
    val history: String get() = profileGroup.history
    val new_payment: String get() = profileGroup.new_payment
    val new_procedure: String get() = profileGroup.new_procedure
    val new_visit: String get() = profileGroup.new_visit
    val open_chart: String get() = profileGroup.open_chart
    val procedures: String get() = profileGroup.procedures
    val no_procedures: String get() = profileGroup.no_procedures
    val no_procedures_action: String get() = profileGroup.no_procedures_action
    val total_charged: String get() = profileGroup.total_charged
    val total_paid: String get() = profileGroup.total_paid
    val total_discount: String get() = profileGroup.total_discount
    val total_refund: String get() = profileGroup.total_refund
    val discount: String get() = profileGroup.discount
    val wallet_balance: String get() = profileGroup.wallet_balance
    val debt_remaining: String get() = profileGroup.debt_remaining
    val transactions: String get() = profileGroup.transactions
    val no_transactions: String get() = profileGroup.no_transactions
    val transfer_case: String get() = profileGroup.transfer_case
    val select_doctor: String get() = profileGroup.select_doctor
    val delete_patient: String get() = profileGroup.delete_patient
    val files: String get() = profileGroup.files
    val medical_alerts: String get() = profileGroup.medical_alerts
    val visit_history: String get() = profileGroup.visit_history
    val general_visit: String get() = profileGroup.general_visit
    val open_gallery: String get() = profileGroup.open_gallery
    val delete_profile_confirm: String get() = profileGroup.delete_profile_confirm
    val delete_procedure_confirm: String get() = profileGroup.delete_procedure_confirm

    // Procedure
    val tooth_number: String get() = procedureGroup.tooth_number
    val sessions: String get() = procedureGroup.sessions
    val add_session: String get() = procedureGroup.add_session
    val session_desc: String get() = procedureGroup.session_desc
    val session_amount: String get() = procedureGroup.session_amount
    val procedure_cost: String get() = procedureGroup.procedure_cost
    val diagnosis: String get() = procedureGroup.diagnosis
    val notes: String get() = procedureGroup.notes
    val in_progress: String get() = procedureGroup.in_progress
    val completed: String get() = procedureGroup.completed
    val planned: String get() = procedureGroup.planned
    val save_procedure: String get() = procedureGroup.save_procedure
    val cash: String get() = procedureGroup.cash
    val card: String get() = procedureGroup.card
    val wallet_pay: String get() = procedureGroup.wallet_pay
    val confirm_payment: String get() = procedureGroup.confirm_payment
    val payment_for: String get() = procedureGroup.payment_for
    val amount: String get() = procedureGroup.amount
    val session_added: String get() = procedureGroup.session_added
    val payment_recorded: String get() = procedureGroup.payment_recorded
    val work_done: String get() = procedureGroup.work_done
    val amount_paid: String get() = procedureGroup.amount_paid
    val save_active: String get() = procedureGroup.save_active
    val save_completed: String get() = procedureGroup.save_completed
    val total_billed: String get() = procedureGroup.total_billed
    val total_due: String get() = procedureGroup.total_due
    val edit_chart: String get() = procedureGroup.edit_chart
    val no_visits: String get() = procedureGroup.no_visits
    val add_payment: String get() = procedureGroup.add_payment
    val save_payment: String get() = procedureGroup.save_payment
    val session_entry: String get() = procedureGroup.session_entry
    val chief_complaint: String get() = procedureGroup.chief_complaint
    val treatment_plan_hint: String get() = procedureGroup.treatment_plan_hint
    val prescription_hint: String get() = procedureGroup.prescription_hint
    val prescription: String get() = procedureGroup.prescription
    val paid_now: String get() = procedureGroup.paid_now
    val confirm_session: String get() = procedureGroup.confirm_session
    val clinical_entry: String get() = procedureGroup.clinical_entry
    val forbidden_drugs_label: String get() = procedureGroup.forbidden_drugs_label
    val quick_session: String get() = procedureGroup.quick_session

    // Chart
    val dental_chart: String get() = chartGroup.dental_chart
    val upper_jaw: String get() = chartGroup.upper_jaw
    val lower_jaw: String get() = chartGroup.lower_jaw
    val permanent: String get() = chartGroup.permanent
    val deciduous: String get() = chartGroup.deciduous
    val filling: String get() = chartGroup.filling
    val root_canal: String get() = chartGroup.root_canal
    val crown: String get() = chartGroup.crown
    val missing: String get() = chartGroup.missing
    val selected: String get() = chartGroup.selected
    val current_clinical_state: String get() = chartGroup.current_clinical_state
    val historical_procedures: String get() = chartGroup.historical_procedures
    val edit_procedure: String get() = chartGroup.edit_procedure
    val add_procedure: String get() = chartGroup.add_procedure

    // Appointments
    val appointments: String get() = appointmentGroup.appointments
    val no_appointments: String get() = appointmentGroup.no_appointments
    val next_step: String get() = appointmentGroup.next_step
    val conflict_msg: String get() = appointmentGroup.conflict_msg

    // Lab
    val lab: String get() = labGroup.lab
    val total_lab_fees: String get() = labGroup.total_lab_fees
    val existing_lab_order_title: String get() = labGroup.existing_lab_order_title
    val existing_lab_order_message: String get() = labGroup.existing_lab_order_message
    val open_existing_lab_order: String get() = labGroup.open_existing_lab_order
    val create_independent_lab_order: String get() = labGroup.create_independent_lab_order
    val lab_order_id: String get() = labGroup.lab_order_id
    val lab_order_status: String get() = labGroup.lab_order_status
    val due_date: String get() = labGroup.due_date
    val lab_material: String get() = labGroup.lab_material
    val shade: String get() = labGroup.shade
    val remake_cycle: String get() = labGroup.remake_cycle

    // Finance screens
    val statistics: String get() = financeGroup.statistics
    val settlement: String get() = financeGroup.settlement
    val expenses: String get() = financeGroup.expenses
    val doctor_revenue: String get() = financeGroup.doctor_revenue
    val wallet_statement: String get() = financeGroup.wallet_statement
    val current_balance: String get() = financeGroup.current_balance
    val transaction_history: String get() = financeGroup.transaction_history
    val deposit: String get() = financeGroup.deposit
    val withdrawal: String get() = financeGroup.withdrawal
    val financial_analytics: String get() = financeGroup.financial_analytics
    val patient_wallet: String get() = financeGroup.patient_wallet
    val clinic_performance: String get() = financeGroup.clinic_performance
    val daily_comparison: String get() = financeGroup.daily_comparison
    val total_debt: String get() = financeGroup.total_debt
    val total_expenses: String get() = financeGroup.total_expenses
    val income_logs: String get() = financeGroup.income_logs
    val net_income: String get() = financeGroup.net_income
    val revenue: String get() = financeGroup.revenue
    val lab_costs: String get() = financeGroup.lab_costs
    val period_income: String get() = financeGroup.period_income
    val revenue_overview: String get() = financeGroup.revenue_overview
    val this_month: String get() = financeGroup.this_month
    val apply_filter: String get() = financeGroup.apply_filter
    val reset_filter: String get() = financeGroup.reset_filter
    val select_range: String get() = financeGroup.select_range
    val total_income: String get() = financeGroup.total_income

    // Settings
    val settings: String get() = settingGroup.settings
    val logout: String get() = settingGroup.logout
    val general_settings: String get() = settingGroup.general_settings
    val security_lock: String get() = settingGroup.security_lock
    val backup_cloud: String get() = settingGroup.backup_cloud
    val quick_alerts: String get() = settingGroup.quick_alerts
    val conditions_history: String get() = settingGroup.conditions_history
    val clinical_notes: String get() = settingGroup.clinical_notes
    val other_materials: String get() = settingGroup.other_materials
    val settings_title: String get() = settingGroup.settings_title
    val treatment_plan: String get() = settingGroup.treatment_plan
    val plan_tab: String get() = settingGroup.plan_tab
    val management: String get() = settingGroup.management
    val total: String get() = settingGroup.total
    val open: String get() = settingGroup.open
    val updated: String get() = settingGroup.updated
    val cleared: String get() = settingGroup.cleared
    val live: String get() = settingGroup.live
    val offline: String get() = settingGroup.offline
    val preferences: String get() = settingGroup.preferences
    val no_upcoming: String get() = settingGroup.no_upcoming

    // Medical
    val heart: String get() = medicalGroup.heart
    val diabetes: String get() = medicalGroup.diabetes
    val allergy: String get() = medicalGroup.allergy
    val thinners: String get() = medicalGroup.thinners
    val hepatitis: String get() = medicalGroup.hepatitis
    val pregnancy: String get() = medicalGroup.pregnancy

    // Auth
    val enter_pin: String get() = authGroup.enter_pin
    val wrong_pin: String get() = authGroup.wrong_pin
    val too_many_attempts: String get() = authGroup.too_many_attempts

    // Forms
    val unsaved_changes: String get() = formGroup.unsaved_changes
    val unsaved_changes_confirm: String get() = formGroup.unsaved_changes_confirm
    val discard: String get() = formGroup.discard
    val keep_editing: String get() = formGroup.keep_editing

    // Validation
    val phone_required: String get() = validationGroup.phone_required
    val invalid_phone_format: String get() = validationGroup.invalid_phone_format
    val name_required: String get() = validationGroup.name_required
    val name_too_short: String get() = validationGroup.name_too_short
    val amount_required: String get() = validationGroup.amount_required
    val invalid_amount: String get() = validationGroup.invalid_amount
    val amount_negative: String get() = validationGroup.amount_negative

    // Finalize
    val finalize_visit: String get() = finalizeGroup.finalize_visit
    val finalize_visit_confirm: String get() = finalizeGroup.finalize_visit_confirm
    val finalize: String get() = finalizeGroup.finalize

    // Empty states
    val empty_default: String get() = emptyGroup.empty_default
    val empty_default_sub: String get() = emptyGroup.empty_default_sub

    // WhatsApp Templates
    val whatsapp_appt_reminder: String get() = whatsappGroup.whatsapp_appt_reminder
    val whatsapp_debt_reminder: String get() = whatsappGroup.whatsapp_debt_reminder
    val whatsapp_post_op: String get() = whatsappGroup.whatsapp_post_op

    // Additional
    val timeline: String get() = additionalGroup.timeline
    val time: String get() = additionalGroup.time
    val reason: String get() = additionalGroup.reason
    val next_patient: String get() = additionalGroup.next_patient
    val plan_next_visit: String get() = additionalGroup.plan_next_visit
    val save_open: String get() = additionalGroup.save_open
}

val EnglishStrings = AppStrings(
    general = GeneralStrings(
        app_name = "AOClinic", save = "Save", cancel = "Cancel", delete = "Delete", edit = "Edit",
        confirm = "Confirm", back = "Back", search = "Search", search_placeholder = "Search...",
        loading = "Loading...", retry = "Retry", view_all = "View All", add = "Add", close = "Close",
        synced = "Synced", syncing = "Syncing", currency = "EGP"
    ),
    dashboard = DashboardStrings(
        today = "Today", yesterday = "Yesterday", today_patients = "Today", remaining = "Remaining",
        today_revenue = "Revenue", pending = "Pending", today_schedule = "Today's Schedule",
        week_revenue = "Weekly Revenue", needs_followup = "Needs Follow-up", reception = "Reception",
        all_today = "All Today", attended = "Attended", upcoming = "Upcoming", new_patient = "New Patient",
        book_appointment = "Book Appointment", day_summary = "Day Summary", all_appointments = "All Appointments",
        present = "Present", inside = "Inside", coming = "Coming", finished = "Done ✓",
        revenue_today = "TODAY'S REVENUE", see_all = "See All", no_apps_today = "No appointments scheduled.",
        hello_doc = "Hello, Doctor", lab_work = "Lab Work", daily_summary = "Daily Summary",
        daily_summary_desc = "Revenue & sessions log", calendar = "Calendar", registry = "Patients",
        registry_title = "Patient Records", today_appointments = "Scheduled", patients_count = "Patients",
        directory = "Directory"
    ),
    patientGroup = PatientStrings(
        patients = "Patients", patient = "Patient", patients_count = "Patients", search_patient = "Search by name or phone...",
        all_patients = "All", with_debt = "With Debt", not_visited = "Not Visited", wallet = "Wallet",
        debt = "Debt", paid = "Paid", settled = "Settled", balance = "Balance",
        no_patients = "No Patients Yet", no_patients_action = "Add your first patient", last_visit = "Last visit",
        full_name = "Full Name", phone = "Phone", age = "Age", gender = "Gender", male = "Male",
        female = "Female", address = "Address", family_id = "Smart Family Linker",
        search_hint = "Search by name or phone...", call_patient = "Call Patient", all = "All",
        profile = "Profile", digital_ledger = "Digital Ledger", clinical_tab = "Clinical",
        finance_tab = "Finance", media_tab = "Media", family_members = "Family Members",
        filter_all = "All",
        filter_balance = "With Balance",
        filter_new = "New",
        filter_children = "Children",
        filters_button = "Filters",
        archived_patients = "Archived Patients",
        empty_patients_v3 = "No patients yet, tap + to add your first patient",
        no_search_v3 = "No patient found with this name. Would you like to add them?",
        add = "Add",
        call = "Call",
        whatsapp = "WhatsApp",
        new_appointment = "New Appointment",
        archive = "Archive",
        archive_confirm = "Are you sure you want to archive this patient?",
        cancel = "Cancel",
        confirm = "Confirm"
    ),
    profileGroup = PatientProfileStrings(
        patient_profile = "Patient Profile", clinical_record = "Record", finance = "Finance",
        history = "History", new_payment = "New Payment", new_procedure = "New Procedure",
        new_visit = "New Visit", open_chart = "Open Chart", procedures = "Procedures",
        no_procedures = "No Procedures", no_procedures_action = "Start new procedure",
        total_charged = "Charged", total_paid = "Paid", total_discount = "Discount",
        total_refund = "Refund", discount = "Discount", wallet_balance = "Wallet",
        debt_remaining = "Debt", transactions = "Transactions", no_transactions = "No transactions found",
        transfer_case = "Transfer", select_doctor = "Select doctor:", delete_patient = "Delete",
        files = "Files", medical_alerts = "Medical Alerts:", visit_history = "Visit History",
        general_visit = "General Visit", open_gallery = "Open Patient Gallery",
        delete_profile_confirm = "Delete Profile? This action cannot be undone.",
        delete_procedure_confirm = "Delete this procedure?"
    ),
    procedureGroup = ProcedureStrings(
        tooth_number = "Tooth", sessions = "Sessions", add_session = "+ Session",
        session_desc = "Session description...", session_amount = "Amount paid",
        procedure_cost = "Procedure Cost", diagnosis = "Diagnosis", notes = "Notes",
        in_progress = "⏳ In Progress", completed = "✓ Completed", planned = "📋 Planned",
        save_procedure = "Save Procedure", cash = "💵 Cash", card = "💳 Card",
        wallet_pay = "📱 Wallet", confirm_payment = "✓ Confirm Payment", payment_for = "Payment for",
        amount = "Amount (EGP)", session_added = "✓ Session added", payment_recorded = "✓ Payment recorded",
        work_done = "Work Done", amount_paid = "Amount Paid", save_active = "Save Progress (Keep Open)",
        save_completed = "Finish & Close Treatment", total_billed = "Total Billed", total_due = "Total Due",
        edit_chart = "Edit Chart", no_visits = "No visits yet", add_payment = "Add Payment",
        save_payment = "Save Payment", session_entry = "Session Entry", chief_complaint = "Chief Complaint",
        treatment_plan_hint = "Treatment Plan", prescription_hint = "Prescription / Home Care", prescription = "Prescription",
        paid_now = "Paid Now", confirm_session = "Confirm Session", clinical_entry = "Clinical Entry",
        forbidden_drugs_label = "FORBIDDEN DRUGS:", quick_session = "Quick Session"
    ),
    chartGroup = ChartStrings(
        dental_chart = "Dental Chart", upper_jaw = "UPPER JAW", lower_jaw = "LOWER JAW",
        permanent = "Permanent", deciduous = "Deciduous", filling = "Filling", root_canal = "RCT",
        crown = "Crown", missing = "Missing", selected = "Selected",
        current_clinical_state = "CURRENT CLINICAL STATE", historical_procedures = "HISTORICAL PROCEDURES",
        edit_procedure = "Edit Procedure", add_procedure = "+ Add Procedure"
    ),
    appointmentGroup = AppointmentStrings(
        appointments = "Appointments", no_appointments = "No appointments", next_step = "Next Step",
        conflict_msg = "Conflict: already has an appointment!"
    ),
    labGroup = LabStrings(
        lab = "Lab", total_lab_fees = "Total Lab Fees",
        existing_lab_order_title = "Existing Lab Order Found",
        existing_lab_order_message = "This procedure already has one or more laboratory orders. Open an existing order or confirm that you want to create a separate order.",
        open_existing_lab_order = "Open Existing Order",
        create_independent_lab_order = "Create New Order",
        lab_order_id = "Order ID", lab_order_status = "Status", due_date = "Due date",
        lab_material = "Material / work", shade = "Shade", remake_cycle = "Cycle"
    ),
    financeGroup = FinanceStrings(
        statistics = "Statistics", settlement = "Settlement", expenses = "Expenses",
        doctor_revenue = "Clinician Activity", wallet_statement = "Wallet Statement",
        current_balance = "Current Balance", transaction_history = "Transaction History",
        deposit = "Deposit", withdrawal = "Withdrawal", financial_analytics = "Financial Analytics",
        patient_wallet = "Patient Wallet", clinic_performance = "Clinic Performance",
        daily_comparison = "Daily Comparison", total_debt = "Total Debt",
        total_expenses = "Total Expenses", income_logs = "Income Logs", net_income = "Net",
        revenue = "Revenue", lab_costs = "Lab Costs", period_income = "Period Income",
        revenue_overview = "Revenue Overview", this_month = "This Month", apply_filter = "Apply Filter",
        reset_filter = "Reset", select_range = "Select Range", total_income = "Total Income"
    ),
    settingGroup = SettingStrings(
        settings = "Settings", logout = "Logout", general_settings = "General",
        security_lock = "Security & Lock", backup_cloud = "Backup & Cloud", quick_alerts = "Quick Alerts",
        conditions_history = "Conditions / History", clinical_notes = "Clinical Notes",
        other_materials = "Details / Other Materials", settings_title = "App Settings",
        treatment_plan = "Treatment Plan", plan_tab = "Plan", management = "Management",
        total = "Total", open = "Open", updated = "Updated", cleared = "Cleared",
        live = "Live", offline = "Offline", preferences = "Preferences", no_upcoming = "No upcoming"
    ),
    medicalGroup = MedicalStrings(
        heart = "Heart", diabetes = "Diabetes", allergy = "Allergy", thinners = "Thinners",
        hepatitis = "Hepatitis", pregnancy = "Pregnancy"
    ),
    authGroup = AuthStrings(
        enter_pin = "Enter your PIN", wrong_pin = "Wrong PIN, try again",
        too_many_attempts = "Too many attempts — wait before retrying"
    ),
    formGroup = FormStrings(
        unsaved_changes = "Unsaved Changes",
        unsaved_changes_confirm = "You have unsaved changes. Are you sure you want to discard them?",
        discard = "Discard", keep_editing = "Keep Editing"
    ),
    validationGroup = ValidationStrings(
        phone_required = "Phone number is required", invalid_phone_format = "Invalid phone format (01x...)",
        name_required = "Name is required", name_too_short = "Name is too short",
        amount_required = "Amount is required", invalid_amount = "Invalid amount",
        amount_negative = "Amount cannot be negative"
    ),
    finalizeGroup = FinalizeStrings(
        finalize_visit = "Finalize Visit",
        finalize_visit_confirm = "This visit will be locked and you won't be able to edit it later. Are you sure?",
        finalize = "Finalize"
    ),
    emptyGroup = EmptyStrings(
        empty_default = "Nothing here yet", empty_default_sub = "Add something to get started"
    ),
    whatsappGroup = WhatsAppStrings(
        whatsapp_appt_reminder = "Hello {name}, this is a reminder for your appointment at AO Clinic on {date} at {time}.",
        whatsapp_debt_reminder = "Hello {name}, your remaining balance at AO Clinic is {amount} EGP. Please let us know when you can settle it.",
        whatsapp_post_op = "Hello {name}, here are your post-procedure instructions:\n{instructions}"
    ),
    additionalGroup = AdditionalStrings(
        timeline = "Timeline", time = "Time", reason = "Reason", next_patient = "NEXT PATIENT",
        plan_next_visit = "Plan for Next Visit", save_open = "Save (Open)"
    ),
    homeV2 = HomeV2Strings(
        collected_today = "Collected Today",
        still_owed = "Still owed by patients:",
        appointments_today = "Today",
        remaining = "Remaining",
        done = "Done",
        coming_next = "Coming Next",
        see_all = "See All",
        needs_followup = "Needs Follow-Up",
        nothing_followup = "Nothing needs follow-up",
        new_visit = "New Visit",
        book_appointment = "Book Appointment",
        online = "Online",
        offline = "Offline",
        arrived = "Arrived",
        coming = "Coming",
        currency_short = "EGP",
        backup_warning_title = "Backup Password Missing",
        backup_warning_body = "Tap to set up automated local & cloud backups",
        backup_now = "Backup Now ➔",
        greeting_morning = "Good morning",
        greeting_evening = "Good evening"
    ),
    moreV2 = MoreV2Strings(
        tab_home = "Home",
        tab_appointments = "Appointments",
        tab_patients = "Patients",
        tab_accounts = "Accounts",
        tab_more = "More",
        clinical_analytics = "Clinical Analytics",
        audit_logs = "Audit Logs",
        archived_patients = "Archived Patients",
        labs = "Lab Orders",
        price_list = "Price List",
        expenses = "Expenses",
        manage_doctors = "Manage Doctors",
        sync_status = "Sync Status",
        settings = "Settings",
        backup = "Backup"
    )
)

val ArabicStrings = AppStrings(
    general = GeneralStrings(
        app_name = "عيادة AO", save = "حفظ", cancel = "إلغاء", delete = "حذف", edit = "تعديل",
        confirm = "تأكيد", back = "رجوع", search = "بحث", search_placeholder = "بحث...",
        loading = "جاري التحميل...", retry = "إعادة المحاولة", view_all = "عرض الكل", add = "إضافة",
        close = "إغلاق", synced = "متزامن", syncing = "جاري المزامنة", currency = "ج.م"
    ),
    dashboard = DashboardStrings(
        today = "اليوم", yesterday = "أمس", today_patients = "مريض اليوم", remaining = "متبقي",
        today_revenue = "الإيراد", pending = "معلق", today_schedule = "جدول اليوم",
        week_revenue = "إيرادات الأسبوع", needs_followup = "يحتاج متابعة", reception = "الاستقبال",
        all_today = "الكل اليوم", attended = "حضروا", upcoming = "قادمون", new_patient = "مريض جديد",
        book_appointment = "حجز موعد", day_summary = "ملخص اليوم", all_appointments = "كل المواعيد",
        present = "حاضر", inside = "داخل", coming = "قادم", finished = "خلص ✓",
        revenue_today = "إيراد اليوم", see_all = "عرض الكل", no_apps_today = "لا توجد مواعيد مجدولة.",
        hello_doc = "مرحباً", lab_work = "المعمل", daily_summary = "ملخص اليوم",
        daily_summary_desc = "سجل الإيرادات والزيارات", calendar = "التقويم", registry = "المرضى",
        registry_title = "سجلات المرضى", today_appointments = "المجدولة", patients_count = "مريض",
        directory = "الدليل"
    ),
    patientGroup = PatientStrings(
        patients = "المرضى", patient = "مريض", patients_count = "مريض", search_patient = "ابحث بالاسم أو الهاتف...",
        all_patients = "الكل", with_debt = "عليهم ديون", not_visited = "لم يزوروا", wallet = "محفظة",
        debt = "دين", paid = "مدفوع", settled = "مسدد", balance = "رصيد",
        no_patients = "لا يوجد مرضى بعد", no_patients_action = "أضف أول مريض", last_visit = "آخر زيارة",
        full_name = "الاسم الكامل", phone = "الهاتف", age = "السن", gender = "الجنس", male = "ذكر",
        female = "أنثى", address = "العنوان", family_id = "Smart Family Linker",
        search_hint = "بحث بالاسم أو الهاتف...", call_patient = "اتصال بالمريض", all = "الكل",
        profile = "الملف الشخصي", digital_ledger = "دفتر الأستاذ الرقمي", clinical_tab = "العيادي",
        finance_tab = "المالية", media_tab = "الصور", family_members = "أفراد العائلة",
        filter_all = "الكل",
        filter_balance = "عليهم باقي",
        filter_new = "جدد",
        filter_children = "أطفال",
        filters_button = "تصفية",
        archived_patients = "المرضى المؤرشفون",
        empty_patients_v3 = "لسه مفيش مرضى، دوس + عشان تضيف أول مريض",
        no_search_v3 = "مفيش مريض بالاسم ده. تحب تضيفه؟",
        add = "إضافة",
        call = "اتصال",
        whatsapp = "واتساب",
        new_appointment = "موعد جديد",
        archive = "أرشفة",
        archive_confirm = "هل أنت متأكد من أرشفة هذا المريض؟",
        cancel = "إلغاء",
        confirm = "تأكيد"
    ),
    profileGroup = PatientProfileStrings(
        patient_profile = "بروفايل المريض", clinical_record = "السجل", finance = "المالية",
        history = "التاريخ", new_payment = "دفعة جديدة", new_procedure = "إجراء جديد",
        new_visit = "زيارة جديدة", open_chart = "فتح الرسم", procedures = "الإجراءات",
        no_procedures = "لا توجد إجراءات", no_procedures_action = "ابدأ إجراءً جديداً",
        total_charged = "إجمالي الفاتورة", total_paid = "إجمالي مدفوع", total_discount = "الخصومات",
        total_refund = "الاسترداد", discount = "الخصم", wallet_balance = "رصيد المحفظة",
        debt_remaining = "دين متبقي", transactions = "آخر المعاملات", no_transactions = "لا توجد معاملات",
        transfer_case = "تحويل", select_doctor = "اختر الطبيب:", delete_patient = "حذف",
        files = "ملفات", medical_alerts = "تنبيهات طبية:", visit_history = "سجل الزيارات",
        general_visit = "زيارة عامة", open_gallery = "فتح معرض المريض",
        delete_profile_confirm = "حذف الملف؟ لا يمكن التراجع عن هذا الإجراء.",
        delete_procedure_confirm = "حذف هذا الإجراء؟"
    ),
    procedureGroup = ProcedureStrings(
        tooth_number = "السن", sessions = "الجلسات", add_session = "+ جلسة",
        session_desc = "وصف الجلسة...", session_amount = "المبلغ المدفوع",
        procedure_cost = "تكلفة الإجراء", diagnosis = "التشخيص", notes = "ملاحظات",
        in_progress = "⏳ جارٍ", completed = "✓ مكتمل", planned = "📋 مخطط",
        save_procedure = "حفظ الإجراء", cash = "💵 كاش", card = "💳 بطاقة",
        wallet_pay = "📱 محفظة", confirm_payment = "✓ تأكيد الدفعة", payment_for = "دفعة لـ",
        amount = "المبلغ بالجنيه", session_added = "✓ تم إضافة الجلسة", payment_recorded = "✓ تم تسجيل الدفعة",
        work_done = "العمل المنجز", amount_paid = "المبلغ المدفوع", save_active = "حفظ (إبقاء الزيارة مفتوحة)",
        save_completed = "إنهاء وإغلاق المعالجة", total_billed = "إجمالي التكلفة", total_due = "إجمالي المتبقي",
        edit_chart = "تعديل الرسم", no_visits = "لا توجد زيارات بعد", add_payment = "إضافة دفعة",
        save_payment = "حفظ الدفعة", session_entry = "تسجيل جلسة", chief_complaint = "الشكوى الرئيسية",
        treatment_plan_hint = "خطة العلاج", prescription_hint = "الروشتة / العناية المنزلية", prescription = "روشتة",
        paid_now = "المدفوع الآن", confirm_session = "تأكيد الجلسة", clinical_entry = "البيانات العيادية",
        forbidden_drugs_label = "أدوية ممنوعة:", quick_session = "جلسة سريعة"
    ),
    chartGroup = ChartStrings(
        dental_chart = "الرسم السني", upper_jaw = "الفك العلوي", lower_jaw = "الفك السفلي",
        permanent = "دائمة", deciduous = "لبنية", filling = "حشو", root_canal = "علاج عصب",
        crown = "تاج", missing = "مفقود", selected = "مختار",
        current_clinical_state = "الحالة الإكلينيكية الحالية", historical_procedures = "الإجراءات السابقة",
        edit_procedure = "تعديل الإجراء", add_procedure = "+ إضافة إجراء"
    ),
    appointmentGroup = AppointmentStrings(
        appointments = "المواعيد", no_appointments = "لا توجد مواعيد", next_step = "الخطوة القادمة",
        conflict_msg = "تنبيه: يوجد موعد مسبق لهذا الوقت!"
    ),
    labGroup = LabStrings(
        lab = "المعمل", total_lab_fees = "إجمالي المعمل",
        existing_lab_order_title = "يوجد طلب معمل بالفعل",
        existing_lab_order_message = "يوجد طلب معمل مرتبط بهذا الإجراء. افتح طلبًا قائمًا أو أكّد رغبتك في إنشاء طلب مستقل.",
        open_existing_lab_order = "فتح الطلب الحالي",
        create_independent_lab_order = "إنشاء طلب جديد",
        lab_order_id = "رقم الطلب", lab_order_status = "الحالة", due_date = "تاريخ التسليم",
        lab_material = "الخامة / العمل", shade = "الدرجة", remake_cycle = "الدورة"
    ),
    financeGroup = FinanceStrings(
        statistics = "الإحصائيات", settlement = "التسوية", expenses = "المصروفات",
        doctor_revenue = "نشاط الطبيب", wallet_statement = "كشف حساب المحفظة",
        current_balance = "الرصيد الحالي", transaction_history = "سجل المعاملات", deposit = "إيداع",
        withdrawal = "سحب", financial_analytics = "التحليلات المالية", patient_wallet = "محفظة المريض",
        clinic_performance = "أداء العيادة", daily_comparison = "مقارنة يومية",
        total_debt = "إجمالي المديونية", total_expenses = "إجمالي المصاريف", income_logs = "سجلات الدخل",
        net_income = "الصافي", revenue = "الإيرادات", lab_costs = "تكاليف المعمل",
        period_income = "دخل الفترة", revenue_overview = "نظرة عامة على الإيرادات",
        this_month = "هذا الشهر", apply_filter = "تطبيق الفلتر", reset_filter = "إعادة ضبط",
        select_range = "اختر الفترة", total_income = "إجمالي الدخل"
    ),
    settingGroup = SettingStrings(
        settings = "الإعدادات", logout = "تسجيل خروج", general_settings = "عام",
        security_lock = "الأمان والقفل", backup_cloud = "النسخ الاحتياطي", quick_alerts = "تنبيهات سريعة",
        conditions_history = "الحالات / التاريخ", clinical_notes = "ملاحظات عيادية",
        other_materials = "تفاصيل / مواد أخرى", settings_title = "إعدادات التطبيق",
        treatment_plan = "خطة العلاج", plan_tab = "الخطة", management = "الإدارة",
        total = "إجمالي", open = "فتح", updated = "تم التحديث", cleared = "خالص",
        live = "مباشر", offline = "غير متصل", preferences = "التفضيلات", no_upcoming = "لا يوجد مواعيد قادمة"
    ),
    medicalGroup = MedicalStrings(
        heart = "قلب", diabetes = "سكري", allergy = "حساسية", thinners = "سيولة",
        hepatitis = "كبد", pregnancy = "حمل"
    ),
    authGroup = AuthStrings(
        enter_pin = "أدخل رمز PIN", wrong_pin = "الرمز غير صحيح، حاول مجدداً",
        too_many_attempts = "محاولات كثيرة — انتظر قبل المحاولة"
    ),
    formGroup = FormStrings(
        unsaved_changes = "تغييرات غير محفوظة",
        unsaved_changes_confirm = "لديك تغييرات غير محفوظة. هل أنت متأكد من رغبتك في تجاهلها؟",
        discard = "تجاهل", keep_editing = "متابعة التعديل"
    ),
    validationGroup = ValidationStrings(
        phone_required = "رقم الهاتف مطلوب", invalid_phone_format = "تنسيق الهاتف غير صحيح (01x...)",
        name_required = "الاسم مطلوب", name_too_short = "الاسم قصير جداً",
        amount_required = "المبلغ مطلوب", invalid_amount = "مبلغ غير صحيح",
        amount_negative = "لا يمكن أن يكون المبلغ سالباً"
    ),
    finalizeGroup = FinalizeStrings(
        finalize_visit = "إغلاق الجلسة",
        finalize_visit_confirm = "سيتم قفل هذه الجلسة ولن تتمكن من تعديلها لاحقاً. هل أنت متأكد؟",
        finalize = "إغلاق"
    ),
    emptyGroup = EmptyStrings(
        empty_default = "لا يوجد شيء هنا بعد", empty_default_sub = "أضف شيئاً للبدء"
    ),
    whatsappGroup = WhatsAppStrings(
        whatsapp_appt_reminder = "مرحباً {name}، نود تذكيرك بموعدك في عيادة AO يوم {date} الساعة {time}.",
        whatsapp_debt_reminder = "مرحباً {name}، يوجد مديونية متبقية في عيادة AO قدرها {amount} ج.م. يرجى التنسيق لسدادها في أقرب وقت.",
        whatsapp_post_op = "مرحباً {name}، إليك تعليمات ما بعد العملية:\n{instructions}"
    ),
    additionalGroup = AdditionalStrings(
        timeline = "سجل الزيارات", time = "الوقت", reason = "السبب", next_patient = "المريض التالي",
        plan_next_visit = "خطة للزيارة القادمة", save_open = "حفظ (مفتوح)"
    ),
    homeV2 = HomeV2Strings(
        collected_today = "اتحصّل النهارده",
        still_owed = "لسه عند المرضى:",
        appointments_today = "اليوم",
        remaining = "المتبقي",
        done = "تم",
        coming_next = "الجاي",
        see_all = "الكل",
        needs_followup = "محتاج متابعة",
        nothing_followup = "مفيش حد محتاج متابعة",
        new_visit = "زيارة جديدة",
        book_appointment = "حجز موعد",
        online = "أونلاين",
        offline = "أوفلاين",
        arrived = "وصل",
        coming = "جاي",
        currency_short = "ج.م",
        backup_warning_title = "تنبيه النسخ الاحتياطي",
        backup_warning_body = "اضغط لإعداد النسخ الاحتياطي التلقائي",
        backup_now = "نسخ الآن ➔",
        greeting_morning = "صباح الخير",
        greeting_evening = "مساء الخير"
    ),
    moreV2 = MoreV2Strings(
        tab_home = "الرئيسية",
        tab_appointments = "المواعيد",
        tab_patients = "المرضى",
        tab_accounts = "الحسابات",
        tab_more = "المزيد",
        clinical_analytics = "التحليلات الإكلينيكية",
        audit_logs = "سجل التدقيق",
        archived_patients = "المرضى المؤرشفون",
        labs = "المعامل",
        price_list = "قائمة الأسعار",
        expenses = "المصروفات",
        manage_doctors = "إدارة الأطباء",
        sync_status = "حالة المزامنة",
        settings = "الإعدادات",
        backup = "النسخ الاحتياطي"
    )
)
