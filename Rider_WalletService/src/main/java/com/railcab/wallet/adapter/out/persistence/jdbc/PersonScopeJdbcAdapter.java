package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.railcab.wallet.domain.port.PersonScope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** PostgreSQL adapter of {@link PersonScope}: every place the wallet stores a person's id, filtered by organization. */
@Component
public class PersonScopeJdbcAdapter implements PersonScope {

    private static final String SOURCES = "SELECT owner_id AS id FROM ledger_account WHERE tenant_id = :t "
            + "UNION SELECT initiated_by_user_id FROM journal WHERE tenant_id = :t "
            + "UNION SELECT subject_user_id FROM journal WHERE tenant_id = :t AND subject_user_id IS NOT NULL "
            + "UNION SELECT raised_by FROM wallet_dispute WHERE tenant_id = :t "
            + "UNION SELECT resolved_by FROM wallet_dispute WHERE tenant_id = :t AND resolved_by IS NOT NULL "
            + "UNION SELECT subject_user_id FROM wallet_dispute WHERE tenant_id = :t AND subject_user_id IS NOT NULL "
            + "UNION SELECT collector_user_id FROM cash_handover WHERE tenant_id = :t "
            + "UNION SELECT decided_by FROM cash_handover WHERE tenant_id = :t AND decided_by IS NOT NULL "
            + "UNION SELECT closed_by FROM wallet_period_close WHERE tenant_id = :t "
            + "UNION SELECT actor FROM wallet_treasury_entry WHERE tenant_id = :t "
            + "UNION SELECT acknowledged_by FROM wallet_alert WHERE tenant_id = :t AND acknowledged_by IS NOT NULL "
            + "UNION SELECT updated_by FROM wallet_alert_settings WHERE tenant_id = :t AND updated_by IS NOT NULL";

    private final org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate jdbc;

    public PersonScopeJdbcAdapter(JdbcTemplate jdbc) {
        this.jdbc = new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc);
    }

    @Override
    public Set<String> known(String tenantId, Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Set.of();
        }
        List<String> ids = new ArrayList<>(userIds);
        List<String> found = jdbc.queryForList("SELECT id FROM (" + SOURCES + ") people WHERE id IN (:ids)",
                new org.springframework.jdbc.core.namedparam.MapSqlParameterSource().addValue("t", tenantId).addValue("ids", ids), String.class);
        return new HashSet<>(found);
    }
}
