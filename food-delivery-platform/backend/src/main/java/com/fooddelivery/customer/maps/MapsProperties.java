package com.fooddelivery.customer.maps;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.maps")
public record MapsProperties(String photonBaseUrl, String osrmBaseUrl, String userAgent) {}
