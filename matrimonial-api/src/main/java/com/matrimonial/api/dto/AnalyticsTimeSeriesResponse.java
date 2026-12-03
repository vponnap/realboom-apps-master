package com.matrimonial.api.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * One chart's worth of data: several named series sharing one bucketed x-axis.
 *
 * Buckets are half-open [start, next start), so a row is counted exactly once no matter how
 * the client renders it, and every series carries the *same* buckets - including empty ones -
 * so the frontend never has to align or gap-fill two series against each other.
 */
@Data
@Builder
public class AnalyticsTimeSeriesResponse {

    /** DAY, WEEK or MONTH - echoed back because the server may coarsen what was asked for. */
    private String interval;

    private Instant from;
    private Instant to;

    /** Bucket start instants, ascending - the shared x-axis for every series below. */
    private List<Instant> buckets;

    private List<Series> series;

    @Data
    @Builder
    public static class Series {
        /** Stable machine key (e.g. "signups") - the UI owns the display label. */
        private String key;
        /** COUNT or MONEY - tells the client how to format the axis and tooltips. */
        private String unit;
        /**
         * One value per bucket, same order and length as `buckets`: a number for a COUNT series, a {code, value} amount
         * (money stage 3) for a MONEY series.
         */
        private List<Object> values;

        /** The bucket values as numbers: the value of each MONEY amount, each COUNT as it is (for arithmetic, not for the API). */
        @com.fasterxml.jackson.annotation.JsonIgnore
        public List<java.math.BigDecimal> numbers() {
            return values == null ? List.of() : values.stream()
                    .map(v -> v instanceof com.matrimonial.api.util.Money money ? money.value() : (java.math.BigDecimal) v)
                    .toList();
        }
    }
}
