package com.railcab.wallet.adapter.out.persistence.jdbc;

import com.railcab.wallet.adapter.out.persistence.JdbcValues;
import com.railcab.wallet.adapter.out.persistence.PersistenceSql;
import com.railcab.wallet.domain.model.AgentLink;
import com.railcab.wallet.domain.model.LinkSource;
import com.railcab.wallet.domain.model.LinkStatus;
import com.railcab.wallet.domain.port.AgentLinkRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * PostgreSQL adapter of {@link AgentLinkRepository}. The "one ACTIVE link per customer" rule is enforced by the
 * partial unique index; inserts use {@code ON CONFLICT ... DO NOTHING} so a lost race never aborts the caller's
 * transaction.
 */
@Component
public class AgentLinkJdbcAdapter implements AgentLinkRepository {

    /** Maps one {@code agent_customer_link} row. */
    static final RowMapper<AgentLink> ROW = (rs, n) -> new AgentLink(JdbcValues.uuid(rs, "id"),
            rs.getString("tenant_id"), rs.getString("customer_user_id"), rs.getString("agent_user_id"),
            rs.getString("app_code"), LinkSource.valueOf(rs.getString("source")),
            LinkStatus.valueOf(rs.getString("status")), JdbcValues.instant(rs, "linked_at"),
            JdbcValues.instant(rs, "ended_at"), rs.getString("ended_by"));

    private final JdbcTemplate jdbc;

    public AgentLinkJdbcAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<AgentLink> findActive(String tenantId, String customerUserId) {
        return jdbc.query(PersistenceSql.LINK_ACTIVE, ROW, tenantId, customerUserId).stream().findFirst();
    }

    @Override
    public boolean insertIfNoActive(AgentLink link) {
        return jdbc.update(PersistenceSql.LINK_INSERT_IF_NO_ACTIVE, link.id(), link.tenantId(), link.customerUserId(),
                link.agentUserId(), link.appCode(), link.source().name(), link.status().name(),
                JdbcValues.ts(link.linkedAt()), JdbcValues.ts(link.endedAt()), link.endedBy()) == 1;
    }

    @Override
    public Optional<AgentLink> findById(UUID id) {
        return jdbc.query(PersistenceSql.LINK_BY_ID, ROW, id).stream().findFirst();
    }

    @Override
    public void update(AgentLink link) {
        jdbc.update(PersistenceSql.LINK_UPDATE, link.status().name(), JdbcValues.ts(link.endedAt()), link.endedBy(),
                link.id());
    }
}
