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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.system.AuthManager
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SessionState
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.AppError
import com.aoclinic.domain.ProcedureType
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.RefusalScreen
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.screens.*
import com.aoclinic.ui.screens.appointments.AppointmentsBoardScreen
import com.aoclinic.ui.screens.patient.PatientProfileScreen
import com.aoclinic.ui.screens.payments.PatientPaymentsScreen
import com.aoclinic.ui.screens.workspace.ProcedureWorkspaceScreen
import kotlinx.coroutines.launch

@Composable
fun AppNavGraph(
    navController: NavHostController,
    authManager: AuthManager,
    sessionManager: SessionManager,
    drawerState: DrawerState,
    setCustomDrawer: ((@Composable ColumnScope.() -> Unit)?) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val securityVm: SecurityVm = hiltViewModel()
    val hasPasscode by securityVm.hasPasscodeFlow.collectAsState(initial = false)

    val handleProcedureNavigation: (String) -> Unit = { route ->
        if (route == "procedure_view_only") {
            android.widget.Toast.makeText(context, "Tooth finding (view only)", android.widget.Toast.LENGTH_SHORT).show()
        } else {
            navController.navigate(route)
        }
    }

    val userProfile by authManager.userProfile.collectAsState()
    val session by sessionManager.session.collectAsState()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val preAuthRoutes = listOf(Routes.SPLASH, Routes.LOGIN, Routes.REGISTER, Routes.FORGOT_PASSWORD, Routes.CREATE_PIN)

    LaunchedEffect(userProfile, currentRoute) {
        if (userProfile == null && !authManager.isLoggedIn && currentRoute !in preAuthRoutes) {
            navController.navigate(Routes.LOGIN) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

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
                val user = sessionManager.session.value
                if (user.sessionState != SessionState.SESSION_READY || !authManager.isLoggedIn) {
                    navController.navigate(Routes.LOGIN) { popUpTo(Routes.SPLASH) { inclusive = true } }
                } else {
                    val dest = if (user.role == UserRole.ASSISTANT || user.role == UserRole.RECEPTION) Routes.ASSISTANT_DASHBOARD else Routes.DASHBOARD
                    navController.navigate(dest) { popUpTo(Routes.SPLASH) { inclusive = true } }
                }
            })
        }

        composable(Routes.LOGIN) {
            LoginScreen(
                onLoginSuccess = {
                    val role = sessionManager.session.value.role
                    val dest = if (role == UserRole.ASSISTANT || role == UserRole.RECEPTION) Routes.ASSISTANT_DASHBOARD else Routes.DASHBOARD
                    if (!hasPasscode) {
                        navController.navigate(Routes.CREATE_PIN) { popUpTo(Routes.LOGIN) { inclusive = true } }
                    } else {
                        navController.navigate(dest) { popUpTo(Routes.LOGIN) { inclusive = true } }
                    }
                },
                onNavigateToSignUp = { navController.navigate(Routes.REGISTER) },
                onNavigateToForgotPassword = { navController.navigate(Routes.FORGOT_PASSWORD) }
            )
        }

        composable(Routes.REGISTER) {
            RegisterScreen(
                onNavigateToLogin = { navController.navigate(Routes.LOGIN) { popUpTo(Routes.REGISTER) { inclusive = true } } },
                onSuccess = {
                    val role = sessionManager.session.value.role
                    val dest = if (role == UserRole.ASSISTANT || role == UserRole.RECEPTION) Routes.ASSISTANT_DASHBOARD else Routes.DASHBOARD
                    if (!hasPasscode) {
                        navController.navigate(Routes.CREATE_PIN) { popUpTo(Routes.REGISTER) { inclusive = true } }
                    } else {
                        navController.navigate(dest) { popUpTo(Routes.REGISTER) { inclusive = true } }
                    }
                }
            )
        }

        composable(Routes.FORGOT_PASSWORD) {
            ForgotPasswordScreen(
                onNavigateToLogin = { navController.navigate(Routes.LOGIN) { popUpTo(Routes.FORGOT_PASSWORD) { inclusive = true } } }
            )
        }

        composable(Routes.CREATE_PIN) {
            CreatePinScreen(
                onPinCreated = {
                    val role = sessionManager.session.value.role
                    val dest = if (role == UserRole.ASSISTANT || role == UserRole.RECEPTION) Routes.ASSISTANT_DASHBOARD else Routes.DASHBOARD
                    navController.navigate(dest) { popUpTo(Routes.CREATE_PIN) { inclusive = true } }
                }
            )
        }

        composable(Routes.DASHBOARD) {
            LaunchedEffect(Unit) { setCustomDrawer(null) } // إعادة تعيين للقائمة الافتراضية
            DashboardV2Screen(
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
            val session by sessionManager.session.collectAsState()
            if (session.role != UserRole.OWNER) {
                RefusalScreen(onBack = { navController.popBackStack() })
            } else {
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
        }

        composable(Routes.MORE) {
            val role = session.role
            MoreScreen(
                userRole = role,
                onNavigate = { route -> navigateMain(route) }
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

        composable(
            route = "${Routes.ADD_PATIENT}?phone={phone}&address={address}",
            arguments = listOf(
                navArgument("phone") { type = NavType.StringType; nullable = true; defaultValue = "" },
                navArgument("address") { type = NavType.StringType; nullable = true; defaultValue = "" }
            )
        ) { backStackEntry ->
            val phone = backStackEntry.arguments?.getString("phone") ?: ""
            val address = backStackEntry.arguments?.getString("address") ?: ""
            PatientFormScreen(
                mode = PatientFormMode.ADD,
                initialPhone = phone,
                initialAddress = address,
                onBack = { navController.popBackStack() },
                onSaveAndVisit = { patientId ->
                    navController.navigate("${Routes.PATIENT_PROFILE}/$patientId") {
                        popUpTo(Routes.ADD_PATIENT) { inclusive = true }
                    }
                },
                onOpenPatient = { id ->
                    navController.navigate("${Routes.PATIENT_PROFILE}/$id") {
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
                onBack = { navController.popBackStack() },
                onOpenPatient = { id ->
                    navController.navigate("${Routes.PATIENT_PROFILE}/$id") {
                        popUpTo("${Routes.EDIT_PATIENT}/$patientId") { inclusive = true }
                    }
                }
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
                onOpenPrescription = {
                    navController.navigate(Routes.prescription(patientId = patientId, visitId = "current"))
                },
                onOpenProcedure = { visitId, tooth, type, recId -> 
                    Log.d("AO_FORENSIC_B1_NAV", "AppNavGraph onOpenProcedure -> Routes.resolveProcedureNavigation(visitId=$visitId, tooth=$tooth, type=$type, patientId=$patientId, recordId=$recId) timestamp=${System.currentTimeMillis()}")
                    handleProcedureNavigation(Routes.resolveProcedureNavigation(visitId, tooth, type, patientId = patientId, appointmentId = appointmentId, recordId = recId)) 
                },
                onOpenFiles = { id -> navController.navigate("${Routes.PATIENT_GALLERY_FULL}/$id") },
                onEditPatient = { id -> navController.navigate("${Routes.EDIT_PATIENT}/$id") },
                onTransferPatient = { /* Handle transfer */ },
                onOpenPatient = { id ->
                    navController.navigate("${Routes.PATIENT_PROFILE}/$id") {
                        launchSingleTop = true
                    }
                },
                onOpenFinance = { id ->
                    navController.navigate("${Routes.PATIENT_FINANCE_FULL}/$id")
                },
                onOpenLabOrders = { id ->
                    navController.navigate("${Routes.LAB_ORDERS}?patientId=$id")
                },
                onOpenAppointment = {
                    navController.navigate(Routes.APPOINTMENT_HUB)
                },
                onAddFamilyMember = { phone, address ->
                    navController.navigate(Routes.addPatient(phone = phone, address = address))
                },
                onOpenMedicalHistory = { id ->
                    navController.navigate(Routes.medicalHistory(id))
                }
            )
        }

        composable(
            route = "${Routes.MEDICAL_HISTORY}/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.StringType })
        ) { backStackEntry ->
            val patientId = backStackEntry.arguments?.getString("patientId") ?: ""
            val medHistVm: com.aoclinic.ui.screens.patient.MedicalHistoryVm = hiltViewModel(backStackEntry)
            com.aoclinic.ui.screens.patient.MedicalHistoryScreen(
                patientId = patientId,
                vm = medHistVm,
                onBack = { navController.popBackStack() }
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
                onOpenPayments = { id -> navController.navigate(Routes.patientPayments(id)) }
            )
        }

        composable(
            route = "${Routes.PATIENT_PAYMENTS}/{patientId}",
            arguments = listOf(navArgument("patientId") { type = NavType.StringType })
        ) { backStackEntry ->
            val patientId = backStackEntry.arguments?.getString("patientId") ?: ""
            PatientPaymentsScreen(patientId, onBack = { navController.popBackStack() })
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
                    handleProcedureNavigation(Routes.resolveProcedureNavigation(visitId, tooth, type, patientId = pId, appointmentId = aId))
                },
                onAddProcedure = { tooth, type, contextId ->
                    handleProcedureNavigation(Routes.resolveProcedureNavigation(vId, tooth, type, units = tooth.toString(), patientId = pId, appointmentId = aId, contextId = contextId))
                },
                onMultiAddProcedure = { teeth, type, contextId ->
                    val unitsParam = teeth.joinToString(",")
                    handleProcedureNavigation(Routes.resolveProcedureNavigation(vId, teeth.first(), type.name, units = unitsParam, patientId = pId, appointmentId = aId, contextId = contextId))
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
                onOpenPrescription = { visitId ->
                    navController.navigate(Routes.prescription(patientId = pId, visitId = visitId))
                },
                onOpenLabOrder = { order ->
                    navController.navigate("${Routes.LAB_ORDERS}?patientId=${order.patientId}&labOrderId=${order.id}")
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "${Routes.PRESCRIPTION}/{patientId}?visitId={visitId}&recordId={recordId}",
            arguments = listOf(
                navArgument("patientId") { type = NavType.StringType },
                navArgument("visitId") { type = NavType.StringType; defaultValue = "current" },
                navArgument("recordId") { type = NavType.StringType; nullable = true; defaultValue = null }
            )
        ) { backStackEntry ->
            val patientId = backStackEntry.arguments?.getString("patientId") ?: ""
            val visitId = backStackEntry.arguments?.getString("visitId") ?: "current"
            val recordId = backStackEntry.arguments?.getString("recordId")
            com.aoclinic.ui.screens.prescription.PrescriptionScreen(
                patientId = patientId,
                visitId = visitId,
                recordId = recordId,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.APPOINTMENT_HUB) {
            AppointmentsBoardScreen(
                onBack = { navController.popBackStack() },
                onOpenPatientProfile = { patientId, appointmentId ->
                    navController.navigate(Routes.patientProfile(patientId, appointmentId)) {
                        launchSingleTop = true
                    }
                },
                onOpenProcedureWorkspace = { record, appointmentId ->
                    navController.navigate(
                        Routes.resolveProcedureNavigation(
                            visitId = record.visitId,
                            tooth = record.toothNumber,
                            typeStr = record.procedureType.name,
                            patientId = "",
                            appointmentId = appointmentId,
                            recordId = record.id
                        )
                    )
                },
                onOpenChart = { patientId, visitId ->
                    navController.navigate(Routes.chart(patientId, visitId))
                }
            )
        }
        
        composable(Routes.FINANCIAL_CENTER) {
            val session by sessionManager.session.collectAsState()
            if (session.role != UserRole.OWNER) {
                RefusalScreen(onBack = { navController.popBackStack() })
            } else {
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
            val session by sessionManager.session.collectAsState()
            if (session.role != UserRole.OWNER) {
                RefusalScreen(onBack = { navController.popBackStack() })
            } else {
                ExpensesScreen(onBack = { navController.popBackStack() })
            }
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
        composable(Routes.CHANGE_PIN) { ChangePinScreen(onExit = { navController.popBackStack() }) }
        composable(Routes.SETTINGS_CLINIC) { ClinicSettingsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.SETTINGS_BACKUP) { BackupSettingsScreen(onBack = { navController.popBackStack() }) }
        
        composable(Routes.AUDIT_LOGS) {
            val auditVm: AuditVm = hiltViewModel()
            AuditScreen(auditVm, onBack = { navController.popBackStack() })
        }

        composable(Routes.PRICE_LIST) {
            PriceListScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.SYNC_REVIEW) {
            SyncReviewScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.SYNC_HEALTH) {
            val syncHealthVm: SyncHealthViewModel = hiltViewModel()
            SyncHealthScreen(
                viewModel = syncHealthVm,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.ARCHIVED_PATIENTS) {
            if (session.role == UserRole.OWNER) {
                ArchivedPatientsScreen(
                    onBack = { navController.popBackStack() },
                    drawerState = drawerState
                )
            } else {
                LaunchedEffect(Unit) {
                    navController.navigate(Routes.DASHBOARD) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }
        }
    }
}
