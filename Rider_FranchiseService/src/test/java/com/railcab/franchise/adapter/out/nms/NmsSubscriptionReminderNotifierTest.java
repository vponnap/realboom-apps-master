package com.railcab.franchise.adapter.out.nms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.NmsProperties;
import com.railcab.franchise.config.ResilienceProperties;
import com.railcab.franchise.domain.subscription.DriverSubscription;
import com.railcab.franchise.domain.subscription.DriverSubscriptionPlan;
import com.railcab.franchise.domain.subscription.SubscriptionPeriod;
import com.railcab.franchise.domain.subscription.SubscriptionStatus;
import com.railcab.resilient.ResilientCaller;

import reactor.core.publisher.Mono;

/** The subscription reminder as NMS gets it: to the driver by user id, in-app and push, with its origin and a stable message id. */
class NmsSubscriptionReminderNotifierTest {

    private static final LocalDate END = LocalDate.of(2026, 11, 7);

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<JsonNode> sent = new ArrayList<>();

    private NmsSubscriptionReminderNotifier notifier(Executor executor) {
        ExchangeFunction exchange = request -> {
            var out = new org.springframework.mock.http.client.reactive.MockClientHttpRequest(request.method(), request.url());
            request.writeTo(out, ExchangeStrategies.withDefaults()).block();
            try {
                sent.add(mapper.readTree(out.getBodyAsString().block()));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            return Mono.just(ClientResponse.create(HttpStatus.OK).header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body("{}").build());
        };
        ResilienceProperties resilience = new ResilienceProperties(2000, 1, 5, 20, 10, 50f, 1000);
        NmsClient client = new NmsClient(WebClient.builder().exchangeFunction(exchange),
                new NmsProperties("http://nms", null, resilience, new NmsProperties.Executor(1, 1, 1)),
                new ResilientCaller("test-nms", resilience.toProfile()), mapper);
        return new NmsSubscriptionReminderNotifier(client, executor);
    }

    private static DriverSubscription subscription() {
        return new DriverSubscription("s1", "org-a", "drv-1", null, "p1", null, SubscriptionStatus.ACTIVE, true, END.minusDays(7), END, null,
                null, 0, Instant.EPOCH, Instant.EPOCH);
    }

    private static DriverSubscriptionPlan plan() {
        return new DriverSubscriptionPlan("p1", "org-a", null, "Weekly", SubscriptionPeriod.WEEKLY, new BigDecimal("600.00"), "INR",
                new BigDecimal("50"), true, END.minusDays(30), null, 0);
    }

    @Test
    void theReminderGoesToTheDriverWithThePlanAndItsOrigin() {
        notifier(Runnable::run).periodEnding(subscription(), plan());

        JsonNode message = sent.get(0);
        JsonNode request = message.path("requestObject");
        assertThat(message.path("messageID").asText()).isEqualTo("franchise:DRIVER_SUBSCRIPTION_REMINDER:s1:2026-11-07");
        assertThat(request.path("event").asText()).isEqualTo("DRIVER_SUBSCRIPTION_REMINDER");
        assertThat(request.path("userIds").get(0).asText()).isEqualTo("drv-1");
        assertThat(request.path("channels")).extracting(JsonNode::asText).containsExactly("IN_APP", "FCM_PUSH");
        assertThat(request.path("variables").path("planName").asText()).isEqualTo("Weekly");
        assertThat(request.path("variables").path("periodEnd").asText()).isEqualTo("2026-11-07");
        assertThat(request.path("variables").path("price").asText()).isEqualTo("600.00");
        assertThat(request.path("variables").path("autoRenew").asText()).isEqualTo("true");
        assertThat(request.path("sourceService").asText()).isEqualTo("franchise");
        assertThat(request.path("tenantId").asText()).isEqualTo("org-a");
        assertThat(request.path("entityType").asText()).isEqualTo("DRIVER_SUBSCRIPTION");
        assertThat(request.path("entityId").asText()).isEqualTo("s1");
    }

    @Test
    void aFullQueueDropsTheReminderWithoutAnError() {
        assertThatCode(() -> notifier(task -> {
            throw new RejectedExecutionException("full");
        }).periodEnding(subscription(), plan())).doesNotThrowAnyException();
        assertThat(sent).isEmpty();
    }
}
