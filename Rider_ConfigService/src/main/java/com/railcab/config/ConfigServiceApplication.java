package com.railcab.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point of the Rider config service: admin-managed business settings (global with per-city
 * overrides, versioned, audited, maker-checker for HIGH risk) plus banners, FAQs and app-version content.
 * See {@code README.md} and {@code docs/CONFIG_SERVICE.md}.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class ConfigServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConfigServiceApplication.class, args);
    }
}
