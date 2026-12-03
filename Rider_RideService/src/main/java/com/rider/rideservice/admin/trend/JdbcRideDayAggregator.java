package com.rider.rideservice.admin.trend;

import com.rider.rideservice.model.RideStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * PostgreSQL implementation of {@link RideDayAggregator}: one grouped query over {@code ride_requests}, so the work happens in the
 * database and nothing is loaded into memory. {@code created_at} is already a wall-clock value in the legacy zone, so its date is
 * the business day.
 */
@Component
public class JdbcRideDayAggregator implements RideDayAggregator {

    private static final String SQL = """
            select coalesce(tenant_id, '') as tenant_key,
                   cast(created_at as date) as stat_day,
                   count(*) as requested,
                   count(*) filter (where status in (%s)) as completed,
                   count(*) filter (where status in (%s)) as cancelled,
                   coalesce(sum(case when status in (%s) then coalesce(final_fare, estimated_fare, 0) else 0 end), 0) as revenue
            from ride_requests
            where created_at >= ? and created_at < ?
              and (? or coalesce(tenant_id, '') in (?, ?))
            group by 1, 2
            order by 2""".formatted(literals(RideTrendConstants.COMPLETED), literals(RideTrendConstants.CANCELLED),
            literals(RideTrendConstants.COMPLETED));

    private final JdbcTemplate jdbc;

    /** @param jdbc JDBC access to the service database */
    public JdbcRideDayAggregator(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<String, List<DailyRideStat>> aggregate(LocalDate from, LocalDate to, boolean unrestricted, String tenantId) {
        Map<String, List<DailyRideStat>> byTenant = new LinkedHashMap<>();
        String tenant = tenantId == null ? RideTrendConstants.SHARED_TENANT : tenantId;
        jdbc.query(SQL, rs -> {
            byTenant.computeIfAbsent(rs.getString("tenant_key"), key -> new ArrayList<>()).add(new DailyRideStat(
                    rs.getObject("stat_day", LocalDate.class), rs.getLong("requested"), rs.getLong("completed"),
                    rs.getLong("cancelled"), rs.getBigDecimal("revenue")));
        }, from.atStartOfDay(), to.plusDays(1).atStartOfDay(), unrestricted, RideTrendConstants.SHARED_TENANT, tenant);
        return byTenant;
    }

    /** Status names of the enum, quoted for an in-list; they are fixed enum names, never caller input. */
    private static String literals(List<RideStatus> statuses) {
        return statuses.stream().map(status -> "'" + status.name() + "'").collect(Collectors.joining(", "));
    }
}
