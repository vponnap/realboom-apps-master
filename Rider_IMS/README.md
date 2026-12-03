# 2026 RailCab IMS (Inventory Management System)

Single system of record for physical inventory — item master, warehouse locations, and an immutable
double-entry stock ledger, plus the full lifecycle around it: receiving, traceability, valuation,
transfers, cycle counting, picking/packing/shipping, returns, replenishment, security/RBAC,
barcode/GS1 scanning, integrations, and reporting. Built from
`Project Docs/PDFS/Inventory_FSD.pdf` (IMS-FSD-2.0). Standalone service, not a module of any other
RailCab app.

**Every module in the FSD's own map (§2.2) has a real, working implementation** — this is not a
stub or a UI mockup; every endpoint below enforces the business rules and state machines the FSD
specifies, backed by dual JPA/MySQL and MongoDB persistence. It is, however, one engineering pass
over an enterprise-scale spec, not a multi-quarter program: every module's class-level Javadoc
states exactly which Should/Could-priority requirements were traded off for time, and the "Scope"
section below collects all of them in one place. Nothing is silently faked — a deferred capability
is either absent (the endpoint doesn't exist) or its simplification is named in the code comment
next to it.

## Tech Stack

| Layer         | Technology                                                        |
|---------------|--------------------------------------------------------------------|
| Framework     | Spring Boot 4.1.0                                                  |
| Language      | Java 21                                                             |
| Database      | MySQL/JPA + Flyway (default) or MongoDB (profile-gated)             |
| Auth          | OAuth2 resource server — validates corporate-IdP JWTs (ASM-07); no password store |
| Service mesh  | Eureka client (railcab-service-registry), OpenTelemetry tracing, Prometheus metrics |
| API docs      | springdoc-openapi (`/swagger-ui.html`, `/v3/api-docs`)             |

## Architecture

Clean/hexagonal, package-by-feature — one top-level package per module, not per layer:

```
com.railcab.ims.<feature>/
├── <Aggregate>.java              # plain domain class, zero persistence annotations
├── <Aggregate>Repository.java    # store-agnostic port
├── <Feature>ServiceUseCase.java  # explicit use-case contract (nested Input/Output records)
├── <Feature>Service.java         # application layer — implements the use case, holds the rules
├── <Feature>Controller.java      # REST, translates HTTP <-> use-case records
├── persistence/jpa/<Aggregate>Entity.java     \
├── persistence/mongo/<Aggregate>Document.java  } two infrastructure adapters, one port
├── repository/jpa/<Aggregate>JpaRepositoryAdapter.java
└── repository/mongo/<Aggregate>MongoRepositoryAdapter.java
```

Both adapters implement the same port; the active one is chosen at startup by
`railcab.ims.persistence.type=mysql|mongo` (`@ConditionalOnProperty`), so domain and application
code never import a JPA or Mongo type. `ReasonCode` is the one aggregate that's always relational
regardless of the flag (see its class comment — a small, low-churn reference table). Everything
else across every module is fully dual-adapted, including the newer ones: `Lot`/`SerialUnit`/
`Recall` (TRC), `AccountingPeriod`/`CostLayer`/`StandardCost`/`CostMethodPolicy`/
`PurchasePriceVariance` (VAL), `ReceiptDocument` (RCV), `CountDocument` (CNT), `TransferOrder`
(TRF), `OutboundOrder` (OUT), `ReturnOrder` (RTN), `ReplenishmentPolicy`/`ReplenishmentProposal`
(RPL), `Role`/`RoleAssignment`/`SoDRule`/`ElectronicSignature`/`BreakGlassElevation` (SEC),
`Device`/`ScanEvent` (SCN), `OutboxEvent`/`InboundIntegrationMessage`/`DeadLetterMessage` (INT).

**Cross-module dependency inversion**: whenever one module needs data another module owns, the
*consumer* defines the port and the *producer* supplies the adapter — never the other way round:

| Port (defined by consumer) | Adapter (lives in producer) |
|---|---|
| `item.ItemStockStatusPort` | `ledger.ItemStockStatusAdapter` |
| `location.LocationOccupancyPort` | `ledger.LocationOccupancyAdapter` |
| `ledger.TrackingPort` | `traceability.TrackingPortAdapter` |
| `ledger.CostingPort` | `valuation.CostingPortAdapter` |
| `ledger.DomainEventPublisher` | `integration.OutboxDomainEventPublisher` (`@Primary`) |

This is why, for example, `item`/`location` never import anything from `ledger`, and `ledger` never
imports anything from `traceability`/`valuation`/`integration` — only their port interfaces, which
those modules implement.

## Modules

Each module below is a real vertical slice: domain state machine, business-rule enforcement, REST
API, dual persistence. The "Not built" line is intentionally specific — it's the exact set of
FR/BR ids this pass didn't reach, not a vague disclaimer.

### ITM — Item & SKU master (`item`)
Lifecycle state machine (§6.1: DRAFT → PENDING_APPROVAL → ACTIVE → RESTRICTED/DISCONTINUED →
OBSOLETE), four-eyes approval (FR-ITM-007), field-completeness gate at submit (FR-ITM-006),
movement-immutability guard on baseUom/trackingMode (FR-ITM-005), GTIN check-digit validation
(`GtinValidator`, FR-ITM-003).
**Not built**: multi-identifier storage (FR-ITM-002), multi-UOM conversions (FR-ITM-004),
per-site overrides (FR-ITM-008), kits/catch-weight/substitution (FR-ITM-009/010/011), bulk upload
(FR-ITM-012), full version-diff history, search/type-ahead integration (FR-ITM-016).

### LOC — Locations (`location`)
Self-referencing hierarchy up to 6 levels below the site root (FR-LOC-001); the root row
(`level == SITE`) plays the role the FSD calls `Site` (see the class comment). Temperature/hazmat/
mixing/capacity compatibility (BR-030/031/032/033) as pure, unit-tested domain methods; block/
retire lifecycle (FR-LOC-013). TRANSIT-type locations (used by TRF) are exempt from temperature/
hazmat/mixing checks — they're a logical holding pen, not physical storage.
**Not built**: bulk code generation (FR-LOC-002), zones with work-type/equipment eligibility
(FR-LOC-007), utilisation heatmaps (FR-LOC-011), licence-plate moves (FR-LOC-012). Capacity
enforcement is implemented and unit-tested but not wired into the posting path (needs Item
dimension data that doesn't exist, FR-ITM-004).

### The stock ledger (`ledger`, cross-cutting, §2.3/§4.4)
Balanced, atomic, idempotent posting (`POST /v1/movements`, `Idempotency-Key` required);
immutable movements (BR-001); reversal (BR-001, period-checked); on-hand projection atomically
upserted alongside every movement (`StockBucketBalance`); stock enquiry. This is the one piece
every other module posts through.

### TRC — Lot/serial traceability (`traceability`)
`Lot` (genealogy via `parentLotIds`, quality-status hold/release, FEFO candidate ordering),
`SerialUnit` (§6.4 state machine — IN_STOCK/ALLOCATED/IN_TRANSIT/SHIPPED/RETURNED/SCRAPPED,
BR-006 reuse prevention), `Recall` (mass hold across every lot in scope, BR-043 hard-blocks any
movement of a recalled lot). Wired directly into the ledger via `TrackingPort` — every receipt/
scrap/relocate movement auto-provisions and updates `Lot`/`SerialUnit` records, and every posting
is checked against hold/recall/reuse before it's allowed.
**Not built**: forward/backward trace is a single combined query, not FSD's two separate
directional traces; FR-TRC-009's per-item serial-capture-timing configurability.

### VAL — Valuation & costing (`valuation`)
Cost layers under FIFO/LIFO/weighted-average/standard (`CostingPortAdapter`), purchase-price
variance for STANDARD-costed receipts, accounting periods with real enforcement (BR-005/BR-050 —
posting into a closed period returns `423 locked`, checked on both post and reverse).
**Not built**: EOQ isn't computed from cost inputs (caller pre-computes it); no live demand-forecast
consumption (FR-RPL-003 territory); landed cost (FR-VAL-004); NRV write-downs (FR-VAL-008);
point-in-time historical valuation and full roll-forward (FR-VAL-010/015 — no dated snapshots are
retained, only current state); GL reconciliation (FR-VAL-011 — no GL exists in this codebase, §1.3).

### RCV — Goods receipt & putaway (`receiving`)
Full state machine (ARRIVED → IN_PROGRESS → PUTAWAY_PENDING → CLOSED → REVERSED), over-receipt
tolerance (FR-RCV-003), shelf-life rejection (FR-RCV-005), directed putaway with overflow fallback
(FR-RCV-008), quarantine + release-from-quarantine (BR-042, via a status-change movement),
reversal within an open period (FR-RCV-015, delegates to the ledger's own reversal).
**Not built**: no EDI/ASN pre-build (FR-RCV-002 — every receipt starts blank, not pre-populated);
cross-dock (FR-RCV-010); photographic evidence (FR-RCV-011); landed-cost apportionment beyond a
simple value split; label printing (FR-RCV-016).

### CNT — Cycle counting (`counting`)
Blind counting (FR-CNT-003 — expected quantity is computed server-side, never sent to the
counter), independent recount when variance exceeds threshold (FR-CNT-004), four-eyes variance
approval with mandatory root-cause code (FR-CNT-011), posts as an `ADJ-CYCLE-COUNT` movement.
**Not built**: dynamic-reconciliation mode only — no location freeze (BR-035 needs a cross-module
lock port not built); lot/serial-level mismatch detail (FR-CNT-008); full physical-inventory tag
control (FR-CNT-009).

### TRF — Inter-site transfers (`transfer`)
DRAFT → RELEASED → IN_TRANSIT → RECEIVED → CLOSED, with a real in-transit location (one
lazily-created TRANSIT-type `Location` per site — see its class comment for why this beats
inventing a siteless virtual-location concept), intercompany pricing gate when entities differ
(FR-TRF-003), receipt-vs-despatch discrepancy flagging (FR-TRF-006), cancellation before despatch
(FR-TRF-008).
**Not built**: multi-leg/hub transfers (FR-TRF-005); customs/restricted-item enforcement
(FR-TRF-009 — Item has no commodity-code field); in-transit shipment redirect; FX rate is
caller-supplied, not sourced live (FR-TRF-004).

### OUT — Picking, packing & shipping (`outbound`)
Full state machine (§6.5), soft reservation at capture / hard allocation at release (FR-OUT-002),
FEFO-preferred allocation with lock-to-ALLOCATED-status movement, scan verification at pick
(FR-OUT-007, rejects a mismatched location/item/lot/serial), short-pick handling (FR-OUT-008),
pack-quantity verification (FR-OUT-010), despatch posted at trailer close, not pick (FR-OUT-013).
**Not built**: only one allocation strategy (FEFO-or-first-available) of the six FR-OUT-003 lists;
waves/pick-task-generation modes (FR-OUT-005/006); cartonisation (FR-OUT-009); shipping-document
generation (FR-OUT-011); SSCC is a plain generated id, not real GS1 (FR-OUT-012); cancellation
after pick start (FR-OUT-015's exception path).

### RTN — Returns & RMA (`returns`)
Full process (REQUESTED → AUTHORISED → RECEIVED → GRADED → DISPOSITIONED → CLOSED), unauthorised-
return intake to a holding location (FR-RTN-003), grading against a condition scale, disposition-
driven ledger posting per outcome (restock/refurbish/return-to-vendor/scrap), shelf-life guard on
restock (FR-RTN-006), credit trigger fires on disposition not receipt (FR-RTN-008).
**Not built**: return-quantity-vs-shipped validation (FR-RTN-001 — no query exposed for "movements
in this set"); live return-window/warranty eligibility check (FR-RTN-002 — caller asserts via an
override flag); refurbishment as a real work order (FR-RTN-007).

### RPL — Replenishment & reorder planning (`replenishment`)
Min/max, reorder-point, and period-order-quantity policies; safety stock via the standard
`Z * sqrt(...)` formula with a service-level lookup table; MOQ/order-multiple rounding
(FR-RPL-004); fully explainable proposals (every input retained, FR-RPL-006); accept/amend/defer/
reject workflow (FR-RPL-007); releasing a TRANSFER-type proposal creates a real `TransferOrder`.
**Not built**: EOQ isn't computed from cost inputs; no live forecast consumption (FR-RPL-003);
supplier consolidation (FR-RPL-005); ABC/XYZ reclassification (FR-RPL-010); excess/obsolescence
identification (FR-RPL-011); policy-change simulation (FR-RPL-012); accepted PURCHASE proposals
have no ERP to become a PO in (no procurement integration exists, §1.3).

### SEC — Security, roles & audit (`security.rbac`, plus `security`/`audit`)
A genuinely working RBAC engine: fixed permission catalog (`PermissionCode`, can't be created at
runtime, §3.4), roles with per-permission thresholds, scoped role assignments (entity/site/item-
category, wildcards via empty sets, time-boxed delegation), SoD conflict checking with a
compensating-control override path (BR-063), electronic signatures (hash-bound, §12.3), time-boxed
break-glass elevation (FR-SEC-008). The audit trail (`AuditEvent`) is append-only and now
queryable (`GET /v1/audit-events`).
**Not built, importantly**: `checkPermission` is real and callable but **not retrofitted as a gate
in front of the ~15 controllers built in earlier modules** — every other endpoint in this service
still only requires a valid JWT, not a specific permission/scope. SCIM provisioning (FR-SEC-002),
quarterly access recertification (FR-SEC-009), and DSAR/erasure pseudonymisation (FR-SEC-012) are
also not built.

### SCN — Barcode, RFID & mobile (`scanning`)
A real GS1 application-identifier parser (`Gs1Parser` — AIs 00/01/10/17/21/30/37/310n, FNC1
variable-length-field handling, verified against a known EAN-13 test vector) plus flat-GTIN parsing
for EAN-13/UPC-A/ITF-14; device registry (registration, firmware/battery/last-seen); idempotent
scan-event journaling, including as a batch for offline-queue replay (FR-SCN-003/004).
**Not built**: RFID portal hardware integration (FR-SCN-007); label printing (FR-SCN-010); voice
picking (FR-SCN-009); generic cross-entity scan *resolution* (parsing is generic and real, but
turning a parsed GTIN/lot/serial into "which live DB row is this" is left to the calling module,
which already has the item/location context the parser doesn't).

### INT — Integrations (`integration`)
A real durable event outbox (`OutboxEvent`, replacing the earlier logging-only publisher as the
`@Primary` `DomainEventPublisher` everywhere it's injected) with a replay endpoint
(`GET /v1/integration/events?since=`), satisfying FR-INT-002's "durable bus + consumer replay"
without depending on an external broker. Generic inbound-message journaling for EDI/flat-file
intake with dead-letter capture and replay (FR-INT-004/005/007).
**Not built**: no real X12 EDI segment/loop parsing or fixed-width/CSV layout parsing — intake is
journaled, not interpreted, into business objects (that needs a dedicated EDI library and
per-partner mapping specs); no SFTP client (files are accepted via the API directly); dead-letter
"replay" doesn't retry against a real downstream processor, since none of the above exists yet.

### RPT — Reporting (`reporting`)
Three reports exposed via `ReportingController`, each delegating to another module's own use case:
stock on hand (RPT-001), stock valuation (RPT-040), integration health (RPT-067).
**Not built, deliberately scoped down**: this is NOT a generic reporting engine — no scheduling, no
CSV/XLSX/PDF export (FR-RPT-001/002), no data-warehouse-style read model. The FSD's other ~25
reports aren't exposed because several would need new cross-module query methods added to ports
that were designed for their own module's workflow, not for reporting (e.g. `CountRepository`/
`RoleAssignmentRepository` only support the exact lookups their own services need).

### §12 Compliance
- **SOX**: SoD (BR-063, SEC) ✓. Immutable audit trail with actor+reason (SOX-03) ✓. Period close
  (SOX-05) ✓, enforced on post *and* reverse. Continuous cycle counting (SOX-08) ✓. **Not built**:
  daily GL reconciliation (SOX-04, no GL exists); cost-method-change approval gating (SOX-06);
  quarterly access recertification (SOX-07).
- **21 CFR Part 11**: ALCOA via the immutable ledger+audit (CFR-01) ✓. Electronic signatures with
  printed name/meaning/timestamp, hash-linked (CFR-02/03) ✓. Enforced state-machine sequencing
  everywhere (CFR-07) ✓. **Not built**: two-factor re-authentication at signing time (CFR-04);
  IQ/OQ/PQ validation packs (CFR-08, an organisational process, not code).
- **GDPR**: **Not built** — no DSAR export, no erasure/pseudonymisation job (GDPR-03/07). Minimal
  personal data is collected in this backend to begin with (operational `customerRef` strings, no
  names/addresses), which reduces exposure but doesn't substitute for the missing controls.
- **ISO 9001 / GS1 / SOC 2**: Traceability (ISO-02) ✓ via TRC. Nonconforming-output control
  (ISO-03) ✓ via quarantine/hold/disposition across RCV/RTN/TRC. GS1 barcode parsing (GS1-04) ✓ via
  SCN. **Not built**: supplier performance tracking (ISO-01, no supplier entity); real GS1 SSCC/
  label generation (GS1-01/02/03); change/incident management (SOC-02/03, organisational process).

## API surface

Context-path `/api/ims`; every controller adds its own `/v1/...` prefix, so the full external path
is e.g. `/api/ims/v1/items`. Full list is in each controller; the ledger's own core contract (§9.2):

| Method | Path | Notes |
|--------|------|-------|
| POST | `/movements` | `Idempotency-Key` header required; posts one or more balanced lines atomically |
| POST | `/movements/sets/{setId}/reverse` | BR-001 compensating reversal, period-checked |
| GET | `/stock` | filterable by entity/site/location/item/lot/serial |

Errors follow §9.4's RFC 9457 problem-details contract (`type`: `invalid-request`, `not-found`,
`version-conflict`, `insufficient-stock`, `business-rule-violation` (carries a `ruleId`),
`out-of-scope`, `locked`).

## Running it

```
./gradlew bootRun                      # MySQL, localhost:3306/railcab_ims, port 9008
./gradlew bootRun --args='--spring.profiles.active=mongo'   # swap to Mongo adapters (MySQL/Flyway still required for reason codes)
./gradlew test
```

Needs a reachable MySQL (`railcab_ims` schema, Flyway migrates it — 26 migration files, V10
through V260) and, if the `mongo` profile is active, a reachable MongoDB. Eureka/Vault/OTLP are
soft dependencies — the service starts without them; it is not yet wired into ApiGateway's
`RouteConfig` (standing the service up on its own was the scope of this pass).

## Testing

Unit tests (JUnit 5 + Mockito + AssertJ, no Spring context): `UlidTest`, `LocationTest`
(temperature/hazmat/mixing/capacity rules), `ItemTest` (field-completeness gate, tracking-mode
derivation), `ItemServiceTest` (lifecycle state machine, four-eyes, movement-immutability guard),
`MovementEndpointTest` (bucket-key composition), `LedgerServiceTest` (idempotent replay,
insufficient-stock rejection, balanced posting, period-check), `GtinValidatorTest` (check-digit
algorithm, verified against a known EAN-13 test vector).

No integration tests against a real MySQL/Mongo yet (`de.flapdoodle.embed.mongo` and H2 are on the
test classpath for that follow-up), and no tests exist yet for the 12 modules built after the
initial ledger-foundation pass (RCV/TRC/VAL/CNT/TRF/OUT/RTN/RPL/SEC/SCN/INT/RPT) beyond compiling
cleanly and passing the existing suite unmodified — that test-writing pass is the natural next step.
