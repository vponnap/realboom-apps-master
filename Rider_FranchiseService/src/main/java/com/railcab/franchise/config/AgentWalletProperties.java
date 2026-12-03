package com.railcab.franchise.config;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;

/**
 * The agent wallet allocation ({@code franchise.agent-wallet.*}): how many times its fee a franchise is given to share between
 * its agents, and how the pending credits are delivered. Credits are only sent while {@code franchise.wallet.enabled} is on;
 * until then they wait, recorded, and nothing is lost.
 *
 * @param multiplier       times the fee (2 by default); 0 records no allocation
 * @param batchSize        most allocations one delivery run sends
 * @param leaseSeconds     how long one instance holds a claimed allocation before another may take it
 */
@Validated
@ConfigurationProperties(prefix = "franchise.agent-wallet")
public record AgentWalletProperties(@DefaultValue("2") @NotNull @DecimalMin("0") BigDecimal multiplier,
                                    @DefaultValue("50") @Min(1) int batchSize,
                                    @DefaultValue("60") @Min(5) int leaseSeconds) {
}
