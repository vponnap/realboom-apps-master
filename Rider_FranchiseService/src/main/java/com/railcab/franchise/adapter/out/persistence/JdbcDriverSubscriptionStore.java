package com.railcab.franchise.adapter.out.persistence;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.subscription.BlockedReason;
import com.railcab.franchise.domain.subscription.CashbackStatus;
import com.railcab.franchise.domain.subscription.ChargeStatus;
import com.railcab.franchise.domain.subscription.DriverSubscription;
import com.railcab.franchise.domain.subscription.DriverSubscriptionStore;
import com.railcab.franchise.domain.subscription.SubscriptionCharge;
import com.railcab.franchise.domain.subscription.SubscriptionStatus;

/**
 * {@link DriverSubscriptionStore} on {@code driver_subscription} and {@code driver_subscription_charge} (V32). Claims take a lease
 * token with {@code for update skip locked}, like the sale outbox, so several instances never work on the same row and a crashed
 * instance's claim runs out. Every statement that names one row filters on the organization.
 */
@Repository
class JdbcDriverSubscriptionStore implements DriverSubscriptionStore {

    private static final String COLUMNS = "id, tenant_id, driver_user_id, franchise_id, plan_id, next_plan_id, status, auto_renew, "
            + "current_period_start, current_period_end, blocked_reason, reminder_sent_for, version, created_at, updated_at";

    private static final String CHARGE_COLUMNS = "id, tenant_id, subscription_id, driver_user_id, franchise_id, plan_id, period_start, "
            + "period_end, amount, currency, cashback_amount, event_id, status, cashback_due_on, cashback_status, cashback_credited_at, "
            + "created_at, charged_at";

    private static final RowMapper<DriverSubscription> ROW = (rs, n) -> new DriverSubscription(rs.getString("id"), rs.getString("tenant_id"),
            rs.getString("driver_user_id"), rs.getString("franchise_id"), rs.getString("plan_id"), rs.getString("next_plan_id"),
            SubscriptionStatus.valueOf(rs.getString("status")), rs.getBoolean("auto_renew"), rs.getObject("current_period_start", LocalDate.class),
            rs.getObject("current_period_end", LocalDate.class), reason(rs.getString("blocked_reason")),
            rs.getObject("reminder_sent_for", LocalDate.class), rs.getLong("version"), instant(rs, "created_at"), instant(rs, "updated_at"));

    private static final RowMapper<SubscriptionCharge> CHARGE = (rs, n) -> new SubscriptionCharge(rs.getString("id"), rs.getString("tenant_id"),
            rs.getString("subscription_id"), rs.getString("driver_user_id"), rs.getString("franchise_id"), rs.getString("plan_id"),
            rs.getObject("period_start", LocalDate.class), rs.getObject("period_end", LocalDate.class), rs.getBigDecimal("amount"),
            rs.getString("currency"), rs.getBigDecimal("cashback_amount"), rs.getString("event_id"), ChargeStatus.valueOf(rs.getString("status")),
            rs.getObject("cashback_due_on", LocalDate.class), CashbackStatus.valueOf(rs.getString("cashback_status")),
            instant(rs, "cashback_credited_at"), instant(rs, "created_at"), instant(rs, "charged_at"));

    private final NamedParameterJdbcTemplate jdbc;

    JdbcDriverSubscriptionStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<DriverSubscription> find(String tenantId, String driverUserId) {
        return jdbc.query("select " + COLUMNS + " from driver_subscription where tenant_id = :t and driver_user_id = :driver",
                new MapSqlParameterSource("t", tenantId).addValue("driver", driverUserId), ROW).stream().findFirst();
    }

    @Override
    public Optional<DriverSubscription> findById(String tenantId, String subscriptionId) {
        return jdbc.query("select " + COLUMNS + " from driver_subscription where tenant_id = :t and id = :id",
                new MapSqlParameterSource("t", tenantId).addValue("id", subscriptionId), ROW).stream().findFirst();
    }

    @Override
    public boolean insert(DriverSubscription s) {
        try {
            jdbc.update("""
                    insert into driver_subscription (id, tenant_id, driver_user_id, franchise_id, plan_id, next_plan_id, status, auto_renew,
                                                     current_period_start, current_period_end, blocked_reason, reminder_sent_for, version,
                                                     created_at, updated_at)
                    values (:id, :t, :driver, :franchise, :plan, :nextPlan, :status, :autoRenew, :start, :end, :reason, :reminded, :version,
                            :created, :updated)""", params(s).addValue("version", s.version()));
            return true;
        } catch (DuplicateKeyException duplicate) {
            return false;
        }
    }

    @Override
    public boolean update(DriverSubscription s) {
        return jdbc.update("""
                update driver_subscription set franchise_id = :franchise, plan_id = :plan, next_plan_id = :nextPlan, status = :status,
                       auto_renew = :autoRenew, current_period_start = :start, current_period_end = :end, blocked_reason = :reason,
                       reminder_sent_for = :reminded, version = version + 1, updated_at = :updated, lease_until = null, lease_token = null
                where tenant_id = :t and id = :id and version = :version""", params(s).addValue("version", s.version())) == 1;
    }

    @Override
    public void release(String tenantId, String subscriptionId) {
        jdbc.update("update driver_subscription set lease_until = null, lease_token = null where tenant_id = :t and id = :id",
                new MapSqlParameterSource("t", tenantId).addValue("id", subscriptionId));
    }

    @Override
    public Paging.Result<DriverSubscription> list(String tenantId, SubscriptionStatus status, String franchiseId, String driverUserId,
                                                  Paging.Query page) {
        StringBuilder where = new StringBuilder(" where tenant_id = :t");
        MapSqlParameterSource params = new MapSqlParameterSource("t", tenantId);
        if (status != null) {
            where.append(" and status = :status");
            params.addValue("status", status.name());
        }
        if (franchiseId != null) {
            where.append(" and franchise_id = :franchise");
            params.addValue("franchise", franchiseId);
        }
        if (driverUserId != null) {
            where.append(" and driver_user_id = :driver");
            params.addValue("driver", driverUserId);
        }
        Long total = jdbc.queryForObject("select count(*) from driver_subscription" + where, params, Long.class);
        List<DriverSubscription> rows = jdbc.query("select " + COLUMNS + " from driver_subscription" + where
                        + " order by updated_at desc, id limit :size offset :offset",
                params.addValue("size", page.size()).addValue("offset", page.offset()), ROW);
        return new Paging.Result<>(rows, page.page(), page.size(), total == null ? 0 : total);
    }

    @Override
    public List<DriverSubscription> claimRenewals(LocalDate today, Instant blockedBefore, Instant now, Duration lease, int max) {
        String token = UUID.randomUUID().toString();
        jdbc.update("""
                update driver_subscription set lease_until = :until, lease_token = :token
                where id in (select id from driver_subscription
                             where auto_renew
                               and ((status = 'ACTIVE' and current_period_end <= :today)
                                    or (status = 'BLOCKED_DUES' and updated_at <= :blockedBefore))
                               and (lease_until is null or lease_until < :now)
                             order by current_period_end nulls first, id limit :max for update skip locked)""",
                new MapSqlParameterSource("until", Timestamp.from(now.plus(lease))).addValue("token", token)
                        .addValue("today", Date.valueOf(today)).addValue("blockedBefore", Timestamp.from(blockedBefore))
                        .addValue("now", Timestamp.from(now)).addValue("max", max));
        return jdbc.query("select " + COLUMNS + " from driver_subscription where lease_token = :token order by id",
                new MapSqlParameterSource("token", token), ROW);
    }

    @Override
    public List<DriverSubscription> claimReminders(LocalDate periodEnd, Instant now, Duration lease, int max) {
        String token = UUID.randomUUID().toString();
        jdbc.update("""
                update driver_subscription set lease_until = :until, lease_token = :token
                where id in (select id from driver_subscription
                             where status = 'ACTIVE' and current_period_end = :end
                               and (reminder_sent_for is null or reminder_sent_for <> :end)
                               and (lease_until is null or lease_until < :now)
                             order by id limit :max for update skip locked)""",
                new MapSqlParameterSource("until", Timestamp.from(now.plus(lease))).addValue("token", token)
                        .addValue("end", Date.valueOf(periodEnd)).addValue("now", Timestamp.from(now)).addValue("max", max));
        return jdbc.query("select " + COLUMNS + " from driver_subscription where lease_token = :token order by id",
                new MapSqlParameterSource("token", token), ROW);
    }

    @Override
    public Optional<SubscriptionCharge> findCharge(String tenantId, String subscriptionId, LocalDate periodStart) {
        return jdbc.query("select " + CHARGE_COLUMNS + " " + """
                 from driver_subscription_charge where tenant_id = :t and subscription_id = :sub and period_start = :start""",
                new MapSqlParameterSource("t", tenantId).addValue("sub", subscriptionId).addValue("start", Date.valueOf(periodStart)), CHARGE)
                .stream().findFirst();
    }

    @Override
    public boolean insertCharge(SubscriptionCharge c) {
        try {
            jdbc.update("""
                    insert into driver_subscription_charge (id, tenant_id, subscription_id, driver_user_id, franchise_id, plan_id, period_start,
                                                            period_end, amount, currency, cashback_amount, event_id, status, cashback_due_on,
                                                            cashback_status, cashback_credited_at, created_at, charged_at)
                    values (:id, :t, :sub, :driver, :franchise, :plan, :start, :end, :amount, :currency, :cashback, :event, :status, :due,
                            :cashbackStatus, :credited, :created, :charged)""", chargeParams(c));
            return true;
        } catch (DuplicateKeyException duplicate) {
            return false;
        }
    }

    @Override
    public void updateCharge(SubscriptionCharge c) {
        jdbc.update("""
                update driver_subscription_charge set status = :status, cashback_status = :cashbackStatus, cashback_credited_at = :credited,
                       charged_at = :charged, lease_until = null, lease_token = null
                where tenant_id = :t and id = :id""", chargeParams(c));
    }

    @Override
    public void releaseCharge(String tenantId, String chargeId) {
        jdbc.update("update driver_subscription_charge set lease_until = null, lease_token = null where tenant_id = :t and id = :id",
                new MapSqlParameterSource("t", tenantId).addValue("id", chargeId));
    }

    @Override
    public Paging.Result<SubscriptionCharge> charges(String tenantId, String subscriptionId, Paging.Query page) {
        MapSqlParameterSource params = new MapSqlParameterSource("t", tenantId).addValue("sub", subscriptionId);
        Long total = jdbc.queryForObject("select count(*) from driver_subscription_charge where tenant_id = :t and subscription_id = :sub",
                params, Long.class);
        List<SubscriptionCharge> rows = jdbc.query("select " + CHARGE_COLUMNS + " " + """
                 from driver_subscription_charge where tenant_id = :t and subscription_id = :sub
                order by period_start desc, id limit :size offset :offset""",
                params.addValue("size", page.size()).addValue("offset", page.offset()), CHARGE);
        return new Paging.Result<>(rows, page.page(), page.size(), total == null ? 0 : total);
    }

    @Override
    public List<SubscriptionCharge> claimCashbacks(LocalDate today, Instant now, Duration lease, int max) {
        String token = UUID.randomUUID().toString();
        jdbc.update("""
                update driver_subscription_charge set lease_until = :until, lease_token = :token
                where id in (select id from driver_subscription_charge
                             where cashback_status = 'PENDING' and cashback_due_on <= :today and status <> 'FAILED'
                               and (lease_until is null or lease_until < :now)
                             order by cashback_due_on, id limit :max for update skip locked)""",
                new MapSqlParameterSource("until", Timestamp.from(now.plus(lease))).addValue("token", token)
                        .addValue("today", Date.valueOf(today)).addValue("now", Timestamp.from(now)).addValue("max", max));
        return jdbc.query("select " + CHARGE_COLUMNS + " from driver_subscription_charge where lease_token = :token order by id",
                new MapSqlParameterSource("token", token), CHARGE);
    }

    private static MapSqlParameterSource params(DriverSubscription s) {
        return new MapSqlParameterSource("id", s.id()).addValue("t", s.tenantId()).addValue("driver", s.driverUserId())
                .addValue("franchise", s.franchiseId(), Types.VARCHAR).addValue("plan", s.planId())
                .addValue("nextPlan", s.nextPlanId(), Types.VARCHAR).addValue("status", s.status().name())
                .addValue("autoRenew", s.autoRenew()).addValue("start", date(s.currentPeriodStart()), Types.DATE)
                .addValue("end", date(s.currentPeriodEnd()), Types.DATE)
                .addValue("reason", s.blockedReason() == null ? null : s.blockedReason().name(), Types.VARCHAR)
                .addValue("reminded", date(s.reminderSentFor()), Types.DATE)
                .addValue("created", Timestamp.from(s.createdAt())).addValue("updated", Timestamp.from(s.updatedAt()));
    }

    private static MapSqlParameterSource chargeParams(SubscriptionCharge c) {
        return new MapSqlParameterSource("id", c.id()).addValue("t", c.tenantId()).addValue("sub", c.subscriptionId())
                .addValue("driver", c.driverUserId()).addValue("franchise", c.franchiseId(), Types.VARCHAR).addValue("plan", c.planId())
                .addValue("start", Date.valueOf(c.periodStart())).addValue("end", Date.valueOf(c.periodEnd())).addValue("amount", c.amount())
                .addValue("currency", c.currency()).addValue("cashback", c.cashbackAmount()).addValue("event", c.eventId())
                .addValue("status", c.status().name()).addValue("due", Date.valueOf(c.cashbackDueOn()))
                .addValue("cashbackStatus", c.cashbackStatus().name())
                .addValue("credited", timestamp(c.cashbackCreditedAt()), Types.TIMESTAMP)
                .addValue("created", Timestamp.from(c.createdAt()))
                .addValue("charged", timestamp(c.chargedAt()), Types.TIMESTAMP);
    }

    private static Date date(LocalDate day) {
        return day == null ? null : Date.valueOf(day);
    }

    private static Timestamp timestamp(Instant at) {
        return at == null ? null : Timestamp.from(at);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static BlockedReason reason(String value) {
        return value == null ? null : BlockedReason.valueOf(value);
    }
}
