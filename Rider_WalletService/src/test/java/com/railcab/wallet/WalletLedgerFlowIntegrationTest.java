package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.application.HoldExpiryService;
import com.railcab.wallet.application.ReconciliationService;
import com.railcab.wallet.application.view.ReconciliationRunView;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;

import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** End-to-end ledger behaviour over HTTP on a real (embedded) PostgreSQL. */
class WalletLedgerFlowIntegrationTest extends AbstractWalletIntegrationTest {

    @Autowired
    private ReconciliationService reconciliation;
    @Autowired
    private HoldExpiryService holdExpiry;

    private static JsonNode perApp(JsonNode wallet, String appCode) {
        return StreamSupport.stream(wallet.get("perApp").spliterator(), false)
                .filter(n -> n.get("appCode").asText().equals(appCode)).findFirst()
                .orElseThrow(() -> new AssertionError("no per-app row for " + appCode + " in " + wallet));
    }

    private static JsonNode line(JsonNode detail, String accountType, String direction) {
        return StreamSupport.stream(detail.get("entries").spliterator(), false)
                .filter(n -> n.get("accountType").asText().equals(accountType)
                        && n.get("direction").asText().equals(direction)).findFirst()
                .orElseThrow(() -> new AssertionError("no " + direction + " " + accountType + " line in " + detail));
    }

    @Test
    void agentLoadThenConsumeInAnotherAppTracksTheSourceLot() {
        String agent = newUser("agent");
        String customer = newUser("cust");

        JsonNode topUp = topUp(agent, "20000");
        assertThat(topUp.get("journalType").asText()).isEqualTo("AGENT_FLOAT_TOPUP");
        assertThat(topUp.get("totalAmount").path("value").asText()).isEqualTo("20000.00");

        JsonNode loadJournal = ok(load(agent, customer, "10000"));
        assertThat(loadJournal.get("journalType").asText()).isEqualTo("AGENT_LOAD");
        assertThat(loadJournal.get("subjectUserId").asText()).isEqualTo(customer);
        assertThat(loadJournal.get("initiatedByUserId").asText()).isEqualTo(agent);
        assertThat(loadJournal.get("replayed").asBoolean()).isFalse();

        JsonNode loadDetail = journal(loadJournal.get("journalId").asText());
        assertThat(loadDetail.get("lots")).hasSize(1);
        assertThat(loadDetail.get("lots").get(0).get("sourceAppCode").asText()).isEqualTo("MATRIMONY");
        assertThat(loadDetail.get("lots").get(0).get("sourceAgentId").asText()).isEqualTo(agent);
        assertThat(loadDetail.get("lots").get(0).get("remainingAmount").path("value").asText()).isEqualTo("10000.00");

        // the wallet holds no commission logic, so an agent load no longer links the customer to the agent
        JsonNode link = ok(call("GET", BASE + "/admin/users/" + customer + "/wallet", bearer(adminToken()), null))
                .get("agentLink");
        assertThat(link == null || link.isNull()).as("agentLink %s", link).isTrue();

        JsonNode wallet = wallet(customer);
        assertThat(wallet.get("balance").path("value").asText()).isEqualTo("10000.00");
        assertThat(perApp(wallet, "MATRIMONY").get("totalCredit").path("value").asText()).isEqualTo("10000.00");
        assertThat(perApp(wallet, "MATRIMONY").get("totalDebit").path("value").asText()).isEqualTo("0.00");

        JsonNode agentMe = ok(call("GET", BASE + "/agent/me", bearer(agentToken(agent)), null));
        assertThat(agentMe.get("floatBalance").path("value").asText()).isEqualTo("10000.00");

        JsonNode consume = ok(consume(customer, "500", key()));
        assertThat(consume.get("journalType").asText()).isEqualTo("CONSUME");
        JsonNode detail = journal(consume.get("journalId").asText());
        assertThat(detail.get("allocations")).hasSize(1);
        JsonNode allocation = detail.get("allocations").get(0);
        assertThat(allocation.get("lotId").asText()).isEqualTo(loadDetail.get("lots").get(0).get("lotId").asText());
        assertThat(allocation.get("sourceAppCode").asText()).isEqualTo("MATRIMONY");
        assertThat(allocation.get("sourceAgentId").asText()).isEqualTo(agent);
        assertThat(allocation.get("consumingAppCode").asText()).isEqualTo("BESTRIDE");
        assertThat(allocation.get("amount").path("value").asText()).isEqualTo("500.00");
        JsonNode revenue = line(detail, "SYS_APP_REVENUE", "CREDIT");
        assertThat(revenue.get("amount").path("value").asText()).isEqualTo("500.00");
        assertThat(revenue.get("appCode").asText()).isEqualTo("BESTRIDE");
        assertThat(revenue.get("accountNo").asText()).contains("BESTRIDE");

        JsonNode after = wallet(customer);
        assertThat(after.get("balance").path("value").asText()).isEqualTo("9500.00");
        assertThat(perApp(after, "BESTRIDE").get("totalDebit").path("value").asText()).isEqualTo("500.00");

        JsonNode transactions = ok(call("GET", BASE + "/me/transactions", bearer(customerToken(customer)), null));
        assertThat(transactions.get("totalElements").asInt()).isEqualTo(2);
        ok(call("GET", BASE + "/me/transactions/" + consume.get("journalId").asText(),
                bearer(customerToken(customer)), null));
        error(call("GET", BASE + "/me/transactions/" + consume.get("journalId").asText(),
                bearer(customerToken(newUser("stranger"))), null), 404, "NOT_FOUND");
    }

    @Test
    void sameKeyWithADifferentBodyConflicts() {
        String customer = newUser("cust");
        grant(customer, "MATRIMONY", "100");
        String key = key();
        JsonNode first = ok(consume(customer, "10", key));
        JsonNode replay = ok(consume(customer, "10.00", key));
        assertThat(replay.get("replayed").asBoolean()).isTrue();
        assertThat(replay.get("journalId").asText()).isEqualTo(first.get("journalId").asText());
        error(consume(customer, "11", key), 409, "IDEMPOTENCY_CONFLICT");
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("90.00");
    }

    @Test
    void holdCaptureReturnsTheRestAndAClosedHoldCanNotBeCapturedAgain() {
        String customer = newUser("cust");
        grant(customer, "MATRIMONY", "1000");

        JsonNode hold = ok(call("POST", BASE + "/internal/holds", service(key()), Map.of("userId", customer,
                "appCode", "BESTRIDE", "amount", "300", "referenceType", "RIDE", "referenceId", "ride-h")));
        assertThat(hold.get("status").asText()).isEqualTo("OPEN");
        assertThat(hold.get("amount").path("value").asText()).isEqualTo("300.00");
        JsonNode during = wallet(customer);
        assertThat(during.get("balance").path("value").asText()).isEqualTo("700.00");
        assertThat(during.get("held").path("value").asText()).isEqualTo("300.00");

        String holdId = hold.get("holdId").asText();
        JsonNode captured = ok(call("POST", BASE + "/internal/holds/" + holdId + "/capture", service(key()),
                Map.of("amount", "200")));
        assertThat(captured.get("status").asText()).isEqualTo("CAPTURED");
        assertThat(captured.get("capturedAmount").path("value").asText()).isEqualTo("200.00");
        JsonNode after = wallet(customer);
        assertThat(after.get("balance").path("value").asText()).as("100 of the 300 went back").isEqualTo("800.00");
        assertThat(after.get("held").path("value").asText()).isEqualTo("0.00");

        JsonNode captureDetail = journal(captured.get("closeJournalId").asText());
        assertThat(line(captureDetail, "SYS_APP_REVENUE", "CREDIT").get("amount").path("value").asText()).isEqualTo("200.00");
        assertThat(line(captureDetail, "CUSTOMER_WALLET", "CREDIT").get("amount").path("value").asText()).isEqualTo("100.00");

        error(call("POST", BASE + "/internal/holds/" + holdId + "/capture", service(key()), Map.of("amount", "50")),
                409, "HOLD_NOT_OPEN");
        error(call("POST", BASE + "/internal/holds/" + holdId + "/release", service(key()), null), 409,
                "HOLD_NOT_OPEN");
        error(call("POST", BASE + "/internal/holds/" + java.util.UUID.randomUUID() + "/release", service(key()),
                null), 404, "NOT_FOUND");
    }

    @Test
    void captureAboveTheHeldAmountIsRefused() {
        String customer = newUser("cust");
        grant(customer, "MATRIMONY", "100");
        JsonNode hold = ok(call("POST", BASE + "/internal/holds", service(key()), Map.of("userId", customer,
                "appCode", "BESTRIDE", "amount", "40", "referenceType", "RIDE", "referenceId", "r")));
        error(call("POST", BASE + "/internal/holds/" + hold.get("holdId").asText() + "/capture", service(key()),
                Map.of("amount", "40.01")), 400, "VALIDATION_ERROR");
        JsonNode released = ok(call("POST", BASE + "/internal/holds/" + hold.get("holdId").asText() + "/release",
                service(key()), null));
        assertThat(released.get("status").asText()).isEqualTo("RELEASED");
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("100.00");
    }

    @Test
    void expiredHoldsAreReleasedByTheExpiryJob() {
        String customer = newUser("cust");
        grant(customer, "MATRIMONY", "100");
        ok(call("POST", BASE + "/internal/holds", service(key()), Map.of("userId", customer, "appCode", "BESTRIDE",
                "amount", "60", "referenceType", "RIDE", "referenceId", "r", "ttlSeconds", 60)));
        assertThat(holdExpiry.releaseExpired()).isZero();
        clock.advance(Duration.ofSeconds(61));
        assertThat(holdExpiry.releaseExpired()).isGreaterThanOrEqualTo(1);
        JsonNode wallet = wallet(customer);
        assertThat(wallet.get("balance").path("value").asText()).isEqualTo("100.00");
        assertThat(wallet.get("held").path("value").asText()).isEqualTo("0.00");
    }

    @Test
    void refundIsCappedAtTheConsumedAmount() {
        String customer = newUser("cust");
        grant(customer, "MATRIMONY", "500");
        String consumeId = ok(consume(customer, "100", key())).get("journalId").asText();

        error(refund(consumeId, "100.01"), 409, "LIMIT_EXCEEDED");
        JsonNode refund = ok(refund(consumeId, "60"));
        assertThat(refund.get("journalType").asText()).isEqualTo("REFUND");
        error(refund(consumeId, "40.01"), 409, "LIMIT_EXCEEDED");
        ok(refund(consumeId, "40"));
        error(refund(consumeId, "0.01"), 409, "LIMIT_EXCEEDED");
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("500.00");
        // only consumptions can be refunded
        String grantId = grant(customer, "MATRIMONY", "1").get("journalId").asText();
        error(refund(grantId, "1"), 400, "VALIDATION_ERROR");
    }

    private HttpResponse<String> refund(String journalId, String amount) {
        return call("POST", BASE + "/internal/refunds", service(key()),
                Map.of("originalJournalId", journalId, "amount", amount, "reason", "test"));
    }

    @Test
    void reversalRestoresBalancesAndLotsAndCanNotBeRepeated() {
        String customer = newUser("cust");
        JsonNode grant = grant(customer, "MATRIMONY", "1000");
        String consumeId = ok(consume(customer, "250", key())).get("journalId").asText();
        String grantLot = journal(grant.get("journalId").asText()).get("lots").get(0).get("lotId").asText();

        JsonNode reversal = ok(reverse(consumeId));
        assertThat(reversal.get("journalType").asText()).isEqualTo("REVERSAL");
        assertThat(reversal.get("reversalOfJournalId").asText()).isEqualTo(consumeId);
        assertThat(reversal.get("totalAmount").path("value").asText()).isEqualTo("250.00");

        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("1000.00");
        JsonNode grantDetail = journal(grant.get("journalId").asText());
        assertThat(grantDetail.get("lots").get(0).get("lotId").asText()).isEqualTo(grantLot);
        assertThat(grantDetail.get("lots").get(0).get("remainingAmount").path("value").asText()).isEqualTo("1000.00");
        JsonNode consumeDetail = journal(consumeId);
        assertThat(consumeDetail.get("status").asText()).isEqualTo("REVERSED");
        assertThat(consumeDetail.get("allocations")).as("released allocations are no longer listed").isEmpty();

        error(reverse(consumeId), 400, "VALIDATION_ERROR");
        error(reverse(reversal.get("journalId").asText()), 400, "VALIDATION_ERROR");

        // a grant whose credits were spent can not be reversed; an unspent one can
        ok(consume(customer, "1", key()));
        error(reverse(grant.get("journalId").asText()), 409, "INSUFFICIENT_BALANCE");
        JsonNode other = grant(customer, "FOOD", "5");
        ok(reverse(other.get("journalId").asText()));
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("999.00");
    }

    private HttpResponse<String> reverse(String journalId) {
        return call("POST", BASE + "/admin/journals/" + journalId + "/reverse", bearer(adminToken(), key()),
                Map.of("reason", "test reversal"));
    }

    /** The wallet holds no commission logic: an agent-loaded customer's spending earns the agent nothing here. */
    @Test
    void consumeOfAnAgentLoadedCustomerPostsNoCommissionAndTheRuleEndpointsAreGone() {
        String agent = newUser("agent");
        String customer = newUser("cust");
        topUp(agent, "5000");
        ok(load(agent, customer, "1000"));

        String consume = ok(consume(customer, "401", key())).get("journalId").asText();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM journal WHERE journal_type = 'AGENT_COMMISSION' "
                + "AND (related_journal_id = ?::uuid OR subject_user_id = ?)", Integer.class, consume, agent)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM agent_customer_link WHERE customer_user_id = ?", Integer.class, customer))
                .as("an agent load no longer links the customer").isZero();
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("599.00");
        assertThat(call("GET", BASE + "/admin/commission-rules", bearer(adminToken()), null).statusCode())
                .isIn(404, 405);
    }

    @Test
    void agentLoadIsLimitedByFloatPlusCreditLimit() {
        String agent = newUser("agent");
        String customer = newUser("cust");
        topUp(agent, "1000");

        error(load(agent, customer, "1000.01"), 409, "INSUFFICIENT_BALANCE");
        JsonNode limit = ok(call("PUT", BASE + "/admin/agents/" + agent + "/credit-limit", bearer(adminToken()),
                Map.of("creditLimit", "500.00", "reason", "trusted agent")));
        assertThat(limit.get("creditLimit").path("value").asText()).isEqualTo("500.00");

        ok(load(agent, customer, "1500"));
        JsonNode agentMe = ok(call("GET", BASE + "/agent/me", bearer(agentToken(agent)), null));
        assertThat(agentMe.get("floatBalance").path("value").asText()).isEqualTo("-500.00");
        assertThat(agentMe.get("available").path("value").asText()).isEqualTo("0.00");
        error(load(agent, customer, "0.01"), 409, "INSUFFICIENT_BALANCE");
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("1500.00");
    }

    @Test
    void agentMayOnlyLoadAppsInTheirTokenAndNeverThemselves() {
        String agent = newUser("agent");
        topUp(agent, "100");
        HttpResponse<String> noApp = call("POST", BASE + "/agent/loads",
                bearer(token(agent, java.util.List.of("BESTRIDE"), "AGENT"), key()),
                Map.of("customerUserId", newUser("cust"), "amount", "1", "appCode", "MATRIMONY"));
        error(noApp, 403, "APP_NOT_GRANTED");
        error(load(agent, agent, "1"), 400, "VALIDATION_ERROR");
        when(directory.exists(anyString())).thenReturn(false);
        error(load(agent, newUser("ghost"), "1"), 404, "CUSTOMER_NOT_FOUND");
    }

    @Test
    void directoryOutageAnswers503ButAnIdempotentRetryStillReplays() {
        String agent = newUser("agent");
        String customer = newUser("cust");
        topUp(agent, "100");
        String key = key();
        Map<String, String> body = Map.of("customerUserId", customer, "amount", "10", "appCode", "MATRIMONY");
        JsonNode first = ok(call("POST", BASE + "/agent/loads", bearer(agentToken(agent), key), body));

        WalletDomainException down = new WalletDomainException(WalletErrorCode.DOWNSTREAM_UNAVAILABLE,
                "Identity directory unavailable");
        when(directory.exists(anyString())).thenThrow(down);
        when(directory.lookup(anyString(), anyInt())).thenThrow(down);

        error(load(agent, newUser("cust"), "10"), 503, "DOWNSTREAM_UNAVAILABLE");
        error(call("GET", BASE + "/agent/customers/lookup?q=98765", bearer(agentToken(agent)), null), 503,
                "DOWNSTREAM_UNAVAILABLE");
        error(call("POST", BASE + "/admin/grants", bearer(adminToken(), key()), Map.of("userId", customer,
                "amount", "1", "appCode", "MATRIMONY", "reason", "x")), 503, "DOWNSTREAM_UNAVAILABLE");

        JsonNode retry = ok(call("POST", BASE + "/agent/loads", bearer(agentToken(agent), key), body));
        assertThat(retry.get("replayed").asBoolean()).isTrue();
        assertThat(retry.get("journalId").asText()).isEqualTo(first.get("journalId").asText());
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("10.00");
    }

    @Test
    void serviceGrantPostsAnAdminGrantInitiatedBySERVICEAndReplaysOnRetry() {
        String customer = newUser("cust");
        String grantKey = "MATRIMONY:REFERRAL:" + customer;
        Map<String, String> body = Map.of("userId", customer, "appCode", "MATRIMONY", "amount", "50.00",
                "reason", "Referral reward", "referenceType", "MATRIMONY_REFERRAL", "referenceId", "ref-1");

        JsonNode granted = ok(call("POST", BASE + "/internal/grants", service(grantKey), body));
        assertThat(granted.get("journalType").asText()).isEqualTo("ADMIN_GRANT");
        assertThat(granted.get("initiatedByRole").asText()).isEqualTo("SERVICE");
        assertThat(granted.get("subjectUserId").asText()).isEqualTo(customer);
        assertThat(granted.get("referenceType").asText()).isEqualTo("MATRIMONY_REFERRAL");
        assertThat(granted.get("referenceId").asText()).isEqualTo("ref-1");
        assertThat(granted.get("totalAmount").path("value").asText()).isEqualTo("50.00");
        assertThat(granted.get("replayed").asBoolean()).isFalse();

        JsonNode detail = journal(granted.get("journalId").asText());
        assertThat(line(detail, "SYS_ISSUANCE", "DEBIT").get("amount").path("value").asText()).isEqualTo("50.00");
        assertThat(line(detail, "CUSTOMER_WALLET", "CREDIT").get("amount").path("value").asText()).isEqualTo("50.00");
        assertThat(detail.get("lots")).hasSize(1);

        JsonNode replay = ok(call("POST", BASE + "/internal/grants", service(grantKey), body));
        assertThat(replay.get("journalId").asText()).isEqualTo(granted.get("journalId").asText());
        assertThat(replay.get("replayed").asBoolean()).isTrue();
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("50.00");

        error(call("POST", BASE + "/internal/grants", service(), body), 400, "IDEMPOTENCY_KEY_REQUIRED");
        assertThat(call("POST", BASE + "/internal/grants", bearer(adminToken(), key()), body).statusCode())
                .isIn(401, 403);
        error(call("POST", BASE + "/internal/grants", service(key()), Map.of("userId", customer,
                "appCode", "NOPE", "amount", "1", "reason", "x", "referenceType", "T", "referenceId", "r")),
                409, "APP_NOT_ENABLED");
    }

    @Test
    void openingBalanceAndRefundCreditPostBalancedJournalsOverHttp_andReconcile() {
        String customer = newUser("cust");
        String openingKey = "payment-wallet-account-1";
        Map<String, String> opening = Map.of("userId", customer, "appCode", "MATRIMONY", "amount", "120.00",
                "sourceSystem", "PAYMENT_SERVICE", "sourceRef", openingKey);

        JsonNode posted = ok(call("POST", BASE + "/internal/opening-balances", inDefaultTenant(service(openingKey)), opening));
        assertThat(posted.get("journalType").asText()).isEqualTo("OPENING_BALANCE");
        assertThat(posted.get("initiatedByRole").asText()).isEqualTo("SERVICE");
        assertThat(posted.get("replayed").asBoolean()).isFalse();
        JsonNode detail = journal(posted.get("journalId").asText());
        assertThat(line(detail, "SYS_OPENING_BALANCE", "DEBIT").get("amount").path("value").asText()).isEqualTo("120.00");
        assertThat(line(detail, "CUSTOMER_WALLET", "CREDIT").get("amount").path("value").asText()).isEqualTo("120.00");
        assertThat(detail.get("lots")).hasSize(1);
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("120.00");

        // a retry replays; a second key for the same user and app is refused; bad input and credentials are refused
        assertThat(ok(call("POST", BASE + "/internal/opening-balances", inDefaultTenant(service(openingKey)), opening))
                .get("replayed").asBoolean()).isTrue();
        error(call("POST", BASE + "/internal/opening-balances", inDefaultTenant(service(key())), opening), 409, "IDEMPOTENCY_CONFLICT");
        error(call("POST", BASE + "/internal/opening-balances", inDefaultTenant(service(key())), Map.of("userId", newUser("cust"),
                "appCode", "MATRIMONY", "amount", "0", "sourceSystem", "PAYMENT_SERVICE", "sourceRef", "x")),
                400, "VALIDATION_ERROR");
        error(call("POST", BASE + "/internal/opening-balances", inDefaultTenant(service(key())), Map.of("userId", newUser("cust"),
                "appCode", "NOPE", "amount", "5", "sourceSystem", "PAYMENT_SERVICE", "sourceRef", "x")),
                409, "APP_NOT_ENABLED");
        error(call("POST", BASE + "/internal/opening-balances", inDefaultTenant(service()), opening), 400, "IDEMPOTENCY_KEY_REQUIRED");
        assertThat(call("POST", BASE + "/internal/opening-balances", bearer(adminToken(), key()), opening).statusCode())
                .isIn(401, 403);
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("120.00");

        // refund credit: one journal per refund id
        Map<String, String> refund = Map.of("userId", customer, "appCode", "MATRIMONY", "amount", "30.00",
                "paymentId", "pay-1", "refundId", "refund-1");
        JsonNode credited = ok(call("POST", BASE + "/internal/refund-credits", inDefaultTenant(service("refund-1")), refund));
        assertThat(credited.get("journalType").asText()).isEqualTo("REFUND_CREDIT");
        JsonNode refundDetail = journal(credited.get("journalId").asText());
        assertThat(line(refundDetail, "SYS_REFUND_CLEARING", "DEBIT").get("amount").path("value").asText()).isEqualTo("30.00");
        assertThat(ok(call("POST", BASE + "/internal/refund-credits", inDefaultTenant(service("refund-1")), refund))
                .get("replayed").asBoolean()).isTrue();
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("150.00");

        // an admin can reverse the opening balance (nobody else), and the books still reconcile
        ok(reverse(posted.get("journalId").asText()));
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("30.00");
        assertThat(reconciliation.run().mismatches()).isEmpty();
    }

    @Test
    void frozenWalletRefusesSpendingAndPurchasesAreDisabledByDefault() {
        String customer = newUser("cust");
        grant(customer, "MATRIMONY", "100");
        String walletId = wallet(customer).get("accountId").asText();

        JsonNode frozen = ok(call("PUT", BASE + "/admin/accounts/" + walletId + "/status", bearer(adminToken()),
                Map.of("status", "FROZEN", "reason", "investigation")));
        assertThat(frozen.get("status").asText()).isEqualTo("FROZEN");
        error(consume(customer, "10", key()), 409, "ACCOUNT_FROZEN");
        ok(call("PUT", BASE + "/admin/accounts/" + walletId + "/status", bearer(adminToken()),
                Map.of("status", "ACTIVE", "reason", "cleared")));
        ok(consume(customer, "10", key()));

        error(call("POST", BASE + "/internal/purchases", inDefaultTenant(service(key())), Map.of("userId", customer,
                "appCode", "MATRIMONY", "amount", "10", "paymentId", "pay-1")), 409, "PURCHASE_DISABLED");
        // FOOD may not consume yet (seeded can_consume = false)
        error(call("POST", BASE + "/internal/consume", service(key()), Map.of("userId", customer, "appCode", "FOOD",
                "amount", "1", "referenceType", "ORDER", "referenceId", "o-1")), 409, "APP_NOT_ENABLED");
    }

    @Test
    void ledgerEntriesAreAppendOnly() {
        String customer = newUser("cust");
        grant(customer, "MATRIMONY", "10");
        assertThatThrownBy(() -> jdbc.update("UPDATE ledger_entry SET amount = amount + 1"))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM ledger_entry"))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
        assertThat(wallet(customer).get("balance").path("value").asText()).isEqualTo("10.00");
    }

    @Test
    void reconciliationPassesAfterAMixedWorkload() {
        String agent = newUser("agent");
        String customer = newUser("cust");
        topUp(agent, "3000");
        ok(load(agent, customer, "2000"));
        grant(customer, "FOOD", "300");
        String consumeId = ok(consume(customer, "700", key())).get("journalId").asText();
        ok(call("POST", BASE + "/internal/refunds", service(key()),
                Map.of("originalJournalId", consumeId, "amount", "200", "reason", "partial")));
        JsonNode hold = ok(call("POST", BASE + "/internal/holds", service(key()), Map.of("userId", customer,
                "appCode", "BESTRIDE", "amount", "400", "referenceType", "RIDE", "referenceId", "r")));
        ok(call("POST", BASE + "/internal/holds/" + hold.get("holdId").asText() + "/capture", service(key()),
                Map.of("amount", "150")));
        ok(call("POST", BASE + "/internal/holds", service(key()), Map.of("userId", customer,
                "appCode", "BESTRIDE", "amount", "50", "referenceType", "RIDE", "referenceId", "open")));
        String walletId = wallet(customer).get("accountId").asText();
        ok(call("POST", BASE + "/admin/adjustments", bearer(adminToken(), key()), Map.of("accountId", walletId,
                "direction", "DEBIT", "amount", "25", "appCode", "MATRIMONY", "reason", "correction")));
        ok(reverse(ok(consume(customer, "30", key())).get("journalId").asText()));

        // 2000 + 300 - 700 + 200 - 150 - 50 (open hold) - 25 = 1575
        JsonNode wallet = wallet(customer);
        assertThat(wallet.get("balance").path("value").asText()).isEqualTo("1575.00");
        assertThat(wallet.get("held").path("value").asText()).isEqualTo("50.00");

        ReconciliationRunView run = reconciliation.run();
        assertThat(run.mismatches()).isEmpty();
        assertThat(run.status()).isEqualTo("PASSED");
        assertThat(run.accountsChecked()).isPositive();

        JsonNode runs = ok(call("GET", BASE + "/admin/reconciliation/runs", bearer(adminToken()), null));
        assertThat(runs.get("content").findValuesAsText("runId")).contains(run.runId());

        BigDecimal debits = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM ledger_entry WHERE direction = 'DEBIT'", BigDecimal.class);
        BigDecimal credits = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM ledger_entry WHERE direction = 'CREDIT'", BigDecimal.class);
        assertThat(debits).isEqualByComparingTo(credits);
    }
}
