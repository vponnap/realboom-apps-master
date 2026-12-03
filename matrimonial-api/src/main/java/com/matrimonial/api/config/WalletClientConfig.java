package com.matrimonial.api.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.service.wallet.WalletClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;

/** Wires the Rider_WalletService client with explicit connect/read timeouts. */
@Configuration
public class WalletClientConfig {

    @Bean
    public WalletClient walletClient(WalletProperties properties, ObjectMapper objectMapper) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(properties.getConnectTimeout()).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.getReadTimeout());
        RestClient restClient = RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(requestFactory)
                .build();
        return new WalletClient(restClient, properties, objectMapper);
    }
}
