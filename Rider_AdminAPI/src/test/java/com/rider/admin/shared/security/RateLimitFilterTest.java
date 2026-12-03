package com.rider.admin.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.shared.config.RateLimitProperties;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import jakarta.servlet.FilterChain;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** Per-client request limits on the auth and api buckets, answering 429 once a client's permits are used up. */
class RateLimitFilterTest {

    private final RateLimitProperties properties = new RateLimitProperties();
    private RateLimiterRegistry registry;
    private RateLimitFilter filter;

    @BeforeEach
    void setUp() {
        RateLimiterConfig onePermit = RateLimiterConfig.custom().limitForPeriod(1)
                .limitRefreshPeriod(Duration.ofHours(1)).timeoutDuration(Duration.ZERO).build();
        registry = RateLimiterRegistry.ofDefaults();
        registry.addConfiguration("api", onePermit);
        registry.addConfiguration("auth", onePermit);
        filter = new RateLimitFilter(properties, registry, new ObjectMapper().findAndRegisterModules());
    }

    private static MockHttpServletRequest request(String uri, String forwardedFor, String remoteAddr) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.setRequestURI(uri);
        request.setRemoteAddr(remoteAddr);
        if (forwardedFor != null) {
            request.addHeader(SecurityConstants.FORWARDED_FOR_HEADER, forwardedFor);
        }
        return request;
    }

    private MockHttpServletResponse call(MockHttpServletRequest request, FilterChain chain) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    @Test
    void onlyVersionedApiPathsAreLimitedAndOnlyWhenEnabled() {
        assertThat(filter.shouldNotFilter(request("/api/v1/rides", null, "1.1.1.1"))).isFalse();
        assertThat(filter.shouldNotFilter(request("/actuator/health", null, "1.1.1.1"))).isTrue();

        properties.setEnabled(false);
        assertThat(filter.shouldNotFilter(request("/api/v1/rides", null, "1.1.1.1"))).isTrue();
    }

    @Test
    void theSecondRequestFromTheSameClientIsRefusedWith429() throws Exception {
        MockFilterChain first = new MockFilterChain();
        MockHttpServletResponse ok = call(request("/api/v1/rides", null, "9.9.9.9"), first);
        assertThat(ok.getStatus()).isEqualTo(200);
        assertThat(first.getRequest()).isNotNull();

        MockFilterChain second = new MockFilterChain();
        MockHttpServletResponse limited = call(request("/api/v1/rides", null, "9.9.9.9"), second);

        assertThat(limited.getStatus()).isEqualTo(429);
        assertThat(limited.getContentType()).startsWith("application/json");
        assertThat(limited.getContentAsString()).contains("RATE_LIMITED").contains("Too many requests");
        assertThat(second.getRequest()).as("the request must not reach the application").isNull();
    }

    @Test
    void clientsAreCountedSeparatelyAndTheFirstForwardedAddressIsTheKey() throws Exception {
        call(request("/api/v1/rides", "5.5.5.5, 10.0.0.1", "10.0.0.1"), new MockFilterChain());

        assertThat(call(request("/api/v1/rides", "5.5.5.5", "10.0.0.2"), new MockFilterChain()).getStatus())
                .as("same forwarded client, different proxy").isEqualTo(429);
        assertThat(call(request("/api/v1/rides", "6.6.6.6", "10.0.0.1"), new MockFilterChain()).getStatus())
                .as("another client behind the same proxy").isEqualTo(200);
    }

    @Test
    void authAndApiHaveTheirOwnBuckets() throws Exception {
        assertThat(call(request("/api/v1/auth/login", null, "7.7.7.7"), new MockFilterChain()).getStatus()).isEqualTo(200);
        assertThat(call(request("/api/v1/rides", null, "7.7.7.7"), new MockFilterChain()).getStatus()).isEqualTo(200);
        assertThat(call(request("/api/v1/auth/login", null, "7.7.7.7"), new MockFilterChain()).getStatus()).isEqualTo(429);
    }
}
