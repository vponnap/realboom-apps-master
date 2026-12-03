package com.railcab.wallet.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Boot 4 defaults to Jackson 3 for MVC and no longer auto-configures a Jackson 2 {@code ObjectMapper}; the
 * adapters (outbox, UAM client, security entry point) and jjwt-jackson still use Jackson 2.
 */
@Configuration
public class JacksonConfig {

    /** @return the Jackson 2 mapper (java.time as ISO strings) */
    @Bean
    public ObjectMapper objectMapper() {
        return new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }
}
