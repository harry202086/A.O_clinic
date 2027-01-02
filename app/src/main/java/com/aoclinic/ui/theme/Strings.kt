package com.aoclinic.ui.theme

import com.aoclinic.domain.ProcedureType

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
    val currency: String,
    val access_refused: String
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
    val confirm: String,
    val basic_info: String,
    val medical_history: String,
    val medical_notes: String,
    val current_meds: String,
    val forbidden_drugs: String,
    val save_and_visit: String,
    val duplicate_phone_title: String,
    val continue_as_another: String,
    val open_existing_file: String,
    val select_relation: String,
    val relation_father: String,
    val relation_brother: String,
    val relation_son: String,
    val relation_uncle: String,
    val relation_grandfather: String,
    val relation_mother: String,
    val relation_sister: String,
    val patient_data: String,
    val family: String,
    val add_family_member: String,
    val from_existing_patients: String,
    val new_patient_sheet: String,
    val medical_history_row: String,
    val dental_history_row: String,
    val imaging_row: String,
    val documents_row: String,
    val coming_soon: String,
    val unlink: String,
    val unlink_confirm: String,
    val family_member: String,
    val tab_today: String,
    val tab_plan: String,
    val tab_account: String,
    val tab_file: String,
    val tab_status: String,
    val tab_teeth: String,
    val tab_visits: String,
    val no_visits_yet: String,
    val new_visit: String,
    val visits_newest_first_format: String,
    val visit_number_prefix: String,
    val needs_work: String,
    val more_count_format: String,
    val procedures_count_format: String,
    val paid_label: String,
    val open_status: String,
    val closed_status: String,
    val doctor_prefix: String,
    val all_badge: String,
    val charged_label: String,
    val due_label: String,
    val continue_btn: String,
    val schedule_appointment: String,
    val payment: String,
    val chart: String,
    val account: String,
    val status_charged: String,
    val status_paid: String,
    val status_due: String,
    val relation_daughter: String,
    val relation_aunt: String,
    val relation_grandmother: String,
    val relation_other: String,
    val required_field: String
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
    val no_open_visit: String,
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
    val quick_session: String,
    val recorded_on_closed_visit: String,
    val unpriced: String,
    val tooth_symptoms_format: String,
    val pain_level_format: String,
    val open_visit_exists: String,
    val open_visit_exists_msg: String,
    val start_new: String,
    val continue_visit: String,
    val multiple_open_encounters: String,
    val multiple_open_encounters_msg: String,
    val encounter_details: String,
    val appointment_format: String,
    val encounter_services: String,
    val explicit_visit_payments: String,
    val none_explicitly_attributed: String,
    val patient_account_status: String,
    val fully_settled: String,
    val remaining_patient_debt_format: String,
    val save_changes: String,
    val encounter_closed_readonly: String,
    val general_procedure: String,
    val general_badge: String,
    val general_procedure_subtitle: String,
    val general_procedure_uppercase: String,
    val add_general_procedure: String,
    val general_parenthetical: String,
    val new_prescription: String,
    val prescription_saved_visit_notice: String,
    val link_procedure: String,
    val ready_prescriptions: String,
    val medicines: String,
    val add_medicine: String,
    val dose: String,
    val frequency: String,
    val duration: String,
    val patient_notes: String,
    val save_prescription: String,
    val rx_marker: String,
    val prescription_label: String,
    val visit_prefix: String,
    val no_other_procedures: String,
    val no_medications_prompt: String,
    val drug_name_hint: String,
    val visit_records_load_error: String,
    val tmpl_surgical_extraction: String,
    val tmpl_pain_endo: String,
    val tmpl_pediatric: String,
    val tmpl_pregnancy_safe: String,
    val rx_default_dose: String,
    val rx_err_visit_mismatch: String,
    val rx_err_missing_context: String,
    val rx_err_save_failed: String,
    val rx_err_visit_create_permission: String,
    val rx_err_pdf_media_failed: String,
    val rx_err_pdf_gen_failed: String,
    val rx_saved_confirmation: String,
    val rx_new_visit_on_save: String,
    val rx_whatsapp_launch_failed: String,
    val tooth_prefix: String,
    val prescription_prefix: String,
    val procedure_prefix: String,
    val loading_visit_procedures: String,
    val send_whatsapp: String,
    val whatsapp_phone_missing: String,
    val send_whatsapp_dialog_title: String,
    val whatsapp_msg_header: String,
    val whatsapp_notes_prefix: String,
    val whatsapp_launch_error: String,
    val sent_notice_opened: String,
    val pdf_current_badge: String,
    val pdf_older_badge: String,
    val rx_recording_notice: String,
    val completed_cancel_info: String,
    val reactivate: String,
    val complete: String,
    val cancel_procedure: String,
    val cancel_procedure_title: String,
    val cancel_procedure_desc: String,
    val retained_amount_hint: String,
    val reason_required: String,
    val reason: String,
    val confirm_cancellation: String,
    val keep_procedure: String,
    val whatsapp_saving_in_progress: String,
    val whatsapp_phone_invalid: String,
    val save_pdf: String,
    val pdf_save_success: String,
    val pdf_save_error: String,
    val rx_pdf_title: String,
    val rx_pdf_default_clinic: String,
    val rx_pdf_patient_label: String,
    val rx_pdf_visit_date_label: String,
    val rx_pdf_doctor_label: String,
    val rx_pdf_col_no: String,
    val rx_pdf_col_drug: String,
    val rx_pdf_col_dose: String,
    val rx_pdf_col_freq: String,
    val rx_pdf_col_dur: String,
    val rx_pdf_notes_label: String,
    val rx_pdf_save_first_notice: String,
    val pdf_file_not_found: String,
    val pdf_no_viewer: String,
    val rx_new_title: String,
    val rx_edit_title: String,
    val rx_subtitle: String,
    val rx_link_procedure: String,
    val rx_templates_header: String,
    val rx_add_drug: String,
    val rx_notes_patient: String,
    val rx_save_prescription: String,
    val rx_closed_visit_notice: String,
    val rx_visit_picker_title: String,
    val rx_visit_open: String,
    val rx_visit_closed: String,
    val rx_filed_on_format: String,
    val rx_send_history: String,
    val rx_err_send_not_launched: String,
    val rx_past_prescriptions: String,
    val rx_drug_count_format: String,
    val rx_open_pdf: String,
    val rx_linked_older_visit: String,
    val rx_remembered_drugs: String,
    val rx_err_open_pdf: String,
    val rx_send_history_more_format: String,
    val rx_versions_title: String,
    val rx_version_format: String,
    val rx_version_drugs_format: String,
    val rx_version_open: String,
    val rx_version_pdf: String,
    val rx_err_empty_prescription: String,
    val rx_err_parse_failed: String,
    val rx_version_sent_label: String,
    val rx_version_dose_label: String,
    val rx_version_freq_label: String,
    val rx_version_dur_label: String,
    val rx_version_notes_label: String,
    val settings_clinic_profile: String,
    val clinic_profile_saved: String,
    val clinic_name_label: String,
    val doctor_name_label: String,
    val specialty_label: String,
    val phone_label: String,
    val address_label: String,
    val email_label: String,
    val rx_pdf_dispense_note: String,
    val rx_pdf_signature: String,
    val rx_pdf_stamp: String,
    val years_suffix: String,
    val rx_pdf_age_label: String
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
    val add_procedure: String,
    val tooth_label: String,
    val select_procedure: String,
    val quick_add: String,
    val more_procedures: String,
    val diagnosis_load_error: String,
    val no_diagnoses_recorded: String,
    val extraction: String,
    val bridge: String,
    val veneer: String,
    val scaling: String,
    val endo_retreatment: String,
    val impacted_surgery: String,
    val abscess_drainage: String,
    val implant_placement: String,
    val endodontics_category: String,
    val restorative_category: String,
    val prosthodontics_category: String,
    val surgery_category: String,
    val multi_unit_format: String,
    val usually: String,
    val pulpotomy: String,
    val pulpectomy: String,
    val rpd: String,
    val complete_denture: String,
    val follow_up: String,
    val bleaching: String,
    val gingivectomy: String,
    val deep_scaling: String,
    val fluoride: String,
    val sealant: String,
    val recementation: String,
    val splinting: String,
    val night_guard: String,
    val apexification: String,
    val vital_pulp_therapy: String,
    val revascularization: String,
    val pedo_gen: String,
    val inlay: String,
    val onlay: String,
    val overlay: String,
    val endocrown: String,
    val periodontal_chart: String,
    val caries: String,
    val existing_resto: String,
    val existing_prostho: String,
    val biopsy: String,
    val oral_lesion_dx: String,
    val tmj_therapy: String,
    val jaw_fracture_fix: String,
    val hospital_referral: String,
    val bite_raising: String,
    val occlusal_splint: String,
    val space_maintainer: String,
    val bone_graft: String,
    val intact: String,
    val fractured: String,
    val gum_graft: String,
    val drug_prescription: String,
    val add_other_diagnosis: String,
    val diagnosis_name: String,
    val add_label: String,
    val cancel_label: String,
    val most_used_first: String,
    val catalog_not_seeded: String,
    val no_active_findings: String,
    val retry: String,
    val other_diagnosis_hint: String,
    val implant_restoration: String,
    val sinus_lift: String,
    val periodontal_pocket: String,
    val periapical_lesion: String,
    val tooth_wear: String,
    val other_procedure: String,
    val less: String,
    val view_all: String,
    val existing: String,
    val planned: String,
    val active: String,
    val completed: String,
    val cancelled: String,
    val diagnosis_count: String,
    val procedures: String,
    val search_procedure: String,
    val no_open_procedures: String,
    val no_history_records: String,
    val findings_title: String,
    val diagnosis_title: String
)

data class AppointmentStrings(
    val appointments: String,
    val no_appointments: String,
    val next_step: String,
    val conflict_msg: String,
    val board_title: String,
    val today: String,
    val stat_booked: String,
    val stat_arrived: String,
    val stat_chair: String,
    val stat_done: String,
    val waiting_room: String,
    val nobody_waiting: String,
    val minutes_format: String,
    val short_minute_unit: String,
    val start_now: String,
    val needs_booking: String,
    val needs_booking_hint: String,
    val book: String,
    val action_seat: String,
    val action_open_procedure: String,
    val action_arrived: String,
    val action_no_show: String,
    val balance_due: String,
    val balance_paid: String,
    val session_format: String,
    val pain_flag: String,
    val tooth_general: String,
    val no_appointments_day: String,
    val booking_title: String,
    val search_patient: String,
    val plan_item: String,
    val no_plan_item: String,
    val time_label: String,
    val duration_label: String,
    val end_at_format: String,
    val confirm_booking: String,
    val clash_format: String,
    val edit_appointment: String,
    val save_changes: String,
    val delete_appointment: String,
    val confirm_delete: String,
    val open_patient_profile: String,
    val free_slot: String,
    val tap_to_book: String,
    val no_free_slots: String,
    val duration_30: String,
    val duration_60: String,
    val duration_90: String,
    val duration_120: String,
    val reason_label: String,
    val unknown_patient: String,
    val action_cancel_booking: String,
    val confirm_cancel: String,
    val error_arrive_failed: String,
    val error_multiple_open_visits: String,
    val error_stale_open_visit: String,
    val error_older_visit_open: String,
    val error_ambiguous_arrived: String,
    val error_permission_denied_visit: String,
    val error_visit_not_opened: String,
    val error_seat_failed: String,
    val error_book_failed: String,
    val error_reschedule_failed: String,
    val error_status_blocked: String,
    val error_status_failed: String,
    val error_appointment_changed: String,
    val error_visit_not_found: String,
    val error_cannot_determine_patient_context: String,
    val error_missing_patient_context: String,
    val error_slot_conflict: String,
    val cancelled_snackbar: String,
    val undo_label: String,
    val need_patient: String,
    val need_time: String,
    val error_session_not_ready: String,
    val day_count_one: String,
    val day_count_two: String,
    val day_count_few: String,
    val day_count_many: String,
    val now_label: String,
    val late_format: String,
    val cancel_reason_patient: String,
    val cancel_reason_doctor: String,
    val cancel_reason_consequence: String,
    val cancel_note_label: String,
    val confirm_cancel_action: String,
    val reschedule_title: String,
    val reschedule_strip_patient: String,
    val reschedule_strip_doctor: String,
    val confirm_new_appointment: String,
    val defer_to_needs_booking: String,
    val cancel_tag_patient: String,
    val cancel_tag_doctor: String,
    val procedure_no_longer_exists: String,
    val select_procedure: String,
    val was_at_format: String,
    val visit_open: String,
    val booking_day_over: String,
    val booking_day_full: String,
    val overlapping_cases: String,
    val now_on_chair_label: String,
    val in_chair_since_format: String,
    val chair_free_label: String,
    val chair_next_format: String,
    val close_previous_visit_title: String,
    val close_previous_visit_subtitle: String,
    val action_close_it: String,
    val action_leave_open: String,
    val waiting_room_header_format: String,
    val longest_wait_first_label: String,
    val shortcut_noshow: String,
    val shortcut_noshow_desc: String,
    val shortcut_cancel: String,
    val chair_section_label: String,
    val chair_of_duration_format: String,
    val chair_remaining_format: String,
    val chair_overdue_format: String,
    val waiting_section_label: String,
    val needs_booking_section_label: String,
    val empty_chair_label: String,
    val empty_waiting_label: String,
    val empty_needs_booking_label: String,
    val busy_slots_today: String,
    val next_appointment_reminder_title: String,
    val schedule_next_prompt_message: String,
    val schedule_next_confirm_btn: String,
    val not_now: String,
    val schedule_next_session_title: String,
    val next_appointment_notes_label: String,
    val confirm_appointment_btn: String,
    val shortcut_cancel_desc: String,
    val shortcut_reschedule: String,
    val shortcut_reschedule_desc: String,
    val board_overlap_more: String,
    val board_overlap_sheet_title: String,
    val stale_visit_sheet_title: String,
    val stale_visit_sheet_desc: String,
    val stale_visit_open_action: String,
    val stale_visit_cancel_action: String,
    val stale_visit_open_work_header: String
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
    val remake_cycle: String,
    val status_draft: String,
    val status_sent: String,
    val status_received: String,
    val status_delivered: String,
    val status_returned: String,
    val tab_all: String,
    val tab_sent: String,
    val tab_received: String,
    val tab_delivered: String,
    val tab_returned: String,
    val action_send: String,
    val action_receive: String,
    val action_deliver: String,
    val action_return: String,
    val overdue_header: String,
    val days_late_format: String,
    val not_sent_yet: String,
    val review_accepted: String,
    val review_rejected: String,
    val review_unset: String,
    val accept_review: String,
    val reject_review: String,
    val sent_date_label: String,
    val review_status_label: String
)

data class FinanceStrings(
    val statistics: String,
    val settlement: String,
    val expenses: String,
    val doctor_revenue: String,
    val current_balance: String,
    val transaction_history: String,
    val deposit: String,
    val withdrawal: String,
    val financial_analytics: String,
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
    val preferences: String,
    val no_upcoming: String,
    val manage_staff: String,
    val add_manage_assistants: String,
    val link_new_assistant: String,
    val enter_assistant_email: String,
    val assistant_email: String,
    val link_assistant: String,
    val current_assistants: String,
    val no_assistants_yet: String,
    val remove_assistant: String,
    val remove_assistant_confirm: String,
    val clinic_profile_group: String
)

data class SettingsScreenStrings(
    val data_title: String,
    val backup_restore: String,
    val export_data: String,
    val money_check: String,
    val security_title: String,
    val change_password: String,
    val change_pin: String,
    val app_lock: String,
    val auto_lock_timer: String,
    val biometric_lock: String,
    val app_lock_required: String,
    val preferences_title: String,
    val theme_mode: String,
    val theme_dark: String,
    val theme_light: String,
    val theme_system: String,
    val language: String,
    val set_backup_password: String,
    val backup_password_desc: String,
    val password_label: String,
    val cancel: String,
    val confirm: String,
    val close: String,
    val money_check_title: String,
    val count_of_rows: String,
    val total_over_reversed: String,
    val no_over_reversed_rows: String,
    val first_10_rows: String,
    val new_password_label: String,
    val confirm_new_password_label: String,
    val passwords_do_not_match: String,
    val password_changed_successfully: String,
    val password_change_failed: String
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
    val too_many_attempts: String,
    val sign_in: String,
    val sign_up: String,
    val no_account_prompt: String,
    val create_account: String,
    val have_account_prompt: String,
    val email: String,
    val password: String,
    val confirm_password: String,
    val forgot_password: String,
    val forgot_password_title: String,
    val forgot_password_instruction: String,
    val send_reset_link: String,
    val or_divider: String,
    val continue_with_google: String,
    val back_to_login: String,
    val complete_profile: String,
    val full_name: String,
    val clinic_name: String,
    val invite_code: String,
    val role_owner: String,
    val role_assistant: String,
    val unlock_title: String,
    val forgot_pin: String,
    val create_pin_title: String,
    val create_pin_body: String,
    val email_not_verified: String,
    val verify_email_title: String,
    val verify_email_instruction_format: String,
    val resend_countdown_format: String,
    val resend_email: String,
    val verification_email_sent: String,
    val verified_my_email: String,
    val setup_first_clinic: String,
    val create_or_join_clinic: String,
    val create_new_clinic: String,
    val clinic_name_label: String,
    val create_clinic_button: String,
    val join_existing_clinic: String,
    val enter_invitation_code_hint: String,
    val invitation_code_label: String,
    val verify_invitation: String,
    val invitation_preview: String,
    val invited_email: String,
    val assigned_role: String,
    val status: String,
    val expires_format: String,
    val accept_invitation: String,
    val change_code_back: String,
    val confirm_pin: String,
    val save_pin: String,
    val enable_biometric: String,
    val pin_too_simple: String,
    val locked_wait: String,
    val verification_check_failed: String,
    val failed_to_send_email: String,
    val pin_setup_title: String,
    val pin_setup_subtitle: String,
    val pin_confirm_subtitle: String,
    val pin_current_title: String,
    val pin_current_subtitle: String,
    val pin_new_title: String,
    val pin_new_subtitle: String,
    val pin_confirm_title: String,
    val pin_error_mismatch: String,
    val pin_error_same: String,
    val pin_success_title: String,
    val pin_success_body: String,
    val pin_done: String,
    val pin_step_format: String,
    val pin_save_failed: String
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
    val save_open: String,
    val visit_open: String,
    val since: String,
    val from_appointment: String,
    val no_appointment: String,
    val chief_complaint_header: String,
    val add_complaint_prompt: String,
    val in_this_visit: String,
    val carried_from: String,
    val today_label: String,
    val open_status: String,
    val done_status: String,
    val nothing_in_visit: String,
    val nothing_in_visit_sub: String,
    val open_chart_btn: String,
    val close_visit_btn: String,
    val still_open_from_earlier: String,
    val procedures_count: String,
    val more_visits: String
)

data class BackupStrings(
    val vault_migration_error: String,
    val no_backup_yet: String,
    val backup_success_format: String,
    val backup_recovery_v2: String,
    val backup_folder_format: String,
    val change_folder: String,
    val setup_backup: String,
    val backup_now: String,
    val saved_backups: String,
    val backup_item_info_format: String,
    val invalid_corrupt: String,
    val advanced: String,
    val restore_legacy_v1: String,
    val export_json: String,
    val legacy_media_migration: String,
    val migrate_legacy_media: String,
    val delete_legacy_copies: String,
    val developer_tools: String,
    val run_auto_backup_now: String,
    val simulate_stale: String,
    val simulate_retention: String,
    val setup_backup_password: String,
    val backup_password_hint: String,
    val saved_in_safe_place: String,
    val proceed_select_folder: String,
    val confirm_restore: String,
    val confirm_restore_format: String,
    val type_restore_prompt: String,
    val restore_now: String,
    val confirm_delete_backup: String,
    val confirm_delete_backup_format: String,
    val type_delete_prompt: String,
    val delete_permanently: String,
    val confirm_delete_legacy: String,
    val confirm_delete_legacy_desc: String,
    val json_export_password: String,
    val legacy_v1_password: String,
    val enter_legacy_password_desc: String,
    val enter_export_password_desc: String,
    val daily_auto_backup: String,
    val daily_2am: String,
    val retention_policy_desc: String,
    val allow_background_work: String,
    val setup_password_desc: String,
    val status_log: String
)

data class MedicalHistoryStrings(
    val title: String,
    val allergies_section: String,
    val conditions_section: String,
    val medications_section: String,
    val added_pill: String,
    val add_other: String,
    val old_record_title: String,
    val heart_disease: String,
    val diabetes: String,
    val allergies: String,
    val bleeding_disorders: String,
    val hepatitis: String,
    val pregnancy: String,
    val older_records_hidden: String,
    val show_all: String,
    val show_less: String,
    val patient_not_found: String,
    val safe_alternative: String,
    val send_to_patient: String,
    val hide: String,
    val whatsapp_clearance_body: String,
    val risks_and_alerts: String,
    val surgical_history: String,
    val reactivate: String,
    val suppressed: String,
    val health_risks_caution: String,
    val longitudinal_summary: String,
    val add_other_allergy: String,
    val add_other_condition: String,
    val add_other_medication: String,
    val name_asterisk: String,
    val other_conditions: String,
    val yes: String,
    val no: String,
    val rule_bleeding_forbidden: String,
    val rule_bleeding_safe: String,
    val rule_penicillin_forbidden: String,
    val rule_penicillin_safe: String,
    val rule_diabetes_forbidden: String,
    val rule_diabetes_safe: String,
    val rule_hypertension_forbidden: String,
    val rule_hypertension_safe: String,
    val rule_pregnancy_forbidden: String,
    val rule_pregnancy_safe: String,
    val rule_liver_forbidden: String,
    val rule_liver_safe: String,
    val active_count_format: String,
    val verify: String,
    val refute: String,
    val resolve: String,
    val inactivate: String,
    val edit: String,
    val not_available_for_role: String,
    val no_recorded_items: String,
    val more_items_format: String,
    val state_active: String,
    val state_inactive: String,
    val state_refuted: String,
    val state_resolved: String,
    val state_mitigated: String,
    val state_cleared: String,
    val state_unverified: String,
    val state_confirmed: String,
    val state_provisional: String,
    val state_error: String,
    val state_stopped: String,
    val state_completed: String,
    val state_on_hold: String,
    val severity_severe: String,
    val severity_moderate: String,
    val severity_mild: String,
    val severity_unknown: String,
    val severity: String,
    val allergy_type: String,
    val allergen_substance: String,
    val reaction_description: String,
    val edit_allergy: String,
    val status_active: String,
    val status_on_hold: String,
    val status_stopped: String,
    val status_completed: String,
    val edit_medication: String,
    val medication_name: String,
    val dose: String,
    val unit: String,
    val route: String,
    val frequency: String,
    val indication: String,
    val start_date: String,
    val stop_date: String,
    val status: String,
    val notes: String,
    val saving: String,
    val onset_date: String,
    val last_menstrual_period: String,
    val estimated_due_date_prefix: String,
    val pregnancy_needs_lmp: String,
    val lmp_confirmed: String,
    val lmp_unverified: String,
    val pregnancy_date_out_of_range: String,
    val edit_condition: String,
    val clinical_notes: String,
    val invalid_date_format: String,
    val allergy_type_drug: String,
    val allergy_type_food: String,
    val allergy_type_environmental: String,
    val allergy_type_latex: String,
    val allergy_type_other: String,
    val allergy_type_unknown: String,
    val add_patient_risk: String,
    val risk_name_asterisk: String,
    val risk_notes: String,
    val add_surgical_history: String,
    val procedure_name_asterisk: String,
    val age_at_event: String,
    val facility_name: String,
    val add_risk: String,
    val add_surgery: String,
    val add_other_row: String,
    val surgical_age_at_event_format: String,
    val surgical_age_range_format: String,
    val surgical_year_format: String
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
    val backup_stale_warning_format: String,
    val greeting_morning: String,
    val greeting_evening: String,
    val no_appointments_today: String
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
    val manage_clinics: String,
    val sync_status: String,
    val sync_health: String,
    val settings: String,
    val backup: String
)

data class SyncHealthStrings(
    val title: String,
    val refresh: String,
    val database_state: String,
    val schema_version: String,
    val found_corrupted_db: String,
    val recover_db: String,
    val no_corrupted_db: String,
    val recovery_import_run: String,
    val recovery_summary: String,
    val restored_skipped: String,
    val tables_status: String,
    val local_count: String,
    val outbox_waiting: String,
    val local_only: String,
    val last_push: String,
    val never_pushed: String,
    val table_missing: String,
    val yes: String,
    val no: String,
    val just_now: String,
    val local_database_check: String,
    val system_idle: String
)

data class RestorativeStrings(
    val tab_surfaces: String,
    val tab_material: String,
    val tab_steps: String,
    val tab_notes: String,
    val step_anesthesia: String,
    val step_caries_removal: String,
    val step_etch: String,
    val step_bond: String,
    val step_increments: String,
    val step_curing: String,
    val step_occlusion: String,
    val step_finishing: String,
    val step_polish: String,
    val comp_sensitivity: String,
    val comp_high_spot: String,
    val comp_overhang: String,
    val comp_fracture: String,
    val comp_pulpitis: String,
    val comp_free_tag: String,
    val iso_rubber_dam: String,
    val iso_cotton_roll: String,
    val caries_bur: String,
    val caries_excavator: String,
    val caries_chemo: String,
    val shade: String,
    val matrix: String,
    val base_liner: String,
    val dme: String,
    val follow_up_date: String,
    val edit_price: String,
    val edit_notes: String,
    val session_format: String,
    val stage_format: String,
    val open_today: String,
    val open_for_days_format: String,
    val no_diagnosis: String,
    val diagnosis_format: String,
    val general_badge: String,
    val surfaces_selected_format: String,
    val shade_value_format: String,
    val material_label_format: String,
    val steps_recorded_format: String,
    val complications_format: String,
    val shared: String,
    val notes: String,
    val no_notes: String,
    val notes_footnote: String,
    val card_surfaces: String,
    val card_caries_depth: String,
    val card_caries_method: String,
    val card_material: String,
    val card_parameters: String,
    val card_isolation: String,
    val group_preparation: String,
    val group_restoration: String,
    val card_complications: String,
    val detail_optional: String,
    val no_review_date: String,
    val clear: String,
    val select_date: String,
    val cancel: String,
    val save: String,
    val confirm: String,
    val cancel_procedure_title: String,
    val retained_amount: String,
    val reason: String,
    val keep_procedure: String,
    val price: String,
    val variant_format: String,
    val sync_synced: String,
    val visit_subtitle_format: String,
    val procedure_value_label: String,
    val list_price_format: String,
    val counter_format: String,
    val material_hint: String,
    val surfaces_summary_format: String,
    val surfaces_summary_empty: String,
    val caries_depth_hint: String,
    val material_price_list: String,
    val chair_side_steps: String,
    val steps_count_format: String,
    val optional: String,
    val unset: String,
    val follow_up: String,
    val surf_m: String,
    val surf_o: String,
    val surf_d: String,
    val surf_b: String,
    val surf_l: String,
    val surf_i: String,
    val step_condensation: String,
    val step_carving: String,
    val step_conditioner: String,
    val step_mixing: String,
    val step_placement: String,
    val shade_a1: String,
    val shade_a2: String,
    val shade_a3: String,
    val shade_a3_5: String,
    val shade_a4: String,
    val shade_b1: String,
    val shade_b2: String,
    val shade_b3: String,
    val shade_b4: String,
    val shade_c1: String,
    val shade_c2: String,
    val shade_c3: String,
    val shade_c4: String,
    val shade_d2: String,
    val shade_d3: String,
    val shade_d4: String,
    val base_rmgi: String,
    val base_gi: String,
    val base_caoh: String,
    val base_zoe: String,
    val base_flow: String,
    val matrix_sectional: String,
    val matrix_tofflemire: String,
    val matrix_transparent: String,
    val matrix_wedge: String,
    val option_other: String,
    val finish_treatment: String,
    val keep_open: String,
    val validation_missing_surface: String,
    val validation_missing_material: String,
    val existing_restoration: String,
    val none: String,
    val depth_enamel: String,
    val depth_dentin: String,
    val depth_near_pulp: String,
    val depth_pulp_exposure: String,
    val mat_composite: String,
    val mat_amalgam: String,
    val mat_gic: String,
    val mat_resin_cement: String,
    val mat_irm: String,
    val missing_price_title: String,
    val missing_price_body_format: String,
    val missing_price_field: String,
    val missing_price_save_default: String,
    val missing_price_confirm: String,
    val missing_price_invalid: String,
    val price_list_write_failed: String
)

data class SurgicalStrings(
    val tab_extraction: String,
    val tab_socket: String,
    val tab_after_care: String,
    val tab_notes: String,
    val procedure_value_label: String,
    val list_price_format: String,
    val edit_price: String,
    val stage_format: String,
    val open_today: String,
    val open_for_days_format: String,
    val diagnosis_format: String,
    val no_diagnosis: String,
    val general_badge: String,
    val card_extraction_type: String,
    val hint_sets_value: String,
    val type_simple: String,
    val type_surgical: String,
    val card_anesthesia: String,
    val agent: String,
    val cartridges: String,
    val cartridges_value_format: String,
    val medical_alerts_checked: String,
    val card_outcome: String,
    val hint_tap_all: String,
    val technique_elevation: String,
    val technique_forceps: String,
    val technique_root_division: String,
    val card_fractured: String,
    val fractured_note_hint: String,
    val card_bleeding: String,
    val bleeding_pressure: String,
    val bleeding_suture: String,
    val bleeding_haemostatic: String,
    val card_socket: String,
    val packed: String,
    val packed_with: String,
    val socket_at_end: String,
    val state_dry: String,
    val state_oozing: String,
    val state_controlled: String,
    val card_instructions: String,
    val instructions_counter_format: String,
    val send_to_patient: String,
    val sent: String,
    val sent_at_format: String,
    val sent_with_time_format: String,
    val send_again: String,
    val card_review: String,
    val review_date: String,
    val no_review_date: String,
    val suture_removal: String,
    val card_complications: String,
    val comp_none: String,
    val comp_dry_socket: String,
    val comp_bleeding: String,
    val comp_swelling: String,
    val comp_trismus: String,
    val comp_fracture: String,
    val optional: String,
    val shared: String,
    val notes: String,
    val no_notes: String,
    val notes_footnote: String,
    val edit_notes: String,
    val save: String,
    val keep_open: String,
    val finish_treatment: String,
    val cancel: String,
    val validation_missing_type: String,
    val agent_articaine_100: String,
    val agent_articaine_200: String,
    val agent_lido_80: String,
    val agent_lido_100: String,
    val agent_mepi_plain: String,
    val agent_bupi: String,
    val agent_prilo: String,
    val agent_other: String,
    val pack_gelatin: String,
    val pack_collagen: String,
    val pack_oxidised: String,
    val pack_graft: String,
    val pack_prf: String,
    val pack_other: String,
    val missing_price_title: String,
    val missing_price_body_format: String,
    val missing_price_field: String,
    val missing_price_save_default: String,
    val missing_price_confirm: String,
    val missing_price_invalid: String,
    val price_list_write_failed: String,
    val instruction_no_rinsing: String,
    val instruction_soft_diet: String,
    val instruction_cold_compress: String,
    val instruction_pain_relief: String,
    val instruction_no_smoking: String,
    val instruction_call_bleeding: String,
    val unset: String,
    val complications_count_format: String,
    val history_date_pattern: String,
    val validation_missing_phone: String,
    val validation_send_failed: String
)

data class PreventiveStrings(
    val fluoride_agent: String,
    val agent_varnish: String,
    val agent_varnish_conc: String,
    val agent_gel: String,
    val agent_gel_conc: String,
    val agent_foam: String,
    val agent_foam_conc: String,
    val agent_sdf: String,
    val agent_sdf_conc: String,
    val fluoride_teeth: String,
    val fluoride_method: String,
    val method_tray: String,
    val method_brush: String,
    val method_swab: String,
    val fluoride_isolation: String,
    val isolation_cotton_rolls: String,
    val isolation_rubber_dam: String,
    val isolation_gauze: String,
    val fluoride_indications: String,
    val indication_high_caries_risk: String,
    val indication_white_spot: String,
    val indication_post_ortho: String,
    val indication_hypersensitivity: String,
    val fluoride_recall: String,

    val sealant_material: String,
    val sealant_resin_light: String,
    val sealant_gic: String,
    val sealant_flowable: String,
    val material_resin_light_state: String,
    val material_gic_state: String,
    val material_flowable_state: String,
    val sealant_steps: String,
    val sealant_step_clean_pits: String,
    val sealant_step_etch_15s: String,
    val sealant_step_isolate_dry: String,
    val sealant_step_apply_cure: String,
    val sealant_step_check_occlusion: String,
    val sealant_step_count_format: String,
    val sealant_retention: String,
    val retention_complete: String,
    val retention_partial: String,
    val retention_lost: String,
    val sealant_follow_up: String,

    val recall_none: String,
    val recall_3_months: String,
    val recall_6_months: String,
    val recall_12_months: String,

    val pedo_age: String,
    val pedo_age_years: String,
    val pedo_age_months: String,
    val pedo_teeth: String,
    val pedo_cooperation: String,
    val coop_cooperative: String,
    val coop_anxious: String,
    val coop_uncooperative: String,
    val pedo_parent_in_room: String,
    val pedo_prevention: String,
    val prevention_cleaning_polish: String,
    val prevention_fluoride_varnish: String,
    val prevention_sealant: String,
    val prevention_brushing_instruction: String,
    val prevention_dietary_advice: String,
    val prevention_silver_nitrate: String,
    val pedo_caries_risk: String,
    val risk_low: String,
    val risk_moderate: String,
    val risk_high: String,
    val pedo_next_visit: String,
    val pedo_age_value_format: String,
    val fluoride_name: String,
    val sealant_name: String,
    val pedo_name: String
) {
    fun procedureName(type: ProcedureType): String = when (type) {
        ProcedureType.FLUORIDE -> fluoride_name
        ProcedureType.SEALANT -> sealant_name
        ProcedureType.PEDO_GEN -> pedo_name
        else -> type.name
    }
}

data class EndoStrings(
    val tab_access: String,
    val tab_biomech: String,
    val tab_obturation: String,
    val tab_restoration: String,
    val phase_access: String,
    val phase_biomech: String,
    val phase_obturation: String,
    val phase_restoration: String,
    val this_session: String,
    val session_of_format: String,
    val open_for_days_format: String,
    val open_today: String,
    val diagnosis_prefix: String,
    val no_diagnosis: String,
    val procedure_value: String,
    val custom_chip: String,
    val list_price_format: String,
    val edit_price: String,
    val edit_notes: String,
    val unpriced: String,
    val stage_of_format: String,
    val canals_discovered_format: String,
    val canals_and_roots_format: String,
    val access_card: String,
    val access_type: String,
    val access_status: String,
    val access_complete: String,
    val access_incomplete: String,
    val unset: String,
    val canals_card: String,
    val no_canals: String,
    val add_canal: String,
    val delete_canal_title: String,
    val delete_canal_body: String,
    val delete_canal_body_plain: String,
    val access_suggestion_conventional: String,
    val access_suggestion_coronal: String,
    val master_cone_label: String,
    val delete: String,
    val cancel: String,
    val save: String,
    val add: String,
    val new_root: String,
    val canal_code: String,
    val access_footnote: String,
    val prep_card: String,
    val rotary: String,
    val apex_locator: String,
    val irrigation: String,
    val wl_card: String,
    val wl: String,
    val ref_point: String,
    val maf: String,
    val measured_count_format: String,
    val obturated: String,
    val not_obturated: String,
    val master_cone_format: String,
    val obturation_card: String,
    val technique: String,
    val obturation_status_card: String,
    val obturation_footnote: String,
    val restoration_card: String,
    val post_type: String,
    val core_material: String,
    val restoration_done_row: String,
    val done: String,
    val not_done: String,
    val readiness_card: String,
    val readiness_obturation: String,
    val readiness_master_cone: String,
    val readiness_restoration: String,
    val waiting_obturation: String,
    val waiting_restoration: String,
    val ready_to_finish: String,
    val restoration_footnote: String,
    val notes_card: String,
    val shared_chip: String,
    val no_notes: String,
    val notes_footnote: String,
    val keep_open: String,
    val finish_treatment: String,
    val legacy_canals_note: String,
    val tooth_generic: String,
    val canal_mb: String,
    val canal_mb2: String,
    val canal_ml: String,
    val canal_db: String,
    val canal_dl: String,
    val canal_b: String,
    val canal_p: String,
    val canal_d: String,
    val canal_main: String,
    val tooth_molar: String,
    val tooth_premolar: String,
    val tooth_canine: String,
    val tooth_incisor: String,
    val tooth_deciduous: String,
    val cancel_dialog_title: String,
    val retained_amount_hint: String,
    val reason_hint: String,
    val confirm_cancellation: String,
    val keep_procedure: String,
    val list_separator: String,
    val visit_with_date: String,
    val session_label_format: String,
    val session_label_phases_format: String,
    val session_phases_count_format: String,
    val obturated_of_format: String,
    val obturated_of_canals_format: String,
    val canals_count_format: String,
    val use_price: String,
    val root_label: String
)

data class ReceptionHomeStrings(
    val waiting_count_label: String,
    val expected_count_label: String,
    val chair_count_label: String,
    val done_count_label: String,
    val collected_today: String,
    val debtors_total: String,
    val heading_waiting: String,
    val heading_next_up: String,
    val heading_needs_booking: String,
    val action_payment: String,
    val action_arrived: String,
    val action_book: String,
    val empty_waiting: String,
    val empty_next_up: String,
    val empty_needs_booking: String,
    val sheet_title: String,
    val sheet_total_charged: String,
    val sheet_total_paid: String,
    val sheet_debt: String,
    val sheet_amount: String,
    val source_cash: String,
    val source_visa: String,
    val sheet_note: String,
    val sheet_confirm: String,
    val open_visits_strip: String,
    val open_visits_title: String,
    val visit_opened_at_format: String,
    val close_visit_action: String,
    val close_visit_confirm: String,
    val close_visit_failed: String,
    val open_age_less_than_hour: String,
    val open_age_hour_1: String,
    val open_age_hour_2: String,
    val open_age_hours_few: String,
    val open_age_hours_many: String,
    val open_age_day_1: String,
    val open_age_day_2: String,
    val open_age_days_few: String,
    val open_age_days_many: String,
    val open_age_hour_1_min_1: String,
    val open_age_hour_1_mins: String,
    val open_age_hour_2_min_1: String,
    val open_age_hour_2_mins: String,
    val open_age_hours_few_min_1: String,
    val open_age_hours_few_mins: String,
    val open_age_hours_many_min_1: String,
    val open_age_hours_many_mins: String,
    val open_age_day1_min_1: String,
    val open_age_day2_min_1: String,
    val open_age_days_few_min_1: String,
    val open_age_days_many_min_1: String,
    val open_age_day1_hour_1: String,
    val open_age_day1_hour_2: String,
    val open_age_day1_hours_few: String,
    val open_age_day1_hours_many: String,
    val open_age_day2_hour_1: String,
    val open_age_day2_hour_2: String,
    val open_age_day2_hours_few: String,
    val open_age_day2_hours_many: String,
    val open_age_days_few_hour_1: String,
    val open_age_days_few_hour_2: String,
    val open_age_days_few_hours_few: String,
    val open_age_days_few_hours_many: String,
    val open_age_days_many_hour_1: String,
    val open_age_days_many_hour_2: String,
    val open_age_days_many_hours_few: String,
    val open_age_days_many_hours_many: String
)

data class PaymentHistoryStrings(
    val title: String,
    val total_paid_row: String,
    val summary_title: String,
    val summary_count: String,
    val summary_largest: String,
    val empty: String,
    val recorded_by_format: String,
    val footnote: String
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
    val moreV2: MoreV2Strings,
    val medicalHistoryGroup: MedicalHistoryStrings,
    val syncHealthGroup: SyncHealthStrings,
    val backupGroup: BackupStrings,
    val endoGroup: EndoStrings,
    val restorativeGroup: RestorativeStrings,
    val surgicalGroup: SurgicalStrings,
    val preventiveGroup: PreventiveStrings,
    val settingsScreenGroup: SettingsScreenStrings,
    val receptionHomeGroup: ReceptionHomeStrings,
    val paymentHistoryGroup: PaymentHistoryStrings
) {
    val preventive: PreventiveStrings get() = preventiveGroup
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
    val call: String get() = patientGroup.call
    val whatsapp: String get() = patientGroup.whatsapp
    val schedule_appointment: String get() = patientGroup.schedule_appointment
    val payment: String get() = patientGroup.payment
    val chart: String get() = patientGroup.chart
    val status_charged: String get() = patientGroup.status_charged
    val status_paid: String get() = patientGroup.status_paid
    val status_due: String get() = patientGroup.status_due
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
    val recorded_on_closed_visit: String get() = procedureGroup.recorded_on_closed_visit
    val unpriced: String get() = procedureGroup.unpriced
    val new_prescription: String get() = procedureGroup.new_prescription
    val prescription_saved_visit_notice: String get() = procedureGroup.prescription_saved_visit_notice
    val link_procedure: String get() = procedureGroup.link_procedure
    val ready_prescriptions: String get() = procedureGroup.ready_prescriptions
    val medicines: String get() = procedureGroup.medicines
    val add_medicine: String get() = procedureGroup.add_medicine
    val dose: String get() = procedureGroup.dose
    val frequency: String get() = procedureGroup.frequency
    val duration: String get() = procedureGroup.duration
    val patient_notes: String get() = procedureGroup.patient_notes
    val save_prescription: String get() = procedureGroup.save_prescription
    val rx_marker: String get() = procedureGroup.rx_marker
    val prescription_label: String get() = procedureGroup.prescription_label
    val visit_prefix: String get() = procedureGroup.visit_prefix
    val no_other_procedures: String get() = procedureGroup.no_other_procedures
    val no_medications_prompt: String get() = procedureGroup.no_medications_prompt
    val drug_name_hint: String get() = procedureGroup.drug_name_hint
    val visit_records_load_error: String get() = procedureGroup.visit_records_load_error
    val tmpl_surgical_extraction: String get() = procedureGroup.tmpl_surgical_extraction
    val tmpl_pain_endo: String get() = procedureGroup.tmpl_pain_endo
    val tmpl_pediatric: String get() = procedureGroup.tmpl_pediatric
    val tmpl_pregnancy_safe: String get() = procedureGroup.tmpl_pregnancy_safe
    val tooth_prefix: String get() = procedureGroup.tooth_prefix
    val prescription_prefix: String get() = procedureGroup.prescription_prefix
    val procedure_prefix: String get() = procedureGroup.procedure_prefix
    val loading_visit_procedures: String get() = procedureGroup.loading_visit_procedures
    val send_whatsapp: String get() = procedureGroup.send_whatsapp
    val whatsapp_phone_missing: String get() = procedureGroup.whatsapp_phone_missing
    val send_whatsapp_dialog_title: String get() = procedureGroup.send_whatsapp_dialog_title
    val whatsapp_msg_header: String get() = procedureGroup.whatsapp_msg_header
    val whatsapp_notes_prefix: String get() = procedureGroup.whatsapp_notes_prefix
    val whatsapp_launch_error: String get() = procedureGroup.whatsapp_launch_error
    val sent_notice_opened: String get() = procedureGroup.sent_notice_opened
    val whatsapp_saving_in_progress: String get() = procedureGroup.whatsapp_saving_in_progress
    val whatsapp_phone_invalid: String get() = procedureGroup.whatsapp_phone_invalid
    val save_pdf: String get() = procedureGroup.save_pdf
    val pdf_save_success: String get() = procedureGroup.pdf_save_success
    val pdf_save_error: String get() = procedureGroup.pdf_save_error
    val rx_pdf_title: String get() = procedureGroup.rx_pdf_title
    val rx_pdf_default_clinic: String get() = procedureGroup.rx_pdf_default_clinic
    val rx_pdf_patient_label: String get() = procedureGroup.rx_pdf_patient_label
    val rx_pdf_visit_date_label: String get() = procedureGroup.rx_pdf_visit_date_label
    val rx_pdf_doctor_label: String get() = procedureGroup.rx_pdf_doctor_label
    val rx_pdf_col_no: String get() = procedureGroup.rx_pdf_col_no
    val rx_pdf_col_drug: String get() = procedureGroup.rx_pdf_col_drug
    val rx_pdf_col_dose: String get() = procedureGroup.rx_pdf_col_dose
    val rx_pdf_col_freq: String get() = procedureGroup.rx_pdf_col_freq
    val rx_pdf_col_dur: String get() = procedureGroup.rx_pdf_col_dur
    val rx_pdf_notes_label: String get() = procedureGroup.rx_pdf_notes_label
    val rx_pdf_save_first_notice: String get() = procedureGroup.rx_pdf_save_first_notice
    val pdf_file_not_found: String get() = procedureGroup.pdf_file_not_found
    val pdf_no_viewer: String get() = procedureGroup.pdf_no_viewer
    val rx_new_title: String get() = procedureGroup.rx_new_title
    val rx_edit_title: String get() = procedureGroup.rx_edit_title
    val rx_subtitle: String get() = procedureGroup.rx_subtitle
    val rx_link_procedure: String get() = procedureGroup.rx_link_procedure
    val rx_templates_header: String get() = procedureGroup.rx_templates_header
    val rx_add_drug: String get() = procedureGroup.rx_add_drug
    val rx_notes_patient: String get() = procedureGroup.rx_notes_patient
    val rx_save_prescription: String get() = procedureGroup.rx_save_prescription
    val rx_closed_visit_notice: String get() = procedureGroup.rx_closed_visit_notice
    val rx_visit_picker_title: String get() = procedureGroup.rx_visit_picker_title
    val rx_visit_open: String get() = procedureGroup.rx_visit_open
    val rx_visit_closed: String get() = procedureGroup.rx_visit_closed
    val rx_filed_on_format: String get() = procedureGroup.rx_filed_on_format
    val rx_send_history: String get() = procedureGroup.rx_send_history
    val rx_err_send_not_launched: String get() = procedureGroup.rx_err_send_not_launched
    val rx_past_prescriptions: String get() = procedureGroup.rx_past_prescriptions
    val rx_drug_count_format: String get() = procedureGroup.rx_drug_count_format
    val rx_open_pdf: String get() = procedureGroup.rx_open_pdf
    val rx_linked_older_visit: String get() = procedureGroup.rx_linked_older_visit
    val rx_remembered_drugs: String get() = procedureGroup.rx_remembered_drugs
    val rx_err_open_pdf: String get() = procedureGroup.rx_err_open_pdf
    val rx_send_history_more_format: String get() = procedureGroup.rx_send_history_more_format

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
    val tooth_label: String get() = chartGroup.tooth_label
    val select_procedure: String get() = chartGroup.select_procedure
    val quick_add: String get() = chartGroup.quick_add
    val more_procedures: String get() = chartGroup.more_procedures
    val diagnosis_load_error: String get() = chartGroup.diagnosis_load_error
    val no_diagnoses_recorded: String get() = chartGroup.no_diagnoses_recorded
    val extraction: String get() = chartGroup.extraction
    val bridge: String get() = chartGroup.bridge
    val veneer: String get() = chartGroup.veneer
    val scaling: String get() = chartGroup.scaling
    val endo_retreatment: String get() = chartGroup.endo_retreatment
    val impacted_surgery: String get() = chartGroup.impacted_surgery
    val abscess_drainage: String get() = chartGroup.abscess_drainage
    val implant_placement: String get() = chartGroup.implant_placement
    val endodontics_category: String get() = chartGroup.endodontics_category
    val restorative_category: String get() = chartGroup.restorative_category
    val prosthodontics_category: String get() = chartGroup.prosthodontics_category
    val surgery_category: String get() = chartGroup.surgery_category
    val multi_unit_format: String get() = chartGroup.multi_unit_format
    val usually: String get() = chartGroup.usually

    // Appointments
    val appointments: String get() = appointmentGroup.appointments
    val no_appointments: String get() = appointmentGroup.no_appointments
    val next_step: String get() = appointmentGroup.next_step
    val conflict_msg: String get() = appointmentGroup.conflict_msg

    val backup_stale_warning_format: String get() = homeV2.backup_stale_warning_format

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
    val status_draft: String get() = labGroup.status_draft
    val status_sent: String get() = labGroup.status_sent
    val status_received: String get() = labGroup.status_received
    val status_delivered: String get() = labGroup.status_delivered
    val status_returned: String get() = labGroup.status_returned
    val tab_all: String get() = labGroup.tab_all
    val tab_sent: String get() = labGroup.tab_sent
    val tab_received: String get() = labGroup.tab_received
    val tab_delivered: String get() = labGroup.tab_delivered
    val tab_returned: String get() = labGroup.tab_returned
    val action_send: String get() = labGroup.action_send
    val action_receive: String get() = labGroup.action_receive
    val action_deliver: String get() = labGroup.action_deliver
    val action_return: String get() = labGroup.action_return
    val overdue_header: String get() = labGroup.overdue_header
    val days_late_format: String get() = labGroup.days_late_format
    val not_sent_yet: String get() = labGroup.not_sent_yet
    val review_accepted: String get() = labGroup.review_accepted
    val review_rejected: String get() = labGroup.review_rejected
    val review_unset: String get() = labGroup.review_unset
    val accept_review: String get() = labGroup.accept_review
    val reject_review: String get() = labGroup.reject_review
    val sent_date_label: String get() = labGroup.sent_date_label
    val review_status_label: String get() = labGroup.review_status_label

    // Finance screens
    val statistics: String get() = financeGroup.statistics
    val settlement: String get() = financeGroup.settlement
    val expenses: String get() = financeGroup.expenses
    val doctor_revenue: String get() = financeGroup.doctor_revenue
    val current_balance: String get() = financeGroup.current_balance
    val transaction_history: String get() = financeGroup.transaction_history
    val deposit: String get() = financeGroup.deposit
    val withdrawal: String get() = financeGroup.withdrawal
    val financial_analytics: String get() = financeGroup.financial_analytics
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
    val preferences: String get() = settingGroup.preferences
    val no_upcoming: String get() = settingGroup.no_upcoming
    val manage_staff: String get() = settingGroup.manage_staff
    val add_manage_assistants: String get() = settingGroup.add_manage_assistants
    val link_new_assistant: String get() = settingGroup.link_new_assistant
    val enter_assistant_email: String get() = settingGroup.enter_assistant_email
    val assistant_email: String get() = settingGroup.assistant_email
    val link_assistant: String get() = settingGroup.link_assistant
    val current_assistants: String get() = settingGroup.current_assistants
    val no_assistants_yet: String get() = settingGroup.no_assistants_yet
    val remove_assistant: String get() = settingGroup.remove_assistant
    val remove_assistant_confirm: String get() = settingGroup.remove_assistant_confirm

    // Medical
    val heart: String get() = medicalGroup.heart
    val diabetes: String get() = medicalGroup.diabetes
    val allergy: String get() = medicalGroup.allergy
    val thinners: String get() = medicalGroup.thinners
    val hepatitis: String get() = medicalGroup.hepatitis
    val pregnancy: String get() = medicalGroup.pregnancy
    val add_other_allergy: String get() = medicalHistoryGroup.add_other_allergy
    val add_other_condition: String get() = medicalHistoryGroup.add_other_condition
    val add_other_medication: String get() = medicalHistoryGroup.add_other_medication
    val name_asterisk: String get() = medicalHistoryGroup.name_asterisk
    val other_conditions: String get() = medicalHistoryGroup.other_conditions
    val yes: String get() = medicalHistoryGroup.yes
    val rule_bleeding_forbidden: String get() = medicalHistoryGroup.rule_bleeding_forbidden
    val rule_bleeding_safe: String get() = medicalHistoryGroup.rule_bleeding_safe
    val rule_penicillin_forbidden: String get() = medicalHistoryGroup.rule_penicillin_forbidden
    val rule_penicillin_safe: String get() = medicalHistoryGroup.rule_penicillin_safe
    val rule_diabetes_forbidden: String get() = medicalHistoryGroup.rule_diabetes_forbidden
    val rule_diabetes_safe: String get() = medicalHistoryGroup.rule_diabetes_safe
    val rule_hypertension_forbidden: String get() = medicalHistoryGroup.rule_hypertension_forbidden
    val rule_hypertension_safe: String get() = medicalHistoryGroup.rule_hypertension_safe
    val rule_pregnancy_forbidden: String get() = medicalHistoryGroup.rule_pregnancy_forbidden
    val rule_pregnancy_safe: String get() = medicalHistoryGroup.rule_pregnancy_safe
    val rule_liver_forbidden: String get() = medicalHistoryGroup.rule_liver_forbidden
    val rule_liver_safe: String get() = medicalHistoryGroup.rule_liver_safe

    // Auth
    val enter_pin: String get() = authGroup.enter_pin
    val wrong_pin: String get() = authGroup.wrong_pin
    val too_many_attempts: String get() = authGroup.too_many_attempts
    val email_not_verified: String get() = authGroup.email_not_verified
    val verify_email_title: String get() = authGroup.verify_email_title
    val verify_email_instruction_format: String get() = authGroup.verify_email_instruction_format
    val resend_countdown_format: String get() = authGroup.resend_countdown_format
    val resend_email: String get() = authGroup.resend_email
    val verification_email_sent: String get() = authGroup.verification_email_sent
    val verified_my_email: String get() = authGroup.verified_my_email
    val setup_first_clinic: String get() = authGroup.setup_first_clinic
    val create_or_join_clinic: String get() = authGroup.create_or_join_clinic
    val create_new_clinic: String get() = authGroup.create_new_clinic
    val clinic_name_label: String get() = authGroup.clinic_name_label
    val create_clinic_button: String get() = authGroup.create_clinic_button
    val join_existing_clinic: String get() = authGroup.join_existing_clinic
    val enter_invitation_code_hint: String get() = authGroup.enter_invitation_code_hint
    val invitation_code_label: String get() = authGroup.invitation_code_label
    val verify_invitation: String get() = authGroup.verify_invitation
    val invitation_preview: String get() = authGroup.invitation_preview
    val invited_email: String get() = authGroup.invited_email
    val assigned_role: String get() = authGroup.assigned_role
    val status: String get() = authGroup.status
    val expires_format: String get() = authGroup.expires_format
    val accept_invitation: String get() = authGroup.accept_invitation
    val change_code_back: String get() = authGroup.change_code_back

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
    val sync_health: String get() = moreV2.sync_health
    val endo: EndoStrings get() = endoGroup
    val restorative: RestorativeStrings get() = restorativeGroup
    val surgical: SurgicalStrings get() = surgicalGroup
}
