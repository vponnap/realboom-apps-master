package com.railcab.franchise.config;

import com.railcab.franchise.application.AgentWalletService;
import com.railcab.franchise.domain.commission.WalletPosting;
import com.railcab.franchise.domain.wallet.AgentWalletAllocationStore;
import com.railcab.franchise.domain.wallet.AgentWalletPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Wiring of the agent wallet allocation. */
@Configuration
public class AgentWalletConfig {

    @Bean
    public AgentWalletPolicy agentWalletPolicy(AgentWalletProperties properties) {
        return new AgentWalletPolicy(properties.multiplier());
    }

    @Bean
    public AgentWalletService agentWalletService(AgentWalletAllocationStore store, WalletPosting wallet, AgentWalletPolicy policy, Clock clock) {
        return new AgentWalletService(store, wallet, policy, clock);
    }
}
