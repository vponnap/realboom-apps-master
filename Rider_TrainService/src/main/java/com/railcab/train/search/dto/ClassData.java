package com.railcab.train.search.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

/**
 * One journey class with its availability per quota.
 *
 * @param trainClass class code (serialised as {@code class})
 * @param quotas     availability keyed by quota code, in request order
 */
public record ClassData(
        @JsonProperty("class") String trainClass,
        Map<String, QuotaAvailability> quotas) {
}
