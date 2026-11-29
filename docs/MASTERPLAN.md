# A.O Clinic: MASTERPLAN (ordered steps)

Read BLUEPRINT.md first. One step = one Gemini prompt (or a short set of parts). Gemini builds, tests, commits and pushes. The engineer verifies each step on master by file content before the next step.
Every phase starts with a read-only audit step that writes docs/AUDIT_<phase>.md (what exists, what is wrong, keep/rewrite/delete verdict). Every phase ends with deletion of the old code it replaced (port, then delete).
Tests: each step runs assembleDebug and targeted tests. Full suite at the end of a phase and for any step touching money, Room or migrations. Rewrites of ledger, wallet or Room: characterization tests first, a migration test per schema change, and a plain-words explanation to Ahmed before the fix prompt.
Columns: ID | Goal | What Ahmed tests | Tap budget | Needs.

## Queue rule (Ahmed 32275075)
Follow the plan order only. New ideas never jump the queue: each is placed at its right spot below. Only bugs that belong to the current phase are fixed at once so the phase closes fully. Before every step: discussion brief, then his approval, then the prompt.
Next after P0-2D: DOC upload brief, then F0.

## Phase 0: Cleanup (in progress)
P0-2C | Remove old ProcedureScreen, route everything to the workspace | open any procedure, nothing crashes | n/a | P0-2A
P0-2E | MISSING and EXISTING_PROSTHO hidden from add lists, old records view-only (approved by Ahmed, option A; gap until Findings phase accepted) | old records show view-only | n/a | P0-2C
P0-2D | "Prescription" button inside any workspace + standalone from patient profile | prescription in 2 taps from profile, 1 tap inside a procedure | profile: 2, workspace: 1 | P0-2C
P0-END | Full test suite green, docs/AUDIT_P0.md closed | nothing visible | n/a | all above

## Phase F: Foundation (before any redesign)
F0 | Audit, read-only: Room schema and migrations, data access, ledger, sync and backup, navigation and roles, DI and layering, build. Writes docs/AUDIT_FOUNDATION.md ranked by risk with keep/rewrite/delete per area | nothing | n/a | P0-END
F1 | Release keystore plan (Ahmed makes it, never in git), release signing config read from local.properties, documented release command; free GitHub Actions workflow (assemble + unit tests) | signed release APK installs next to the dev app and opens | n/a | F0
F2 | Build modernisation: version catalog, AGP/Kotlin/plugin alignment, Compose BOM, Navigation, remove unused libs (icon packs, XML material, legacy play-services-auth), no alpha libs except where no stable exists | app opens and behaves the same | n/a | F0
F3 | Room to latest stable, schema export check, migration tests for every existing version step | open app with existing data, patients and money unchanged | n/a | F2
F4 | compileSdk/targetSdk 36, edge-to-edge, predictive back; permissions cleanup (remove all-files, install-packages, legacy storage; media and backup through the system file picker and app-private storage) | photo capture, backup export, import still work | n/a | F2
F5 | Rules agreement: one Capability table, Firestore rules tests with the emulator, ledger create-only in rules, invitations single use | assistant cannot edit a payment; doctor cannot read all money | n/a | F0
F6 | Ledger rewrite decision from the audit: append-only ledger, Long minor units, SettlementMath pinned by characterization tests; migration of old rows | every patient balance and daily total identical before and after | n/a | F0,F5
F7 | Sync engine: table registry, outbox, retry, status chip, conflict policies (append-only, version, review list); delete the copied per-table branches | edit on two phones offline, both reconnect, no data lost, conflicts listed | n/a | F3,F6
F8 | Clinical model unification: one model for findings, procedures, prescriptions, plans (decide from audit which of tooth_records / clinical_procedures / canonical_* survive); migration with tests | every old visit and tooth still appears | n/a | F3
F9 | DI and layering cleanup: no repository in a composable, no business logic in screens, VM size limit; navigation guards in one place | nothing visible | n/a | F0
F-END | Full suite, AUDIT_FOUNDATION.md closed, old code deleted | | | F1-F9

## Phase A: Sign-in and first run
A0 | Audit auth screens, onboarding, session, rules | | | F-END
A1 | Welcome, Sign in, Create account (no role or invite fields), Verify email, password reset | new account to clinic creation | create account: 5 taps + typing | A0
A2 | Create clinic (one batch: clinic, owner membership, default price list, payment sources) + 3-step first-run checklist | | 3 taps after the name | A1
A3 | Invitations: owner creates a single-use QR or link with role and expiry; staff scans or taps, previews, accepts; revoke; list | assistant joins from his own phone | join: 3 taps | A1,F5
A4 | Offline cached session, retry paths, sign-out on revoked membership, app lock simplification | open app in airplane mode | 0 taps | A1
A-END | Delete old signup code (role/invite fields, AuthManager stubs, phone-as-email) | | | A1-A4

## Phase 1: Design system
D0 | Audit colours, type, spacing, components, hard-coded values, RTL | | | A-END
D1 | Tokens (colour, type, spacing, shape, motion), light and dark, Arabic and Latin fonts bundled, Cairo/Noto style | | | D0
D2 | Core components: top bar, bottom bar, list row, card, chip, field, sheet, dialog, empty, loading, error, sync chip, money text | | | D1
D3 | Arabic string resources (ar, en), per-app language switch, remove the hand-made string table | switch language, nothing breaks | | D1
D4 | RTL pass on every shared component + screenshot tests | Arabic looks right | | D2,D3
D-END | Delete old theme files and unused components | | | D1-D4

## Phase 2: Findings and chart
C0 | Audit chart, tooth records, canonical findings, V3 FindingCatalog (concept only) | | | D-END
C1 | (Decided by Ahmed 32143140 relay: engineer extends the state list; existing prosthesis = type + note; a completed extraction auto-marks the tooth missing or extracted, whichever fits, with undo.) Finding model + catalog (missing, extracted, existing prosthesis, existing filling, caries with depth, fracture, wear, mobility...) in Room with migration and sync | | | F8
C1b | Custom finding types that learn: free-text type saved as CustomEntry, usage-ranked suggestions, rename/merge/hide by owner (BLUEPRINT 8b). Brief to Ahmed first: findings only or also procedures and drugs | type a new finding once, it is suggested first next time | 0 extra taps | C1
C2 | Chart redesign: tooth colours from active findings, tap a tooth for a sheet (add finding, add procedure), adult/child/mixed | mark a missing tooth | 2 taps | C1
C3 | Migrate old MISSING / EXISTING_* / CARIES records to findings; delete those workspace types and forms | old charts look the same | | C1
C-END | Tests, delete old chart code | | | C1-C3

## Phase 3: Patient list
L0 | Audit patient list and add/edit | | | D-END
L1 | Patient list: paged, fast search (name, phone), filters (debt, wallet, today, no recent visit), swipe actions (call, WhatsApp), row = name, phone, balance, last visit | find a patient | 2 taps (open search, type) | L0
L2 | Add/Edit patient: 4 fields to save (name, phone, age/birth, sex), the rest optional, duplicate detection by phone and name | add a patient | 1 screen, under 10 s | L0
L3 | Import from contacts or file (optional) | | | L2
L-END | Delete old patients and form screens | | | L1-L2

## Phase 4: Patient profile
R0 | Audit profile, history, finance screens | | | L-END
R1 | Header (name, age, phone, alert strip, balance, next appointment) and 4 tabs: File, Visits, Money, Media | open a patient and see everything important | 1 tap | R0
R2 | File tab: alerts, chart summary, notes, history timeline (PatientHistoryScreen content ported) | | | R1,C-END
R3 | Money tab: balance, charges, payments, wallet statement rows (wallet history), take payment, refund, cancel flows with the money rules already decided | take payment | 3 taps | R1,F6
R4 | Media tab: gallery, add X-ray/photo from camera in 2 taps | | 2 | R1
R-END | Delete PatientHistoryScreen, PatientFinance full screen, old gallery screens | | | R1-R4

## Phase 5: Medical history redesign
M0 | Audit allergies, conditions, medications, risks, surgeries | | | R-END
M1 | One intake sheet with chips: no known allergies (1 tap), common conditions (diabetes, hypertension, cardiac, hepatitis B/C, bleeding, kidney, asthma, epilepsy), pregnancy, medications (anticoagulant, bisphosphonate...), allergies (penicillin, NSAID, latex, local anaesthetic) | fill an intake | under 8 taps | M0
M2 | Alert strip everywhere the doctor looks (profile, chart, workspace, prescription) | | 0 | M1
M3 | Conflict warnings: procedure vs alerts (anticoagulant + extraction, pregnancy, bleeding disorders) with an override reason. Prescription-drug conflicts move to W4c (needs the drug list) | | | M1,P0-2D
M-END | Delete old medical history screens and repositories not needed | | | M1-M3

## Phase 6: Price list and workspaces
W0 | Audit price list, variants, workspace modules, posting | | | M-END
W1 | Service catalog = price list: families, per tooth / per unit / per arch / per visit, variants (material), duration, active flag; V3 PriceFamily concept ported | add a service in 4 taps | 4 | W0
W2 | Price snapshot on every procedure, override with reason, price history list | change price, old charges unchanged | | W1,F6
W3 | Workspace shell unification: header, form, price, notes, media, lab link, Prescription, action bar; every procedure type through one shell | | doctor: choose service 2 taps, complete 1 tap | W1
W4a | Own clean prescription screen (Ahmed 32346914): slim frame with patient, 'Prescription' title, visit date, sync chip; no workspace tabs, no tooth chip, no cost bar; one Save button (final on save); delete for doctors with confirm only if it posts no money rows; same record and routes; the ledger test 'prescription with cost 100 posts no ledger row' is added here (or earlier in any step touching tests). The frame becomes the light variant of the W3 shell and may serve the referral form | open prescription from profile: no tabs, no tooth chip | save: 1 | W3
W4b | Drugs that learn (Ahmed 32269358: scope drugs): clinic drug list in Room (name+strength, default dose/frequency/duration, useCount, lastUsedAt, custom, hidden), seeded from the 11 presets and his past prescriptions, usage-ranked suggestions in the drug name box, top-10 chips, hide/rename by doctor, synced; built on the CustomEntry engine from C1b (if C1b is not yet built, W4b builds it and C1b reuses it) | type 'Augm', tap Augmentin = line filled | 2 | W3,F7,C1b
W4c | Allergy and condition conflict warning on prescriptions (moved from M3): drug names tagged by active ingredient/class in the drug list, warn against patient alerts with an override reason | prescribe amoxicillin to a penicillin-allergic patient, warning shows | 0 | W4b,M1
W4 | Port remaining form modules (endo, filling, extraction, prostho, perio, pedo, TMD, biopsy, ortho appliances, RPD) to the shell; delete the old forms | | | W3
W-END | Full suite, delete old procedure code | | | W1-W4

## Phase 7: Appointments
T0 | Audit appointment hub, calendar, assistant flows | | | W-END
T1 | Day view (list with times), week view, new appointment in 3 taps (patient, time, service), duration from the service | book a patient | 3 | T0
T2 | Status in one tap: arrived, in chair, done, no-show, cancelled; "Start visit" creates the visit | | 1 per status | T1
T3 | Double-booking warning (doctor, chair), working hours, waiting list | | | T1
T4 | Reminders through WhatsApp deep link with a prepared message (no paid SMS); generic lock-screen text on notifications | | 2 taps per reminder | T1
T-END | Delete the 4 old appointment screens | | | T1-T4

## Phase 8: Dashboard
H0 | Audit dashboard, daily settlement, financial center | | | T-END
H1 | Role-based Home: Owner (today money, debts, next patients, alerts), Doctor (my queue, next patient), Assistant (today schedule, take payment) | | 0 taps to see numbers | H0
H2 | Daily settlement and financial center rebuilt on the new ledger, sources INSTAPAY, VODAFONE_CASH, CASH, CARD, TRANSFER | totals match yesterday's | | F6
H-END | Delete old dashboard screens | | | H1-H2

## Phase 9: Settings, profile, staff
S0 | Audit settings screens | | | H-END
S1 | Settings home grouped: Clinic profile (name, logo, address, phones, letterhead), Staff and roles (invitations from A3), Payment sources, Language, Security (lock, secure screens), Backup and restore, Audit log, About | | any setting in 2 taps | S0
S2 | User profile: name, photo, password change, sign-out, delete account | | | S1
S-END | Delete old settings screens | | | S1-S2

## Phase 10: Backup, restore, export
B0 | Audit BackupV2, drive stubs | | | S-END
B1 | Backup in 2 taps (encrypted file via system picker), automatic reminder weekly, restore with verification and a clear summary before replacing | restore on a second phone | 2 | B0
B2 | Per-patient PDF export; data deletion on request | | | B1
B-END | Remove duplicate backup managers and drive stubs | | | B1-B2

## Phase 11: Modules (Ahmed's order, updated: app = daily workflow, web = management)
Decision (Ahmed, 35400437): one complete clinic solution, but reports, inventory and booking go to WEB interfaces. The Android app stays focused on the daily workflow. One shared Firebase backend, financial rules written once (same ledger, same SettlementMath) and used by app and web. clinicId stays on every row and rule. Order: app foundation (phases F, A, 1-10), then web reports, then web inventory and booking.
APP (Android, daily workflow): X2 Appointments extras | X3a Plans and installments, creation and payment inside the visit (V3 Plan/PlanItem concept) | X4a Lab orders and doctor share shown per visit | X5 PDFs (prescription with letterhead, receipt, report) and odontogram export | X6a Roles and invitations.
WEB (later, after the app foundation): X1 Reports and payment sources | X3b Plans overview and installment follow-up | X4b Inventory and doctor commission reports | X6b Online booking link (hardened: rate limits, no direct database writes, App Check, review queue).
Web rules: reads the same Firestore collections through hardened rules (F5), no separate money logic, no copy of the ledger. Each web module starts with its own audit and ends with deletion of what it replaces. Tax e-receipt is dropped.
Prescription PDF/WhatsApp share and allergy conflict warnings are in X5 and M3.

## Phase 12: Release
Z1 | Performance pass: cold start under 2 s, list paging, baseline profile, image sizes | | | all
Z2 | Crash reporting, final permission review, signed release build, install on the clinic phones, parallel run period with the old app | | | F1
Z3 | Play Store decision (needs target 36, a developer account fee, privacy policy) or private APK updates | | | Z2

## Separate queue: Mizan (own repo)
M1 to M5 run only when Ahmed asks. Money is Long piastres. Each prompt starts with the repo name.

## Cross-cutting rules
- Taps budget is a test: the audit of each phase records current taps and the step must beat them.
- New data in Room needs a migration test and a sync policy.
- No step ends with an old screen kept "because the new one lacks it".
- Everything free.
