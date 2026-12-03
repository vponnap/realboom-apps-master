package com.rider.locationservice.maps.place;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

/**
 * Shared HTTP plumbing for {@link PlaceProvider} implementations; each one builds its own request and reads its own
 * response. GET calls take an already-encoded {@link URI}: handing WebClient an encoded String would encode it a second
 * time ("hitech city" → {@code q=hitech%2520city}), which made every multi-word search come back empty.
 */
public abstract class AbstractPlaceProvider implements PlaceProvider {

    private static final Duration CALL_TIMEOUT = Duration.ofSeconds(10);

    protected final WebClient webClient;

    protected AbstractPlaceProvider(WebClient webClient) {
        this.webClient = webClient;
    }

    protected JsonNode get(URI uri) {
        return webClient.get()
                .uri(uri)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block(CALL_TIMEOUT);
    }

    protected JsonNode post(String url, Map<String, String> headers, Object body) {
        return webClient.post()
                .uri(URI.create(url))
                .headers(h -> headers.forEach(h::set))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .block(CALL_TIMEOUT);
    }
}
