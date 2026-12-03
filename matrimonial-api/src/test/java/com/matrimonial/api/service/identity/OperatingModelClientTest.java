package com.matrimonial.api.service.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/** The operating-model lookup on the wire: path and service token, the model, 404 as no model, any other error as unavailable. */
class OperatingModelClientTest {

    private final List<ClientRequest> sent = new ArrayList<>();

    private OperatingModelClient answering(HttpStatus status, String body) {
        WebClient web = WebClient.builder().baseUrl("http://uam.test").exchangeFunction(request -> {
            sent.add(request);
            return Mono.just(ClientResponse.create(status)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE).body(body).build());
        }).build();
        return new OperatingModelClient(web, new ResilientCaller("uam-operating-model", ResilienceProfile.defaults().withMaxAttempts(1)),
                "token-1");
    }

    @Test
    void readsTheModelWithTheServiceToken() {
        OperatingModelClient client = answering(HttpStatus.OK,
                "{\"success\":true,\"responseObject\":{\"organizationId\":\"org-a\",\"date\":\"2026-11-08\",\"model\":\"FRANCHISE\"}}");

        assertThat(client.modelOf("org-a")).contains("FRANCHISE");
        assertThat(sent.get(0).url().getPath()).isEqualTo("/api/v1/uam/internal/organizations/org-a/operating-model");
        assertThat(sent.get(0).headers().getFirst("X-Rider-Service-Token")).isEqualTo("token-1");
    }

    @Test
    void anOrganizationUamDoesNotKnowHasNoModel() {
        assertThat(answering(HttpStatus.NOT_FOUND, "{\"success\":false}").modelOf("org-x")).isEmpty();
    }

    @Test
    void anyOtherErrorIsUnavailable() {
        assertThatThrownBy(() -> answering(HttpStatus.UNAUTHORIZED, "{}").modelOf("org-a"))
                .isInstanceOf(DownstreamUnavailableException.class);
        assertThatThrownBy(() -> answering(HttpStatus.BAD_GATEWAY, "{}").modelOf("org-a"))
                .isInstanceOf(DownstreamUnavailableException.class);
    }
}
