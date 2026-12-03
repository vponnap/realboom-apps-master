package com.railcab.franchise.adapter.out.persistence;

import static com.railcab.franchise.adapter.out.persistence.SqlParams.now;
import static com.railcab.franchise.adapter.out.persistence.SqlParams.tenant;

import java.time.Clock;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.named.PlanLinkStore;
import com.railcab.franchise.domain.named.PlanLinks;

/** Which named plans the applications of franchises follow, in {@code franchise_plan_link}. Every query filters on the organization. */
@Repository
class JdbcPlanLinkStore implements PlanLinkStore {

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    JdbcPlanLinkStore(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public void link(String tenantId, String franchiseId, String applicationCode, PlanLinks links, String actorUserId) {
        if (links == null || links.isEmpty()) {
            return;
        }
        for (NamedPlanKind kind : NamedPlanKind.values()) {
            String code = links.code(kind);
            if (code == null) {
                continue;
            }
            jdbc.update("""
                    insert into franchise_plan_link (tenant_id, franchise_id, application_code, kind, plan_code, created_by, created_at)
                    values (:t, :franchise, :app, :kind, :code, :actor, :now)
                    on conflict (tenant_id, franchise_id, application_code, kind) do update set plan_code = excluded.plan_code""",
                    key(tenantId, franchiseId, applicationCode).addValue("kind", kind.name()).addValue("code", code)
                            .addValue("actor", actorUserId).addValue("now", now(clock)));
        }
    }

    @Override
    public Optional<String> find(String tenantId, String franchiseId, String applicationCode, NamedPlanKind kind) {
        return jdbc.queryForList("""
                select plan_code from franchise_plan_link
                where tenant_id = :t and franchise_id = :franchise and application_code = :app and kind = :kind""",
                key(tenantId, franchiseId, applicationCode).addValue("kind", kind.name()), String.class).stream().findFirst();
    }

    @Override
    public PlanLinks find(String tenantId, String franchiseId, String applicationCode) {
        Map<NamedPlanKind, String> codes = new EnumMap<>(NamedPlanKind.class);
        jdbc.query("""
                select kind, plan_code from franchise_plan_link where tenant_id = :t and franchise_id = :franchise and application_code = :app""",
                key(tenantId, franchiseId, applicationCode), rs -> {
                    codes.put(NamedPlanKind.valueOf(rs.getString("kind")), rs.getString("plan_code"));
                });
        return new PlanLinks(codes.get(NamedPlanKind.FEE_SCHEDULE), codes.get(NamedPlanKind.COMMISSION_PLAN), codes.get(NamedPlanKind.REFERRAL_PLAN));
    }

    private static MapSqlParameterSource key(String tenantId, String franchiseId, String applicationCode) {
        return tenant(tenantId).addValue("franchise", franchiseId == null ? "" : franchiseId)
                .addValue("app", applicationCode == null ? "" : applicationCode.trim().toUpperCase(Locale.ROOT));
    }
}
