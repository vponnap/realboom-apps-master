package com.rider.rideservice.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards against Spring Cloud's load-balancer filter replacing the correlation-id filter on the outbound
 * clients: with it attached, calls to "http://bestride-pricing-container:9010" were treated as a Eureka service
 * id and failed with "No servers available", so rides were created with no fare and no route.
 */
@SpringBootTest
@ActiveProfiles("test")
class WebClientFiltersTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:webclientfilters;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        // The outbox drain SQL is PostgreSQL-only; it is tested on embedded PostgreSQL in DurableEventOutboxTest.
        registry.add("rider.outbox.enabled", () -> "false");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.H2Dialect");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.data.redis.host", () -> "localhost");
        registry.add("rider.websocket-relay.enabled", () -> "false");
    }

    @Autowired @Qualifier("pricingServiceWebClient") WebClient pricing;
    @Autowired @Qualifier("locationServiceWebClient") WebClient location;
    @Autowired @Qualifier("dispatchServiceWebClient") WebClient dispatch;
    @Autowired @Qualifier("customerServiceWebClient") WebClient customer;

    @Test
    void outboundClientsUseTheCorrelationFilterAndNoLoadBalancer() {
        for (WebClient client : List.of(pricing, location, dispatch, customer)) {
            Object filters = ReflectionTestUtils.getField(client.mutate(), "filters");
            List<String> names = ((List<?>) filters).stream().map(f -> f.getClass().getName()).toList();
            assertThat(names).noneMatch(n -> n.contains("LoadBalancer"));
            assertThat(names).isNotEmpty();
        }
    }
}
