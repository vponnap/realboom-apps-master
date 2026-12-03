package com.railcab.franchise.adapter.out.audit;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.reactive.function.client.WebClient;

import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * Wiring for the push to Rider_AuditService: properties, a WebClient carrying the correlation id, a resilient caller with its own
 * timeout, bulkhead and breaker, the sink, the outbox, the publisher and the {@link AuditRecorder} the use cases call. Wiring only.
 */
@Configuration
@EnableScheduling
public class AuditConfig {

    @Bean(AuditConstants.AUDIT_WEB_CLIENT_BEAN)
    WebClient centralAuditWebClient(WebClient.Builder builder, AuditProperties properties) {
        return builder.clone().baseUrl(properties.baseUrl()).filter(CorrelationIdPropagation.filter()).build();
    }

    @Bean(AuditConstants.AUDIT_RESILIENT_CALLER_BEAN)
    ResilientCaller centralAuditResilientCaller(AuditProperties properties) {
        ResilienceProfile profile = ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofMillis(properties.callTimeoutMs()))
                .withMaxAttempts(properties.maxAttempts())
                .withMaxConcurrentCalls(properties.maxConcurrentCalls());
        return new ResilientCaller(AuditConstants.AUDIT_DOWNSTREAM, profile);
    }

    @Bean
    AuditSink centralAuditSink(@Qualifier(AuditConstants.AUDIT_WEB_CLIENT_BEAN) WebClient client,
                               @Qualifier(AuditConstants.AUDIT_RESILIENT_CALLER_BEAN) ResilientCaller caller, AuditProperties properties) {
        return new HttpAuditSink(client, caller, properties.serviceToken());
    }

    @Bean
    AuditOutbox centralAuditOutbox(NamedParameterJdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        return new JdbcAuditOutbox(jdbc, transactionManager);
    }

    @Bean
    AuditPublisher centralAuditPublisher(AuditProperties properties, AuditOutbox outbox, AuditSink sink, Clock clock,
                                         ObjectProvider<MeterRegistry> metrics) {
        return new AuditPublisher(properties, outbox, sink, clock, metrics.getIfAvailable(SimpleMeterRegistry::new));
    }

    @Bean
    AuditRecorder auditRecorder(AuditPublisher publisher, Clock clock) {
        return new CentralAuditRecorder(publisher, clock);
    }
}
