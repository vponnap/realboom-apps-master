package com.railcab.franchise.adapter.out.persistence;

import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.subscription.DriverFranchiseLookup;
import com.railcab.franchise.domain.subscription.DriverSubscriptionConstants;

/**
 * {@link DriverFranchiseLookup} on {@code franchise_member}: the franchise of the driver's ACTIVE membership of type DRIVER in the
 * organization (D1: at most one; should there ever be more, the latest wins), and only while that franchise is ACTIVE.
 */
@Repository
class JdbcDriverFranchiseLookup implements DriverFranchiseLookup {

    private final NamedParameterJdbcTemplate jdbc;

    JdbcDriverFranchiseLookup(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<String> franchiseOf(String tenantId, String driverUserId) {
        return jdbc.queryForList("""
                select m.franchise_id from franchise_member m join franchise f on f.id = m.franchise_id and f.tenant_id = m.tenant_id
                where m.tenant_id = :t and m.user_id = :driver and m.member_type = :type and m.application_code = :app and m.status = :active
                  and f.status = :franchiseActive
                order by m.onboarded_at desc, m.id limit 1""",
                new MapSqlParameterSource("t", tenantId).addValue("driver", driverUserId)
                        .addValue("type", FranchiseConstants.MEMBER_TYPE_DRIVER).addValue("app", DriverSubscriptionConstants.VERTICAL).addValue("active", FranchiseConstants.MEMBER_ACTIVE)
                        .addValue("franchiseActive", FranchiseConstants.STATUS_ACTIVE), String.class)
                .stream().findFirst();
    }
}
