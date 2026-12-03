package com.rider.dispatchservice.config;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.TenantIdPropagation;
import com.rider.dispatchservice.client.ClientConstants;
import com.rider.dispatchservice.shared.constants.HttpHeaderConstants;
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
 * WebClient instances for the two inter-service HTTP clients (LocationServiceClient,
 * RideServiceClient). This service's own controllers stay plain blocking
 * @RestController endpoints — WebClient is used here purely as an HTTP client
 * (synchronous call style via .block() in each client), not for reactive request
 * handling.
 *
 * Both clients share the same connect/read/write/response timeouts (rider.http-client.*)
 * via a reactor-netty HttpClient wired in through ReactorClientHttpConnector — a hung
 * Location/Ride service must not hang this service's request threads indefinitely,
 * since dispatch search/accept/decline are on the hot path.
 */
@Configuration
@RequiredArgsConstructor
public class WebClientConfig {

    private final HttpClientProperties httpClientProperties;

    @Bean
    public WebClient locationServiceWebClient(
            @Value("${location.service.url:http://localhost:9110}") String locationServiceUrl,
            @Value("${rider.internal.service-token:}") String serviceToken) {
        // Offering a ride has no end-user token, so Location's service-token endpoints are used.
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .defaultHeader(HttpHeaderConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .baseUrl(locationServiceUrl + ClientConstants.LOCATION_API_BASE)
                .build();
    }

    @Bean
    public WebClient rideServiceWebClient(
            @Value("${ride.service.url:http://localhost:9115}") String rideServiceUrl,
            @Value("${rider.internal.service-token:}") String serviceToken) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .baseUrl(rideServiceUrl + ClientConstants.RIDE_API_BASE)
                .defaultHeader(HttpHeaderConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .build();
    }

    /**
     * Client for Rider_PricingService's internal API (geo zones for the airport queue). The organization is set per
     * call by PricingServiceClient, because dispatch rounds also run on threads with no request organization.
     */
    @Bean
    public WebClient pricingServiceWebClient(
            @Value("${pricing.service.url:http://localhost:9114}") String pricingServiceUrl,
            @Value("${rider.internal.service-token:}") String serviceToken) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .baseUrl(pricingServiceUrl + ClientConstants.PRICING_API_BASE)
                .defaultHeader(HttpHeaderConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .build();
    }

    /** Client for Rider_FranchiseService's internal API (a driver's subscription status before they go online). */
    @Bean
    public WebClient franchiseServiceWebClient(
            @Value("${franchise.service.url:http://localhost:9124}") String franchiseServiceUrl,
            @Value("${rider.internal.service-token:}") String serviceToken) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(franchiseServiceUrl + ClientConstants.FRANCHISE_API_BASE)
                .defaultHeader(HttpHeaderConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .build();
    }

    @Bean
    public WebClient nmsServiceWebClient(
            @Value("${nms.service.url:http://localhost:9111}") String nmsServiceUrl) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildHttpClient()))
                .filter(CorrelationIdPropagation.filter())
                .filter(TenantIdPropagation.filter())
                .baseUrl(nmsServiceUrl)
                .build();
    }

    /**
     * Client for Rider_DMS (document storage), used by DmsServiceClient for driver KYC
     * document upload/list. DMS's own GatewayAuthFilter hard-rejects any request missing a
     * valid X-Gateway-Token header (checked against its "gateway-forward-key" property)
     * before its own SecurityConfig is consulted, so that shared secret is sent as a
     * default header on every request this WebClient issues — see DmsServiceClient's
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

    private HttpClient buildHttpClient() {
        return HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, httpClientProperties.getConnectTimeoutMs())
                .responseTimeout(Duration.ofMillis(httpClientProperties.getResponseTimeoutMs()))
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(httpClientProperties.getReadTimeoutMs(), TimeUnit.MILLISECONDS))
                        .addHandlerLast(new WriteTimeoutHandler(httpClientProperties.getWriteTimeoutMs(), TimeUnit.MILLISECONDS)));
    }
}
