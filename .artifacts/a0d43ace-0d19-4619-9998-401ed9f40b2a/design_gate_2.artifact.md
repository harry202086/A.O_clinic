# A.O Clinic 2.0 — Design Gate 2: Contract Specification

## 1. Tenant Context Architecture
- **Contract:** All mutations MUST be bound to a `clinicId` derived from the *mutation source* (command/intent), not global session state.
- **Invariant:** `ClinicContext` must be immutable during execution. If the user switches clinics, any in-flight mutation bound to the old `clinicId` must be either safely completed or aborted.

## 2. Financial Mutation Boundary
- **Authority:** `LedgerEngine` is the *only* component authorized to write to `ledger_entries`. All financial logic currently in `ClinicRepository` MUST be moved to `LedgerEngine` or dedicated `FinancialCommand` handlers.
- **Transaction:** Each financial operation MUST be a single Room transaction: `[Validate Domain Rule] -> [Write Ledger] -> [Write Outbox Intent]`.

## 3. SyncIntent Subsystem (Formal Outbox)
- **Schema:** The `SyncIntent` table will replace `PendingPush`.
- **Identity:** Idempotency key will be derived from the deterministic mutation ID (e.g., `PAY_...`, `CHG_...`).
- **Coalescing:** Only non-financial entity updates (e.g., Patient demographics) will be coalesced. Ledger/financial events are strictly ordered and NOT coalesced.

## 4. Repository Decomposition
- **ClinicRepository Split:** `ClinicRepository` will be decomposed into domain-specific repositories:
    - `PatientRepository`
    - `ClinicalRepository`
    - `FinancialRepository` (replaces parts of `LedgerEngine`/`ClinicRepository`)
    - `SyncIntentRepository`

## 5. Architectural Decisions
| Decision | Status |
| :--- | :--- |
| **ClinicContext** | Immutable per command/worker |
| **Financial Authority** | `LedgerEngine` (Sole) |
| **SyncIntent** | Transactional Outbox (Formal) |

---
### Final Verdict: READY FOR DESIGN GATE 3

The contracts for Tenant Context, Financial Authority, and SyncIntent are now sufficiently defined to guide the implementation. We have moved from discovery to a concrete blueprint.

**Next step:** Design Gate 3 will focus on the actual Implementation Roadmap, Migration Strategy, and Test Contract.
