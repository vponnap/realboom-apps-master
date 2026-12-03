package com.railcab.wallet.application;

import java.time.Duration;
import java.util.EnumSet;
import java.util.Set;

/**
 * When a sale's earnings wait for its money (docs/FRANCHISE_PLAN.md, decision D7), as the use cases see it (built from
 * {@code railcab.wallet.settlement.*} by the configuration layer).
 *
 * @param pendingSources sale sources booked PENDING (default GATEWAY and CASH); WALLET and OFFLINE money is already in hand
 * @param staleAfter     how long a sale may stay PENDING before the settlement report raises an alert (default P3D)
 */
public record SettlementSettings(Set<WalletCommands.SaleSource> pendingSources, Duration staleAfter) {

    /** Default age after which a PENDING sale is reported. */
    public static final Duration DEFAULT_STALE_AFTER = Duration.ofDays(3);

    /** Applies the defaults; WALLET and OFFLINE never wait (their money is already in the ledger). */
    public SettlementSettings {
        Set<WalletCommands.SaleSource> sources = pendingSources == null
                ? EnumSet.of(WalletCommands.SaleSource.GATEWAY, WalletCommands.SaleSource.CASH)
                : pendingSources.isEmpty() ? EnumSet.noneOf(WalletCommands.SaleSource.class) : EnumSet.copyOf(pendingSources);
        sources.remove(WalletCommands.SaleSource.WALLET);
        sources.remove(WalletCommands.SaleSource.OFFLINE);
        // a sale from the driver's earnings takes money already in the ledger: never pending
        sources.remove(WalletCommands.SaleSource.EARNINGS);
        pendingSources = Set.copyOf(sources);
        staleAfter = staleAfter == null || staleAfter.isNegative() || staleAfter.isZero() ? DEFAULT_STALE_AFTER : staleAfter;
    }

    /** The defaults: gateway and cash sales wait, reported after three days. */
    public static SettlementSettings defaults() {
        return new SettlementSettings(null, null);
    }

    /** @return true when a sale paid this way is booked PENDING */
    public boolean pending(WalletCommands.SaleSource source) {
        return pendingSources.contains(source);
    }
}
