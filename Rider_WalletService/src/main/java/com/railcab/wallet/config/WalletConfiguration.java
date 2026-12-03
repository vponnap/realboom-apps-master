package com.railcab.wallet.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.railcab.wallet.adapter.out.uam.UamClientConstants;
import com.railcab.wallet.adapter.out.uam.UamUserDirectoryClient;
import com.railcab.wallet.application.AppRegistrationPolicy;
import com.railcab.wallet.application.WalletSettings;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.UserDirectory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Clock;
import java.time.Duration;

/** Wiring: turns {@link WalletProperties} into the application's {@link WalletSettings} and builds the UAM client. */
@Configuration
public class WalletConfiguration {

    private static final Logger log = LoggerFactory.getLogger(WalletConfiguration.class);

    /** @return how UAM applications are registered as wallet apps automatically (on by default) */
    @Bean
    public AppRegistrationPolicy appRegistrationPolicy(AppRegistrationProperties p) {
        return new AppRegistrationPolicy(p.enabled(), p.defaultEnabled(), p.defaultCanIssue(), p.defaultCanConsume(),
                p.maxPerRun(), Duration.ofSeconds(p.missCacheSeconds()));
    }

    /** @return the business limits and switches of the use cases */
    @Bean
    public WalletSettings walletSettings(WalletProperties p) {
        return new WalletSettings(Money.of(p.limits().maxPerLoad()), Money.of(p.limits().maxDailyLoadPerAgent()),
                Money.of(p.limits().maxPerConsume()), Duration.ofSeconds(p.limits().holdTtlSeconds()),
                Duration.ofSeconds(p.limits().maxHoldTtlSeconds()), p.purchaseEnabled(),
                p.defaultTenant(), p.lookupMaxResults(), p.outbox().batchSize(), p.outbox().maxAttempts(),
                p.holds().expiryBatchSize(), p.schedulerLease());
    }

    /**
     * The Rider_UAM backed directory (replaced by a test double in tests through {@code @MockitoBean}).
     *
     * @return the user directory
     */
    @Bean
    @ConditionalOnMissingBean(UserDirectory.class)
    public UserDirectory userDirectory(WebClient.Builder builder, WalletProperties properties, ObjectMapper json,
                                       Clock clock, @Value("${rider.internal.service-token:}") String serviceToken) {
        WebClient client = null;
        if (properties.uam().baseUrl().isBlank()) {
            log.warn("wallet.uam.disabled reason=railcab.wallet.uam.base-url-not-configured "
                    + "(customer lookups and existence checks will answer 503)");
        } else {
            client = builder.clone().baseUrl(properties.uam().baseUrl())
                    .filter(CorrelationIdPropagation.filter()).build();
        }
        ResilientCaller caller = new ResilientCaller(UamClientConstants.DOWNSTREAM, ResilienceProfile.defaults()
                .withCallTimeout(properties.uam().callTimeout())
                .withMaxAttempts(properties.uam().maxAttempts()));
        return new UamUserDirectoryClient(client, caller, properties.auth().jwtSecret(), serviceToken, json, clock);
    }
}
