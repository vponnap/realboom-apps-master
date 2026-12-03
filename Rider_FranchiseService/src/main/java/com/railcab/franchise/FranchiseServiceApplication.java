package com.railcab.franchise;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the Rider franchise service: franchises with their applications, fees and agent places, franchise plans,
 * the roles linked to applications, the agents of each franchise, and the commission ledger (shadow mode). Logins, roles
 * and application access stay in Rider_UAM, which this service calls. See {@code README.md}.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class FranchiseServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(FranchiseServiceApplication.class, args);
    }
}
