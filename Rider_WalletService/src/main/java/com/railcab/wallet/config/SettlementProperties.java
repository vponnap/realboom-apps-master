package com.railcab.wallet.config;

import com.railcab.wallet.application.SettlementSettings;
import com.railcab.wallet.application.WalletCommands;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.EnumSet;
import java.util.Set;

/**
 * Settlement of sales ({@code railcab.wallet.settlement.*}),
 * docs/FRANCHISE_PLAN.md step 8.
 *
 * @param holdEnabled    the one switch for holding: true (default) books gateway and cash sales PENDING until their money arrives;
 *                       false settles every sale at once. An empty {@code pending-sources} does NOT switch holding off (Spring
 *                       binds an empty value as "not set" or as an empty list depending on the source, so it is read as the
 *                       default list); use {@code hold-enabled=false} ({@code WALLET_SETTLEMENT_HOLD_ENABLED=false}).
 * @param pendingSources while holding is on, the sale sources whose earnings wait for the money (default GATEWAY,CASH; WALLET and
 *                       OFFLINE never wait)
 * @param staleAfter     age after which a PENDING sale is reported and alerted (default P3D)
 * @param reportCron     when the stale-settlement report runs (UTC, default 03:15 every day)
 */
@ConfigurationProperties(prefix = "railcab.wallet.settlement")
public record SettlementProperties(Boolean holdEnabled, Set<WalletCommands.SaleSource> pendingSources, Duration staleAfter,
                                   String reportCron) {

    /** @return the use cases' settings: nothing waits when holding is off; an unset or empty list means the default list */
    public SettlementSettings toSettings() {
        if (Boolean.FALSE.equals(holdEnabled)) {
            return new SettlementSettings(EnumSet.noneOf(WalletCommands.SaleSource.class), staleAfter);
        }
        return new SettlementSettings(pendingSources == null || pendingSources.isEmpty() ? null : pendingSources, staleAfter);
    }
}
