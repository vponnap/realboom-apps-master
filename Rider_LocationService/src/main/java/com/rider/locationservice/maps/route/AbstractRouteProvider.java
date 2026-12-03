package com.rider.locationservice.maps.route;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Map;

/**
 * Shared HTTP plumbing for {@link RouteProvider} implementations. Each
 * concrete provider only needs to build its own request URL and parse its
 * own response shape. Every call runs through the provider's circuit breaker and bulkhead
 * ({@link RouteCallGuard}) and blocks for at most the route call timeout.
 */
public abstract class AbstractRouteProvider implements RouteProvider {

    protected final WebClient webClient;
    private final RouteCallGuard guard;
    private final String guardName;

    protected AbstractRouteProvider(WebClient webClient, RouteCallGuard guard, String guardName) {
        this.webClient = webClient;
        this.guard = guard;
        this.guardName = guardName;
    }

    protected JsonNode post(String url, Map<String, String> headers, Object body) {
        return guard.call(guardName, () -> webClient.post()
                .uri(url)
                .headers(h -> headers.forEach(h::set))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block(guard.callTimeout()));
    }

    protected JsonNode get(String url) {
        return guard.call(guardName, () -> webClient.get()
                .uri(url)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block(guard.callTimeout()));
    }
}
