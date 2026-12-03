package com.rider.rideservice.admin.trend;


import com.rider.rideservice.shared.Money;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The SQL of the rollup against a real PostgreSQL with the real Flyway scripts (embedded binaries, no Docker): status groups,
 * revenue, day boundaries, upsert and the organization filter.
 */
class JdbcRideTrendAdaptersTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 4);

    private static EmbeddedPostgres pg;
    private static JdbcTemplate jdbc;
    private static JdbcRideDayAggregator aggregator;
    private static JdbcRideDailyStatsStore store;

    @BeforeAll
    static void start() throws IOException {
        pg = EmbeddedPostgres.builder().start();
        DataSource ds = pg.getPostgresDatabase();
        Flyway.configure().dataSource(ds).locations("classpath:db/migration")
                .configuration(Map.of("flyway.postgresql.transactional.lock", "false")).load().migrate();
        jdbc = new JdbcTemplate(ds);
        aggregator = new JdbcRideDayAggregator(jdbc);
        store = new JdbcRideDailyStatsStore(jdbc, Clock.fixed(Instant.parse("2026-11-05T01:00:00Z"), ZoneOffset.UTC), () -> "INR");
    }

    @AfterAll
    static void stop() throws IOException {
        pg.close();
    }

    @BeforeEach
    void clean() {
        jdbc.update("delete from ride_requests");
        jdbc.update("delete from ride_daily_stats");
    }

    private static void ride(String id, String tenant, String status, String createdAt, String estimated, String finalFare) {
        jdbc.update("""
                insert into ride_requests (id, customer_id, status, payment_status, created_at, tenant_id, estimated_fare, final_fare,
                                           estimated_fare_currency, final_fare_currency)
                values (?, 'c', ?, 'PENDING', cast(? as timestamp), ?, cast(? as numeric), cast(? as numeric), ?, ?)""",
                id, status, createdAt, tenant, estimated, finalFare, estimated == null ? null : "INR",
                finalFare == null ? null : "INR");
    }

    private static DailyRideStat only(Map<String, List<DailyRideStat>> found, String tenant) {
        assertThat(found.get(tenant)).hasSize(1);
        return found.get(tenant).get(0);
    }

    @Test
    void countsRequestedCompletedAndCancelledAndSumsTheFareOfCompletedRidesOnly() {
        ride("r1", "org-a", "RIDE_COMPLETED", "2026-11-04 10:00:00", "100.00", "120.50");
        ride("r2", "org-a", "CLOSED", "2026-11-04 11:00:00", "80.00", null);
        ride("r3", "org-a", "CANCELLED", "2026-11-04 12:00:00", "999.00", null);
        ride("r4", "org-a", "NO_DRIVER", "2026-11-04 12:30:00", "50.00", null);
        ride("r5", "org-a", "SEARCHING", "2026-11-04 13:00:00", "70.00", null);

        DailyRideStat stat = only(aggregator.aggregate(DAY, DAY, true, null), "org-a");

        assertThat(stat.day()).isEqualTo(DAY);
        assertThat(stat.requested()).isEqualTo(5);
        assertThat(stat.completed()).isEqualTo(2);
        assertThat(stat.cancelled()).isEqualTo(2);
        assertThat(stat.revenue()).isEqualByComparingTo(new BigDecimal("200.50"));
    }

    @Test
    void aRideBelongsToTheCalendarDayItWasCreatedOnIncludingTheLastSecondAndExcludingTheNextMidnight() {
        ride("a", "", "RIDE_COMPLETED", "2026-11-04 00:00:00", "10", "10");
        ride("b", "", "RIDE_COMPLETED", "2026-11-04 23:59:59.999", "10", "10");
        ride("c", "", "RIDE_COMPLETED", "2026-11-05 00:00:00", "10", "10");
        ride("d", "", "RIDE_COMPLETED", "2026-11-03 23:59:59", "10", "10");

        List<DailyRideStat> days = aggregator.aggregate(DAY, DAY, true, null).get("");

        assertThat(days).hasSize(1);
        assertThat(days.get(0).requested()).isEqualTo(2);
    }

    @Test
    void ridesWithoutAnOrganizationAreGroupedUnderTheSharedKey() {
        ride("legacy", null, "RIDE_COMPLETED", "2026-11-04 09:00:00", "10", "10");

        assertThat(aggregator.aggregate(DAY, DAY, true, null)).containsOnlyKeys(RideTrendConstants.SHARED_TENANT);
    }

    @Test
    void organizationBNeverSeesOrganizationAsRidesInTheLiveCount() {
        ride("a1", "org-a", "RIDE_COMPLETED", "2026-11-04 09:00:00", "10", "500");
        ride("a2", "org-a", "CANCELLED", "2026-11-04 09:30:00", "10", null);
        ride("b1", "org-b", "RIDE_COMPLETED", "2026-11-04 10:00:00", "10", "40");
        ride("legacy", null, "RIDE_COMPLETED", "2026-11-04 11:00:00", "10", "7");

        Map<String, List<DailyRideStat>> asB = aggregator.aggregate(DAY, DAY, false, "org-b");
        Map<String, List<DailyRideStat>> noTenant = aggregator.aggregate(DAY, DAY, false, null);

        assertThat(asB).containsOnlyKeys("org-b", "");
        assertThat(only(asB, "org-b").requested()).isEqualTo(1);
        assertThat(only(asB, "org-b").revenue()).isEqualByComparingTo("40");
        assertThat(noTenant).containsOnlyKeys("");
        assertThat(aggregator.aggregate(DAY, DAY, true, null)).containsOnlyKeys("org-a", "org-b", "");
    }

    @Test
    void upsertReplacesTheDayAndTheStoredRowsAreIsolatedPerOrganization() {
        store.upsert("org-a", new DailyRideStat(DAY, 10, 8, 2, new BigDecimal("1000.00")));
        store.upsert("org-a", new DailyRideStat(DAY, 12, 9, 3, new BigDecimal("1100.00")));
        store.upsert("org-b", new DailyRideStat(DAY, 1, 1, 0, new BigDecimal("30.00")));
        store.upsert("", new DailyRideStat(DAY, 2, 2, 0, new BigDecimal("5.00")));

        List<DailyRideStat> asA = store.read(false, "org-a", DAY, DAY);
        List<DailyRideStat> asB = store.read(false, "org-b", DAY, DAY);
        List<DailyRideStat> all = store.read(true, null, DAY, DAY);
        List<DailyRideStat> unowned = store.read(false, null, DAY, DAY);

        assertThat(asA).singleElement().satisfies(s -> {
            assertThat(s.requested()).isEqualTo(14);
            assertThat(s.revenue()).isEqualByComparingTo("1105.00");
        });
        assertThat(asB).singleElement().satisfies(s -> assertThat(s.requested()).isEqualTo(3));
        assertThat(all).singleElement().satisfies(s -> assertThat(s.requested()).isEqualTo(15));
        assertThat(unowned).singleElement().satisfies(s -> assertThat(s.requested()).isEqualTo(2));
        assertThat(jdbc.queryForObject("select count(*) from ride_daily_stats", Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForList("select distinct revenue_currency from ride_daily_stats", String.class))
                .as("the revenue is recorded with its currency").containsExactly("INR");
    }

    @Test
    void theRevenueIsRecordedInTheConfiguredCurrency() {
        JdbcRideDailyStatsStore aed = new JdbcRideDailyStatsStore(jdbc, Clock.systemUTC(), () -> "AED");

        aed.upsert("org-a", new DailyRideStat(DAY, 1, 1, 0, new BigDecimal("12.00")));

        assertThat(jdbc.queryForObject("select revenue_currency from ride_daily_stats where tenant_key = 'org-a'", String.class))
                .isEqualTo("AED");
    }

    @Test
    void tenantKeysAndOldestDayDescribeWhatIsStored() {
        assertThat(store.oldestDay()).isEmpty();

        store.upsert("org-a", DailyRideStat.empty(DAY));
        store.upsert("org-b", DailyRideStat.empty(DAY.minusDays(3)));

        assertThat(store.oldestDay()).contains(DAY.minusDays(3));
        assertThat(store.tenantKeys(DAY, DAY)).containsExactly("org-a");
        assertThat(store.tenantKeys(DAY.minusDays(5), DAY)).containsExactlyInAnyOrder("org-a", "org-b");
    }

    @Test
    void theWholeRollupAndTrendWorkOnRealRows() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-05T05:00:00Z"), ZoneOffset.UTC);
        RideTrendService service = new RideTrendService(aggregator, new JdbcRideDailyStatsStore(jdbc, clock, () -> "INR"), clock,
                () -> "INR");
        ride("a1", "org-a", "RIDE_COMPLETED", "2026-11-04 09:00:00", "10", "500");
        ride("b1", "org-b", "CANCELLED", "2026-11-04 10:00:00", "10", null);
        ride("a2", "org-a", "RIDE_COMPLETED", "2026-11-05 01:00:00", "10", "60");

        service.rebuildRecent();
        ride("late", "org-a", "RIDE_COMPLETED", "2026-11-05 02:00:00", "10", "40");
        List<RideTrendPoint> asA = service.trend(2, false, "org-a");
        List<RideTrendPoint> asB = service.trend(2, false, "org-b");

        assertThat(asA).extracting(RideTrendPoint::requested).containsExactly(1L, 2L);
        assertThat(asA).extracting(p -> p.revenue().value().intValue()).containsExactly(500, 100);
        assertThat(asB).extracting(RideTrendPoint::requested).containsExactly(1L, 0L);
        assertThat(asB.get(0).cancelled()).isEqualTo(1);
        assertThat(asB.get(0).revenue()).isEqualTo(new Money("INR", new BigDecimal("0.00")));
    }
}
