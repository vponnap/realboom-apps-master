package com.matrimonial.api.service.ops.rollup;

import com.matrimonial.api.config.AnalyticsRollupProperties;
import com.matrimonial.api.repository.AnalyticsDailyStatsRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Keeps the daily analytics rollup current: every run recomputes the last few completed days and backfills any day in the
 * backfill window that was never computed (so the first run fills the whole history). Rebuilding a day replaces it from the source
 * data, so running twice, or on several instances (the store lets only one rebuild at a time), gives the same result.
 */
@Component
@Profile("postgresql")
@ConditionalOnProperty(name = "matrimony.analytics.rollup.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class AnalyticsRollupJob {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsRollupJob.class);

    private final AnalyticsDailyStatsRepository store;
    private final AnalyticsRollupProperties properties;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${matrimony.analytics.rollup.interval-ms:3600000}",
            initialDelayString = "${matrimony.analytics.rollup.initial-delay-ms:30000}")
    public void scheduledRun() {
        try {
            run();
        } catch (RuntimeException e) {
            // A failed run is retried on the next tick; the analytics fall back to live meanwhile.
            log.warn("matrimony.analytics.rollup.failed reason={}", e.toString());
        }
    }

    /**
     * One run. Returns how many days were rebuilt (0 when another instance holds the lock or nothing is due).
     */
    public int run() {
        if (!store.supported()) {
            return 0;
        }
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        LocalDate backfillFrom = today.minusDays(Math.max(properties.getBackfillDays(), properties.getRecomputeDays()));
        Set<LocalDate> computed = store.computedDays(backfillFrom, today);

        TreeSet<LocalDate> due = new TreeSet<>();
        int missing = 0;
        for (LocalDate day = backfillFrom; day.isBefore(today); day = day.plusDays(1)) {
            boolean recent = !day.isBefore(today.minusDays(Math.max(properties.getRecomputeDays(), 0)));
            if (!computed.contains(day)) {
                missing++;
                due.add(day);
            } else if (recent) {
                due.add(day);
            }
        }

        int rebuilt = 0;
        for (List<LocalDate> run : contiguousRuns(due, Math.max(properties.getChunkDays(), 1))) {
            LocalDate first = run.get(0);
            LocalDate last = run.get(run.size() - 1);
            if (!store.rebuild(first, last.plusDays(1), clock.instant())) {
                log.debug("matrimony.analytics.rollup.skipped reason=locked");
                break;
            }
            rebuilt += run.size();
        }
        if (missing > 0 && rebuilt >= missing) {
            log.info("matrimony.analytics.rollup.backfilled days={} from={} to={}", missing, backfillFrom, today);
        }
        return rebuilt;
    }

    /** Splits the days into runs of consecutive days, no longer than {@code maxLength}. */
    static List<List<LocalDate>> contiguousRuns(TreeSet<LocalDate> days, int maxLength) {
        List<List<LocalDate>> runs = new ArrayList<>();
        List<LocalDate> current = new ArrayList<>();
        for (LocalDate day : days) {
            if (!current.isEmpty() && (current.size() >= maxLength || !current.get(current.size() - 1).plusDays(1).equals(day))) {
                runs.add(current);
                current = new ArrayList<>();
            }
            current.add(day);
        }
        if (!current.isEmpty()) {
            runs.add(current);
        }
        return runs;
    }
}
