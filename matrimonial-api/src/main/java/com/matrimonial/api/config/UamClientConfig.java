package com.matrimonial.api.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Lets a client reach another Rider service by its Eureka name (for example {@code http://REALBOOM-UAM}) instead of a
 * hard-coded host. Cloned per client and used only when that client has no explicit address: an explicit address always
 * goes through a plain builder, since a load-balanced client would look a real hostname up as a service id and fail.
 */
@Configuration
public class UamClientConfig {

    @Bean
    @LoadBalanced
    public WebClient.Builder loadBalancedWebClientBuilder() {
        return WebClient.builder();
    }
}
