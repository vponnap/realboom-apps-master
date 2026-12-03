package com.railcab.searchsync;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Rider_SearchSync: a one-shot batch process that bulk-syncs source databases into the platform's Elasticsearch search
 * index. It has no web server; the exit code reflects the result (see docs/DESIGN.md). Closing the application context before
 * {@link System#exit(int)} flushes the final OTLP metrics.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class SearchSyncApplication {

    /**
     * Starts the process and exits with the run's result code.
     *
     * @param args launch arguments (for example {@code --job=uam-user-mongo --mode=FULL})
     */
    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(SearchSyncApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        System.exit(SpringApplication.exit(application.run(args)));
    }
}
