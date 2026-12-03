package com.railcab.train;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point of the Rider train service: IRCTC train search, availability, PNR, booking (through
 * the IRCTC web view), cancellation / TDR / Vikalp, reconciliation and ticket PDFs.
 *
 * <p>Layout follows Rider_UAM: package-per-feature, each with a controller, a use-case interface, a
 * service, a repository port and its persistence adapter. See {@code README.md}.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class TrainServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(TrainServiceApplication.class, args);
    }
}
