package com.rider.locationservice.geo;

import com.uber.h3core.H3Core;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.io.UncheckedIOException;

/** {@link H3Core#newInstance()} loads reference data and can throw, so build it once as a singleton bean. */
@Configuration
public class H3CoreConfig {

    @Bean
    public H3Core h3Core() {
        try {
            return H3Core.newInstance();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to initialize H3Core", e);
        }
    }
}
