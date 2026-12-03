package com.rider.customerservice.config;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.TenantIdPropagation;
import com.rider.customerservice.client.ClientConstants;
import com.rider.customerservice.shared.constants.HttpHeaderConstants;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * WebClients for this service's outbound HTTP clients (DmsServiceClient, RideServiceClient,
 * WalletServiceClient), mirroring Rider_DispatchService's WebClientConfig pattern — a
 * reactor-netty HttpClient wired in through ReactorClientHttpConnector applies
 * rider.http-client.* timeouts, and this service's own controllers stay plain blocking
 * @RestController endpoints (WebClient is used purely as an HTTP client, called
 * synchronously via .block() in each of those clients).
 *
 * RideServiceClient/WalletServiceClient back CustomerService#deleteAccount's account-deletion
 * safety guards (active-ride / non-zero-wallet-balance checks) — see AccountDeletionBlockedException's
 * javadoc for why those two calls are treated fail-closed rather than degrading like DMS's
 * profile-photo calls do NOT (DMS failures are already surfaced, not degraded either — see
 * DmsIntegrationException) or like a best-effort enrichment read would.
 */
@Configuration
@RequiredArgsConstructor
public class WebClientConfig {

    private final HttpClientProperties httpClientProperties;

    /**
     * Client for Rider_DMS (document storage), used by DmsServiceClient for customer
     * profile-photo upload/lookup. DMS's own GatewayAuthFilter hard-rejects any request
     * missing a valid X-Gateway-Token header (checked against its "gateway-forward-key"
     * property) before its own SecurityConfig is consulted, so that shared secret is sent
     * as a default header on every request this WebClient issues — see DmsServiceClient's
     * javadoc for the full trust-model rationale.
     */
    @Bean
    public WebClient dmsWebClient(
            @Value("${dms.service.url:http://localhost:9104/api/v1/dms}") String dmsServiceUrl,
            @Value("${dms.gateway-forward-key:}") String gatewayForwardKey) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .baseUrl(dmsServiceUrl)
                .defaultHeader(HttpHeaderConstants.GATEWAY_TOKEN_HEADER, gatewayForwardKey)
                .build();
    }

    /**
     * Client for Rider_UAM, used by UamServiceClient to read the caller's own account
     * (GET /users/me) when a customer has a login but no profile row yet. The caller's bearer
     * token is forwarded per request, so no default auth header is set here.
     */
    @Bean
    public WebClient uamWebClient(
            @Value("${uam.service.url:http://localhost:9103/api/v1/uam}") String uamServiceUrl) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .baseUrl(uamServiceUrl)
                .build();
    }

    /**
     * Client for Rider_RideService, used by RideServiceClient for the account-deletion
     * active-ride check (GET /rides/active, which adds the service token per call) and the
     * invoice ride lookup (which forwards the user's bearer token). No default auth header,
     * so the two credentials never travel together.
     */
    @Bean
    public WebClient rideServiceWebClient(
            @Value("${services.ride.base-url:http://localhost:9115/api/v1/ride}") String rideServiceUrl) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .baseUrl(rideServiceUrl)
                .build();
    }

    /**
     * Client for Rider_WalletService's internal API, used by WalletServiceClient to grant new customers their welcome
     * credits. That API accepts only the shared service token, sent here as a default header.
     */
    @Bean
    public WebClient walletServiceWebClient(
            @Value("${services.wallet.base-url:http://localhost:9121/api/v1/wallet/internal}") String walletServiceUrl,
            @Value("${rider.internal.service-token}") String serviceToken) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .defaultHeader(ClientConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .defaultHeader(ClientConstants.SERVICE_NAME_HEADER, ClientConstants.SERVICE_NAME)
                .baseUrl(walletServiceUrl)
                .build();
    }

    /**
     * Client for Rider_FranchiseService's internal API, used by FranchiseServiceClient to detach a deleted account from its
     * demand votes. That API accepts only the shared service token, sent here as a default header.
     */
    @Bean
    public WebClient franchiseServiceWebClient(
            @Value("${services.franchise.base-url:http://localhost:9124/api/v1/franchise/internal}") String franchiseServiceUrl,
            @Value("${rider.internal.service-token}") String serviceToken) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .defaultHeader(ClientConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .defaultHeader(ClientConstants.SERVICE_NAME_HEADER, ClientConstants.SERVICE_NAME)
                .baseUrl(franchiseServiceUrl)
                .build();
    }

    private HttpClient buildHttpClient() {
        return HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, httpClientProperties.getConnectTimeoutMs())
                .responseTimeout(Duration.ofMillis(httpClientProperties.getResponseTimeoutMs()))
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(httpClientProperties.getReadTimeoutMs(), TimeUnit.MILLISECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(httpClientProperties.getWriteTimeoutMs(), TimeUnit.MILLISECONDS)));
    }
}
