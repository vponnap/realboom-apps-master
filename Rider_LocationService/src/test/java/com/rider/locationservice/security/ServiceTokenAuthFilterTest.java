package com.rider.locationservice.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

class ServiceTokenAuthFilterTest {

    private final ServiceTokenAuthFilter filter = new ServiceTokenAuthFilter("s3cret", new ObjectMapper());

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletResponse call(String uri, String token) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        request.setRequestURI(uri);
        if (token != null) request.addHeader(ServiceTokenAuthFilter.HEADER, token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void validTokenAuthenticatesInternalCall() throws Exception {
        assertThat(call("/api/v1/internal/location/route", "s3cret").getStatus()).isEqualTo(200);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    void wrongOrMissingTokenIsRejected() throws Exception {
        assertThat(call("/api/v1/internal/location/route", "nope").getStatus()).isEqualTo(401);
        assertThat(call("/api/v1/internal/location/route", null).getStatus()).isEqualTo(401);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void publicPathsAreLeftToJwt() throws Exception {
        assertThat(call("/api/v1/location/route", null).getStatus()).isEqualTo(200);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
