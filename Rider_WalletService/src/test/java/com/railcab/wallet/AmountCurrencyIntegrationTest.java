package com.railcab.wallet;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Every amount the service writes carries the configured ledger currency (V17). The tests run with
 * {@code railcab.wallet.currency=XTS} (application-test.properties), a code different from the columns' database default
 * (INR), so a row showing XTS proves the service wrote the currency itself. The JSON answers are unchanged: amounts are still
 * decimal strings.
 */
class AmountCurrencyIntegrationTest extends AbstractWalletIntegrationTest {

    private static final String TEST_CURRENCY = "XTS";

    private List<String> column(String sql, Object... args) {
        return jdbc.queryForList(sql, String.class, args);
    }

    @Test
    void aGrantAndAConsumeWriteTheConfiguredCurrencyNextToEveryAmount() {
        String user = newUser("cur");
        JsonNode granted = grant(user, "BESTRIDE", "40.00");
        String grantJournal = granted.get("journalId").asText();
        JsonNode consumed = ok(consume(user, "15.50", key()));
        String consumeJournal = consumed.get("journalId").asText();

        // money stage 3: amounts are answered as {code, value} in the ledger currency, the value a JSON number
        assertThat(granted.get("totalAmount").get("code").asText()).isEqualTo(TEST_CURRENCY);
        assertThat(granted.get("totalAmount").get("value").isNumber()).isTrue();
        assertThat(granted.get("totalAmount").get("value").decimalValue()).isEqualByComparingTo("40.00");
        // the object form is accepted on requests as well as the legacy string the helpers above send
        JsonNode objectGrant = ok(call("POST", BASE + "/admin/grants", bearer(adminToken(), key()), Map.of("userId", user,
                "amount", Map.of("code", TEST_CURRENCY, "value", 2.5), "appCode", "BESTRIDE", "reason", "object form")));
        assertThat(objectGrant.get("totalAmount").get("value").decimalValue()).isEqualByComparingTo("2.50");

        for (String journalId : List.of(grantJournal, consumeJournal)) {
            assertThat(column("SELECT total_amount_currency FROM journal WHERE id = ?::uuid", journalId))
                    .containsExactly(TEST_CURRENCY);
            assertThat(column("SELECT DISTINCT amount_currency || '/' || balance_after_currency FROM ledger_entry "
                    + "WHERE journal_id = ?::uuid", journalId)).containsExactly(TEST_CURRENCY + "/" + TEST_CURRENCY);
        }
        assertThat(column("SELECT DISTINCT balance_currency || '/' || credit_limit_currency FROM ledger_account WHERE owner_id = ?", user))
                .containsExactly(TEST_CURRENCY + "/" + TEST_CURRENCY);
        assertThat(column("SELECT DISTINCT l.original_amount_currency || '/' || l.remaining_amount_currency FROM credit_lot l "
                + "JOIN ledger_account a ON a.id = l.customer_account_id WHERE a.owner_id = ?", user))
                .containsExactly(TEST_CURRENCY + "/" + TEST_CURRENCY);
        assertThat(column("SELECT DISTINCT la.amount_currency || '/' || la.refunded_amount_currency FROM lot_allocation la "
                + "WHERE la.consume_journal_id = ?::uuid", consumeJournal)).containsExactly(TEST_CURRENCY + "/" + TEST_CURRENCY);
        assertThat(column("SELECT DISTINCT s.total_credit_currency || '/' || s.total_debit_currency FROM app_ledger_summary s "
                + "JOIN ledger_account a ON a.id = s.account_id WHERE a.owner_id = ?", user))
                .containsExactly(TEST_CURRENCY + "/" + TEST_CURRENCY);
        // balances are unchanged by the currency: 40.00 - 15.50 + 2.50
        assertThat(wallet(user).get("balance").get("value").decimalValue()).isEqualByComparingTo("27.00");
    }

    @Test
    void aHoldAndTheAlertSettingsWriteTheConfiguredCurrency() {
        String user = newUser("curh");
        grant(user, "BESTRIDE", "30.00");
        JsonNode hold = ok(call("POST", BASE + "/internal/holds", service(key()), Map.of("userId", user, "appCode", "BESTRIDE",
                "amount", "12.00", "referenceType", "RIDE", "referenceId", "ride-cur")));
        String holdId = hold.get("holdId").asText();
        assertThat(column("SELECT amount_currency || '/' || captured_amount_currency FROM wallet_hold WHERE id = ?::uuid",
                holdId)).containsExactly(TEST_CURRENCY + "/" + TEST_CURRENCY);
        // close the hold so the shared clock of the other tests never finds it expired
        ok(call("POST", BASE + "/internal/holds/" + holdId + "/release", service(key()), Map.of()));

        ok(call("PUT", BASE + "/admin/alerts/settings", bearer(adminToken()), Map.of("enabled", true,
                "recipients", List.of("ops@example.com"), "lowFloatThreshold", "100.00")));
        assertThat(column("SELECT coalesce(low_float_threshold_currency, '-') || '/' || coalesce(large_transfer_threshold_currency, '-') "
                + "FROM wallet_alert_settings WHERE tenant_id = 'default'")).containsExactly(TEST_CURRENCY + "/-");
    }
}
