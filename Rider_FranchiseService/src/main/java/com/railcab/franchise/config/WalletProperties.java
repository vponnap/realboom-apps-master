package com.railcab.franchise.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Whether and how earnings are credited to wallets ({@code franchise.wallet.*}). On by default: commission shares and new
 * agents' wallet allocations are credited to the people's wallets. Set it off to keep the ledger in shadow mode (nothing reaches a
 * wallet; agent allocations stay recorded and are sent once it is turned on).
 *
 * @param enabled     credit the people's shares to their wallets when an event is booked
 * @param baseUrl     address of Rider_WalletService; the default is the load-balanced service name
 * @param serviceName the name sent so the wallet can tell which service posted
 * @param resilience  timeouts, retries, bulkhead and circuit breaker of the calls
 */
@ConfigurationProperties(prefix = "franchise.wallet")
public record WalletProperties(@DefaultValue("true") boolean enabled,
                               @DefaultValue("http://RealBoom-WalletService") @NotBlank String baseUrl,
                               @DefaultValue("rider-franchise-service") @NotBlank String serviceName,
                               @DefaultValue ResilienceProperties resilience) {
}
