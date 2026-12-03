package com.railcab.train.admin.dashboard.rollup;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.railcab.train.admin.dashboard.AdminDashboardConstants;

/**
 * PostgreSQL implementation of {@link BookingDayAggregator}: one grouped query over the service's own bookings table, so the
 * work happens in the database and nothing is loaded into memory.
 */
@Component
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "postgres")
public class JdbcBookingDayAggregator implements BookingDayAggregator {

    private static final String SQL = """
            select coalesce(tenant_id, '') as tenant_key,
                   (created_at at time zone ?)::date as stat_day,
                   count(*) as bookings,
                   coalesce(sum(total_amount), 0) as revenue
            from train_bookings
            where created_at >= ? and created_at < ?
            group by 1, 2
            order by 2""";

    private final JdbcTemplate jdbc;
    private final ZoneId zone;

    /**
     * @param jdbc JDBC access to the service database
     * @param zone the zone that defines a calendar day (property {@code railcab.train.admin.zone})
     */
    public JdbcBookingDayAggregator(JdbcTemplate jdbc,
            @Value("${railcab.train.admin.zone:" + AdminDashboardConstants.DEFAULT_ZONE + "}") String zone) {
        this.jdbc = jdbc;
        this.zone = ZoneId.of(zone);
    }

    @Override
    public Map<String, List<DailyBookingStat>> aggregate(LocalDate from, LocalDate to) {
        Map<String, List<DailyBookingStat>> byTenant = new LinkedHashMap<>();
        jdbc.query(SQL, rs -> {
            byTenant.computeIfAbsent(rs.getString("tenant_key"), key -> new ArrayList<>()).add(new DailyBookingStat(
                    rs.getObject("stat_day", LocalDate.class), rs.getLong("bookings"), rs.getBigDecimal("revenue")));
        }, zone.getId(), from.atStartOfDay(zone).toOffsetDateTime(), to.plusDays(1).atStartOfDay(zone).toOffsetDateTime());
        return byTenant;
    }
}
