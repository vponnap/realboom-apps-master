package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Driver earnings and dues on the real (embedded) Postgres (docs/OPERATING_MODEL_DESIGN.md, section 6): a cash ride's fee is
 * taken from earnings or becomes dues, a gateway ride's share recovers dues first, a wallet ride can pay the driver into
 * earnings, a payout can never take more than the earnings, each ride and payout is booked once whatever the key, and
 * organizations are kept apart.
 */
class DriverEarningsIntegrationTest extends AbstractWalletIntegrationTest {

    private static final String DRIVERS = BASE + "/internal/drivers";
    private static final String SALES = DRIVERS + "/ride-sales";
    private static final String PAYOUTS = DRIVERS + "/payouts";
    private static final String APP = "BESTRIDE";

    private static Map<String, String> sale(String driver, String rideId, String fare, String fee, String payment) {
        return Map.of("driverUserId", driver, "appCode", APP, "rideId", rideId, "fare", fare, "platformFee", fee, "payment", payment);
    }

    private static Map<String, String> payout(String driver, String payoutId, String amount) {
        return Map.of("driverUserId", driver, "appCode", APP, "payoutId", payoutId, "amount", amount);
    }

    private JsonNode earnings(String driver) {
        return ok(call("GET", DRIVERS + "/" + driver + "/earnings", inDefaultTenant(service()), null));
    }

    private BigDecimal revenue() {
        return jdbc.queryForObject("SELECT COALESCE(SUM(balance), 0) FROM ledger_account WHERE tenant_id = 'default' "
                + "AND account_type = 'SYS_APP_REVENUE' AND app_code = ?", BigDecimal.class, APP);
    }

    private int unbalancedJournals(String referenceId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT journal_id FROM ledger_entry WHERE journal_id IN "
                + "(SELECT id FROM journal WHERE reference_id = ?) GROUP BY journal_id "
                + "HAVING SUM(CASE WHEN direction = 'DEBIT' THEN amount ELSE -amount END) <> 0) t", Integer.class, referenceId);
    }

    @Test
    void aCashFeeBecomesDuesAndTheNextGatewayRideRecoversThemBeforeAnythingIsPayable() {
        String driver = newUser("drv");
        String cashRide = "ride-" + newUser("c");
        String cardRide = "ride-" + newUser("g");
        BigDecimal revenueBefore = revenue();

        JsonNode cash = ok(call("POST", SALES, inDefaultTenant(service("ride-sale:" + cashRide)), sale(driver, cashRide, "100.00", "15.00", "CASH")));
        assertThat(cash.get("journalType").asText()).isEqualTo("RIDE_CASH_SALE");
        assertThat(earnings(driver).get("dues").path("value").decimalValue()).isEqualByComparingTo("15.00");
        assertThat(earnings(driver).get("payable").path("value").decimalValue()).isEqualByComparingTo("0.00");

        ok(call("POST", SALES, inDefaultTenant(service("ride-sale:" + cardRide)), sale(driver, cardRide, "200.00", "30.00", "GATEWAY")));
        JsonNode after = earnings(driver);
        // share 170, of which 15 pays the dues
        assertThat(after.get("dues").path("value").decimalValue()).isEqualByComparingTo("0.00");
        assertThat(after.get("earnings").path("value").decimalValue()).isEqualByComparingTo("155.00");
        assertThat(after.get("payable").path("value").decimalValue()).isEqualByComparingTo("155.00");
        assertThat(revenue().subtract(revenueBefore)).isEqualByComparingTo("45.00");
        assertThat(unbalancedJournals(cashRide) + unbalancedJournals(cardRide)).as("unbalanced journals").isZero();
    }

    @Test
    void aCashFeeIsTakenFromExistingEarningsFirst() {
        String driver = newUser("drv");
        String cardRide = "ride-" + newUser("g");
        String cashRide = "ride-" + newUser("c");
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale(driver, cardRide, "50.00", "10.00", "GATEWAY")));

        ok(call("POST", SALES, inDefaultTenant(service(key())), sale(driver, cashRide, "300.00", "60.00", "CASH")));

        JsonNode after = earnings(driver);
        assertThat(after.get("earnings").path("value").decimalValue()).isEqualByComparingTo("0.00");
        assertThat(after.get("dues").path("value").decimalValue()).isEqualByComparingTo("20.00");
    }

    @Test
    void aRideIsBookedOnceAndAnotherKeyForItIsAStable409() {
        String driver = newUser("drv");
        String ride = "ride-" + newUser("r");
        JsonNode first = ok(call("POST", SALES, inDefaultTenant(service("ride-sale:" + ride)), sale(driver, ride, "100.00", "10.00", "GATEWAY")));

        JsonNode again = ok(call("POST", SALES, inDefaultTenant(service("ride-sale:" + ride)), sale(driver, ride, "100.00", "10.00", "GATEWAY")));
        assertThat(again.get("journalId").asText()).isEqualTo(first.get("journalId").asText());
        assertThat(again.get("replayed").asBoolean()).isTrue();
        error(call("POST", SALES, inDefaultTenant(service(key())), sale(driver, ride, "100.00", "10.00", "CASH")), 409, "IDEMPOTENCY_CONFLICT");

        assertThat(earnings(driver).get("earnings").path("value").decimalValue()).isEqualByComparingTo("90.00");
    }

    @Test
    void aPayoutTakesNoMoreThanTheEarningsAndAReturnGivesItBack() {
        String driver = newUser("drv");
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale(driver, "ride-" + newUser("r"), "100.00", "20.00", "GATEWAY")));

        error(call("POST", PAYOUTS, inDefaultTenant(service(key())), payout(driver, "po-" + newUser("x"), "80.01")), 409, "INSUFFICIENT_BALANCE");
        String payoutId = "po-" + newUser("p");
        JsonNode paid = ok(call("POST", PAYOUTS, inDefaultTenant(service("driver-payout:" + payoutId)), payout(driver, payoutId, "50.00")));
        assertThat(paid.get("journalType").asText()).isEqualTo("DRIVER_PAYOUT");
        assertThat(earnings(driver).get("payable").path("value").decimalValue()).isEqualByComparingTo("30.00");
        error(call("POST", PAYOUTS, inDefaultTenant(service(key())), payout(driver, payoutId, "10.00")), 409, "IDEMPOTENCY_CONFLICT");

        ok(call("POST", DRIVERS + "/payout-returns", inDefaultTenant(service(key())), payout(driver, payoutId, "50.00")));
        assertThat(earnings(driver).get("payable").path("value").decimalValue()).isEqualByComparingTo("80.00");
    }

    @Test
    void aWalletRideCanPayTheDriverIntoEarningsWithDuesRecovered() {
        String rider = newUser("rider");
        String driver = newUser("drv");
        grant(rider, APP, "500.00");
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale(driver, "ride-" + newUser("c"), "100.00", "25.00", "CASH")));

        Map<String, Object> body = new HashMap<>(Map.of("payerUserId", rider, "payeeUserId", driver, "appCode", APP, "amount", "120.00",
                "platformFee", "12.00", "referenceType", "RIDE", "referenceId", "ride-" + newUser("w"), "payeeToEarnings", true));
        JsonNode settled = ok(call("POST", BASE + "/internal/ride-settlements", inDefaultTenant(service(key())), body));

        assertThat(settled.get("journalType").asText()).isEqualTo("RIDE_SETTLEMENT");
        assertThat(wallet(rider).get("balance").path("value").asText()).isEqualTo("380.00");
        assertThat(wallet(driver).get("balance").path("value").asText()).as("nothing spendable").isEqualTo("0.00");
        // share 108, of which 25 pays the dues
        assertThat(earnings(driver).get("earnings").path("value").decimalValue()).isEqualByComparingTo("83.00");
        assertThat(earnings(driver).get("dues").path("value").decimalValue()).isEqualByComparingTo("0.00");
    }

    @Test
    void anotherOrganizationsEarningsStayItsOwnAndAnOrganizationIsRequired() {
        String driver = newUser("drv");
        ok(call("POST", SALES, inDefaultTenant(service(key())), sale(driver, "ride-" + newUser("a"), "100.00", "10.00", "GATEWAY")));
        ok(call("POST", SALES, inTenant(service(key()), "org-b"), sale(driver, "ride-" + newUser("b"), "40.00", "4.00", "GATEWAY")));

        assertThat(earnings(driver).get("earnings").path("value").decimalValue()).isEqualByComparingTo("90.00");
        assertThat(ok(call("GET", DRIVERS + "/" + driver + "/earnings", inTenant(service(), "org-b"), null)).get("earnings").path("value").decimalValue())
                .isEqualByComparingTo("36.00");
        assertThat(call("POST", SALES, service(key()), sale(driver, "ride-x", "10.00", "1.00", "GATEWAY")).statusCode()).isEqualTo(400);
    }

    @Test
    void badSalesAreRefused() {
        String driver = newUser("drv");
        assertThat(call("POST", SALES, inDefaultTenant(service(key())), sale(driver, "r1", "10.00", "11.00", "GATEWAY")).statusCode()).isEqualTo(400);
        assertThat(call("POST", SALES, inDefaultTenant(service(key())), sale(driver, "r2", "10.00", "0.00", "CASH")).statusCode()).isEqualTo(400);
        assertThat(call("POST", SALES, inDefaultTenant(service(key())), sale(driver, "r3", "10.00", "1.00", "CARD")).statusCode()).isEqualTo(400);
    }
}
