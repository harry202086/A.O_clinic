package com.aoclinic.ui.theme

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
        confirm = "Confirm",
        basic_info = "Basic Information",
        medical_history = "Medical History",
        medical_notes = "Medical Notes (Free Text)",
        current_meds = "Current medications",
        forbidden_drugs = "Allergies / Forbidden drugs",
        save_and_visit = "Save & Start Visit",
        duplicate_phone_title = "Phone Already Registered",
        continue_as_another = "Continue as another person",
        open_existing_file = "Open existing file",
        select_relation = "Select family relation:",
        relation_father = "Father",
        relation_brother = "Brother",
        relation_son = "Son",
        relation_uncle = "Uncle",
        relation_grandfather = "Grandfather",
        relation_mother = "Mother",
        relation_sister = "Sister",
        relation_daughter = "Daughter",
        relation_aunt = "Aunt",
        relation_grandmother = "Grandmother",
        relation_other = "Other",
        required_field = "This field is required"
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
