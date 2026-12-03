package com.railcab.config.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/** Behaviour settings of the service ({@code railcab.config.*}); defaults mirror application.properties. */
@Getter
@Setter
@ConfigurationProperties(prefix = "railcab.config")
public class ConfigServiceProperties {

    /** Base URL of THIS service as reachable from Rider_WorkflowService, used to build the apply callback URL. */
    private String callbackBaseUrl = "";

    /** Store catalog defaults as global values on startup when no global row exists (insert-if-absent). */
    private boolean seedDefaultsOnStartup = true;

    private final MakerChecker makerChecker = new MakerChecker();
    private final Workflow workflow = new Workflow();
    private final Catalog catalog = new Catalog();
    private final Outbox outbox = new Outbox();
    private final Scheduling scheduling = new Scheduling();
    private final PublicApi publicApi = new PublicApi();

    /** Maker-checker switch. */
    @Getter
    @Setter
    public static class MakerChecker {
        /** When false HIGH settings apply immediately (local development only; refused elsewhere at startup). */
        private boolean enabled = true;
    }

    /** Rider_WorkflowService client settings. */
    @Getter
    @Setter
    public static class Workflow {
        /** Explicit base URL; empty means discover through Eureka using {@link #discoveryUrl}. */
        private String baseUrl = "";
        private String discoveryUrl = "http://RealBoom-WorkflowService";
        private long timeoutMs = 3000;
    }

    /** Catalog file location. */
    @Getter
    @Setter
    public static class Catalog {
        private String location = "classpath:config-definitions.json";
    }

    /** Outbox relay. */
    @Getter
    @Setter
    public static class Outbox {
        private String channel = "rider:config:changed";
        private boolean relayEnabled = true;
        private long relayIntervalMs = 2000;
        private int batchSize = 100;
    }

    /** Scheduled activation job. */
    @Getter
    @Setter
    public static class Scheduling {
        private boolean activationEnabled = true;
        private long activationIntervalMs = 15000;
    }

    /** Public endpoint caching. */
    @Getter
    @Setter
    public static class PublicApi {
        private long cacheMaxAgeSeconds = 60;
    }
}
