package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.application.ReconciliationService;
import com.railcab.wallet.application.SettlementReportService;
import com.railcab.wallet.application.view.ReconciliationRunView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sale request v2 and settlement on the real (embedded) Postgres (docs/FRANCHISE_PLAN.md steps 7 and 8): V18 franchise accounts,
 * V19 settlement status, settle and cancel over HTTP, the stale-settlement report, reconciliation of pending accounts, and the
 * organization required on the older credit endpoints.
 */
class SaleSettlementIntegrationTest extends AbstractWalletIntegrationTest {

    private static final String SALES = BASE + "/internal/sales";

    @Autowired
    private SettlementReportService report;
    @Autowired
    private ReconciliationService reconciliation;

    private static Map<String, Object> v2Share(String partyType, String partyId, String amount) {
        Map<String, Object> share = new HashMap<>(Map.of("partyType", partyType, "amount", amount));
        if (partyId != null) {
            share.put("partyId", partyId);
        }
        return share;
    }

    private static Map<String, Object> sale(String eventId, String gross, String source, String payer, List<Map<String, Object>> shares) {
        Map<String, Object> body = new HashMap<>(Map.of("appCode", "BESTRIDE", "requestType", "RIDE_COMPLETED", "eventId", eventId,
                "gross", gross, "source", source, "shares", shares, "eventType", "RIDE_COMPLETED"));
        if (payer != null) {
            body.put("payerUserId", payer);
        }
        return body;
    }

    private BigDecimal party(String tenant, String accountType, String ownerId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(balance), 0) FROM ledger_account WHERE tenant_id = ? AND account_type = ? "
                + "AND owner_id = ?", BigDecimal.class, tenant, accountType, ownerId);
    }

    private String settlement(String tenant, String eventId) {
        return jdbc.queryForObject("SELECT settlement_status FROM journal WHERE tenant_id = ? AND journal_type = 'SALE' "
                + "AND reference_id = ?", String.class, tenant, eventId);
    }

    @Test
    void aV2GatewaySaleWaitsForItsMoneyThenSettlesOnceIntoFranchiseAndAgentEarnings() {
        String franchise = newUser("fr");
        String agent = newUser("agent");
        String event = "ride-completed:" + newUser("r");

        JsonNode sale = ok(call("POST", SALES, inTenant(service("sale:" + event), "org-st"), sale(event, "100.00", "GATEWAY", null, List.of(
                v2Share("PLATFORM", null, "40.00"), v2Share("FRANCHISE", franchise, "45.00"), v2Share("AGENT", agent, "15.00")))));

        assertThat(sale.get("journalType").asText()).isEqualTo("SALE");
        assertThat(settlement("org-st", event)).isEqualTo("PENDING");
        assertThat(party("org-st", "FRANCHISE_EARNINGS_PENDING", franchise)).isEqualByComparingTo("45.00");
        assertThat(party("org-st", "FRANCHISE_EARNINGS", franchise)).isEqualByComparingTo("0");
        assertThat(jdbc.queryForObject("SELECT metadata->>'eventType' FROM journal WHERE reference_id = ?", String.class, event))
                .isEqualTo("RIDE_COMPLETED");

        JsonNode settled = ok(call("POST", SALES + "/" + event + "/settle", inTenant(service("sale-settle:" + event), "org-st"), null));
        JsonNode again = ok(call("POST", SALES + "/" + event + "/settle", inTenant(service(key()), "org-st"), null));

        assertThat(settled.get("journalType").asText()).isEqualTo("SALE_SETTLEMENT");
        assertThat(again.get("journalId").asText()).isEqualTo(settled.get("journalId").asText());
        assertThat(again.get("replayed").asBoolean()).isTrue();
        assertThat(settlement("org-st", event)).isEqualTo("SETTLED");
        assertThat(party("org-st", "FRANCHISE_EARNINGS", franchise)).isEqualByComparingTo("45.00");
        assertThat(party("org-st", "AGENT_EARNINGS", agent)).isEqualByComparingTo("15.00");
        assertThat(party("org-st", "FRANCHISE_EARNINGS_PENDING", franchise)).isEqualByComparingTo("0");
        assertThat(jdbc.queryForObject("SELECT owner_type FROM ledger_account WHERE tenant_id = 'org-st' "
                + "AND account_type = 'FRANCHISE_EARNINGS' AND owner_id = ?", String.class, franchise)).isEqualTo("FRANCHISE");
        assertThat(jdbc.queryForObject("SELECT settled_at IS NOT NULL FROM journal WHERE journal_type = 'SALE' AND reference_id = ?",
                Boolean.class, event)).isTrue();
        assertThat(party("other-org", "FRANCHISE_EARNINGS", franchise)).as("one account per organization").isEqualByComparingTo("0");
    }

    @Test
    void aDirectCollectionsChannelIsKeptInTheSaleJournalMetadata() {
        String driver = newUser("drv");
        String event = "ride-completed:" + newUser("u");
        Map<String, Object> body = sale(event, "100.00", "CASH", null, List.of(
                v2Share("PLATFORM", null, "20.00"), v2Share("PROVIDER", driver, "80.00")));
        body.put("channel", "UPI");

        ok(call("POST", SALES, inTenant(service("sale:" + event), "org-ch"), body));

        assertThat(jdbc.queryForObject("SELECT metadata->>'channel' FROM journal WHERE reference_id = ?", String.class, event))
                .isEqualTo("UPI");
        assertThat(jdbc.queryForObject("SELECT metadata->>'source' FROM journal WHERE reference_id = ?", String.class, event))
                .isEqualTo("CASH");

        Map<String, Object> wrong = sale("ride-completed:" + newUser("x"), "10.00", "CASH", null, List.of(
                v2Share("PROVIDER", driver, "10.00")));
        wrong.put("channel", "CHEQUE");
        error(call("POST", SALES, inTenant(service(key()), "org-ch"), wrong), 400, "VALIDATION_ERROR");
    }

    @Test
    void theOldShareShapeIsStillAcceptedAndMeansAPersonsWallet() {
        String owner = newUser("owner");
        String event = "evt-" + newUser("v1");
        Map<String, Object> v1 = new HashMap<>(Map.of("party", "OWNER", "userId", owner, "amount", "20.00"));

        ok(call("POST", SALES, inDefaultTenant(service(key())), sale(event, "50.00", "GATEWAY", null,
                List.of(Map.of("party", "PLATFORM", "amount", "30.00"), v1))));
        assertThat(party("default", "CUSTOMER_WALLET_PENDING", owner)).isEqualByComparingTo("20.00");
        ok(call("POST", SALES + "/" + event + "/settle", inDefaultTenant(service(key())), null));

        assertThat(party("default", "CUSTOMER_WALLET", owner)).isEqualByComparingTo("20.00");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM credit_lot l JOIN ledger_account a ON a.id = l.customer_account_id "
                + "WHERE a.owner_id = ? AND l.source_type = 'SALE_SHARE'", Integer.class, owner)).isEqualTo(1);
        error(call("POST", SALES, inDefaultTenant(service(key())), sale("evt-" + newUser("bad"), "10.00", "GATEWAY", null,
                List.of(v2Share("USER", owner, "10.00")))), 400, "VALIDATION_ERROR");
    }

    @Test
    void walletSalesSettleAtOnceAndAPendingSaleCanBeCancelled() {
        String rider = newUser("rider");
        String franchise = newUser("fr");
        grant(rider, "BESTRIDE", "100.00");
        String walletEvent = "w-" + newUser("w");
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale(walletEvent, "60.00", "WALLET", rider, List.of(
                v2Share("PLATFORM", null, "20.00"), v2Share("FRANCHISE", franchise, "40.00")))));
        assertThat(settlement("default", walletEvent)).isEqualTo("SETTLED");
        assertThat(party("default", "FRANCHISE_EARNINGS", franchise)).isEqualByComparingTo("40.00");

        String event = "g-" + newUser("c");
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale(event, "30.00", "GATEWAY", null, List.of(
                v2Share("PLATFORM", null, "10.00"), v2Share("FRANCHISE", franchise, "20.00")))));
        JsonNode reversal = ok(call("POST", SALES + "/" + event + "/cancel", inDefaultTenant(service(key())),
                Map.of("reason", "payment failed")));

        assertThat(reversal.get("journalType").asText()).isEqualTo("REVERSAL");
        assertThat(settlement("default", event)).isEqualTo("CANCELLED");
        assertThat(party("default", "FRANCHISE_EARNINGS_PENDING", franchise)).isEqualByComparingTo("0");
        error(call("POST", SALES + "/" + event + "/settle", inDefaultTenant(service(key())), null), 409, "SALE_NOT_PENDING");
        error(call("POST", SALES + "/" + walletEvent + "/cancel", inDefaultTenant(service(key())), Map.of("reason", "x")), 409,
                "SALE_NOT_PENDING");
        error(call("POST", SALES + "/" + event + "/cancel", inDefaultTenant(service(key())), Map.of()), 400, "VALIDATION_ERROR");
        error(call("POST", SALES + "/never-" + newUser("n") + "/settle", inDefaultTenant(service(key())), null), 404, "NOT_FOUND");
    }

    @Test
    void anotherOrganizationCanNotSettleTheSale() {
        String agent = newUser("agent");
        String event = "g-" + newUser("t");
        ok(call("POST", SALES, inTenant(service(key()), "org-s1"), sale(event, "10.00", "GATEWAY", null,
                List.of(v2Share("AGENT", agent, "10.00")))));

        error(call("POST", SALES + "/" + event + "/settle", inTenant(service(key()), "org-s2"), null), 404, "NOT_FOUND");
        assertThat(settlement("org-s1", event)).isEqualTo("PENDING");
        assertThat(call("POST", SALES + "/" + event + "/settle", service(key()), null).statusCode())
                .as("the organization is required").isEqualTo(400);
    }

    @Test
    void aSaleWaitingTooLongRaisesOneAlertADay() {
        String tenant = "org-stale-" + newUser("t");
        String event = "g-" + newUser("s");
        ok(call("POST", SALES, inTenant(service(key()), tenant), sale(event, "25.00", "GATEWAY", null,
                List.of(v2Share("AGENT", newUser("agent"), "25.00")))));
        assertThat(report.run()).noneMatch(g -> g.tenantId().equals(tenant));

        clock.advance(Duration.ofDays(4));
        try {
            assertThat(report.run()).anyMatch(g -> g.tenantId().equals(tenant) && g.count() == 1);
            report.run();

            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM wallet_alert WHERE tenant_id = ? AND alert_type = 'STALE_SETTLEMENT'",
                    Integer.class, tenant)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT app_code FROM wallet_alert WHERE tenant_id = ?", String.class, tenant)).isEqualTo("BESTRIDE");
        } finally {
            clock.advance(Duration.ofDays(-4));
        }
    }

    @Test
    void pendingAccountsReconcileThroughSettleAndCancel() {
        String franchise = newUser("fr");
        String settled = "g-" + newUser("rs");
        String cancelled = "g-" + newUser("rc");
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale(settled, "10.00", "GATEWAY", null,
                List.of(v2Share("FRANCHISE", franchise, "10.00")))));
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale(cancelled, "5.00", "GATEWAY", null,
                List.of(v2Share("FRANCHISE", franchise, "5.00")))));
        ok(call("POST", SALES + "/" + settled + "/settle", inDefaultTenant(service(key())), null));
        ok(call("POST", SALES + "/" + cancelled + "/cancel", inDefaultTenant(service(key())), Map.of("reason", "failed")));
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale("g-" + newUser("rp"), "7.00", "GATEWAY", null,
                List.of(v2Share("FRANCHISE", franchise, "7.00")))));

        ReconciliationRunView run = reconciliation.run();

        assertThat(run.mismatches()).noneMatch(m -> m.kind().equals("PENDING_SETTLEMENT"));
        assertThat(party("default", "FRANCHISE_EARNINGS_PENDING", franchise)).isEqualByComparingTo("7.00");
        assertThat(party("default", "FRANCHISE_EARNINGS", franchise)).isEqualByComparingTo("10.00");
    }

    @Test
    void theOlderCreditEndpointsNeedAnOrganization() {
        JsonNode commission = error(call("POST", BASE + "/internal/franchise-commissions", service(key()), Map.of("appCode", "MATRIMONY",
                "franchiseId", "f-1", "eventId", "e-1", "shares", List.of(Map.of("userId", "u-1", "party", "OWNER", "amount", "1.00")))),
                400, "TENANT_REQUIRED");
        assertThat(commission.get("message").asText()).contains("X-Tenant-Id");
        error(call("POST", BASE + "/internal/ride-settlements", service(key()), Map.of("payerUserId", "a", "payeeUserId", "b",
                "appCode", "BESTRIDE", "amount", "1.00", "platformFee", "0.10", "referenceType", "RIDE", "referenceId", "r-1")),
                400, "TENANT_REQUIRED");
        error(call("POST", BASE + "/internal/ride-settlements", inTenant(service(key()), "bad tenant!"), Map.of()), 400, "VALIDATION_ERROR");
    }
}
