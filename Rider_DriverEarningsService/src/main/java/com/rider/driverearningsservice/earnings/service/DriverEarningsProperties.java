package com.rider.driverearningsservice.earnings.service;

import com.rider.driverearningsservice.shared.constants.MoneyConstants;
import com.rider.driverearningsservice.shared.money.MoneyDefaults;
import jakarta.annotation.PostConstruct;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Settings of the driver earnings views ({@code rider.driver-earnings.*}). There is no fee percentage: a driver's net comes only
 * from each ride's own split, fixed by Rider_RideService from the central commission plan (docs/FRANCHISE_PLAN.md, step 10).
 */
@Data
@Component
@ConfigurationProperties(prefix = "rider.driver-earnings")
public class DriverEarningsProperties {

    /**
     * Currency (ISO 4217 code) recorded next to every amount this service stores: payout requests and incentive bonuses.
     * Every amount of one deployment is in this currency.
     */
    private String currency = MoneyConstants.DEFAULT_CURRENCY;

    /**
     * Pay drivers out of their Rider_WalletService earnings (docs/OPERATING_MODEL_DESIGN.md, section 6): what is available for a
     * payout is the Wallet balance, and each payout request takes the amount from it. Off: worked out from ride history as before.
     */
    private boolean walletPayoutsEnabled = false;

    /** The Wallet app the drivers' earnings belong to (Rider_RideService's WALLET_APP_CODE). */
    private String walletAppCode = "BESTRIDE_RIDER_APP";

    /**
     * Publishes {@link #currency} as the currency a legacy bare amount (a number without a currency) is read in.
     *
     * @throws IllegalArgumentException at start-up when it is not an ISO 4217 code
     */
    @PostConstruct
    void publishCurrency() {
        MoneyDefaults.useCurrency(currency);
    }
}
