package com.railcab.franchise.adapter.out.persistence;

import java.sql.Timestamp;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.attribution.AttributionSource;
import com.railcab.franchise.domain.attribution.CustomerAttribution;
import com.railcab.franchise.domain.attribution.CustomerAttributionStore;

/**
 * {@link CustomerAttributionStore} on {@code customer_attribution} (V27). Every statement filters on the organization. The upsert
 * fills only empty columns in the database itself, so two calls racing for the same customer can never overwrite each other.
 */
@Repository
class JdbcCustomerAttributionStore implements CustomerAttributionStore {

    private static final String COLUMNS = "tenant_id, application_code, customer_user_id, franchise_id, agent_user_id, referrer_user_id,"
            + " source, attributed_at, updated_at";

    private static final RowMapper<CustomerAttribution> ROW = (rs, n) -> new CustomerAttribution(rs.getString("tenant_id"),
            rs.getString("application_code"), rs.getString("customer_user_id"), rs.getString("franchise_id"), rs.getString("agent_user_id"),
            rs.getString("referrer_user_id"), AttributionSource.valueOf(rs.getString("source")), rs.getTimestamp("attributed_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    JdbcCustomerAttributionStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<CustomerAttribution> find(String tenantId, String applicationCode, String customerUserId) {
        return jdbc.query("select " + COLUMNS + " from customer_attribution where tenant_id = :t and application_code = :app"
                        + " and customer_user_id = :customer",
                new MapSqlParameterSource("t", tenantId).addValue("app", applicationCode).addValue("customer", customerUserId), ROW)
                .stream().findFirst();
    }

    @Override
    public CustomerAttribution upsert(CustomerAttribution a) {
        return jdbc.queryForObject("""
                insert into customer_attribution (tenant_id, application_code, customer_user_id, franchise_id, agent_user_id,
                                                  referrer_user_id, source, attributed_at, updated_at)
                values (:t, :app, :customer, :franchise, :agent, :referrer, :source, :attributedAt, :updatedAt)
                on conflict (tenant_id, application_code, customer_user_id) do update set
                    franchise_id = coalesce(customer_attribution.franchise_id, excluded.franchise_id),
                    agent_user_id = coalesce(customer_attribution.agent_user_id, excluded.agent_user_id),
                    referrer_user_id = coalesce(customer_attribution.referrer_user_id, excluded.referrer_user_id),
                    updated_at = excluded.updated_at
                returning\s""" + COLUMNS,
                new MapSqlParameterSource("t", a.tenantId()).addValue("app", a.applicationCode()).addValue("customer", a.customerUserId())
                        .addValue("franchise", a.franchiseId()).addValue("agent", a.agentUserId()).addValue("referrer", a.referrerUserId())
                        .addValue("source", a.source().name()).addValue("attributedAt", Timestamp.from(a.attributedAt()))
                        .addValue("updatedAt", Timestamp.from(a.updatedAt())), ROW);
    }
}
