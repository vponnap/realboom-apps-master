package com.rider.admin.integration.registry;

import com.rider.admin.integration.IntegrationConstants;
import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import com.rider.admin.shared.exception.riderException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.net.URI;

/**
 * Reads the service registry (Rider_ServiceRegistry, a Eureka server) over its REST API.
 *
 * <p>The registry address and its HTTP Basic credentials are taken from {@code EUREKA_URL}
 * ({@code eureka.client.service-url.defaultZone}, e.g. {@code http://user:pass@host:9100/eureka/}),
 * which every service already has -- so no new secret is introduced. Only the first URL of a
 * comma-separated list is used.
 */
@Component
public class EurekaRegistryClient {


    private final String zone;
    private final ResilientCaller caller;
    private WebClient webClient;

    public EurekaRegistryClient(@Value("${eureka.client.service-url.defaultZone:}") String zone,
                                ResilientCallers callers) {
        this.zone = zone;
        this.caller = callers.get(DownstreamDefaults.REGISTRY);
    }

    /**
     * The registry's {@code /eureka/apps} document, as JSON. A GET, so it runs through the shared
     * {@link ResilientCaller}; an outage is a 503, never an empty document.
     */
    public JsonNode applications() {
        WebClient client = client(); // resolved outside the call so a missing EUREKA_URL is a plain 503, not retried
        return InternalApiErrors.get(IntegrationConstants.REGISTRY_SERVICE, caller, () -> client.get().uri(IntegrationConstants.EUREKA_APPS_PATH)
                .accept(MediaType.APPLICATION_JSON).retrieve().bodyToMono(JsonNode.class));
    }

    private synchronized WebClient client() {
        if (webClient == null) {
            webClient = build(zone);
        }
        return webClient;
    }

    static WebClient build(String defaultZone) {
        String first = defaultZone == null ? "" : defaultZone.split(",")[0].trim();
        if (first.isEmpty()) {
            throw new riderException("The service registry address is not configured (EUREKA_URL)", HttpStatus.SERVICE_UNAVAILABLE);
        }
        URI uri = URI.create(first);
        String base = uri.getScheme() + "://" + uri.getHost() + (uri.getPort() > 0 ? ":" + uri.getPort() : "");
        WebClient.Builder builder = WebClient.builder().baseUrl(base)
                .filter(CorrelationIdPropagation.filter());
        String userInfo = uri.getUserInfo(); // already percent-decoded
        if (userInfo != null && userInfo.contains(":")) {
            int split = userInfo.indexOf(':');
            String user = userInfo.substring(0, split);
            String password = userInfo.substring(split + 1);
            builder.defaultHeaders(headers -> headers.setBasicAuth(user, password));
        }
        return builder.build();
    }
}
