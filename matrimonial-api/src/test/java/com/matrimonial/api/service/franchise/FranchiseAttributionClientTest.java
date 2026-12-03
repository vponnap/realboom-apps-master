package com.matrimonial.api.service.franchise;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/** The attribution PUT on the wire: path, service token and organization header; 400 is a refusal, other errors an outage, retried. */
class FranchiseAttributionClientTest {

    private static final FranchiseAttributionClient.Attribution AGENT_ADDED = new FranchiseAttributionClient.Attribution(
            "PASUPU_KUMKUMA_MATRIMONY_APP", "cust-1", "fr-a", "agent-9", null, "AGENT_CREATED");

    private final List<ClientRequest> sent = new ArrayList<>();

    private FranchiseAttributionClient answering(int attempts, HttpStatus... statuses) {
        AtomicInteger call = new AtomicInteger();
        WebClient web = WebClient.builder().baseUrl("http://franchise.test").exchangeFunction(request -> {
            sent.add(request);
            HttpStatus status = statuses[Math.min(call.getAndIncrement(), statuses.length - 1)];
            return Mono.just(ClientResponse.create(status).header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .body("{\"success\":" + status.is2xxSuccessful() + "}").build());
        }).build();
        return new FranchiseAttributionClient(web, new ResilientCaller("franchise-attribution",
                ResilienceProfile.defaults().withMaxAttempts(attempts)), "token-1");
    }

    @Test
    void putsTheAttributionWithTheServiceTokenAndTheOrganization() {
        assertThat(answering(1, HttpStatus.OK).put("org-a", AGENT_ADDED)).isEqualTo(FranchiseAttributionClient.Outcome.RECORDED);

        ClientRequest request = sent.get(0);
        assertThat(request.method()).isEqualTo(HttpMethod.PUT);
        assertThat(request.url().getPath()).isEqualTo("/api/v1/franchise/internal/attributions");
        assertThat(request.headers().getFirst("X-Rider-Service-Token")).isEqualTo("token-1");
        assertThat(request.headers().getFirst("X-Tenant-Id")).isEqualTo("org-a");
    }

    @Test
    void aFailedPutIsRetriedBecauseItIsIdempotent() {
        assertThat(answering(3, HttpStatus.BAD_GATEWAY, HttpStatus.OK).put("org-a", AGENT_ADDED))
                .isEqualTo(FranchiseAttributionClient.Outcome.RECORDED);
        assertThat(sent).hasSize(2);
    }

    @Test
    void aBadRequestIsARefusalAndAnyOtherErrorIsUnavailable() {
        assertThat(answering(1, HttpStatus.BAD_REQUEST).put("org-a", AGENT_ADDED)).isEqualTo(FranchiseAttributionClient.Outcome.REFUSED);
        assertThatThrownBy(() -> answering(1, HttpStatus.UNAUTHORIZED).put("org-a", AGENT_ADDED))
                .isInstanceOf(DownstreamUnavailableException.class);
    }

    @Test
    void withoutAServiceTokenNothingIsSent() {
        FranchiseAttributionClient client = new FranchiseAttributionClient(WebClient.builder().build(),
                new ResilientCaller("franchise-attribution", ResilienceProfile.defaults()), " ");
        assertThatThrownBy(() -> client.put("org-a", AGENT_ADDED)).isInstanceOf(IllegalStateException.class);
    }
}
