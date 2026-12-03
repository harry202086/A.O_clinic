package com.aoclinic.ui.theme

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
        confirm = "تأكيد",
        basic_info = "المعلومات الأساسية",
        medical_history = "التاريخ الطبي",
        medical_notes = "ملاحظات طبية",
        current_meds = "الأدوية الحالية",
        forbidden_drugs = "الحساسية والأدوية الممنوعة",
        save_and_visit = "حفظ وبدء الزيارة",
        duplicate_phone_title = "رقم الهاتف مسجل مسبقاً",
        continue_as_another = "متابعة كشخص آخر",
        open_existing_file = "فتح الملف الموجود",
        select_relation = "اختر صلة القرابة:",
        relation_father = "أب",
        relation_brother = "أخ",
        relation_son = "ابن",
        relation_uncle = "عم / خال",
        relation_grandfather = "جد",
        relation_mother = "أم",
        relation_sister = "أخت",
        relation_daughter = "ابنة",
        relation_aunt = "عمة / خالة",
        relation_grandmother = "جدة",
        relation_other = "آخر",
        required_field = "هذا الحقل مطلوب"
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
