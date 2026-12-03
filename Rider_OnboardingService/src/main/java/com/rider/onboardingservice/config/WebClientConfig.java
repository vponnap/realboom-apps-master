package com.rider.onboardingservice.config;

import com.rider.onboardingservice.security.TenantAccessConstants;
import com.rider.onboardingservice.common.OnboardingCommonConstants;
import com.railcab.resilient.CorrelationIdPropagation;
import com.rider.onboardingservice.security.JwtProperties;
import io.jsonwebtoken.Jwts;
import lombok.extern.slf4j.Slf4j;
import io.jsonwebtoken.security.Keys;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.concurrent.TimeUnit;

/**
 * WebClient bean for {@code WorkflowServiceClient}, the only outbound inter-service call
 * this service makes. Structurally modeled on Rider_DispatchService's WebClientConfig
 * (ReactorClientHttpConnector + reactor-netty HttpClient timeouts), but inlined here rather
 * than pulled into a shared HttpClientProperties class — a single WebClient bean doesn't
 * warrant that indirection yet. Timeouts: ~5s to connect, ~10s for the full response, which
 * matters here since startReview/completeTask failures must surface to the caller promptly
 * rather than hang an admin/rider-facing request.
 *
 * Rider_WorkflowService's own JwtAuthFilter guards every non-health/actuator path under
 * /workflow/** with the shared jwt.secret bearer-token convention (backend-to-backend calls
 * included — it is called only by other services, never a browser). This client therefore
 * mints its own short-lived service-identity token, signed with the same shared jwt.secret
 * this service already holds (via JwtProperties), freshly for every outbound call — found missing entirely during live integration testing
 * (every call to Rider_WorkflowService was otherwise rejected with 401).
 */
@Slf4j
@Configuration
public class WebClientConfig {

    /**
     * Eureka-aware builder: a base URL whose host is a registered service id (e.g.
     * {@code http://REALBOOM-UAM/api/v1/uam}) is resolved to a live instance. Cloned per client
     * below, and used ONLY when that client's explicit {@code *.service.url} is blank -- an
     * explicit URL always wins and goes through a plain builder, since a load-balanced client
     * would try to look a real hostname up as a service id and fail with "no instances".
     */
    @Bean
    @LoadBalanced
    public WebClient.Builder loadBalancedWebClientBuilder() {
        return WebClient.builder();
    }

    private static WebClient.Builder builderFor(String explicitUrl, WebClient.Builder loadBalanced) {
        return StringUtils.hasText(explicitUrl) ? WebClient.builder() : loadBalanced.clone();
    }

    private static String baseUrlFor(String explicitUrl, String discoveryUrl) {
        return StringUtils.hasText(explicitUrl) ? explicitUrl : discoveryUrl;
    }

    @Bean
    @Qualifier("workflowWebClient")
    public WebClient workflowWebClient(
            @Value("${workflow.service.url:}") String workflowServiceUrl,
            @Value("${workflow.service.discovery-url}") String workflowDiscoveryUrl,
            @LoadBalanced WebClient.Builder loadBalanced,
            JwtProperties jwtProperties) {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, WebClientConstants.CONNECT_TIMEOUT_MS)
                .responseTimeout(WebClientConstants.RESPONSE_TIMEOUT)
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(WebClientConstants.READ_WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(WebClientConstants.READ_WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS)));
        return builderFor(workflowServiceUrl, loadBalanced)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .baseUrl(baseUrlFor(workflowServiceUrl, workflowDiscoveryUrl))
                .filter(CorrelationIdPropagation.filter())
                .filter(serviceTokenFilter(jwtProperties))
                .build();
    }

    /**
     * Rider_UAM's /identity/auth/** surface is permitAll at its own SecurityConfig (see that
     * class's comment) -- no credential needed, unlike the service-token-guarded clients below.
     */
    @Bean
    @Qualifier("uamWebClient")
    public WebClient uamWebClient(
            @Value("${uam.service.url:}") String uamServiceUrl,
            @Value("${uam.service.discovery-url}") String uamDiscoveryUrl,
            @LoadBalanced WebClient.Builder loadBalanced) {
        return builderFor(uamServiceUrl, loadBalanced)
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(baseUrlFor(uamServiceUrl, uamDiscoveryUrl))
                .build();
    }

    /**
     * Same private service-to-service credential as Rider_CustomerService/Rider_DispatchService's
     * own ServiceAuthenticationFilter (header X-Rider-Service-Token, shared secret
     * rider.internal.service-token) -- AccountProvisioningService calls POST /customers as this
     * service's own internal identity, never as the end user (who has no session yet).
     */
    @Bean
    @Qualifier("customerServiceWebClient")
    public WebClient customerServiceWebClient(
            @Value("${customer.service.url:}") String customerServiceUrl,
            @Value("${customer.service.discovery-url}") String customerDiscoveryUrl,
            @LoadBalanced WebClient.Builder loadBalanced,
            @Value("${rider.internal.service-token}") String serviceToken) {
        return builderFor(customerServiceUrl, loadBalanced)
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(baseUrlFor(customerServiceUrl, customerDiscoveryUrl))
                .defaultHeader(OnboardingCommonConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .build();
    }

    /** Same private service credential as above, for the matrimony API's internal profile endpoint. */
    @Bean
    @Qualifier("matrimonyServiceWebClient")
    public WebClient matrimonyServiceWebClient(
            @Value("${matrimony.service.url:}") String matrimonyServiceUrl,
            @Value("${matrimony.service.discovery-url}") String matrimonyDiscoveryUrl,
            @LoadBalanced WebClient.Builder loadBalanced,
            @Value("${rider.internal.service-token}") String serviceToken) {
        return builderFor(matrimonyServiceUrl, loadBalanced)
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(baseUrlFor(matrimonyServiceUrl, matrimonyDiscoveryUrl))
                .defaultHeader(OnboardingCommonConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .build();
    }

    /** Same reasoning as customerServiceWebClient above, for Rider_DispatchService's /drivers. */
    @Bean
    @Qualifier("dispatchServiceWebClient")
    public WebClient dispatchServiceWebClient(
            @Value("${dispatch.service.url:}") String dispatchServiceUrl,
            @Value("${dispatch.service.discovery-url}") String dispatchDiscoveryUrl,
            @LoadBalanced WebClient.Builder loadBalanced,
            @Value("${rider.internal.service-token}") String serviceToken) {
        return builderFor(dispatchServiceUrl, loadBalanced)
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(baseUrlFor(dispatchServiceUrl, dispatchDiscoveryUrl))
                .defaultHeader(OnboardingCommonConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .build();
    }

    /**
     * Rider_FranchiseService's internal driver endpoints (franchise options, franchise look-up, driver membership). Same
     * private service credential as the profile clients above; the organization of each call goes in its own query
     * parameter or {@code X-Tenant-Id} header, set per call by FranchiseDriverClient.
     */
    @Bean
    @Qualifier("franchiseServiceWebClient")
    public WebClient franchiseServiceWebClient(
            @Value("${franchise.service.url:}") String franchiseServiceUrl,
            @Value("${franchise.service.discovery-url}") String franchiseDiscoveryUrl,
            @LoadBalanced WebClient.Builder loadBalanced,
            @Value("${rider.internal.service-token}") String serviceToken) {
        return builderFor(franchiseServiceUrl, loadBalanced)
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(baseUrlFor(franchiseServiceUrl, franchiseDiscoveryUrl))
                .defaultHeader(OnboardingCommonConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .build();
    }

    /**
     * Rider_DMS (document storage). Same explicit-URL-else-Eureka rule as the other clients.
     * Longer timeouts than the others -- DMS scans and stores each upload before answering --
     * and a larger in-memory buffer so a downloaded file (up to DMS's 10 MB limit) isn't cut off
     * at WebClient's 256 KB default. DMS's GatewayAuthFilter rejects any call without the shared
     * X-Gateway-Token, so it is attached to every request (same value as DMS's own
     * GATEWAY_FORWARD_KEY, exactly like Rider_DispatchService does).
     */
    @Bean
    @Qualifier("dmsWebClient")
    public WebClient dmsWebClient(
            @Value("${dms.service.url:}") String dmsServiceUrl,
            @Value("${dms.service.discovery-url}") String dmsDiscoveryUrl,
            @LoadBalanced WebClient.Builder loadBalanced,
            @Value("${dms.gateway-forward-key:}") String gatewayForwardKey) {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, WebClientConstants.CONNECT_TIMEOUT_MS)
                .responseTimeout(Duration.ofSeconds(WebClientConstants.DMS_TIMEOUT_SECONDS))
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(WebClientConstants.DMS_TIMEOUT_SECONDS, TimeUnit.SECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(WebClientConstants.DMS_TIMEOUT_SECONDS, TimeUnit.SECONDS)));
        WebClient.Builder builder = builderFor(dmsServiceUrl, loadBalanced)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(baseUrlFor(dmsServiceUrl, dmsDiscoveryUrl))
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(WebClientConstants.DMS_MAX_IN_MEMORY_BYTES));
        if (StringUtils.hasText(gatewayForwardKey)) {
            builder.defaultHeader(OnboardingCommonConstants.GATEWAY_TOKEN_HEADER, gatewayForwardKey);
            // A short fingerprint (never the key itself) so this can be compared with Rider_DMS's:
            //   printf %s "$GATEWAY_FORWARD_KEY" | sha256sum | cut -c1-8   (run in the DMS container)
            log.info("Rider_DMS gateway key in use: length={}, sha256 prefix={}",
                    gatewayForwardKey.length(), fingerprint(gatewayForwardKey));
        } else {
            log.warn("GATEWAY_FORWARD_KEY is not set -- Rider_DMS will answer 401 to every document upload/view "
                    + "until it is set to the same value Rider_DMS uses.");
        }
        return builder.build();
    }

    private static String fingerprint(String value) {
        try {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 4; i++) {
                hex.append(String.format("%02x", hash[i]));
            }
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            return "unavailable";
        }
    }

    private HttpClient buildHttpClient() {
        return HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, WebClientConstants.CONNECT_TIMEOUT_MS)
                .responseTimeout(WebClientConstants.RESPONSE_TIMEOUT)
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(WebClientConstants.READ_WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(WebClientConstants.READ_WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS)));
    }

    /**
     * Adds a freshly minted service-identity bearer token to every request that does not already carry an
     * Authorization header (a reviewer-token call sets its own). A token minted once at bean creation would expire after
     * {@code jwt.expiry-days} and every later call would be refused with a 401 until the service restarted.
     */
    static ExchangeFilterFunction serviceTokenFilter(JwtProperties jwtProperties) {
        return ExchangeFilterFunction.ofRequestProcessor(request -> {
            if (request.headers().containsKey(HttpHeaders.AUTHORIZATION)) {
                return Mono.just(request);
            }
            return Mono.just(ClientRequest.from(request)
                    .header(HttpHeaders.AUTHORIZATION, OnboardingCommonConstants.BEARER_PREFIX + mintServiceToken(jwtProperties)).build());
        });
    }

    /** Signs a short-lived service-identity bearer token with the shared jwt.secret, for Rider_WorkflowService's JwtAuthFilter. */
    static String mintServiceToken(JwtProperties jwtProperties) {
        SecretKey key = Keys.hmacShaKeyFor(jwtProperties.secret().getBytes(StandardCharsets.UTF_8));
        Date now = new Date();
        return Jwts.builder()
                .subject(OnboardingCommonConstants.SERVICE_TOKEN_SUBJECT)
                .claim(OnboardingCommonConstants.ROLE_CLAIM, TenantAccessConstants.SERVICE_ROLE)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + WebClientConstants.SERVICE_TOKEN_TTL.toMillis()))
                .signWith(key)
                .compact();
    }
}
