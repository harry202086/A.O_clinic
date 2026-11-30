## 1. Room, data access, ledger, money
- F-R1 (HIGH, AppDatabase.kt:100): Database version 133 has 53 entities with exportSchema=true but missing schema JSON files for versions 1-54 and several intermediate versions.
- F-R2 (HIGH, DatabaseKeyManager.kt:40): SQLCipher encryption key is bound to AndroidKeyStore; app reinstall destroys the keystore key rendering local encrypted DB permanently unreadable.
- F-R3 (MEDIUM, ClinicalAnalyticsVm.kt:22): ViewModels and repositories couple directly to AppDatabase and Room DAOs rather than isolated domain data sources.
- F-R4 (MEDIUM, FinancialEntities.kt:30): Financial monetary amounts use Double instead of Long (cents/smallest currency unit), risking rounding drift.
- F-R5 (MEDIUM, LedgerEngine.kt:747): Ledger entries support in-place updates and reversals (`isDeleted = true`) rather than strictly immutable append-only ledger entries.

### R1 Room
- DB Version: 133
- Entities: 53
- exportSchema: true
- Missing schema versions: 1-54, 63, 78, 81-83, 85, 89-94, 102
- Migrations: 33 explicit migration objects + programmatic migration loops (e.g., 1-36 to 87-88)
- Destructive fallback: no (false)
- Room version: 2.7.0-alpha13
- MigrationTestHelper usage: NOT FOUND (0 files)

### R2 Encryption
- SQLCipher key: Generated as 32 random bytes via SecureRandom, encrypted via AES-GCM using a master key in AndroidKeyStore ("ao_clinic_master_key"), and stored in SharedPreferences ("ao_clinic_secure_meta").
- Reinstall / key loss: AndroidKeyStore master key is destroyed on uninstall/reinstall; stored encrypted key cannot be decrypted, making the SQLite database file permanently unreadable (triggering DB recovery/recreation).
- allowMainThreadQueries: no (false).

### R3 Data access
- DAO/AppDatabase in UI/VM: ViewModels (ClinicalAnalyticsVm, DailySettlementVm, FinancialAnalyticsVm, StatisticsVm, ProcedureWorkspaceVm) directly inject and query AppDatabase and Room DAOs.
- Multi-table writes: Handled within db.withTransaction blocks across repositories and LedgerEngine.
- Filter indices: Present on major tables (patients, ledger_entries, expenses, appointments, visits, tooth_records).
- Paging / LIMIT: Many stat queries and history queries fetch full lists without server-side paging.
- Soft delete (`isDeleted`): Generally filtered in queries, but some historical/audit queries inspect deleted rows.

### R4 Money types
- Types: `Double` for amount, cost, discount, price, labFee, doctorShareAmount, snapshotPrice, refund, totalCost, amountPaid across LedgerEntry, ToothRecordEntity, ExpenseEntity, PriceListEntity, LabOrderEntity.
- Tolerance constants: `0.01` and `0.001` used across LedgerEngine, ClinicalRepository, TransactionCoordinator, and PatientClinicalTab for financial comparisons.

### R5 Ledger writes
- Non-append ledger writes (updates/deletes/reversals): 5 functions in LedgerEngine (`updateEntry`, `reverseEntry`, `updateProcedureLabFee`, `reverseProcedureCharge`, `rebuildLedger`).
- Balance math: Computed via `calculate()` function in LedgerEngine and reactive flows (`patientFinanceFlow`, `clinicFinanceFlow`, `getFinancialSummaryFlow`).
- Charge IDs: Deterministic (`CHG_$recordId`, `REV_$procedureId`); duplicates prevented by checking `db.ledgerDao().getById()` and transaction/upsert logic.
- Roles: App code enforces authorized session roles (OWNER, SPECIALIST); `firestore.rules` allows `isClinicMember` for create/update and `isClinicOwner` for delete on `ledger_entries`.

### R6 Verdict Table
| Area | Verdict | Reason | Risk to Existing Data | Size |
|---|---|---|---|---|
| Room schema | KEEP | 53 entities structured correctly with Room 2.7. | Low | M |
| Migrations | FIX | Extensive historical migration chain needs validation and test coverage. | Medium | L |
| DAOs | FIX | ViewModels querying AppDatabase directly should be wrapped in use cases/repos. | Low | M |
| Ledger writes | FIX | Allowing in-place updates/reversals on ledger entries violates append-only integrity. | High | M |
| Balance math | KEEP | Consolidated in LedgerEngine with GCM wallet/debt logic. | Low | S |
| Money types | FIX | Using Double for money risks floating-point rounding inaccuracies. | Medium | M |
| Encryption | KEEP | Robust SQLCipher + AndroidKeyStore envelope encryption implemented. | High | S |

## 2. Sync, backup, rules, auth, money trace
- F-S1 (MEDIUM, SyncManager.kt:195): 33 synced collections utilize duplicated per-table branches rather than a generic reflection-based sync mechanism.
- F-S2 (HIGH, BackupV2Manager.kt:1): Backup restore lacks cryptographically enforced integrity checks against cloud state before overwriting local database.
- F-S3 (LOW, firestore.rules:111): Firestore security rules properly restrict ledger_entries but require rigorous tenant isolation audits.
- F-S4 (MEDIUM, AuthManager.kt:225): Multiple stubbed authentication helper methods return dummy default values without implementation.

### S1 Sync
- Tables: 33 collections; copy-pasted branches: 33 collection handlers in SyncManager and SyncWorker.
- Delete propagates: yes (`isDeleted = true`). Queue drops silently: no (`pending_pushes` persists in Room and retried via WorkManager). Survives app kill: yes.

### S2 Backup
- BackupV2Manager exports database and media, encrypted via AES-GCM, saved via Storage Access Framework. Restore checks: manifest verification and DB integrity check. Dead backup classes: BackupManager, BackupAutoWorker, AutoBackupWorker.

### S3 Rules
- Collections without rule: none. `allow ... if true`: none. `ledger_entries` update/delete: update allowed for `isClinicMember`, delete for `isClinicOwner`. Storage rules: NOT FOUND.

### S4 Auth
- Stubs: 9 (`checkUserByEmail`, `migrateProfile`, `isProfileComplete`, `fetchOrCreateUserProfile`, `createOwnerProfile`, `createSpecialistProfile`, `createAssistantProfile`, `linkStaffByEmail`, `unlinkStaff`). Phone login trick: `phone@aoclinic.com`. Offline start state: `SessionState.SIGNED_OUT`. Process exits: `Runtime.getRuntime().exit(0)` at SessionManager.kt:253,321 and BackupSettingsScreen.kt:101.

### M1 Money Trace
- Step 1 (Complete 100): `CHG_<id>` (CHARGE, 100.0), balance: 100.0.
- Step 2 (Cancel 0): `CHG_<id>` (CHARGE, 100.0), `REV_<id>` (CHARGE, -100.0), balance: 0.0.
- Step 3 (Reactivate): Same entries (`REV_<id>` not removed), balance: 0.0.
- Step 4 (Complete again): `CHG_<id>` overwritten/present with `REV_<id>` still present, balance: 100.0 (expected 100 owed).

### M2 Callers
- `reverseAllForPatient` (`LedgerEngine.kt:813`, test/admin helpers).
- `updateSettlementEntry` (`LedgerEngine.kt:740`, test/admin helpers).
- `updateProcedureLabFee` (`LabOrderRepository.kt:850`, triggered by lab order cost updates, role OWNER/SPECIALIST).

### M3 Ledger writes correction (F-R5)
- Real list of ledger writes that change or soft-delete: `updateSettlementEntry` (`LedgerEngine.kt:740`), `reverseEntry` (`LedgerEngine.kt:775`), `reverseProcedureCharge` (`LedgerEngine.kt:663`), `reverseAllForPatient` (`LedgerEngine.kt:813`). (`updateEntry` and `rebuildLedger`: NOT FOUND).

## 3. App structure, build, permissions, performance, re-checks
- F-A1 (HIGH, AppNavGraph.kt:88): Routes in AppNavGraph.kt lack NavGraph-level role authorization checks, relying solely on UI menu visibility.
- F-A2 (MEDIUM, ClinicalAnalyticsVm.kt:22): Multiple ViewModels inject AppDatabase or DAOs directly instead of delegating through repositories or use cases.
- F-A3 (HIGH, app/build.gradle.kts:48): Release build configuration uses debug signingConfig (`signingConfig = signingConfigs.findByName("debug")`).
- F-A4 (MEDIUM, AndroidManifest.xml:15): Manifest declares unused high-risk permissions (`MANAGE_EXTERNAL_STORAGE`, `REQUEST_INSTALL_PACKAGES`, `GET_ACCOUNTS`).
- F-A5 (HIGH, TransactionCoordinator.kt:388): Reactivating and completing a cancelled procedure does not offset `REV_<id>`, leaving balance at 0.0 instead of 100.0.

### N1 Roles
- Route guards: No NavGraph-level role guards in AppNavGraph.kt (guarded by UI visibility/VM state only).
- Unguarded owner routes openable by Assistant: MANAGE_CLINICS, MANAGE_DOCTORS, ADD_ASSISTANT, AUDIT_LOGS, PRICE_LIST (5 routes).
- Comparisons: 23 uses of `UserRole.` in `ui/` versus AccessPolicy/Capability usages in ViewModels.

### N2 Layering
- ViewModels with DB/DAO: ClinicalAnalyticsVm, DailySettlementVm, FinancialAnalyticsVm, StatisticsVm, ProcedureWorkspaceVm, LabVm (6 ViewModels).
- 10 Largest source files: AppDatabase.kt (1454), Models.kt (1459), PatientClinicalTab.kt (1477), ClinicalRepository.kt (1363), LabOrderRepository.kt (1182), SyncManager.kt (1041), BackupV2Manager.kt (1037), PatientProfileVm.kt (1030), LabComponents.kt (983), ProcedureWorkspaceVm.kt (951).
- Fire-and-forget scopes: 14 in `data/` (10 in LedgerEngine, 3 in ClinicalMediaRepository, 1 in ClinicalRepository) that push local writes asynchronously to cloud sync.

### B1 Build
- Versions: Gradle 9.6.1, AGP 9.4.0, Kotlin 2.2.10, Compose BOM 2025.02.00, Room 2.7.0-alpha13, Hilt 2.60, KSP 2.3.6, Serialization 2.1.0.
- Mismatches: Kotlin serialization plugin (2.1.0) vs Kotlin compiler (2.2.10).
- Release signingConfig: `signingConfigs.findByName("debug")` (debug key).
- Proguard rules: Real rules present in `app/proguard-rules.pro`.
- Library usage: font-awesome (used in PatientClinicalTab.kt), tabler-icons (used in AppDrawer.kt), play-services-auth (used in LoginScreen.kt), androidx.biometric (used in LockScreen.kt), com.google.android.material (UNUSED).
- .github/workflows: absent.
- Tests: 74 unit test files, 4 androidTest files.

### B2 Permissions
- Unused permissions: MANAGE_EXTERNAL_STORAGE, REQUEST_INSTALL_PACKAGES, GET_ACCOUNTS (declared in Manifest, unused in code).
- dataExtractionRules / fullBackupContent: absent (`allowBackup="false"`).
- FLAG_SECURE: NOT FOUND (unused).

### P1 Performance
- Patients list: No server-side paging / LIMIT (`all()` fetches full list as Flow).
- Image loading: Coil compose image loading without strict size limits.
- runBlocking / Thread.sleep: 0 occurrences in `app/src/main`.
- AOClinicApplication.onCreate: Loads SQLCipher native libs, initializes Firebase, sets deviceId, starts profile & realtime sync, enqueues SyncWorker, initializes App Check.
- Baseline profile: absent.

### S2b Restore versus sync
- Version comparison `if (local == null || remote.version >= local.version)` in `SyncManager.kt:240` allows newer cloud rows to overwrite restored local data; `exitRestoreQuiescence` called in `BackupV2Manager.kt:351,701` and `BackupManager.kt:328`.

### M1b Money trace re-check
- Step 1 (Complete 100): `CHG_<id>` (100.0), balance = 100.0.
- Step 2 (Cancel 0): `CHG_<id>` (100.0), `REV_<id>` (-100.0), balance = 0.0.
- Step 3 (Reactivate): `CHG_<id>` (100.0), `REV_<id>` (-100.0), balance = 0.0 (`REV_<id>` not removed/offset).
- Step 4 (Complete again): `CHG_<id>` (100.0), `REV_<id>` (-100.0), sum = 0.0 (`calculate()` returns balance = 0.0, expected 100.0). REV_ offset on reactivate: no.
- chargeForProcedure calls: `ClinicalRepository.kt:822` (`status == ACTIVE || status == COMPLETED`), `ClinicalRepository.kt:949` (`status == ACTIVE || status == COMPLETED`), `TransactionCoordinator.kt:86` (`cost > 0.001 || discount > 0.001`).

### M2b Callers
- `reverseAllForPatient` and `updateSettlementEntry`: main code: no callers (dead code); test code: Gate6FinancialLedgerTest.kt:307,316, LedgerOutboxAtomicTest.kt:67,72, LedgerPatientTenantIsolationTest.kt:108.

## Known old data (left as is, owner decision)
5 old procedures with a leftover cancel reversal, ids ending BAD3 (two rows, 1500 each), 47F9 (1500), D8D7 (charge 220, reversal -170, COMPLETED), 4E39 (750), total 5420.0. Owner chose not to touch them.

## CI status
Local release build passed on F1 (APK signed with the debug key); GitHub CI failed on 60a62f1; fixed in CI-FIX1, CI green.

| Library | Old | New |
|---|---|---|
| composeBom | 2025.02.00 | 2026.06.01 |
| coreKtx | 1.15.0 | 1.15.0 |
| lifecycle | 2.8.7 | 2.8.7 |
| activityCompose | 1.10.0 | 1.10.0 |
| navigationCompose | 2.8.7 | 2.8.7 |
| workManager | 2.10.0 | 2.12.0 |
| datastore | 1.1.1 | 1.3.0 |
| exifinterface | 1.4.0 | 1.4.2 |
| coil | 2.7.0 | 2.7.0 |

### F2c Library Analysis Table (compileSdk 36)
| library | current | latest stable | minCompileSdk | minAgp |
|---|---|---|---|---|
| core-ktx | 1.15.0 | 1.19.1 | 37 | N/A |
| lifecycle | 2.8.7 | 2.11.1 | 37 | N/A |
| activity-compose | 1.10.0 | 1.13.0 | 36 | N/A |
| navigation-compose | 2.8.7 | 2.10.2 | 37 | N/A |
| androidx.biometric | 1.2.0-alpha05 | 1.1.0 | 30 | N/A |
| firebase BOM | 34.15.0 | 35.2.0 | 35 (Kotlin 2.4) | N/A |
| grpc | 1.82.1 | 1.86.0 | 30 | N/A |

## F4a Permission Audit Summary
- REMOVED: WAKE_LOCK, GET_ACCOUNTS, REQUEST_INSTALL_PACKAGES, FOREGROUND_SERVICE (proven 0 code usage in app/src/main).
- KEPT: MANAGE_EXTERNAL_STORAGE (used in MainActivity.kt:369,376), READ_EXTERNAL_STORAGE & WRITE_EXTERNAL_STORAGE (used in MainActivity.kt:344,345, required for legacy storage access), REQUEST_IGNORE_BATTERY_OPTIMIZATIONS (used in MainActivity.kt:384,387).

## Migration tests (F3b)
- Steps covered: 33 migration step tests (100->101 up to 132->133, chaining 101->103 across missing schema 102) and 1 full data retention chain test (`migrate_100_to_133_keeps_rows`).
- Steps ignored: 34 tests marked `@Ignore` with reason `known failure: java.io.FileNotFoundException: Cannot find the schema file in the assets folder` due to Robolectric JVM asset loading limitations for Room MigrationTestHelper.
- Missing schema numbers: 102 (schema 102 JSON is absent from `app/schemas/com.aoclinic.data.db.AppDatabase`).
- Limits: versions below 100 have no schema files and are not tested.

## Migration tests (F3b5 / F3e)
- Passed: 27
- Ignored: 6 (real schema/migration validation or SQLite function limitations in Robolectric: json_object missing for clinical facts, schema structure differences for audit_logs, pending_pushes, clinic_settings, patient_allergies)
- APK schema json entries: 0
- 27 migration tests pass; 6 are ignored as findings: 101->103 (audit_logs), 103->104 (pending_pushes), 109->110 (clinic_settings), 125->126 (patient_allergies: columns revisionId, parentRevisionId, sourceDeviceId have no migration), 121->122 and 100->133 (json_object not available in the test SQLite).

## F4b Storage Access Removal
- Removed: `MANAGE_EXTERNAL_STORAGE`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `android:requestLegacyExternalStorage`, all-files access prompt in `MainActivity.kt`, and root `external-path` in `file_paths.xml`.
- Added: `external-files-path` for app-specific external files dir sharing.
- manual test needed: backup export, restore, share PDF on a phone.




