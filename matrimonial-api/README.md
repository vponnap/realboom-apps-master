# matrimonial-api

Matrimony platform API (Spring Boot). Developer notes are in `CLAUDE.md`; deployment secrets in `DEPLOYMENT_SECRETS.md`.

## What it owns and what it does not

- **Owns:** matrimony profiles, matches and interests, agents' customers, broker-led (franchise) proposals and their cases, and the
  record of each payment attempt (`payment_transactions`), each sale waiting for the ledger (`matrimony_sales`) and each reversal
  of a refunded sale (`matrimony_sale_reversals`).
- **Does not own:** logins, roles, organizations and their operating model (Rider_UAM), franchises and commission plans
  (Rider_FranchiseService), balances and journals (Rider_WalletService, the only writer of money), gateway traffic
  (Rider_PaymentService), notifications (Rider_NMS), files (Rider_DMS), search (Rider_SearchAPI).
- **Datastore:** MongoDB (default profile), MySQL or PostgreSQL (Flyway: `db/migration` for MySQL, `db/migration-postgresql`).

## Money: sales in the Wallet-only ledger

Matrimony never keeps a balance. It asks for postings with an idempotency key; Wallet writes them.

| What happens | Switch off | `MATRIMONY_SALES_JOURNAL_ENABLED=true` (default in `application.properties`, owner decision) |
|---|---|---|
| A gateway subscription purchase is confirmed | nothing is posted | one `SALE`, event id `MATRIMONY:SALE:<paymentTransactionId>`, request type `MATRIMONY_SUBSCRIPTION` |
| A gateway credit-pack purchase is confirmed (packs are retired today, 410) | nothing is posted | one `SALE`, `MATRIMONY:SALE:<paymentTransactionId>`, `MATRIMONY_CREDIT_PACK` |
| An agent or staff member collects the onboarding fee offline | `OFFLINE_COLLECTION` journal, key `MATRIMONY:OFFLINE_COLLECTION:<profileId>` | one OFFLINE `SALE`, `MATRIMONY:OFFLINE_SALE:<profileId>`, `MATRIMONY_ONBOARDING_FEE`, the collector named only as collector |
| The customer paid the onboarding fee straight to the organization or team and Ops confirms it on activation | nothing is posted | one OFFLINE `SALE` under the same key `MATRIMONY:OFFLINE_SALE:<profileId>`, the confirming Ops user named only as collector |
| Ops refunds a purchase whose sale was recorded (fully or in part) | nothing | the sale is reversed in proportion: `MATRIMONY:SALE_REVERSAL:<refundId>` (see below) |
| A marriage is confirmed (franchise proposals) | success fee booked as an OFFLINE sale through the franchise ledger (unchanged, `FRANCHISE_SUCCESS_FEE_AMOUNT`) | unchanged |

- **How a sale is posted:** it is stored in `matrimony_sales` (unique event id, organization on every row) when it happens, and
  `MatrimonySalesJournalJob` posts it to Rider_FranchiseService `POST /api/v1/franchise/internal/ledger/postings` (service token,
  `FranchiseLedgerClient` on `ResilientCaller`, the event id as Idempotency-Key) with how it was paid (`GATEWAY`, or `OFFLINE` with
  the collector). The franchise service shares it by the commission plan in force and books the one Wallet `SALE` journal. A
  failure stays pending and is tried again (5 minutes, doubling up to 6 hours); a repeat books nothing twice. Before the first
  call the row is marked sent (`first_sent_at`).
- **Who operates it:** `MatrimonySaleOperatorResolver` asks UAM for the organization's model. DIRECT (or a model it does not know):
  the organization, no franchise and no agent share. FRANCHISE or HYBRID: the customer's franchise, or the organization when the
  customer is in none. UAM down: the sale waits, it is never booked under a guessed operator.
- **No agent share (owner decision):** a matrimony sale never names an agent on the posting, so the plan's AGENT line is never paid
  to an agent; the agent's only commission is the activation event (a franchise plan event, no longer a Wallet rule). The agent of record (collector of an offline fee, or the
  agent who brought in the customer) stays on the `matrimony_sales` row for reference. In a franchise plan that still has an AGENT
  line, that share is booked to the role (no person) and lands in Wallet's `SYS_UNASSIGNED_SHARES`; give matrimony franchise
  plans no AGENT line to send it to the plan's remainder party instead. The success fee is not changed.
- **One collection, one journal:** a collection recorded with the switch on never posts `OFFLINE_COLLECTION` (the Ops wallet replay
  skips it); a collection recorded with the switch off keeps its old journal for good, also when replayed after the switch is on.
  A fee an agent collected is not booked again when Ops confirms it; fees only Ops confirmed before this change are not
  back-posted (the replay covers agent collections only).
- **Refunds reverse the sale:** `OpsPaymentService.refund` hands the stored refund to `MatrimonySaleReversalService`, which
  stores one row in `matrimony_sale_reversals` (unique `event_id` `MATRIMONY:SALE_REVERSAL:<refundId>`, organization copied from
  the sale) and applies it at once, then with the job's backoff:
  - a POSTED sale: `POST /api/v1/franchise/internal/ledger/reversals` (service token, `ResilientCaller`, the reversal's event id
    as Idempotency-Key). The franchise service shares the refund over the sale's ledger entries in proportion (platform, owner,
    agent, tax) and books one Wallet `SALE_REFUND` (`sale-refund:<eventId>`). If a person already spent their share, Wallet refuses
    and the row keeps retrying, logged;
  - a sale never sent: the refund is taken off the row (`refunded_amount`; the sale is posted for the rest, or `CANCELLED` when
    refunded in full); a sale sent but not yet confirmed waits until POSTED and is then reversed;
  - a purchase with no sale row (bought before the switch) changes nothing; the refund itself is never undone by the ledger.

Settings (`app.sales-journal.*`): `MATRIMONY_SALES_JOURNAL_ENABLED` (true in `application.properties`; the Java default is false),
`MATRIMONY_SALES_JOURNAL_POLL_MS` (60000), `MATRIMONY_SALES_JOURNAL_BATCH_SIZE` (50), `MATRIMONY_SALES_JOURNAL_RETRY_BASE` (PT5M),
`MATRIMONY_SALES_JOURNAL_RETRY_MAX` (PT6H). The reversals use the same settings; there is no separate switch.

### Rollout order

1. Rider_WalletService (its `POST /internal/sales`, `POST /internal/sales/refunds`, `SYS_SALES` and `SYS_OFFLINE_SALES`).
2. Rider_FranchiseService with `FRANCHISE_SALESJOURNAL_ENABLED=true` (and its `POST /internal/ledger/reversals`), and a matrimony
   commission plan in force for every organization (for DIRECT organizations a company-run plan with no OWNER or AGENT line, or
   the posting is refused and retried).
3. matrimonial-api with `MATRIMONY_SALES_JOURNAL_ENABLED=true` (Flyway MySQL V53 / PostgreSQL V19 add the reversal table and two
   columns); it needs the UAM and franchise-service addresses (or Eureka) and `RIDER_INTERNAL_SERVICE_TOKEN`.

Run the franchise service's ledger-versus-Wallet comparison (`GET /api/v1/franchise/internal/ledger/sale-checks`) over the trial.

## Whom it calls

Rider_UAM (identity, operating model), Rider_FranchiseService (franchise codes, ledger postings), Rider_WalletService (credits,
offline collections, agent links and activations), Rider_PaymentService (gateway payments), Rider_NMS, Rider_DMS,
Rider_SearchAPI, Rider_OnboardingService, Rider_WorkflowService (franchise ledger: postings and reversals). Only Rider_WorkflowService calls back
(`POST /api/v1/internal/workflow/callback`, after a decision, not on the request path that started the workflow). The sales
posting chain is matrimony → franchise service → Wallet; neither calls matrimony. Deploy after the registry, UAM,
Rider_FranchiseService, Wallet and NMS.
