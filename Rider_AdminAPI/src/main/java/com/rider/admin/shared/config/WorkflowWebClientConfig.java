package com.rider.admin.shared.config;

import org.springframework.http.HttpHeaders;
import com.rider.admin.shared.security.SecurityConstants;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.concurrent.TimeUnit;

/**
 * WebClient bean for {@code com.rider.admin.integration.workflow.WorkflowServiceClient}, the
 * client for the second real consumer (support-ticket resolution review) of the sibling
 * Rider_WorkflowService. This bean is copied deliberately from Rider_OnboardingService's
 * already-proven {@code config.WebClientConfig#workflowWebClient} — including the exact
 * service-identity-JWT-minting fix found during that service's live integration testing:
 * Rider_WorkflowService's JwtAuthFilter guards every non-health/actuator path under /workflow/**
 * with the shared jwt.secret bearer-token convention, so every outbound call here must carry a
 * token signed with that same shared secret or it is rejected with 401.
 *
 * AdminAPI already holds the shared platform secret as {@code jwt.secret} (added earlier this
 * session for the UAM integration, see {@code UamServiceTokenProvider}) — reused here rather
 * than introducing a second secret property. Unlike UamServiceTokenProvider (which mints a
 * fresh short-lived token per outbound call, appropriate for its own request-time calling
 * convention), this mints ONCE at bean-creation time and bakes the token into the WebClient's
 * default Authorization header, mirroring Rider_OnboardingService's proven bean-creation-time
 * pattern exactly. AdminAPI has no {@code jwt.expiry-days} property (Rider_OnboardingService's
 * JwtProperties record carries one); a 30-day expiry is hardcoded here, matching that record's
 * own fallback default when no expiry is configured.
 */
@Configuration
public class WorkflowWebClientConfig {


    @Bean
    @Qualifier("workflowWebClient")
    public WebClient workflowWebClient(
            @Value("${workflow.service.url:http://localhost:9119/api/v1}") String workflowServiceUrl,
            @Value("${jwt.secret:}") String jwtSecret) {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, WebClientConstants.WORKFLOW_CONNECT_TIMEOUT_MS)
                .responseTimeout(WebClientConstants.RESPONSE_TIMEOUT)
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(WebClientConstants.WORKFLOW_READ_WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(WebClientConstants.WORKFLOW_READ_WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS)));
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .baseUrl(workflowServiceUrl)
                .filter(com.railcab.resilient.CorrelationIdPropagation.filter())
                .defaultHeader(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + mintServiceToken(jwtSecret))
                .build();
    }

    /**
     * Signs a service-identity bearer token with the shared jwt.secret so AdminAPI can
     * authenticate its own outbound calls to Rider_WorkflowService's JwtAuthFilter. This is a
     * backend-to-backend credential, not a per-request user session, so there is no refresh
     * path — a restart re-mints it, same as Rider_OnboardingService's identical bean.
     */
    private String mintServiceToken(String jwtSecret) {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        Date now = new Date();
        Date expiry = new Date(now.getTime() + WebClientConstants.WORKFLOW_SERVICE_TOKEN_TTL.toMillis());
        return Jwts.builder()
                .setSubject(WebClientConstants.WORKFLOW_SERVICE_SUBJECT)
                .claim(SecurityConstants.ROLE_CLAIM, WebClientConstants.WORKFLOW_SERVICE_ROLE)
                .setIssuedAt(now)
                .setExpiration(expiry)
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }
}
