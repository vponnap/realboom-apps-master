package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * One SALE journal per sale on the real (embedded) Postgres (docs/OPERATING_MODEL_DESIGN.md, section 6): every party's share in one
 * balanced journal through the app's sales account, the three payment sources, a person's share as spendable credits, a role's
 * share kept unassigned, booked once per event, organizations apart.
 */
class SaleIntegrationTest extends AbstractWalletIntegrationTest {

    private static final String SALES = BASE + "/internal/sales";

    private static Map<String, String> share(String party, String userId, String amount) {
        Map<String, String> share = new HashMap<>(Map.of("party", party, "amount", amount));
        if (userId != null) {
            share.put("userId", userId);
        }
        return share;
    }

    private static Map<String, Object> sale(String app, String type, String eventId, String gross, String source, String payer,
                                            List<Map<String, String>> shares) {
        Map<String, Object> body = new HashMap<>(Map.of("appCode", app, "requestType", type, "eventId", eventId, "gross", gross,
                "source", source, "shares", shares));
        if (payer != null) {
            body.put("payerUserId", payer);
        }
        return body;
    }

    private BigDecimal system(String tenant, String accountType, String app) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(balance), 0) FROM ledger_account WHERE tenant_id = ? AND account_type = ? "
                + "AND app_code = ?", BigDecimal.class, tenant, accountType, app);
    }

    private BigDecimal party(String tenant, String accountType, String userId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(balance), 0) FROM ledger_account WHERE tenant_id = ? AND account_type = ? "
                + "AND owner_id = ?", BigDecimal.class, tenant, accountType, userId);
    }

    private int salesEntries(String eventId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entry e JOIN ledger_account a ON a.id = e.account_id "
                + "WHERE a.account_type = 'SYS_SALES' AND e.journal_id = (SELECT id FROM journal WHERE reference_id = ? AND journal_type = 'SALE')",
                Integer.class, eventId);
    }

    private int unbalanced(String eventId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT journal_id FROM ledger_entry WHERE journal_id IN "
                + "(SELECT id FROM journal WHERE reference_id = ? AND journal_type = 'SALE') GROUP BY journal_id "
                + "HAVING SUM(CASE WHEN direction = 'DEBIT' THEN amount ELSE -amount END) <> 0) t", Integer.class, eventId);
    }

    @Test
    void aGatewaySaleSharesEveryPartyInOneJournalThroughTheSalesAccount() {
        String owner = newUser("owner");
        String event = "MARRIAGE_CONFIRMED:" + newUser("p");
        BigDecimal revenueBefore = system("default", "SYS_APP_REVENUE", "MATRIMONY");
        BigDecimal taxBefore = system("default", "SYS_TAX_PAYABLE", "MATRIMONY");
        BigDecimal unassignedBefore = system("default", "SYS_UNASSIGNED_SHARES", "MATRIMONY");

        JsonNode journal = ok(call("POST", SALES, inDefaultTenant(service("sale:" + event)), sale("MATRIMONY", "MARRIAGE_CONFIRMED", event,
                "1000.00", "GATEWAY", null, List.of(share("PLATFORM", null, "400.00"), share("OWNER", owner, "300.00"),
                        share("AGENT", null, "120.00"), share("TAX", null, "180.00")))));
        // a gateway sale waits for its money (docs/FRANCHISE_PLAN.md D7): Payment settles it on capture
        ok(call("POST", SALES + "/" + event + "/settle", inDefaultTenant(service("sale-settle:" + event)), null));

        assertThat(journal.get("journalType").asText()).isEqualTo("SALE");
        assertThat(system("default", "SYS_APP_REVENUE", "MATRIMONY").subtract(revenueBefore)).isEqualByComparingTo("400.00");
        assertThat(system("default", "SYS_TAX_PAYABLE", "MATRIMONY").subtract(taxBefore)).isEqualByComparingTo("180.00");
        assertThat(system("default", "SYS_UNASSIGNED_SHARES", "MATRIMONY").subtract(unassignedBefore)).isEqualByComparingTo("120.00");
        assertThat(wallet(owner).get("balance").path("value").asText()).as("the owner's share is spendable").isEqualTo("300.00");
        assertThat(system("default", "SYS_SALES", "MATRIMONY")).as("sales pass through").isEqualByComparingTo("0");
        assertThat(salesEntries(event)).as("in and out of the sales account").isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT reference_type FROM journal WHERE reference_id = ? AND journal_type = 'SALE'", String.class, event))
                .isEqualTo("MARRIAGE_CONFIRMED");
        assertThat(unbalanced(event)).isZero();
    }

    @Test
    void aWalletSalePaysFromThePayerAndTheProviderGetsEarnings() {
        String rider = newUser("rider");
        String driver = newUser("drv");
        grant(rider, "BESTRIDE", "300.00");
        String event = "ride-completed:" + newUser("r");

        ok(call("POST", SALES, inDefaultTenant(service(key())), sale("BESTRIDE", "RIDE_COMPLETED", event, "200.00", "WALLET", rider,
                List.of(share("PLATFORM", null, "20.00"), share("PROVIDER", driver, "170.00"), share("MEMBER_CASHBACK", rider, "10.00")))));

        assertThat(wallet(rider).get("balance").path("value").asText()).as("300 - 200 paid + 10 cashback").isEqualTo("110.00");
        assertThat(party("default", "DRIVER_EARNINGS", driver)).isEqualByComparingTo("170.00");
        assertThat(wallet(driver).get("balance").path("value").asText()).as("not spendable").isEqualTo("0.00");

        String broke = newUser("broke");
        error(call("POST", SALES, inDefaultTenant(service(key())), sale("BESTRIDE", "RIDE_COMPLETED", "ride-completed:" + newUser("x"),
                "50.00", "WALLET", broke, List.of(share("PLATFORM", null, "5.00"), share("PROVIDER", driver, "45.00")))),
                409, "INSUFFICIENT_BALANCE");
    }

    @Test
    void aCashSaleLeavesTheProvidersShareWithThemAndTheRestBecomesDues() {
        String driver = newUser("drv");
        String event = "ride-completed:" + newUser("c");

        ok(call("POST", SALES, inDefaultTenant(service(key())), sale("BESTRIDE", "RIDE_COMPLETED", event, "100.00", "CASH", null,
                List.of(share("PLATFORM", null, "10.00"), share("CUSTOMER_POOL", null, "5.00"), share("PROVIDER", driver, "85.00")))));

        assertThat(party("default", "DRIVER_DUES", driver)).isEqualByComparingTo("15.00");
        assertThat(party("default", "DRIVER_EARNINGS", driver)).isEqualByComparingTo("0");
        assertThat(unbalanced(event)).isZero();
    }

    @Test
    void aSaleIsBookedOnceAndBadSalesAreRefused() {
        String event = "evt-" + newUser("e");
        List<Map<String, String>> shares = List.of(share("PLATFORM", null, "60.00"), share("TAX", null, "40.00"));
        JsonNode first = ok(call("POST", SALES, inDefaultTenant(service("sale:" + event)),
                sale("MATRIMONY", "DRIVER_SUBSCRIPTION", event, "100.00", "GATEWAY", null, shares)));
        JsonNode again = ok(call("POST", SALES, inDefaultTenant(service("sale:" + event)),
                sale("MATRIMONY", "DRIVER_SUBSCRIPTION", event, "100.00", "GATEWAY", null, shares)));
        assertThat(again.get("journalId").asText()).isEqualTo(first.get("journalId").asText());
        error(call("POST", SALES, inDefaultTenant(service(key())), sale("MATRIMONY", "DRIVER_SUBSCRIPTION", event, "100.00", "GATEWAY",
                null, shares)), 409, "IDEMPOTENCY_CONFLICT");

        assertThat(call("POST", SALES, inDefaultTenant(service(key())), sale("MATRIMONY", "X", "e-1", "100.00", "GATEWAY", null,
                List.of(share("PLATFORM", null, "99.00")))).statusCode()).as("shares must add up").isEqualTo(400);
        assertThat(call("POST", SALES, inDefaultTenant(service(key())), sale("MATRIMONY", "X", "e-2", "10.00", "WALLET", null,
                List.of(share("PLATFORM", null, "10.00")))).statusCode()).as("a wallet sale needs a payer").isEqualTo(400);
        assertThat(call("POST", SALES, inDefaultTenant(service(key())), sale("MATRIMONY", "X", "e-3", "10.00", "CASH", null,
                List.of(share("PLATFORM", null, "10.00")))).statusCode()).as("a cash sale names its provider").isEqualTo(400);
        assertThat(call("POST", SALES, service(key()), sale("MATRIMONY", "X", "e-4", "10.00", "GATEWAY", null,
                List.of(share("PLATFORM", null, "10.00")))).statusCode()).as("an organization is required").isEqualTo(400);
    }

    @Test
    void anotherOrganizationsSaleStaysItsOwn() {
        String owner = newUser("owner");
        String event = "evt-" + newUser("o");
        ok(call("POST", SALES, inTenant(service(key()), "org-b"), sale("MATRIMONY", "MARRIAGE_CONFIRMED", event, "50.00", "GATEWAY", null,
                List.of(share("PLATFORM", null, "30.00"), share("OWNER", owner, "20.00")))));
        ok(call("POST", SALES + "/" + event + "/settle", inTenant(service(key()), "org-b"), null));

        assertThat(party("org-b", "CUSTOMER_WALLET", owner)).isEqualByComparingTo("20.00");
        assertThat(party("default", "CUSTOMER_WALLET", owner)).isEqualByComparingTo("0");
    }

    @Test
    void aSuccessFeeCollectedInCashByTheAgentIsBookedFromTheOfflineSalesAccount() {
        String agent = newUser("agent");
        String owner = newUser("owner");
        String event = "MARRIAGE_CONFIRMED:" + newUser("p");
        BigDecimal offlineBefore = system("default", "SYS_OFFLINE_SALES", "MATRIMONY");

        ok(call("POST", SALES, inDefaultTenant(service(key())), sale("MATRIMONY", "MARRIAGE_CONFIRMED", event, "5000.00", "OFFLINE", agent,
                List.of(share("PLATFORM", null, "2000.00"), share("OWNER", owner, "1500.00"), share("AGENT", agent, "737.29"),
                        share("TAX", null, "762.71")))));

        assertThat(system("default", "SYS_OFFLINE_SALES", "MATRIMONY").subtract(offlineBefore))
                .as("cash the agent holds for the organization").isEqualByComparingTo("5000.00");
        assertThat(party("default", "CUSTOMER_WALLET", agent)).as("the agent's own share").isEqualByComparingTo("737.29");
        assertThat(party("default", "CUSTOMER_WALLET", owner)).isEqualByComparingTo("1500.00");
        assertThat(jdbc.queryForObject("SELECT metadata::text FROM journal WHERE reference_id = ?", String.class, event)).contains(agent);
        assertThat(unbalanced(event)).isZero();

        assertThat(call("POST", SALES, inDefaultTenant(service(key())), sale("MATRIMONY", "X", "e-off", "10.00", "OFFLINE", null,
                List.of(share("PLATFORM", null, "10.00")))).statusCode()).as("an offline sale names who collected it").isEqualTo(400);
    }

    @Test
    void anAgentHandsOverTheOfflineSalesCashNeverMoreThanIsHeld() {
        String agent = newUser("agent");
        String event = "MARRIAGE_CONFIRMED:" + newUser("h");
        BigDecimal heldBefore = system("org-h", "SYS_OFFLINE_SALES", "MATRIMONY");
        ok(call("POST", SALES, inTenant(service(key()), "org-h"), sale("MATRIMONY", "MARRIAGE_CONFIRMED", event, "300.00", "OFFLINE", agent,
                List.of(share("PLATFORM", null, "300.00")))));
        String handovers = SALES + "/offline-handovers";

        ok(call("POST", handovers, inTenant(service("handover:r1"), "org-h"),
                Map.of("collectorUserId", agent, "appCode", "MATRIMONY", "amount", 200.00, "reference", "receipt-r1")));
        error(call("POST", handovers, inTenant(service(key()), "org-h"),
                Map.of("collectorUserId", agent, "appCode", "MATRIMONY", "amount", heldBefore.add(new BigDecimal("100.01")), "reference", "receipt-r2")),
                409, "INSUFFICIENT_BALANCE");

        assertThat(system("org-h", "SYS_OFFLINE_SALES", "MATRIMONY").subtract(heldBefore)).isEqualByComparingTo("100.00");
        assertThat(system("org-h", "SYS_CASH_RECEIVED", "MATRIMONY")).isEqualByComparingTo("200.00");
    }

    @Test
    void anAgentCanHandOverOnlyTheCashTheyCollectedThemselves() {
        String first = newUser("agent");
        String second = newUser("agent");
        ok(call("POST", SALES, inTenant(service(key()), "org-pa"), sale("MATRIMONY", "MARRIAGE_CONFIRMED", "MARRIAGE_CONFIRMED:" + newUser("pa"),
                "300.00", "OFFLINE", first, List.of(share("PLATFORM", null, "300.00")))));
        ok(call("POST", SALES, inTenant(service(key()), "org-pa"), sale("MATRIMONY", "MARRIAGE_CONFIRMED", "MARRIAGE_CONFIRMED:" + newUser("pa"),
                "100.00", "OFFLINE", second, List.of(share("PLATFORM", null, "100.00")))));
        String handovers = SALES + "/offline-handovers";

        // The application holds 400, but the second agent collected only 100 of it.
        error(call("POST", handovers, inTenant(service(key()), "org-pa"),
                Map.of("collectorUserId", second, "appCode", "MATRIMONY", "amount", 200.00, "reference", "receipt-" + newUser("r"))),
                409, "INSUFFICIENT_BALANCE");
        ok(call("POST", handovers, inTenant(service(key()), "org-pa"),
                Map.of("collectorUserId", second, "appCode", "MATRIMONY", "amount", 100.00, "reference", "receipt-" + newUser("r"))));
        error(call("POST", handovers, inTenant(service(key()), "org-pa"),
                Map.of("collectorUserId", second, "appCode", "MATRIMONY", "amount", 0.01, "reference", "receipt-" + newUser("r"))),
                409, "INSUFFICIENT_BALANCE");
        ok(call("POST", handovers, inTenant(service(key()), "org-pa"),
                Map.of("collectorUserId", first, "appCode", "MATRIMONY", "amount", 250.00, "reference", "receipt-" + newUser("r"))));
    }

    @Test
    void staffSeeTheCashEachAgentStillHoldsInTheirOwnOrganizationOnly() {
        String holder = newUser("agent");
        String settled = newUser("agent");
        String elsewhere = newUser("agent");
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale("MATRIMONY", "MARRIAGE_CONFIRMED", "MARRIAGE_CONFIRMED:" + newUser("ho"),
                "500.00", "OFFLINE", holder, List.of(share("PLATFORM", null, "500.00")))));
        ok(call("POST", SALES + "/offline-handovers", inDefaultTenant(service(key())),
                Map.of("collectorUserId", holder, "appCode", "MATRIMONY", "amount", 125.50, "reference", "receipt-" + newUser("r"))));
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale("MATRIMONY", "MARRIAGE_CONFIRMED", "MARRIAGE_CONFIRMED:" + newUser("ho"),
                "80.00", "OFFLINE", settled, List.of(share("PLATFORM", null, "80.00")))));
        ok(call("POST", SALES + "/offline-handovers", inDefaultTenant(service(key())),
                Map.of("collectorUserId", settled, "appCode", "MATRIMONY", "amount", 80.00, "reference", "receipt-" + newUser("r"))));
        ok(call("POST", SALES, inTenant(service(key()), "org-other-h"), sale("MATRIMONY", "MARRIAGE_CONFIRMED", "MARRIAGE_CONFIRMED:" + newUser("ho"),
                "70.00", "OFFLINE", elsewhere, List.of(share("PLATFORM", null, "70.00")))));
        String path = BASE + "/admin/sales/offline-holdings?appCode=matrimony&size=100";

        JsonNode held = ok(call("GET", path, bearer(adminToken()), null));
        JsonNode all = ok(call("GET", path + "&heldOnly=false", bearer(adminToken()), null));

        JsonNode mine = find(held.get("content"), holder);
        assertThat(mine).as("the agent who still holds cash is listed").isNotNull();
        assertThat(mine.get("collected").path("value").decimalValue()).isEqualByComparingTo("500.00");
        assertThat(mine.get("handedOver").path("value").decimalValue()).isEqualByComparingTo("125.50");
        assertThat(mine.get("held").path("value").decimalValue()).isEqualByComparingTo("374.50");
        assertThat(mine.get("appCode").asText()).isEqualTo("MATRIMONY");
        assertThat(find(held.get("content"), settled)).as("an agent who handed everything over is left out by default").isNull();
        assertThat(find(all.get("content"), settled).get("held").path("value").decimalValue()).isEqualByComparingTo("0");
        assertThat(find(all.get("content"), elsewhere)).as("another organization's agent is never shown").isNull();
        assertThat(call("GET", path, service(), null).statusCode()).as("the staff list is not for services").isIn(401, 403);
    }

    private static JsonNode find(JsonNode rows, String collector) {
        for (JsonNode row : rows) {
            if (collector.equals(row.get("collectorUserId").asText())) {
                return row;
            }
        }
        return null;
    }

    @Test
    void aStaffMemberRecordsTheHandoverWithTheirOwnToken() {
        String agent = newUser("agent");
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale("MATRIMONY", "MARRIAGE_CONFIRMED", "MARRIAGE_CONFIRMED:" + newUser("s"),
                "120.00", "OFFLINE", agent, List.of(share("PLATFORM", null, "120.00")))));
        BigDecimal receivedBefore = system("default", "SYS_CASH_RECEIVED", "MATRIMONY");

        JsonNode journal = ok(call("POST", BASE + "/admin/sales/offline-handovers", bearer(adminToken(), key()),
                Map.of("collectorUserId", agent, "appCode", "MATRIMONY", "amount", 120.00, "reference", "receipt-" + newUser("r"))));

        assertThat(journal.get("journalType").asText()).isEqualTo("OFFLINE_SALE_HANDOVER");
        assertThat(system("default", "SYS_CASH_RECEIVED", "MATRIMONY").subtract(receivedBefore)).isEqualByComparingTo("120.00");
        assertThat(call("POST", BASE + "/admin/sales/offline-handovers", service(key()),
                Map.of("collectorUserId", agent, "appCode", "MATRIMONY", "amount", 1.00, "reference", "r-x")).statusCode())
                .as("the staff endpoint is not for services").isIn(401, 403);
    }

    @Test
    void bookedSalesAreReadBackWithTheirSharesForTheLedgerComparison() {
        String owner = newUser("owner");
        String driver = newUser("drv");
        String matrimony = "MARRIAGE_CONFIRMED:" + newUser("l");
        String cashRide = "ride-completed:" + newUser("c");
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale("MATRIMONY", "MARRIAGE_CONFIRMED", matrimony, "500.00", "GATEWAY", null,
                List.of(share("PLATFORM", null, "300.00"), share("OWNER", owner, "200.00")))));
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale("BESTRIDE", "RIDE_COMPLETED", cashRide, "100.00", "CASH", null,
                List.of(share("PLATFORM", null, "10.00"), share("PROVIDER", driver, "90.00")))));

        JsonNode found = ok(call("POST", SALES + "/lookups", inDefaultTenant(service()),
                Map.of("eventIds", List.of(matrimony, cashRide, "never-booked"))));

        assertThat(found).hasSize(2);
        JsonNode cash = found.get(0).get("eventId").asText().equals(cashRide) ? found.get(0) : found.get(1);
        assertThat(cash.get("gross").decimalValue()).as("the cash sale's whole gross").isEqualByComparingTo("100.00");
        assertThat(cash.get("requestType").asText()).isEqualTo("RIDE_COMPLETED");
        assertThat(cash.get("status").asText()).isEqualTo("POSTED");
        assertThat(cash.get("shares")).hasSize(2);
        assertThat(ok(call("POST", SALES + "/lookups", inTenant(service(), "org-b"), Map.of("eventIds", List.of(matrimony))))).isEmpty();
        assertThat(call("POST", SALES + "/lookups", inDefaultTenant(service()), Map.of("eventIds", List.of())).statusCode()).isEqualTo(400);
    }

    @Test
    void salesPostedInAWindowAreListedForTheNightlyReconciliation() {
        String driver = newUser("drv");
        String ride = "ride-completed:" + newUser("w");
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale("BESTRIDE", "RIDE_COMPLETED", ride, "80.00", "CASH", null,
                List.of(share("PLATFORM", null, "8.00"), share("PROVIDER", driver, "72.00")))));
        java.time.Instant posted = jdbc.queryForObject("SELECT posted_at FROM journal WHERE journal_type = 'SALE' AND reference_id = ?",
                java.sql.Timestamp.class, ride).toInstant();
        String window = "?from=" + posted.minusSeconds(1) + "&to=" + posted.plusSeconds(1) + "&size=500";

        JsonNode listed = ok(call("GET", SALES + "/lookups" + window, inDefaultTenant(service()), null));

        JsonNode mine = null;
        for (JsonNode sale : listed) {
            if (sale.get("eventId").asText().equals(ride)) {
                mine = sale;
            }
        }
        assertThat(mine).as("the sale posted in the window").isNotNull();
        assertThat(mine.get("gross").decimalValue()).isEqualByComparingTo("80.00");
        assertThat(mine.get("shares")).hasSize(2);
        assertThat(ok(call("GET", SALES + "/lookups" + window, inTenant(service(), "org-b"), null)))
                .as("another organization's sales are not listed").noneMatch(sale -> sale.get("eventId").asText().equals(ride));
        assertThat(call("GET", SALES + "/lookups?from=" + posted + "&to=" + posted.plusSeconds(3 * 86_400), inDefaultTenant(service()), null)
                .statusCode()).as("a window over two days").isEqualTo(400);
    }
}
