package com.railcab.reports.archival.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.HashSet;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class ArchivalPolicyValidator {

    private final ArchivalProperties archivalProperties;

    @PostConstruct
    public void validate() {
        if (!archivalProperties.isEnabled()) {
            return;
        }

        int globalHot = archivalProperties.getHotRetentionDays();
        int globalWarm = archivalProperties.getWarmRetentionDays();
        if (globalHot <= 0 || globalWarm <= 0) {
            throw new IllegalStateException("archival hot/warm retention days must be > 0");
        }
        if (globalWarm <= globalHot) {
            throw new IllegalStateException("archival.warm-retention-days must be greater than archival.hot-retention-days");
        }
        if (archivalProperties.getBatchSize() <= 0) {
            throw new IllegalStateException("archival.batch-size must be > 0");
        }

        Set<String> collectionNames = new HashSet<>();
        for (ArchivalProperties.CollectionPolicy policy : archivalProperties.getCollections()) {
            if (policy == null) {
                continue;
            }

            if (!StringUtils.hasText(policy.getName())) {
                throw new IllegalStateException("archival collection policy name is required");
            }
            if (!StringUtils.hasText(policy.getDateField())) {
                throw new IllegalStateException("archival collection policy date-field is required for " + policy.getName());
            }
            if (!collectionNames.add(policy.getName())) {
                throw new IllegalStateException("duplicate archival collection policy for " + policy.getName());
            }

            int hot = policy.getHotRetentionDays() != null ? policy.getHotRetentionDays() : globalHot;
            int warm = policy.getWarmRetentionDays() != null ? policy.getWarmRetentionDays() : globalWarm;
            if (hot <= 0 || warm <= 0) {
                throw new IllegalStateException("retention days must be > 0 for collection " + policy.getName());
            }
            if (warm <= hot) {
                throw new IllegalStateException("warm retention must be greater than hot retention for collection " + policy.getName());
            }
        }
    }
}
