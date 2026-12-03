package com.rider.admin.testsupport;

import com.rider.admin.integration.resilience.AdminResilienceProperties;
import com.rider.admin.integration.resilience.ResilientCallers;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.http.codec.HttpMessageWriter;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.reactive.function.BodyInserter;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/** In-memory WebClient for client/proxy tests: answers per request and records every request it saw. */
public final class StubWebClient {

    /** A canned downstream answer. */
    public record Reply(HttpStatus status, String body) {
        public static Reply ok(String body) {
            return new Reply(HttpStatus.OK, body);
        }

        public static Reply status(HttpStatus status) {
            return new Reply(status, "{\"message\":\"boom\"}");
        }
    }

    private final List<ClientRequest> seen = new CopyOnWriteArrayList<>();
    private final WebClient client;

    private StubWebClient(Function<ClientRequest, Reply> router) {
        this.client = WebClient.builder().exchangeFunction(request -> {
            seen.add(request);
            Reply reply = router.apply(request);
            ClientResponse.Builder response = ClientResponse.create(reply.status())
                    .header("Content-Type", "application/json");
            // a real empty response carries no body at all (a zero-length one would be decoded and fail)
            if (reply.body() != null && !reply.body().isEmpty()) {
                response.body(reply.body());
            }
            return Mono.just(response.build());
        }).build();
    }

    /** A stub answering every request through {@code router}. */
    public static StubWebClient routed(Function<ClientRequest, Reply> router) {
        return new StubWebClient(router);
    }

    /** A stub answering every request with the same reply. */
    public static StubWebClient always(Reply reply) {
        return new StubWebClient(r -> reply);
    }

    public WebClient client() {
        return client;
    }

    public List<ClientRequest> seen() {
        return seen;
    }

    /** The last request seen, as {@code METHOD path?query}. */
    public String last() {
        ClientRequest r = seen.get(seen.size() - 1);
        return r.method() + " " + r.url().getRawPath() + (r.url().getRawQuery() == null ? "" : "?" + r.url().getRawQuery());
    }

    /** The request body serialised as text (JSON for bodyValue calls). */
    public String bodyOf(ClientRequest request) {
        org.springframework.mock.http.client.reactive.MockClientHttpRequest out =
                new org.springframework.mock.http.client.reactive.MockClientHttpRequest(request.method(), request.url());
        request.body().insert(out, new BodyInserter.Context() {
            @Override
            public List<HttpMessageWriter<?>> messageWriters() {
                return ExchangeStrategies.withDefaults().messageWriters();
            }

            @Override
            public java.util.Optional<ServerHttpRequest> serverRequest() {
                return java.util.Optional.empty();
            }

            @Override
            public Map<String, Object> hints() {
                return Map.of();
            }
        }).block();
        return out.getBodyAsString().block();
    }

    /** Callers with the default resilience profile (real retry, breaker, timeouts). */
    public static ResilientCallers callers() {
        return new ResilientCallers(new AdminResilienceProperties());
    }
}
