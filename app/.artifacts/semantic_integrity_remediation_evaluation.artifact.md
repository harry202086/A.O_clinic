# E.8.8.2 Semantic Integrity Remediation Evaluation Report

## A. Analysis of Heuristic Mappings (`prosth`, `appliance`, `general`)

### 1. Prosthodontic Mapping (`prosth` → `CROWN`)
- **Semantically Lossless?** **NO**. The legacy term `prosth` represents generic or unspecified prosthodontic work, which could be a fixed crown, bridge, removable partial denture (RPD), veneer, or inlay/onlay. Forcing it into `CROWN` manufactures unwarranted clinical specificity.
- **Clinically Safe?** **NO**, because downstream clinical queries, restorative filters, or crown statistics would count generic prosthodontic treatments as specific crowns, distorting clinical reporting and patient history.
- **Required Change:** The canonical model should ideally support a generic or unspecified prosthodontic procedure type (e.g., `UNSPECIFIED_PROSTHO` or `PROSTHODONTIC_WORK`), or migration must flag such records with a strict migration anomaly.

### 2. Appliance Mapping (`appliance` → `SPACE_MAINTAINER`)
- **Semantically Lossless?** **NO**. An appliance can be a space maintainer, an occlusal night guard, an orthodontic retainer, or a functional appliance. Forcing it to `SPACE_MAINTAINER` misclassifies non-space-maintainer appliances.
- **Clinically Safe?** **NO**, because space maintainers are specifically pediatric space preservation devices, whereas appliances span orthodontics and prosthodontics.
- **Required Change:** Introduce an unspecified appliance type or record a classification anomaly.

### 3. General Mapping (`general` → `FOLLOW_UP`)
- **Semantically Lossless?** **NO**. `general` represents a general clinical note, consultation, or check-up, whereas `FOLLOW_UP` specifically denotes a scheduled post-treatment review.
- **Clinically Safe?** **NO**, as it misattributes scheduled follow-up semantics to general notes.
- **Required Change:** Map `general` to a generic clinical procedure or record a migration anomaly rather than assuming `FOLLOW_UP`.

---

## B. Raw JSON vs Canonical Semantics
- **Raw JSON Preservation**: Preserves historical bytes (`detailsJson`), allowing reconstruction of the original form.
- **Canonical Semantics**: Fails when the canonical taxonomy forces an unknown legacy category into a rigid clinical taxonomy (`CROWN`, `SPACE_MAINTAINER`, `FOLLOW_UP`), resulting in **semantic over-interpretation**.

---

## C. Anomaly Logging Evaluation
- Anomaly logging records technical parsing or status errors, but **does not prevent downstream systems from treating heuristic canonical classifications as confirmed clinical facts**.

---

## D. Recommended Remediation Option (Option A / D Hybrid)
To achieve true semantic integrity without disrupting the entire UI form dispatcher:
1. **Model Extension**: Add generic/unspecified fallback categories in `CanonicalProcedureType` (e.g., `GENERIC_PROSTHODONTIC`, `GENERIC_APPLIANCE`, `GENERAL_CLINICAL_EVENT`).
2. **Migration Rule**: Instead of mapping `prosth` directly to `CROWN`, map it to `GENERIC_PROSTHODONTIC` (or record an explicit classification anomaly) so historical meaning is preserved without manufacturing false specificity.

---

## E. E.8.8.2 SEMANTIC INTEGRITY VERDICT

### **C — REMEDIATION REQUIRED**

One or more legacy mappings (`prosth` → `CROWN`, `appliance` → `SPACE_MAINTAINER`, `general` → `FOLLOW_UP`) manufacture clinical specificity that is not supported by the legacy source data. The canonical model must be adjusted to eliminate these heuristic over-interpretations before E.8.8.2 can be closed.
