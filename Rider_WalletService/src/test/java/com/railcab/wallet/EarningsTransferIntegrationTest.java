package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.wallet.application.EarningsTransferUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The one-time move of drivers' unspent wallet-ride earnings into their payout balance, on the real (embedded) Postgres: only
 * RIDE_EARNING credits move, dues are recovered first, the wallet keeps its other credits and still equals its lots, a repeated
 * run moves nothing twice, and another organization is untouched.
 */
class EarningsTransferIntegrationTest extends AbstractWalletIntegrationTest {

    private static final String TRANSFERS = BASE + "/internal/drivers/earnings-transfers";
    private static final String APP = "BESTRIDE";

    @Autowired
    private EarningsTransferUseCase transfers;

    private void walletRide(String rider, String driver, String fare, String fee) {
        Map<String, Object> body = new HashMap<>(Map.of("payerUserId", rider, "payeeUserId", driver, "appCode", APP, "amount", fare,
                "platformFee", fee, "referenceType", "RIDE", "referenceId", "ride-" + newUser("w")));
        ok(call("POST", BASE + "/internal/ride-settlements", inDefaultTenant(service(key())), body));
    }

    private BigDecimal party(String tenant, String accountType, String userId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(balance), 0) FROM ledger_account WHERE tenant_id = ? AND account_type = ? AND owner_id = ?",
                BigDecimal.class, tenant, accountType, userId);
    }

    private BigDecimal lotsLeft(String userId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(cl.remaining_amount), 0) FROM credit_lot cl JOIN ledger_account a ON a.id = cl.customer_account_id "
                + "WHERE a.tenant_id = 'default' AND a.owner_id = ? AND a.account_type = 'CUSTOMER_WALLET'", BigDecimal.class, userId);
    }

    @Test
    void onlyTheOldRideEarningsMoveDuesFirstAndARepeatedRunMovesNothing() {
        String rider = newUser("rider");
        String driver = newUser("drv");
        grant(rider, APP, "1000.00");
        walletRide(rider, driver, "200.00", "20.00");
        walletRide(rider, driver, "100.00", "10.00");
        grant(driver, APP, "50.00");
        ok(call("POST", BASE + "/internal/drivers/ride-sales", inDefaultTenant(service(key())),
                Map.of("driverUserId", driver, "appCode", APP, "rideId", "ride-" + newUser("c"), "fare", "100.00", "platformFee", "30.00",
                        "payment", "CASH")));
        assertThat(party("default", "CUSTOMER_WALLET", driver)).as("ride earnings 270 + grant 50").isEqualByComparingTo("320.00");
        String run = "run-" + newUser("r");

        JsonNode first = ok(call("POST", TRANSFERS, inDefaultTenant(service()), Map.of("runId", run, "limit", 100)));

        assertThat(first.get("movedDrivers").toString()).contains(driver);
        assertThat(party("default", "CUSTOMER_WALLET", driver)).as("the grant stays spendable").isEqualByComparingTo("50.00");
        assertThat(lotsLeft(driver)).as("the wallet still equals its lots").isEqualByComparingTo("50.00");
        assertThat(party("default", "DRIVER_DUES", driver)).as("the cash ride's 30 recovered first").isEqualByComparingTo("0");
        assertThat(party("default", "DRIVER_EARNINGS", driver)).isEqualByComparingTo("240.00");

        JsonNode again = ok(call("POST", TRANSFERS, inDefaultTenant(service()), Map.of("runId", run)));
        assertThat(again.get("movedDrivers").toString()).doesNotContain(driver);
        assertThat(party("default", "DRIVER_EARNINGS", driver)).isEqualByComparingTo("240.00");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM journal WHERE journal_type = 'DRIVER_EARNINGS_TRANSFER' AND reference_id = ?",
                Integer.class, driver)).isEqualTo(1);
    }

    @Test
    void anotherOrganizationIsUntouchedAndARunNeedsAnOrganization() {
        String rider = newUser("rider");
        String driver = newUser("drv");
        grant(rider, APP, "300.00");
        walletRide(rider, driver, "100.00", "10.00");

        ok(call("POST", TRANSFERS, inTenant(service(), "org-b"), Map.of("runId", "run-b")));

        assertThat(party("default", "CUSTOMER_WALLET", driver)).isEqualByComparingTo("90.00");
        assertThat(call("POST", TRANSFERS, service(), Map.of("runId", "run-x")).statusCode()).isEqualTo(400);
    }

    @Test
    void theScheduledPassReachesEveryDriverOnceAndSharesTheEndpointKeys() {
        String rider = newUser("rider");
        String driver = newUser("drv");
        String secondDriver = newUser("drv");
        grant(rider, APP, "500.00");
        walletRide(rider, driver, "100.00", "10.00");
        walletRide(rider, secondDriver, "50.00", "5.00");
        String run = "job-" + newUser("r");

        // pages of one driver: the keyset walk still reaches both
        assertThat(transfers.runScheduled(run, 1)).isPresent();

        assertThat(party("default", "DRIVER_EARNINGS", driver)).isEqualByComparingTo("90.00");
        assertThat(party("default", "DRIVER_EARNINGS", secondDriver)).isEqualByComparingTo("45.00");
        assertThat(party("default", "CUSTOMER_WALLET", driver)).isEqualByComparingTo("0");

        // earnings that arrive later stay where they are under the same run id, whether the job or the endpoint repeats it
        walletRide(rider, driver, "100.00", "10.00");
        assertThat(transfers.runScheduled(run, 1)).isPresent();
        ok(call("POST", TRANSFERS, inDefaultTenant(service()), Map.of("runId", run)));
        assertThat(party("default", "DRIVER_EARNINGS", driver)).as("one move per run id").isEqualByComparingTo("90.00");
        assertThat(party("default", "CUSTOMER_WALLET", driver)).isEqualByComparingTo("90.00");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM journal WHERE journal_type = 'DRIVER_EARNINGS_TRANSFER' AND reference_id = ?",
                Integer.class, driver)).isEqualTo(1);
    }
}
