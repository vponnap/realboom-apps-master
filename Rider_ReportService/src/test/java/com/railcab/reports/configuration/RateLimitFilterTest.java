package com.railcab.reports.configuration;

import jakarta.servlet.ServletException;
import com.railcab.reports.configuration.security.RateLimitFilter;
import com.railcab.reports.configuration.security.RateLimitService;
import com.railcab.reports.configuration.security.RateLimitingProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RateLimitFilterTest {

    private RateLimitService rateLimitService;
    private RateLimitingProperties properties;
    private RateLimitFilter filter;

    @BeforeEach
    void setUp() {
        rateLimitService = mock(RateLimitService.class);
        properties = new RateLimitingProperties();
        properties.setEnabled(true);
        filter = new RateLimitFilter(rateLimitService, properties);
    }

    @Test
    void shouldSkipWhenNoPolicyMatches() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/reports/unlimited");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        verify(rateLimitService, never()).evaluate(anyString(), anyInt(), anyInt());
    }

    @Test
    void shouldAllowWhenUnderLimit() throws ServletException, IOException {
        properties.setPolicies(List.of(policy("/api/v1/reports/trigger-report", "POST", 10, 60)));
        when(rateLimitService.evaluate(anyString(), anyInt(), anyInt()))
                .thenReturn(new RateLimitService.RateLimitDecision(true, 10, 9, 60));

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/reports/trigger-report");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertEquals("10", response.getHeader("X-RateLimit-Limit"));
        assertEquals("9", response.getHeader("X-RateLimit-Remaining"));
    }

    @Test
    void shouldRejectWhenLimitExceeded() throws ServletException, IOException {
        properties.setPolicies(List.of(policy("/api/v1/reports/trigger-report", "POST", 10, 60)));
        when(rateLimitService.evaluate(anyString(), anyInt(), anyInt()))
                .thenReturn(new RateLimitService.RateLimitDecision(false, 10, 0, 42));

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/reports/trigger-report");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(429, response.getStatus());
        assertEquals("42", response.getHeader("Retry-After"));
        assertTrue(response.getContentAsString().contains("RATE_LIMIT_EXCEEDED"));
    }

    private RateLimitingProperties.Policy policy(String path, String method, int limit, int windowSeconds) {
        RateLimitingProperties.Policy policy = new RateLimitingProperties.Policy();
        policy.setPath(path);
        policy.setMethods(List.of(method));
        policy.setLimit(limit);
        policy.setWindowSeconds(windowSeconds);
        policy.setKeyBy(RateLimitingProperties.KeyBy.USER);
        return policy;
    }
}
