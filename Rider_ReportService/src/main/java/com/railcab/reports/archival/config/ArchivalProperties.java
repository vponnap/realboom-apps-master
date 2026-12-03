package com.railcab.reports.archival.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

@Data
@Configuration
@ConfigurationProperties(prefix = "archival")
public class ArchivalProperties {

    private int hotRetentionDays;
    private int warmRetentionDays;
    private int batchSize;
    private boolean enabled;
    private String cron;

    /**
     * Collection level archival config.
     * Example:
     * archival.collections[0].name=C105
     * archival.collections[0].date-field=executionEndTime
     */
    private List<CollectionPolicy> collections = new ArrayList<>();

    @Data
    public static class CollectionPolicy {
        private String name;
        private String dateField;
        private Integer hotRetentionDays;
        private Integer warmRetentionDays;
        private Boolean hotToWarmEnabled;
        private Boolean warmToColdEnabled;
    }
}
