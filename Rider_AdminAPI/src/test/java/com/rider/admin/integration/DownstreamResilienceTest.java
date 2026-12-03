package com.rider.admin.integration;



import com.rider.admin.shared.money.Money;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.JsonNode;
import com.rider.admin.integration.payment.PaymentServiceClient;
import com.rider.admin.integration.resilience.AdminResilienceProperties;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import com.rider.admin.integration.uam.UamServiceTokenProvider;
import com.rider.admin.notification.dto.BroadcastSendRequest;
import com.rider.admin.notification.service.NotificationProxyService;
import com.rider.admin.shared.exception.riderException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Admin's downstream calls: GETs and keyed refunds retry, other POSTs never do, outages surface as 503. */
class DownstreamResilienceTest {

    private static final String OK_BODY = "{\"status\":\"REFUNDED\",\"success\":true,\"responseObject\":{\"content\":[]}}";

    /** A WebClient answering from {@code statuses} in order (the last repeats) and recording every request. */
    private static WebClient stub(List<ClientRequest> seen, HttpStatus... statuses) {
        return WebClient.builder().exchangeFunction(request -> {
            int n = seen.size();
            seen.add(request);
            HttpStatus s = statuses[Math.min(n, statuses.length - 1)];
            ClientResponse.Builder b = ClientResponse.create(s).header("Content-Type", "application/json");
            return Mono.just(b.body(s.is2xxSuccessful() ? OK_BODY : "{\"message\":\"boom\"}").build());
        }).build();
    }

    private static ResilientCallers callers() {
        return new ResilientCallers(new AdminResilienceProperties());
    }

    @Test
    void refund_isRetriedOnA503_withTheSameIdempotencyKeyOnEveryAttempt() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        PaymentServiceClient client = new PaymentServiceClient(
                stub(seen, HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.OK), callers());

        JsonNode result = client.refund("pay-1", Money.of(new BigDecimal("40.0"), "INR"), "r", "admin-1", "key-123");

        assertThat(result.path("status").asText()).isEqualTo("REFUNDED");
        assertThat(seen).hasSize(2);
        assertThat(seen).allSatisfy(r ->
                assertThat(r.headers().getFirst(PaymentServiceClient.IDEMPOTENCY_KEY_HEADER)).isEqualTo("key-123"));
    }

    @Test
    void reconcile_isNeverRetried() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        PaymentServiceClient client = new PaymentServiceClient(stub(seen, HttpStatus.SERVICE_UNAVAILABLE), callers());

        assertThatThrownBy(() -> client.reconcile("pay-1"))
                .isInstanceOfSatisfying(riderException.class,
                        e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(seen).hasSize(1);
    }

    @Test
    void paymentGet_retriesTransientFailures_thenGivesUpWithA503() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        PaymentServiceClient client = new PaymentServiceClient(stub(seen, HttpStatus.BAD_GATEWAY), callers());

        assertThatThrownBy(() -> client.get("pay-1"))
                .isInstanceOfSatisfying(riderException.class,
                        e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(seen).hasSize(DownstreamDefaults.forDownstream(DownstreamDefaults.PAYMENT).maxAttempts());
    }

    @Test
    void a4xxFromPayment_isNotRetried_andKeepsItsStatusAndMessage() {
        List<ClientRequest> seen = new CopyOnWriteArrayList<>();
        PaymentServiceClient client = new PaymentServiceClient(stub(seen, HttpStatus.CONFLICT), callers());

        assertThatThrownBy(() -> client.refund("pay-1", Money.of(new BigDecimal("40.0"), "INR"), "r", "admin-1", "k"))
                .isInstanceOfSatisfying(riderException.class, e -> {
                    assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getMessage()).isEqualTo("boom");
                });
        assertThat(seen).hasSize(1);
    }

    @Test
    void propertyOverrides_changeTheProfile() {
        AdminResilienceProperties props = new AdminResilienceProperties();
        AdminResilienceProperties.Settings s = new AdminResilienceProperties.Settings();
        s.setMaxAttempts(1);
        s.setCallTimeoutMs(1234L);
        props.getDownstream().put(DownstreamDefaults.PAYMENT, s);

        var profile = props.profileFor(DownstreamDefaults.PAYMENT);

        assertThat(profile.maxAttempts()).isEqualTo(1);
        assertThat(profile.callTimeout().toMillis()).isEqualTo(1234L);
        assertThat(props.profileFor(DownstreamDefaults.RIDE).maxAttempts())
                .isEqualTo(DownstreamDefaults.forDownstream(DownstreamDefaults.RIDE).maxAttempts());
    }

    @Test
    void nms_getsAreRetried_butBroadcastPostsAreNot() {
        UamServiceTokenProvider tokens = mock(UamServiceTokenProvider.class);
        when(tokens.mintServiceToken()).thenReturn("t");

        List<ClientRequest> getSeen = new ArrayList<>();
        NotificationProxyService reads = new NotificationProxyService(
                stub(getSeen, HttpStatus.SERVICE_UNAVAILABLE, HttpStatus.OK), tokens, callers(),
                java.time.Clock.system(java.time.ZoneId.of("Asia/Kolkata")));
        assertThat(reads.list(0, 10).getContent()).isEmpty();
        assertThat(getSeen).hasSize(2);

        List<ClientRequest> postSeen = new ArrayList<>();
        NotificationProxyService writes = new NotificationProxyService(
                stub(postSeen, HttpStatus.SERVICE_UNAVAILABLE), tokens, callers(),
                java.time.Clock.system(java.time.ZoneId.of("Asia/Kolkata")));
        BroadcastSendRequest request = new BroadcastSendRequest();
        request.setTitle("t");
        request.setMessage("m");
        request.setTargetAudience("ALL");
        request.setChannels(List.of("PUSH"));
        assertThatThrownBy(() -> writes.send(request)).isInstanceOf(riderException.class);
        assertThat(postSeen).hasSize(1);
    }
}
