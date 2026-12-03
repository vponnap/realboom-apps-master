package com.matrimonial.api.service.ops;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.config.AnalyticsRollupProperties;
import com.matrimonial.api.domain.AnalyticsMetric;
import com.matrimonial.api.dto.AnalyticsTimeSeriesResponse;
import com.matrimonial.api.repository.AnalyticsDailyStatsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Answers a time-series request from the stored daily numbers when that gives exactly what computing it live would.
 *
 * <p>It does so only when the rollup is enabled and supported by the backend, the range starts and ends on UTC midnights, at least
 * the first bucket starts exactly at `from`, at least one day of it is complete (before today, UTC) and every such day has been computed. Today (and later) is computed live by the
 * caller-supplied function and added, because a day that is still going on is not final. Anything else returns empty and the caller
 * computes the whole range live. Week and month buckets are the sums of their days.
 */
@Component
public class AnalyticsRollupReader {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsRollupReader.class);
    private static final long DAY_SECONDS = 86_400L;

    private final AnalyticsDailyStatsRepository store;
    private final AnalyticsRollupProperties properties;
    private final Clock clock;

    public AnalyticsRollupReader(AnalyticsDailyStatsRepository store, AnalyticsRollupProperties properties, Clock clock) {
        this.store = store;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @param range     the validated request window
     * @param bucketing DAY, WEEK or MONTH
     * @param buckets   the response buckets for the window
     * @param scope     whose figures to sum
     * @param liveDays  computes the live series (one DAY bucket per day, response order) for a window of whole or partial days
     * @return the series in response order, or empty when the request must be computed live
     */
    Optional<List<AnalyticsTimeSeriesResponse.Series>> tryRead(AnalyticsRangeService.Range range,
                                                               AnalyticsRangeService.Bucketing bucketing,
                                                               List<Instant> buckets,
                                                               AnalyticsDailyStatsRepository.Scope scope,
                                                               Function<AnalyticsRangeService.Range, List<AnalyticsTimeSeriesResponse.Series>> liveDays) {
        if (!properties.isEnabled() || !store.supported() || !midnight(range.from()) || !midnight(range.to())) {
            return Optional.empty();
        }
        // The live message count of the first bucket starts at the bucket's start, not at `from`, so a week or month range that
        // starts inside its first bucket would count days outside the range; only the live path reproduces that exactly.
        if (!bucketing.bucketFor(range.from()).equals(range.from())) {
            return Optional.empty();
        }
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        LocalDate firstDay = day(range.from());
        LocalDate endDay = day(range.to());
        LocalDate storedEnd = endDay.isBefore(today) ? endDay : today;
        if (!firstDay.isBefore(storedEnd)) {
            return Optional.empty();
        }

        Map<LocalDate, Map<AnalyticsMetric, BigDecimal>> stored;
        try {
            long expected = firstDay.until(storedEnd, java.time.temporal.ChronoUnit.DAYS);
            Set<LocalDate> computed = store.computedDays(firstDay, storedEnd);
            if (computed.size() != expected) {
                return Optional.empty();
            }
            stored = store.read(firstDay, storedEnd, scope);
        } catch (RuntimeException e) {
            log.warn("matrimony.analytics.rollup.read-failed reason={}", e.toString());
            return Optional.empty();
        }

        // Today onwards: computed live, one DAY bucket per day.
        Map<LocalDate, Map<AnalyticsMetric, BigDecimal>> live = new HashMap<>();
        Instant liveFrom = storedEnd.atStartOfDay(ZoneOffset.UTC).toInstant();
        if (liveFrom.isBefore(range.to())) {
            AnalyticsRangeService.Range liveRange = new AnalyticsRangeService.Range(liveFrom, range.to());
            List<Instant> liveBuckets = AnalyticsRangeService.Bucketing.DAY.buckets(liveRange);
            List<AnalyticsTimeSeriesResponse.Series> liveSeries = liveDays.apply(liveRange);
            for (AnalyticsTimeSeriesResponse.Series series : liveSeries) {
                AnalyticsMetric metric = metricOf(series.getKey());
                for (int i = 0; i < liveBuckets.size(); i++) {
                    live.computeIfAbsent(day(liveBuckets.get(i)), d -> new HashMap<>()).put(metric, valueOf(series.getValues().get(i)));
                }
            }
        }

        Map<Instant, Integer> indexOf = new HashMap<>();
        for (int i = 0; i < buckets.size(); i++) {
            indexOf.put(buckets.get(i), i);
        }
        Map<AnalyticsMetric, BigDecimal[]> totals = new HashMap<>();
        for (AnalyticsMetric metric : AnalyticsMetric.ALL) {
            BigDecimal[] values = new BigDecimal[buckets.size()];
            java.util.Arrays.fill(values, BigDecimal.ZERO);
            totals.put(metric, values);
        }
        for (LocalDate day = firstDay; day.isBefore(endDay); day = day.plusDays(1)) {
            Map<LocalDate, Map<AnalyticsMetric, BigDecimal>> source = day.isBefore(storedEnd) ? stored : live;
            Map<AnalyticsMetric, BigDecimal> values = source.getOrDefault(day, Map.of());
            Integer index = indexOf.get(bucketing.bucketFor(day.atStartOfDay(ZoneOffset.UTC).toInstant()));
            if (index == null) {
                continue;
            }
            for (AnalyticsMetric metric : AnalyticsMetric.ALL) {
                BigDecimal value = values.get(metric);
                if (value != null) {
                    totals.get(metric)[index] = totals.get(metric)[index].add(value);
                }
            }
        }

        List<AnalyticsTimeSeriesResponse.Series> result = new ArrayList<>();
        for (AnalyticsMetric metric : AnalyticsMetric.ALL) {
            List<Object> values = new ArrayList<>();
            for (BigDecimal total : totals.get(metric)) {
                values.add(metric.money() ? Money.of(total, OpsConstants.REPORTING_CURRENCY)
                        : total.signum() == 0 ? total : total.setScale(0, java.math.RoundingMode.HALF_UP));
            }
            result.add(AnalyticsTimeSeriesResponse.Series.builder()
                    .key(metric.key()).unit(metric.money() ? "MONEY" : "COUNT").values(values).build());
        }
        return Optional.of(result);
    }

    private static AnalyticsMetric metricOf(String key) {
        for (AnalyticsMetric metric : AnalyticsMetric.ALL) {
            if (metric.key().equals(key)) {
                return metric;
            }
        }
        throw new IllegalStateException("Unknown analytics series " + key);
    }

    private static boolean midnight(Instant instant) {
        return instant.getNano() == 0 && Math.floorMod(instant.getEpochSecond(), DAY_SECONDS) == 0;
    }

    private static LocalDate day(Instant instant) {
        return instant.atZone(ZoneOffset.UTC).toLocalDate();
    }

    /** A live series value as a number: the value of a MONEY bucket ({code, value}), the count of a COUNT bucket. */
    private static BigDecimal valueOf(Object bucket) {
        return bucket instanceof Money money ? money.value() : (BigDecimal) bucket;
    }
}
