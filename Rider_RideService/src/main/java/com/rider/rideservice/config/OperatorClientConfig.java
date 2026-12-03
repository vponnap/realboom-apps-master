package com.rider.rideservice.config;

import com.railcab.resilient.ResilientCaller;
import com.railcab.resilient.TenantIdPropagation;
import com.rider.rideservice.client.CustomerClientConstants;
import com.rider.rideservice.client.OperatorClientConstants;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

/**
 * WebClients and resilient callers of the two operator lookups at booking (Rider_UAM's operating model, Rider_FranchiseService's
 * covering franchise). Same timeouts, correlation and tenant propagation as the other clients ({@link WebClientConfig}); both
 * use the shared service token, since the lookups are internal endpoints.
 */
@Configuration
public class OperatorClientConfig {

    @Bean
    public WebClient uamServiceWebClient(HttpClient ridServiceHttpClient,
                                         @Qualifier("correlationIdPropagatingFilter") ExchangeFilterFunction correlationIdPropagatingFilter,
                                         @Value("${services.uam.base-url}") String baseUrl,
                                         @Value("${rider.internal.service-token}") String serviceToken) {
        return client(ridServiceHttpClient, correlationIdPropagatingFilter, baseUrl, serviceToken);
    }

    @Bean
    public WebClient franchiseServiceWebClient(HttpClient ridServiceHttpClient,
                                               @Qualifier("correlationIdPropagatingFilter") ExchangeFilterFunction correlationIdPropagatingFilter,
                                               @Value("${services.franchise.base-url}") String baseUrl,
                                               @Value("${rider.internal.service-token}") String serviceToken) {
        return client(ridServiceHttpClient, correlationIdPropagatingFilter, baseUrl, serviceToken);
    }

    @Bean
    public ResilientCaller uamResilientCaller(DownstreamResilienceProperties properties) {
        return new ResilientCaller(OperatorClientConstants.UAM_DOWNSTREAM, properties.getUam().toProfile());
    }

    @Bean
    public ResilientCaller franchiseResilientCaller(DownstreamResilienceProperties properties) {
        return new ResilientCaller(OperatorClientConstants.FRANCHISE_DOWNSTREAM, properties.getFranchise().toProfile());
    }

    private static WebClient client(HttpClient httpClient, ExchangeFilterFunction correlation, String baseUrl, String serviceToken) {
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .filter(correlation)
                .filter(TenantIdPropagation.filter())
                .defaultHeader(CustomerClientConstants.SERVICE_TOKEN_HEADER, serviceToken)
                .baseUrl(baseUrl)
                .build();
    }
}
