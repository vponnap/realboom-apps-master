package com.rider.locationservice.shared.config;

import com.rider.locationservice.shared.LocationCommonConstants;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Arrays;
import java.util.List;

@Configuration
public class CorsConfig implements WebMvcConfigurer {

    @Value("${app.cors.allowed-origins:*}")
    private String[] allowedOrigins;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(Arrays.asList(allowedOrigins));
        config.setAllowedMethods(LocationCommonConstants.CORS_ALLOWED_METHODS);
        config.setAllowedHeaders(List.of(LocationCommonConstants.CORS_ANY));
        config.setExposedHeaders(List.of(LocationCommonConstants.AUTHORIZATION_HEADER));
        config.setAllowCredentials(false);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration(LocationCommonConstants.CORS_ALL_PATHS, config);
        return source;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping(LocationCommonConstants.CORS_ALL_PATHS)
                .allowedOriginPatterns(allowedOrigins)
                .allowedMethods(LocationCommonConstants.CORS_ALLOWED_METHODS.toArray(String[]::new))
                .allowedHeaders(LocationCommonConstants.CORS_ANY)
                .allowCredentials(false);
    }
}
