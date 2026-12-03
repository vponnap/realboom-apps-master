package com.rider.onboardingservice.config;

import com.rider.onboardingservice.security.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class WebClientAndCorrelationTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef-secret";

    @Test
    void theServiceTokenIsASignedServiceIdentity() {
        String token = WebClientConfig.mintServiceToken(new JwtProperties(SECRET, 1));

        Claims claims = Jwts.parser().verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .build().parseSignedClaims(token).getPayload();
        assertEquals("SERVICE", claims.get("role"));
        assertEquals("rider-onboarding-service", claims.getSubject());
        assertNotNull(claims.getExpiration());
    }

    @Test
    void theTokenFilterAddsABearerOnlyWhenTheRequestHasNone() {
        ExchangeFilterFunction filter = WebClientConfig.serviceTokenFilter(new JwtProperties(SECRET, 1));
        AtomicReference<ClientRequest> seen = new AtomicReference<>();
        WebClient client = WebClient.builder().filter(filter).exchangeFunction(request -> {
            seen.set(request);
            return Mono.just(ClientResponse.create(org.springframework.http.HttpStatus.OK).build());
        }).build();

        client.get().uri("http://x.test/a").retrieve().toBodilessEntity().block();
        String minted = seen.get().headers().getFirst("Authorization");
        assertNotNull(minted);
        assertEquals(true, minted.startsWith("Bearer ey"));

        client.get().uri("http://x.test/a").header("Authorization", "Bearer reviewer").retrieve().toBodilessEntity().block();
        assertEquals("Bearer reviewer", seen.get().headers().getFirst("Authorization"));
    }

    @Test
    void everyClientBeanIsBuiltWithOrWithoutAnExplicitAddress() {
        WebClientConfig config = new WebClientConfig();
        WebClient.Builder lb = config.loadBalancedWebClientBuilder();
        JwtProperties jwt = new JwtProperties(SECRET, 1);

        assertNotNull(config.workflowWebClient("http://wf.test/api", "http://WF/api", lb, jwt));
        assertNotNull(config.workflowWebClient("", "http://WF/api", lb, jwt));
        assertNotNull(config.uamWebClient("http://uam.test", "http://UAM", lb));
        assertNotNull(config.uamWebClient(" ", "http://UAM", lb));
        assertNotNull(config.customerServiceWebClient("http://c.test", "http://C", lb, "tok"));
        assertNotNull(config.matrimonyServiceWebClient("", "http://M", lb, "tok"));
        assertNotNull(config.dispatchServiceWebClient("http://d.test", "http://D", lb, "tok"));
        assertNotNull(config.dmsWebClient("http://dms.test", "http://DMS", lb, "gateway-key"));
        assertNotNull(config.dmsWebClient("", "http://DMS", lb, ""));
    }

    @Test
    void theCorrelationIdIsKeptOrMintedEchoedAndClearedAfterTheRequest() throws Exception {
        CorrelationIdFilter filter = new CorrelationIdFilter();

        MockHttpServletRequest given = new MockHttpServletRequest(HttpMethod.GET.name(), "/x");
        given.addHeader("X-Correlation-ID", "corr-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> duringRequest = new AtomicReference<>();
        filter.doFilter(given, response, (req, res) -> duringRequest.set(MDC.get("correlationId")));
        assertEquals("corr-1", response.getHeader("X-Correlation-ID"));
        assertEquals("corr-1", duringRequest.get());

        MockHttpServletResponse minted = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest(HttpMethod.GET.name(), "/x"), minted, new MockFilterChain());
        assertNotNull(minted.getHeader("X-Correlation-ID"));
        assertNotEquals("corr-1", minted.getHeader("X-Correlation-ID"));

        MockHttpServletRequest blank = new MockHttpServletRequest(HttpMethod.GET.name(), "/x");
        blank.addHeader("X-Correlation-ID", "  ");
        MockHttpServletResponse blankResponse = new MockHttpServletResponse();
        filter.doFilter(blank, blankResponse, new MockFilterChain());
        assertNotEquals("  ", blankResponse.getHeader("X-Correlation-ID"));

        assertNull(MDC.get("correlationId"));
        URI unused = URI.create("http://x");
        assertNotNull(unused);
    }
}
