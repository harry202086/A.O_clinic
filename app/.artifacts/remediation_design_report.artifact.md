# E.8.8.2 Remediation Design Report: Minimum Architectural Change for Semantic Integrity

## A. CURRENT MODEL FINDINGS
- The existing canonical model defines `CanonicalProcedureType` (in [CanonicalClinicalDomain.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/domain/CanonicalClinicalDomain.kt)) containing specific clinical types but lacking generic or unspecified catch-alls for `prosth`, `appliance`, and `general`.
- `ProcedureType` (legacy enum shared across persistence) already contains variants like `CROWN`, `RPD`, `BRIDGE`, `SPACE_MAINTAINER`, `FOLLOW_UP`, `GENERAL`, `APPLIANCE` (or equivalent names), but mapping them directly without subtype proof caused semantic over-interpretation.

---

## B. ROOT CAUSE
Migration previously forced ambiguous legacy records (`prosth`, `appliance`, `general`) into specific canonical clinical subtypes (`CROWN`, `SPACE_MAINTAINER`, `FOLLOW_UP`), manufacturing false clinical specificity not proven by the source data.

---

## C. RECOMMENDED MINIMUM REMEDIATION
1. **Extend Canonical Taxonomy (`CanonicalProcedureType`)**:
   Add three explicit, safe unspecified/generic fallback types:
   - `UNSPECIFIED_PROSTHO` (Specialty: `PROSTHODONTICS`)
   - `UNSPECIFIED_APPLIANCE` (Specialty: `PEDIATRIC` / `ORTHODONTICS`)
   - `UNSPECIFIED_GENERAL` (Specialty: `GENERAL`)
2. **Update Migration Mappers**:
   - In `ClinicalProcedureMapper` and `CanonicalMigrationWorker`, map legacy `prosth` → `CanonicalProcedureType.UNSPECIFIED_PROSTHO`, `appliance` → `CanonicalProcedureType.UNSPECIFIED_APPLIANCE`, and `general` → `CanonicalProcedureType.UNSPECIFIED_GENERAL`.
   - Record an explicit informational migration anomaly indicating unspecified historical subtype when source details are generic.

---

## D. BLAST-RADIUS
- [CanonicalClinicalDomain.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/domain/CanonicalClinicalDomain.kt): Add 3 enum values to `CanonicalProcedureType`.
- [ClinicalProcedureMapper.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/migration/ClinicalProcedureMapper.kt): Update `resolveSpecialty` and mapping switch cases.
- [CanonicalMigrationWorker.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/migration/CanonicalMigrationWorker.kt): Update `mapSpecialty` switch cases.
- Test files: Update assertions in mapper tests.

---

## E. EXISTING DATA STRATEGY
- Previously migrated heuristic records (`prosth` → `CROWN`, etc.) can be re-migrated cleanly during migration idempotency re-runs or corrected via standard Room upsert overwrites.

---

## F. TEST PLAN
- Add unit tests in `ClinicalProcedureMapperTest.kt`:
  1. `testGenericProsthodonticMappingDoesNotBecomeCrown`
  2. `testGenericApplianceMappingDoesNotBecomeSpaceMaintainer`
  3. `testGenericGeneralMappingDoesNotBecomeFollowUp`
  4. `testExplicitCrownRemainsCrown`
  5. `testExplicitSpaceMaintainerRemainsSpaceMaintainer`

---

## G. PRODUCTION FILES REQUIRING CHANGE
1. [CanonicalClinicalDomain.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/domain/CanonicalClinicalDomain.kt)
2. [ClinicalProcedureMapper.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/migration/ClinicalProcedureMapper.kt)
3. [CanonicalMigrationWorker.kt](file:///C:/Users/denti/Desktop/AO_clinic_UI2_fixedChart_Gradle9/app/src/main/java/com/aoclinic/data/migration/CanonicalMigrationWorker.kt)

---

## H. IMPLEMENTATION ORDER
1. Model update (`CanonicalProcedureType`)
2. Mapper & Worker update (`ClinicalProcedureMapper`, `CanonicalMigrationWorker`)
3. Test additions & updates
4. Gradle unit test verification (`app:testDebugUnitTest`)

---

## I. E.8.8.2 REMEDIATION DESIGN VERDICT
**READY FOR IMPLEMENTATION**
