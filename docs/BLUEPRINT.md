# A.O Clinic: BLUEPRINT (target design)

Owner: Ahmed Mohammed (dentist). Engineer: planning agent. Status: v1, written from a read-only audit of master (Nov 2026).
Rule of this document: the target is a from-scratch quality app. Existing code is reused only when the audit verdict is KEEP. Port the feature, then delete the old code. Never keep an old thing because the new place lacks it.

## 1. Goals and non-goals
Goals: a dental clinic app for one Egyptian clinic (later several), used daily by the doctor, assistants and reception on Samsung phones. Fast, offline-first, Arabic first (RTL), few taps, money always correct, patient data safe.
Non-goals now: insurance claims, multi-country tax, web version, paid services. Everything must be free to build and run (Firebase free tier, GitHub free, no paid SDKs).

## 2. Users and roles
- OWNER: everything, including money reports, staff, price list, backup, settings.
- DOCTOR (code name SPECIALIST): patients, chart, procedures, prescriptions, own revenue. No clinic-wide money, no staff.
- ASSISTANT: patients (basic data), appointments, take payments, lab tracking. No clinical charting, no reports.
- RECEPTION: like assistant, appointments first.
Capability matrix lives in code as one table (Capability enum) and in Firestore rules. Both must agree; a test compares them.

## 3. Facts found by the audit (master, Nov 2026)
- Stack: Kotlin 2.2.10, AGP 9.4.0, Gradle 9.6.1, Compose BOM 2025.02, Hilt 2.60, Room 2.7.0-alpha13 (alpha), SQLCipher 4.5.4, Firebase BoM 34.15.0, Firestore + Auth + App Check, WorkManager, Coil 2. compileSdk and targetSdk 35. Single module :app.
- Release build is signed with the debug key. Manifest holds MANAGE_EXTERNAL_STORAGE and REQUEST_INSTALL_PACKAGES.
- Auth: Firebase email/password and Google. A newer session state machine (SessionManager, fail-closed) plus clinic onboarding (create clinic, or accept invitation by "clinicId:invitationId"). The old signup (role and invite-code fields, AuthManager.create*Profile) is dead code.
- Firestore rules are per clinic with a members collection. Ledger rows can be updated by any active member (should be append-only).
- Local DB is encrypted (SQLCipher). Sync is a 1000 line SyncManager with copied code per table and last-version-wins.
- Clinical data lives in three overlapping models: tooth_records, clinical_procedures and canonical_* tables (findings, tooth states, plans). No finding or tooth-status UI for "missing" or "existing prosthesis".
- 40 routes, 39 screens, 27 ViewModels, 55 entities. Large files: PatientClinicalTab 1400 lines, AppDatabase 1350, SyncManager 1000.
Sources: repo files on master (build.gradle.kts, AndroidManifest.xml, firestore.rules, system/SessionManager.kt, system/AuthManager.kt, ui/screens/AuthVm.kt, system/SyncManager.kt). Play target API rule: support.google.com/googleplay/android-developer/answer/11926878. Room and AGP versions: developer.android.com/jetpack/androidx/releases/room and developer.android.com/build/releases.

## 4. Architecture
Follow the official layered model (developer.android.com/topic/architecture): UI layer, optional domain layer, data layer, single source of truth, unidirectional data flow, offline-first data layer (developer.android.com/topic/architecture/data-layer/offline-first).
- Packages in one module (split into Gradle modules only if build time hurts): core (ui, theme, util, money, time), data (db, sync, repo, backup), domain (models, rules, use cases), feature/<name> (screen, viewmodel, nav). Features never import each other's internals; they talk through domain interfaces.
- Source of truth: Room (SQLCipher). UI reads only Room flows. Writes go to Room and to an outbox table in the same transaction. A sync worker pushes the outbox to Firestore and applies remote changes. The UI never calls Firestore.
- DI: Hilt. State: ViewModel + StateFlow + one sealed UiState and one sealed UiEvent per screen. Navigation: Navigation Compose with typed routes, one nav graph per feature, role guards in one place.
- Money: integer minor units (Long piastres), never Double. All money math in a pure domain object with tests.
- Time: store epoch millis UTC plus clinic timezone setting (Africa/Cairo); never store local strings.
- IDs: client generated ULID/UUID so offline create never collides.

## 5. Build system and libraries (target, decided)
- Gradle wrapper and AGP: current stable at build time (AGP 9.5.x, Gradle matching). One version catalog gradle/libs.versions.toml for every dependency and plugin; no versions inside build files.
- Kotlin and plugins aligned to one version (compose, serialization, KSP). compileSdk and targetSdk 36 (Play requires 36 for updates after 31 Aug 2026; edge-to-edge and predictive back handled in the design system). minSdk 26 stays.
- Room latest stable (2.8.x) with exported schemas and a migration test for every version bump. No alpha libraries in production (replace androidx.biometric alpha with stable).
- Remove: font-awesome and tabler icon packs (use Material icons extended or a small local icon set), XML material library, legacy play-services-auth (use Credential Manager only), duplicate gRPC pins once Firebase BoM fixes it (verify first).
- Release: own release keystore (never in git; Ahmed keeps two copies), R8 on, signed AAB or APK from a documented command. Debug builds keep the .dev suffix.
- Quality gates on every step: assembleDebug, targeted tests; at phase end the full suite. Free GitHub Actions workflow runs assemble and unit tests on every push to master.
- Crash reporting: Firebase Crashlytics (free), with no patient data in logs or keys.

## 6. Authentication and first run (target)
Flow: Splash (no logo wait over 1.5 s) -> if signed out: Welcome -> Sign in, or Create account -> verify email (one screen, auto-checks, resend) -> Choose: "Create my clinic" or "Join a clinic".
- Create account: name, email, password (8+ chars, strength hint). No role field, no invite field. Google sign-in button optional.
- Create my clinic: clinic name, doctor name, specialty (optional) -> clinic, OWNER membership, default price list and payment sources are created in one batch. Success screen with the 3 next steps (add price list, invite staff, add first patient).
- Join a clinic: the owner shows a QR or shares a link (single use, expires in 7 days, role fixed by the owner). Joining = scan or tap link, preview (clinic, role), accept. No typed "clinicId:invitationId".
- Sign in: email or phone? Phone sign-in via a fake email is removed. Real phone auth is a later option; until then email only.
- Password reset: keep (does not reveal if the email exists).
- Session: last verified membership is cached in encrypted storage; app opens offline with the cached role and re-verifies when online; if membership is revoked on re-check, sign out. Errors show Retry and a clear message, never a dead end.
- App lock: biometric or PIN after N minutes (existing lock kept, simplified); FLAG_SECURE optional per patient screens.
- Account deletion and clinic transfer of ownership are in Settings (owner only, two confirmations).

## 7. Data model (target)
Identity: User, Clinic, Membership(clinicId, uid, role, status), Invitation(tokenHash, role, expiresAt, usedBy).
Patient: Patient(name, phone, sex, birth date or age, address, notes, family group), Consent.
Medical history: MedicalAlert(kind: allergy, condition, medication, pregnancy, risk, surgery; label; severity; status; note; recordedBy, recordedAt, resolved), one change log per patient.
Clinical: Finding(scope tooth/quadrant/arch/mouth; type; surfaces; severity; status ACTIVE/RESOLVED; examDate), Visit(patient, doctor, appointment?, status), Procedure(visit, service, tooth or units, typed details, status, price snapshot, discount, doctor), Prescription(visit, items, notes), Referral, Media(patient, tooth?, visit?), LabOrder(procedure, lab, status, cost), Plan and PlanItem(order, service, tooth, status).
Catalog: Service(category, nameAr, nameEn, workspace type, unit, variants, default price, duration, active). The price list IS the Service catalog.
Finance: LedgerEntry append-only (id, patient, visit?, procedure?, type CHARGE | PAYMENT | REFUND | REVERSAL | DISCOUNT, amountMinor, source CASH | INSTAPAY | VODAFONE_CASH | CARD | TRANSFER, reason, createdBy, createdAt, reverses?). Expense, DoctorShare rule, InstallmentPlan (module).
Ops: Appointment, AuditLog, SyncOutbox, Settings.
Rules: tooth states (missing, extracted, existing prosthesis, existing filling, caries) are Findings, not procedures. A prescription is a record on a visit (inside any procedure, or standalone). A completed procedure keeps its own price snapshot; changing the price list never changes past charges. Money is never edited: a correction is a new reversing row.

## 8. Workspaces and the price list
A Service names a workspace type (filling, endo, extraction, crown, scaling, and so on). Choosing a service in a visit opens its workspace with the price prefilled from the Service variant (tooth, units, material). The doctor may override the price with a reason. On completion the workspace posts one CHARGE; cancelling posts a REVERSAL (retained amount kept as income). Workspace sections are the same everywhere: header, form, price, notes, media, lab link, "Prescription" button, action bar (Complete, Cancel). One workspace per procedure; no second procedure screen.

## 8b. Custom types that learn (Ahmed 32267794 and 32269358: findings, procedures and drugs; placement per MASTERPLAN: engine in C1b, drugs in W4b, procedures in W1)
Any typed list (finding types first; maybe procedure names, drugs, diagnoses, materials) accepts free text. A typed value that is not in the catalog is saved as a clinic-level CustomEntry(kind, label, normalizedLabel, createdBy, useCount, lastUsedAt) and linked on the record. Suggestions are ranked: exact and prefix match, then useCount and recency per doctor, then catalog order. Typing is the fallback; tapping a suggestion is the normal path. Rules: normalize case and spaces to avoid duplicates; a custom entry can be renamed, merged into a catalog type or hidden by the owner; custom entries sync like any catalog row; a custom finding has no automatic chart colour until the owner picks one (default neutral). Money never depends on a custom type: a custom procedure name needs a price or an explicit "no charge".

## 9. Sync, conflicts, backup
- One generic sync engine: a registry of tables (name, entity, collection, conflict policy) replaces the copied branches. Outbox with retry and backoff; server timestamps; per-document version.
- Policies: append-only (ledger, audit, history): never overwritten, duplicates dropped by id. Last-writer-wins by version (patient demographics, appointments). Field merge with a review item (medical alerts, medications): conflicts go to a "needs review" list.
- Sync status chip always visible (synced, pending N, offline, error).
- Backup: Firestore is the cloud copy. Plus an encrypted local backup file the owner exports with 2 taps (system file picker, not all-files access), and a restore that verifies row counts before replacing data. A backup is tested by restoring it into a temporary database in a test.
- Data export per patient (PDF) for the patient's request.

## 10. Security
Least data on device: SQLCipher key in Android Keystore; media in app-private storage; no all-files permission; Auto Backup off for the database; FLAG_SECURE on request. Firestore rules: deny by default, role checks, ledger create-only, invitations single use, rules tests with the Firebase emulator. Audit log for sensitive actions (cancel completed procedure, refund, price change, export, role change). Debug builds never touch live data (known risk: DEV shares the live Firebase project, decided by Ahmed to accept; use synthetic patients only). Notifications show a generic text on the lock screen.

## 11. UX principles
1. Few taps: every daily task has a tap budget in MASTERPLAN; the doctor's budget is the strictest.
2. One look: each screen answers one question at a glance (who is next, what does this patient owe, what is wrong with this tooth).
3. Arabic first and RTL correct (start/end, never left/right); numbers and drug names stay Latin where clinically normal; one language switch in Settings. Strings in Android resources (ar, en); no hand-made string tables.
4. Safe by default: dangerous actions (refund, cancel, delete) are never one tap and always say what changes.
5. Offline is normal: no screen blocks because the network is down.
6. Big touch targets (48 dp), one-handed reach: primary action at the bottom, thumb zone.
7. Same pattern everywhere: list, detail with tabs, bottom action bar, bottom sheets for quick add.
8. Empty, loading and error states are designed, never blank.
9. Speed: cold start under 2 s on a mid Samsung; patient list paged (Paging 3); images downsampled; baseline profile.

## 12. Screen map (target)
Auth: Welcome, Sign in, Create account, Verify email, Create clinic, Join clinic, Lock.
Home (role based): Owner (today, cash today, debts, next patients), Doctor (my queue, next patient), Assistant/Reception (today schedule, take payment).
Patients: List (search, filters, paged), Add/Edit (duplicate detection), Profile with 4 tabs (File: alerts, chart, history; Visits; Money; Media), Wallet statement.
Chart: tooth chart with findings colours, Findings sheet, tooth detail.
Visit: Start visit, Procedure workspace (all types), Prescription, Plan.
Appointments: Day view, Week view, New/Edit, Waiting list.
Money: Daily settlement, Financial center (reports), Expenses, Debts, Doctor revenue.
Catalog: Price list (families, variants, per tooth).
Labs: Lab tracker.
Settings: Clinic profile, Staff and invitations, Payment sources, Language, Security, Backup and restore, Audit log, About.
Modules later: in the app: plans and installments (in the visit), PDFs, odontogram export, roles. On the web (same Firebase backend, same financial rules): reports, inventory, commission, plan follow-up, online booking link.

## 13. Missing items found (added to scope)
Release signing and Play readiness; staff invite by QR/link; offline cached session; role/rules agreement test; ledger append-only rules; sync outbox with visible status; restore verification; patient duplicate detection; medical alert conflict warnings with prescriptions and anesthesia; appointment reminders (WhatsApp deep link, no paid SMS); working hours and chair/doctor double-booking warning; price list versioning (snapshot); Arabic resource strings; performance budget; crash reporting; CI; data export and account deletion.
