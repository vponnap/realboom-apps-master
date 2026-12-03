package com.railcab.wallet.config;

import com.railcab.wallet.application.PayoutSettings;
import com.railcab.wallet.application.SettlementSettings;
import com.railcab.wallet.domain.model.Money;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wiring: turns the settlement and payout properties into the use cases' settings. */
@Configuration
public class SettlementConfiguration {

    private static final Logger log = LoggerFactory.getLogger(SettlementConfiguration.class);

    /** @return which sale sources wait for their money, and when a waiting sale is reported */
    @Bean
    public SettlementSettings settlementSettings(SettlementProperties p) {
        SettlementSettings settings = p.toSettings();
        log.info("wallet.settlement hold-enabled={} pending-sources={} stale-after={}", !Boolean.FALSE.equals(p.holdEnabled()),
                settings.pendingSources(), settings.staleAfter());
        return settings;
    }

    /** @return the approval threshold and flow of agent and franchise payouts */
    @Bean
    public PayoutSettings payoutSettings(PayoutProperties p) {
        return new PayoutSettings(Money.of(p.approvalThreshold()), p.flowKey());
    }
}
