package com.railcab.config.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Eureka-aware WebClient builder, used only to reach Rider_WorkflowService by its service name when no explicit
 * base URL is configured. Explicit URLs use a plain {@code WebClient.builder()} because a load-balanced client
 * would try to look host:port up as a service name (same arrangement as Rider_WorkflowService).
 */
@Configuration
public class WebClientConfig {

    @Bean
    @LoadBalanced
    public WebClient.Builder loadBalancedWebClientBuilder() {
        return WebClient.builder();
    }
}
