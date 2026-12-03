package com.rider.admin.shared.config;

import com.rider.admin.shared.security.SecurityConstants;
import io.netty.channel.ChannelOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.reactive.function.client.WebClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

@Configuration
public class WebClientConfig {

    @Bean
    public WebClientCustomizer httpTimeoutCustomizer() {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5_000)
                .responseTimeout(WebClientConstants.RESPONSE_TIMEOUT);
        return builder -> builder.clientConnector(new ReactorClientHttpConnector(httpClient));
    }

    /**
     * Client for Rider_UAM, used by the UAM identity/permission-lookup integration
     * (com.rider.admin.integration.uam.UamClient) — a best-effort verification aid during
     * driver approval, never a hard gate. Connector/timeouts are applied directly here
     * (same reactor-netty HttpClient shape as {@link #httpTimeoutCustomizer()}) since a
     * WebClient built via WebClient.builder() inside a @Bean method does not automatically
     * pick up registered WebClientCustomizer beans.
     */
    @Bean
    public WebClient uamWebClient(@Value("${uam.service.url:http://localhost:9103}") String uamServiceUrl) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .baseUrl(uamServiceUrl)
                .filter(com.railcab.resilient.CorrelationIdPropagation.filter())
                .build();
    }

    /**
     * Client for Rider_DMS, used by the driver KYC document-listing integration
     * (com.rider.admin.integration.dms.DmsClient). DMS's GatewayAuthFilter hard-rejects any
     * request missing a valid X-Gateway-Token header before its own SecurityConfig is ever
     * consulted, so the shared secret is sent as a default header on every request.
     */
    @Bean
    public WebClient dmsWebClient(
            @Value("${dms.service.url:http://localhost:9104/api/v1/dms}") String dmsServiceUrl,
            @Value("${dms.gateway-forward-key:}") String gatewayForwardKey) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .baseUrl(dmsServiceUrl)
                .filter(com.railcab.resilient.CorrelationIdPropagation.filter())
                .defaultHeader(SecurityConstants.GATEWAY_TOKEN_HEADER, gatewayForwardKey)
                .build();
    }

    /**
     * Client for Rider_NMS, used by the admin broadcast-notifications proxy
     * (com.rider.admin.notification.service.NotificationProxyService). NMS validates the same
     * shared-secret JWT as UAM (see com.rider.admin.integration.uam.UamServiceTokenProvider,
     * reused here rather than duplicated).
     */
    @Bean
    public WebClient nmsWebClient(@Value("${nms.service.url:http://localhost:9111}") String nmsServiceUrl) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .baseUrl(nmsServiceUrl)
                .filter(com.railcab.resilient.CorrelationIdPropagation.filter())
                .build();
    }

    @Bean
    public WebClient rideServiceWebClient(
            @Value("${ride.service.url:http://localhost:9115}") String rideServiceUrl,
            @Value("${rider.internal.service-token}") String serviceToken) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .baseUrl(rideServiceUrl)
                .filter(com.railcab.resilient.CorrelationIdPropagation.filter())
                .filter(com.railcab.resilient.TenantIdPropagation.filter())
                .defaultHeader(SecurityConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .build();
    }

    // ── Sibling services' /api/v1/internal/admin/** APIs (postgres mode) ─────────────────────
    // All four check X-Rider-Service-Token against their own rider.internal.service-token, which
    // must equal Admin's (env RIDER_INTERNAL_SERVICE_TOKEN on every service).

    @Bean
    public WebClient pricingServiceWebClient(
            @Value("${pricing.service.url:http://localhost:9114}") String url,
            @Value("${rider.internal.service-token}") String serviceToken) {
        return internalServiceClient(url, serviceToken);
    }

    @Bean
    public WebClient dispatchServiceWebClient(
            @Value("${dispatch.service.url:http://localhost:9108}") String url,
            @Value("${rider.internal.service-token}") String serviceToken) {
        return internalServiceClient(url, serviceToken);
    }

    @Bean
    public WebClient customerServiceWebClient(
            @Value("${customer.service.url:http://localhost:9107}") String url,
            @Value("${rider.internal.service-token}") String serviceToken) {
        return internalServiceClient(url, serviceToken);
    }

    /** Rider_AuditService internal ingest (service token) for domain audit events. */
    @Bean
    public WebClient auditServiceWebClient(
            @Value("${audit.service.url:http://localhost:9106}") String url,
            @Value("${rider.internal.service-token}") String serviceToken) {
        return internalServiceClient(url, serviceToken);
    }

    @Bean
    public WebClient paymentServiceWebClient(
            @Value("${payment.service.url:http://localhost:9113}") String url,
            @Value("${rider.internal.service-token}") String serviceToken) {
        return internalServiceClient(url, serviceToken);
    }

    /**
     * Rider_OnboardingService's internal API (which accounts finished onboarding). It accepts only a shared-secret JWT whose
     * role is SERVICE, so a fresh short-lived one is attached to every call; the organization travels as X-Tenant-Id.
     */
    @Bean
    public WebClient onboardingServiceWebClient(
            @Value("${onboarding.service.url:http://localhost:9112}") String url,
            com.rider.admin.integration.onboarding.OnboardingServiceTokenProvider tokens) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .baseUrl(url)
                .filter(com.railcab.resilient.CorrelationIdPropagation.filter())
                .filter(com.railcab.resilient.TenantIdPropagation.filter())
                .filter((request, next) -> next.exchange(org.springframework.web.reactive.function.client.ClientRequest.from(request)
                        .headers(h -> h.setBearerAuth(tokens.mintServiceToken())).build()))
                .build();
    }

    private WebClient internalServiceClient(String baseUrl, String serviceToken) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .baseUrl(baseUrl)
                .filter(com.railcab.resilient.CorrelationIdPropagation.filter())
                .filter(com.railcab.resilient.TenantIdPropagation.filter())
                .defaultHeader(SecurityConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .build();
    }

    private HttpClient buildHttpClient() {
        return HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5_000)
                .responseTimeout(WebClientConstants.RESPONSE_TIMEOUT);
    }
}
