package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.util.Locale;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.commission.ProviderFranchiseStore;

/**
 * The franchise of a driver, read from {@code franchise_member} (member type DRIVER, status ACTIVE) joined to an ACTIVE
 * {@code franchise} of the same organization. Every query filters on the organization. Should a user ever have more than one such
 * membership, the most recently onboarded one is taken, so the answer is stable.
 */
@Repository
class JdbcProviderFranchiseStore implements ProviderFranchiseStore {

    private final NamedParameterJdbcTemplate jdbc;

    JdbcProviderFranchiseStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<String> activeDriverFranchise(String tenantId, String userId, String applicationCode) {
        if (tenantId == null || userId == null || userId.isBlank() || applicationCode == null || applicationCode.isBlank()) {
            return Optional.empty();
        }
        return jdbc.query("""
                select m.franchise_id from franchise_member m
                join franchise f on f.id = m.franchise_id and f.tenant_id = m.tenant_id
                where m.tenant_id = :t and m.user_id = :user and m.member_type = :type and m.status = :active
                  and m.application_code = :app and f.status = :franchiseActive
                order by m.onboarded_at desc, m.id
                limit 1""",
                tenant(tenantId).addValue("user", userId.trim()).addValue("type", FranchiseConstants.MEMBER_TYPE_DRIVER)
                        .addValue("active", FranchiseConstants.MEMBER_ACTIVE)
                        .addValue("app", applicationCode.trim().toUpperCase(Locale.ROOT))
                        .addValue("franchiseActive", FranchiseConstants.STATUS_ACTIVE),
                (rs, i) -> rs.getString("franchise_id")).stream().findFirst();
    }
}
