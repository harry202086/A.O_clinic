package com.aoclinic.ui.nav

import android.util.Log
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.system.AuthManager
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.AppError
import com.aoclinic.domain.ProcedureType
import com.aoclinic.system.UserRole
import com.aoclinic.ui.screens.*
import com.aoclinic.ui.screens.patient.PatientProfileScreen
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceScreen
import kotlinx.coroutines.launch

@Composable
fun AppNavGraph(
    navController: NavHostController,
    authManager: AuthManager,
    drawerState: DrawerState,
    setCustomDrawer: ((@Composable ColumnScope.() -> Unit)?) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    // مراقبة حالة تسجيل الدخول: إذا خرج المستخدم، انتقل لشاشة الدخول فوراً
    val userProfile by authManager.userProfile.collectAsState()
    LaunchedEffect(userProfile) {
        if (userProfile == null && !authManager.isLoggedIn) {
            navController.navigate(Routes.LOGIN) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    // دالة مساعدة للتنقل بين الأقسام الرئيسية دون تراكم الصفحات
    val navigateMain: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    NavHost(navController = navController, startDestination = Routes.SPLASH, modifier = modifier) {
        composable(Routes.SPLASH) {
            SplashScreen(onNext = {
                val user = authManager.userProfile.value
                if (user == null) {
                    navController.navigate(Routes.LOGIN) { popUpTo(Routes.SPLASH) { inclusive = true } }
                } else {
                    val dest = if (user.role == UserRole.ASSISTANT || user.role == UserRole.RECEPTION) Routes.ASSISTANT_DASHBOARD else Routes.DASHBOARD
                    navController.navigate(dest) { popUpTo(Routes.SPLASH) { inclusive = true } }
                }
            })
        }

        composable(Routes.LOGIN) {
            LoginScreen(onLoginSuccess = {
                val role = authManager.userProfile.value?.role
                val dest = if (role == UserRole.ASSISTANT || role == UserRole.RECEPTION) Routes.ASSISTANT_DASHBOARD else Routes.DASHBOARD
                navController.navigate(dest) { popUpTo(Routes.LOGIN) { inclusive = true } }
            })
        }

        composable(Routes.DASHBOARD) {
            LaunchedEffect(Unit) { setCustomDrawer(null) } // إعادة تعيين للقائمة الافتراضية
            DashboardScreen(
                onOpenPatientProfile = { id -> 
                    navController.navigate("${Routes.PATIENT_PROFILE}/$id") {
                        launchSingleTop = true
                    }
                },
                onOpenTodaySchedule = { navigateMain(Routes.TODAY_SCHEDULE) },
                onNavigate = { route -> navigateMain(route) },
                drawerState = drawerState
            )
        }

        composable(Routes.DAILY_SETTLEMENT) {
            DailySettlementScreen(
                onBack = { navController.popBackStack() },
                onOpenPatientProfile = { id ->
                    navController.navigate("${Routes.PATIENT_PROFILE}/$id") {
                        launchSingleTop = true
                    }
                },
                drawerState = drawerState
            )
        }

        composable(Routes.TODAY_SCHEDULE) {
            AppointmentHubScreen(
                onBack = { navController.popBackStack() },
                onOpenPatientProfile = { patientId, appointmentId -> 
                    navController.navigate(Routes.patientProfile(patientId, appointmentId)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Routes.ASSISTANT_DASHBOARD) {
            AssistantDashboardScreen(
                onOpenPatientProfile = { id -> 
                    navController.navigate("${Routes.PATIENT_PROFILE}/$id") {
                        launchSingleTop = true
                    }
                },
                onAddNewPatient = { navController.navigate(Routes.ADD_PATIENT) },
                onBookAppointment = { navController.navigate(Routes.APPOINTMENT_HUB) },
                onViewDailySummary = { /* ASSISTANT: settlement access restricted */ },
                onViewAllAppointments = { navController.navigate(Routes.APPOINTMENT_HUB) },
                onMenuClick = { scope.launch { drawerState.open() } }
            )
        }

        composable(Routes.ASSISTANT_APPOINTMENTS) {
            AppointmentHubScreen(
                onBack = { navController.popBackStack() },
                onOpenPatientProfile = { patientId, appointmentId -> 
                    navController.navigate(Routes.patientProfile(patientId, appointmentId)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Routes.ALL_APPOINTMENTS) {
            AppointmentHubScreen(
                onBack = { navController.popBackStack() },
                onOpenPatientProfile = { patientId, appointmentId ->
                    navController.navigate(Routes.patientProfile(patientId, appointmentId)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(
            route = "${Routes.PATIENTS}?walletsOnly={walletsOnly}",
            arguments = listOf(navArgument("walletsOnly") { type = NavType.BoolType; defaultValue = false })
        ) { backStackEntry ->
            val walletsOnly = backStackEntry.arguments?.getBoolean("walletsOnly") ?: false
            PatientsScreen( 
                onAdd = { navController.navigate(Routes.ADD_PATIENT) },
                onOpenPatient = { id -> 
                    navController.navigate("${Routes.PATIENT_PROFILE}/$id") {
                        launchSingleTop = true
                    }
                },
                drawerState = drawerState,
                initialWalletsOnly = walletsOnly
            )
        }

        composable(Routes.ADD_PATIENT) {
            PatientFormScreen(
                mode = PatientFormMode.ADD,
                onBack = { navController.popBackStack() },
                onSaveAndVisit = { patientId ->
                    navController.navigate("${Routes.PATIENT_PROFILE}/$patientId") {
                        popUpTo(Routes.ADD_PATIENT) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = "${Routes.EDIT_PATIENT}/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.StringType })
        ) { backStackEntry ->
            val patientId = backStackEntry.arguments?.getString("patientId") ?: ""
            PatientFormScreen(
                mode = PatientFormMode.EDIT,
                patientId = patientId,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "${Routes.PATIENT_PROFILE}/{patientId}?appointmentId={appointmentId}",
            arguments = listOf(
                navArgument("patientId") { type = NavType.StringType },
                navArgument("appointmentId") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            val patientId = backStackEntry.arguments?.getString("patientId") ?: ""
            val appointmentId = backStackEntry.arguments?.getString("appointmentId")
            val profileVm: PatientProfileVm = hiltViewModel(backStackEntry)
            Log.d("AO_FORENSIC_B1_NAV", "AppNavGraph PATIENT_PROFILE entry patientId=$patientId appointmentId=$appointmentId timestamp=${System.currentTimeMillis()}")
            PatientProfileScreen(
                patientId = patientId,
                appointmentId = appointmentId,
                vm = profileVm,
                onBack = { navController.popBackStack() },
                onOpenChart = {
                    Log.d("AO_FORENSIC_B1_NAV", "AppNavGraph onOpenChart (Read-Only) -> Routes.chart(patientId=$patientId, visitId=none) timestamp=${System.currentTimeMillis()}")
                    navController.navigate(Routes.chart(patientId, "none", appointmentId))
                },
                onOpenProcedure = { visitId, tooth, type -> 
                    Log.d("AO_FORENSIC_B1_NAV", "AppNavGraph onOpenProcedure -> Routes.resolveProcedureNavigation(visitId=$visitId, tooth=$tooth, type=$type, patientId=$patientId) timestamp=${System.currentTimeMillis()}")
                    navController.navigate(Routes.resolveProcedureNavigation(visitId, tooth, type, patientId = patientId, appointmentId = appointmentId)) 
                },
                onOpenFiles = { id -> navController.navigate("${Routes.PATIENT_GALLERY_FULL}/$id") },
                onEditPatient = { id -> navController.navigate("${Routes.EDIT_PATIENT}/$id") },
                onTransferPatient = { /* Handle transfer */ },
                onOpenPatient = { id ->
                    navController.navigate("${Routes.PATIENT_PROFILE}/$id") {
                        launchSingleTop = true
                    }
                },
                onOpenWalletStatement = { id ->
                    navController.navigate("${Routes.WALLET_STATEMENT}/$id")
                },
                onOpenLabOrders = { id ->
                    navController.navigate("${Routes.LAB_ORDERS}?patientId=$id")
                },
                onOpenAppointment = {
                    navController.navigate(Routes.APPOINTMENT_HUB)
                }
            )
        }

        composable(
            route = "${Routes.PATIENT_HISTORY}/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.StringType })
        ) { backStackEntry ->
            val patientId = backStackEntry.arguments?.getString("patientId") ?: ""
            PatientHistoryScreen(
                patientId = patientId, 
                onBack = { navController.popBackStack() },
                onOpenProcedure = { visitId, tooth, type ->
                    navController.navigate(Routes.resolveProcedureNavigation(visitId, tooth, type, patientId = patientId))
                },
                onOpenLab = { pid -> navController.navigate("${Routes.LAB_ORDERS}?patientId=$pid") },
                onOpenFinance = { pid -> navController.navigate("${Routes.WALLET_STATEMENT}/$pid") },
                onOpenAppointment = { navController.navigate(Routes.APPOINTMENT_HUB) },
                drawerState = drawerState,
                onMenu = { /* No-op in this context */ }
            )
        }

        composable(
            route = "${Routes.PATIENT_FINANCE_FULL}/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.StringType })
        ) { backStackEntry ->
            val patientId = backStackEntry.arguments?.getString("patientId") ?: ""
            PatientFinanceScreen(
                patientId = patientId, 
                onBack = { navController.popBackStack() },
                onOpenWallet = { id -> navController.navigate("${Routes.WALLET_STATEMENT}/$id") },
                drawerState = drawerState,
                onMenu = { /* No-op */ }
            )
        }

        composable(
            route = "${Routes.PATIENT_GALLERY_FULL}/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.StringType })
        ) { backStackEntry ->
            val patientId = backStackEntry.arguments?.getString("patientId") ?: ""
            PatientGalleryFullScreen(
                patientId = patientId, 
                onBack = { navController.popBackStack() },
                onOpenMedia = { mediaId ->
                    // Logic for opening specific media if needed
                }
            )
        }

        composable(
            route = "${Routes.WALLET_STATEMENT}/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.StringType })
        ) { backStackEntry ->
            val patientId = backStackEntry.arguments?.getString("patientId") ?: ""
            WalletStatementScreen(patientId, onBack = { navController.popBackStack() })
        }

        composable(
            route = "${Routes.NEW_VISIT}/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.StringType })
        ) { backStackEntry ->
            val patientId = backStackEntry.arguments?.getString("patientId") ?: ""
            NewVisitScreen(patientId,
                onBack = { navController.popBackStack() },
                onCreated = { visitId, procedures ->
                    val procParam = if (procedures.isNotEmpty()) "?procedures=${procedures.joinToString(",") { it.name }}" else ""
                    navController.navigate("${Routes.CHART}/$patientId/$visitId$procParam") {
                        popUpTo("${Routes.NEW_VISIT}/$patientId") { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = "${Routes.CHART}/{patientId}/{visitId}?procedures={procedures}&appointmentId={appointmentId}",
            arguments = listOf(
                navArgument("patientId") { type = NavType.StringType },
                navArgument("visitId") { type = NavType.StringType; nullable = true; defaultValue = "none" },
                navArgument("procedures") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("appointmentId") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            val pId = backStackEntry.arguments?.getString("patientId") ?: ""
            val vId = backStackEntry.arguments?.getString("visitId") ?: "none"
            val aId = backStackEntry.arguments?.getString("appointmentId")

            ChartScreen(
                patientId = pId,
                visitId = vId,
                appointmentId = aId,
                onBack = { navController.popBackStack(Routes.PATIENT_PROFILE, false) },
                onEditProcedure = { visitId, tooth, type ->
                    navController.navigate(Routes.resolveProcedureNavigation(visitId, tooth, type, patientId = pId, appointmentId = aId))
                },
                onAddProcedure = { tooth, type, contextId ->
                    navController.navigate(Routes.resolveProcedureNavigation(vId, tooth, type, units = tooth.toString(), patientId = pId, appointmentId = aId, contextId = contextId))
                },
                onMultiAddProcedure = { teeth, type, contextId ->
                    val unitsParam = teeth.joinToString(",")
                    navController.navigate(Routes.resolveProcedureNavigation(vId, teeth.first(), type.name, units = unitsParam, patientId = pId, appointmentId = aId, contextId = contextId))
                }
            )
        }

        composable(
            route = "${Routes.PROCEDURE}/{visitId}/{toothNumber}/{procedureType}?units={units}&patientId={patientId}&appointmentId={appointmentId}",
            arguments = listOf(
                navArgument("visitId") { type = NavType.StringType },
                navArgument("toothNumber") { type = NavType.IntType },
                navArgument("procedureType") { type = NavType.StringType },
                navArgument("units") { type = NavType.StringType; defaultValue = "none" },
                navArgument("patientId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("appointmentId") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            val vId = backStackEntry.arguments?.getString("visitId") ?: ""
            val tNum = backStackEntry.arguments?.getInt("toothNumber") ?: 0
            val pType = backStackEntry.arguments?.getString("procedureType") ?: ""
            val unitsArg = backStackEntry.arguments?.getString("units") ?: "none"
            val pId = backStackEntry.arguments?.getString("patientId") ?: ""
            val aId = backStackEntry.arguments?.getString("appointmentId")

            Log.d("AO_FORENSIC_B1_NAV", "AppNavGraph PROCEDURE route entry visitId=$vId toothNumber=$tNum procedureType=$pType patientId=$pId timestamp=${System.currentTimeMillis()}")

            ProcedureScreen(
                visitId = vId, 
                toothNumber = tNum, 
                procedureTypeName = pType, 
                units = unitsArg,
                patientId = pId,
                appointmentId = aId,
                onBack = {
                    Log.d("AO_FORENSIC_B1_NAV", "AppNavGraph ProcedureScreen onBack -> popBackStack() timestamp=${System.currentTimeMillis()}")
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = "${Routes.PROCEDURE_WORKSPACE}/{visitId}/{toothNumber}/{procedureType}?units={units}&patientId={patientId}&appointmentId={appointmentId}&recordId={recordId}&contextId={contextId}",
            arguments = listOf(
                navArgument("visitId") { type = NavType.StringType },
                navArgument("toothNumber") { type = NavType.IntType },
                navArgument("procedureType") { type = NavType.StringType },
                navArgument("units") { type = NavType.StringType; defaultValue = "none" },
                navArgument("patientId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("appointmentId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("recordId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("contextId") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            val vId = backStackEntry.arguments?.getString("visitId") ?: ""
            val tNum = backStackEntry.arguments?.getInt("toothNumber") ?: 0
            val pType = backStackEntry.arguments?.getString("procedureType") ?: ""
            val unitsArg = backStackEntry.arguments?.getString("units") ?: "none"
            val pId = backStackEntry.arguments?.getString("patientId") ?: ""
            val aId = backStackEntry.arguments?.getString("appointmentId")
            val recId = backStackEntry.arguments?.getString("recordId")
            val ctxId = backStackEntry.arguments?.getString("contextId")

            ProcedureWorkspaceScreen(
                visitId = vId,
                toothNumber = tNum,
                procedureTypeName = pType,
                units = unitsArg,
                patientId = pId,
                appointmentId = aId,
                existingRecordId = recId,
                contextId = ctxId,
                onOpenLabOrder = { order ->
                    navController.navigate("${Routes.LAB_ORDERS}?patientId=${order.patientId}&labOrderId=${order.id}")
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.CALENDAR) {
            AppointmentHubScreen(
                onBack = { navController.popBackStack() },
                onOpenPatientProfile = { patientId, appointmentId ->
                    navController.navigate(Routes.patientProfile(patientId, appointmentId)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Routes.APPOINTMENT_HUB) {
            AppointmentHubScreen(
                onBack = { navController.popBackStack() },
                onOpenPatientProfile = { patientId, appointmentId ->
                    navController.navigate(Routes.patientProfile(patientId, appointmentId)) {
                        launchSingleTop = true
                    }
                }
            )
        }
        
        composable(Routes.FINANCIAL_CENTER) {
            FinancialCenterScreen(
                onBack = { navController.popBackStack() },
                onOpenDoctorRevenue = { uid -> navController.navigate("${Routes.DOCTOR_REVENUE_DETAILS}/$uid") },
                onOpenPatientProfile = { id -> 
                    navController.navigate("${Routes.PATIENT_PROFILE}/$id") {
                        launchSingleTop = true
                    }
                },
                onOpenExpenses = { navController.navigate(Routes.EXPENSES) },
                onOpenDebtors = { navController.navigate(Routes.DEBT_DETAILS) },
                drawerState = drawerState
            )
        }

        composable(Routes.STATISTICS) {
            FinancialCenterScreen(
                onBack = { navController.popBackStack() },
                onOpenDoctorRevenue = { uid -> navController.navigate("${Routes.DOCTOR_REVENUE_DETAILS}/$uid") },
                onOpenPatientProfile = { id -> 
                    navController.navigate("${Routes.PATIENT_PROFILE}/$id") {
                        launchSingleTop = true
                    }
                },
                onOpenExpenses = { navController.navigate(Routes.EXPENSES) },
                onOpenDebtors = { navController.navigate(Routes.DEBT_DETAILS) },
                drawerState = drawerState
            )
        }

        composable(Routes.DEBT_DETAILS) {
            DebtDetailsScreen(
                onBack = { navController.popBackStack() },
                onOpenPatient = { id -> 
                    navController.navigate("${Routes.PATIENT_PROFILE}/$id") {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Routes.EXPENSES) {
            ExpensesScreen(onBack = { navController.popBackStack() })
        }

        composable(
            route = "${Routes.DOCTOR_REVENUE_DETAILS}/{doctorUid}",
            arguments = listOf(navArgument("doctorUid") { type = NavType.StringType })
        ) { backStackEntry ->
            val doctorUid = backStackEntry.arguments?.getString("doctorUid") ?: ""
            DoctorRevenueDetailsScreen(doctorUid, onBack = { navController.popBackStack() })
        }

        composable(
            route = "${Routes.LAB_ORDERS}?patientId={patientId}&labOrderId={labOrderId}",
            arguments = listOf(
                navArgument("patientId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("labOrderId") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            val patientId = backStackEntry.arguments?.getString("patientId")
            val labOrderId = backStackEntry.arguments?.getString("labOrderId")
            LabTrackerScreen(
                patientId = patientId,
                initialLabOrderId = labOrderId,
                onBack = { navController.popBackStack() },
                onNavigateToPatient = { pid -> navController.navigate("${Routes.PATIENT_PROFILE}/$pid") }
            )
        }
        
        composable(Routes.PATHOLOGY_TRACKER) { PathologyTrackerScreen(null, onBack = { navController.popBackStack() }) }

        composable(Routes.CLINICAL_ANALYTICS) {
            ClinicalAnalyticsScreen(
                onBack = { navController.popBackStack() },
                drawerState = drawerState
            )
        }

        composable(
            route = "${Routes.GALLERY}/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.StringType })
        ) { backStackEntry ->
            val patientId = backStackEntry.arguments?.getString("patientId") ?: ""
            PatientGalleryScreen(
                patientId = patientId, 
                onBack = { navController.popBackStack() },
                onOpenMedia = { mediaId ->
                    navController.navigate("${Routes.PATIENT_GALLERY_FULL}/$patientId") // Temporary reuse of full gallery
                }
            )
        }

        composable(Routes.SETTINGS) { 
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onNavigate = { route -> navController.navigate(route) },
                drawerState = drawerState
            )
        }

        // إدراج شاشات الإعدادات الناقصة
        composable(Routes.EDIT_PROFILE) { EditProfileScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.MANAGE_CLINICS) { ManageClinicsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.MANAGE_DOCTORS) { ManageDoctorsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.ADD_ASSISTANT) { AddAssistantScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.SETTINGS_SECURITY) { SecuritySettingsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.SETTINGS_BACKUP) { BackupSettingsScreen(onBack = { navController.popBackStack() }) }
        
        composable(Routes.AUDIT_LOGS) {
            val auditVm: AuditVm = hiltViewModel()
            AuditScreen(auditVm, onBack = { navController.popBackStack() })
        }

        composable(Routes.PRICE_LIST) {
            PriceListScreen(onBack = { navController.popBackStack() })
        }
    }
}
