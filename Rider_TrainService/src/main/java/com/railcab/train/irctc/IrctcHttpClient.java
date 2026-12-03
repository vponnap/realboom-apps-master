package com.railcab.train.irctc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

/**
 * The only {@link IrctcClient}. Every call goes through the {@code irctc} circuit breaker and
 * reports a typed {@link IrctcResult}. Logs the URL path and status only, never the query string,
 * request body or credentials (those carry passenger data, OTPs and IRCTC logins).
 */
@Component
public class IrctcHttpClient implements IrctcClient {
    private static final Logger log = LoggerFactory.getLogger(IrctcHttpClient.class);

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final IrctcProperties properties;
    private final String basicAuthHeader;
    private final CircuitBreaker circuitBreaker;

    public IrctcHttpClient(ObjectMapper objectMapper, IrctcProperties properties, CircuitBreakerRegistry breakers) {
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.basicAuthHeader = IrctcConstants.BASIC_AUTH_PREFIX + Base64.getEncoder().encodeToString(
                (nullToEmpty(properties.basicAuthUser()) + ":" + nullToEmpty(properties.basicAuthPass()))
                        .getBytes(StandardCharsets.UTF_8));
        this.circuitBreaker = breakers.circuitBreaker(IrctcConstants.CIRCUIT_BREAKER_NAME);
    }

    @Override
    public IrctcProperties properties() {
        return properties;
    }

    @Override
    public IrctcResult getResult(String url, Map<String, String> params, Duration timeout) {
        return execute("GET", url, params, null, timeout);
    }

    @Override
    public IrctcResult postResult(String url, Object body, Duration timeout) {
        return execute("POST", url, null, body, timeout);
    }

    private IrctcResult execute(String method, String url, Map<String, String> params, Object body, Duration timeout) {
        try {
            return circuitBreaker.executeCallable(() -> send(method, url, params, body, timeout));
        } catch (CallNotPermittedException e) {
            log.warn("[irctc] {} {} skipped: circuit open", method, pathOf(url));
            return IrctcResult.failure(IrctcResult.Kind.CIRCUIT_OPEN, 0, "IRCTC temporarily unavailable");
        } catch (HttpTimeoutException e) {
            return IrctcResult.failure(IrctcResult.Kind.TIMEOUT, 0, "IRCTC did not answer in time");
        } catch (IrctcServerException e) {
            return IrctcResult.failure(IrctcResult.Kind.HTTP_ERROR, e.status, "HTTP " + e.status);
        } catch (Exception e) {
            return IrctcResult.failure(IrctcResult.Kind.TRANSPORT_ERROR, 0, e.getClass().getSimpleName());
        }
    }

    /**
     * Sends one request. A timeout, transport error or 5xx is thrown so the circuit breaker counts it;
     * a 4xx is a normal answer ("IRCTC said no") and is returned without tripping the breaker.
     */
    private IrctcResult send(String method, String url, Map<String, String> params, Object body, Duration timeout)
            throws Exception {
        long start = System.nanoTime();
        String fullUrl = appendParams(url, params);
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(fullUrl))
                .timeout(timeout)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.AUTHORIZATION, basicAuthHeader)
                .header(HttpHeaders.USER_AGENT, IrctcConstants.USER_AGENT);
        HttpRequest request = "POST".equals(method)
                ? builder.POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body))).build()
                : builder.GET().build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            long ms = (System.nanoTime() - start) / 1_000_000;
            int status = response.statusCode();
            if (status >= 500) {
                log.warn("[irctc] {} {} -> HTTP {} ({}ms)", method, pathOf(url), status, ms);
                throw new IrctcServerException(status);
            }
            if (status < 200 || status >= 300) {
                log.warn("[irctc] {} {} -> HTTP {} ({}ms)", method, pathOf(url), status, ms);
                return IrctcResult.failure(IrctcResult.Kind.HTTP_ERROR, status, "HTTP " + status);
            }
            log.debug("[irctc] {} {} -> HTTP {} ({}ms)", method, pathOf(url), status, ms);
            JsonNode json = parse(response.body());
            return json == null
                    ? IrctcResult.failure(IrctcResult.Kind.TRANSPORT_ERROR, status, "Unparsable response")
                    : IrctcResult.ok(status, json);
        } catch (HttpTimeoutException e) {
            log.warn("[irctc] {} {} -> TIMEOUT after {}ms (limit {}ms)", method, pathOf(url),
                    (System.nanoTime() - start) / 1_000_000, timeout.toMillis());
            throw e;
        }
    }

    private JsonNode parse(String text) {
        try {
            return objectMapper.readTree(text);
        } catch (Exception e) {
            return null;
        }
    }

    /** Thrown inside the breaker for 5xx answers so they count as failures; {@link #execute} converts it to a typed result. */
    private static final class IrctcServerException extends Exception {
        private final int status;

        IrctcServerException(int status) {
            super("HTTP " + status);
            this.status = status;
        }
    }

    private static String appendParams(String url, Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return url;
        }
        StringBuilder sb = new StringBuilder(url).append('?');
        boolean first = true;
        for (Map.Entry<String, String> e : params.entrySet()) {
            if (!first) {
                sb.append('&');
            }
            first = false;
            sb.append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)).append('=')
                    .append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    /** Path part only, so logs never contain query strings. */
    private static String pathOf(String url) {
        try {
            return URI.create(url).getPath();
        } catch (Exception e) {
            return "?";
        }
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
