package com.railcab.config.setting;

import com.railcab.config.metrics.MetricsConstants;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionOperations;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.config.changerequest.ChangeRequestGateway;
import com.railcab.config.city.persistence.ConfigCity;
import com.railcab.config.city.repository.ConfigCityRepository;
import com.railcab.config.common.ConfigException;
import com.railcab.config.config.ConfigServiceProperties;
import com.railcab.config.definition.model.Risk;
import com.railcab.config.definition.persistence.ConfigDefinition;
import com.railcab.config.definition.repository.ConfigDefinitionRepository;
import com.railcab.config.metrics.ConfigMetrics;
import com.railcab.config.outbox.ConfigOutboxService;
import com.railcab.config.security.TenantAccess;
import com.railcab.config.setting.ChangeModels.Actor;
import com.railcab.config.setting.ChangeModels.ApplyCommand;
import com.railcab.config.setting.ChangeModels.ChangeOutcome;
import com.railcab.config.setting.SettingSnapshots.State;
import com.railcab.config.setting.model.ChangeAction;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.model.ValueStatus;
import com.railcab.config.setting.persistence.ConfigValue;
import com.railcab.config.setting.persistence.ConfigValueHistory;
import com.railcab.config.setting.repository.ConfigValueHistoryRepository;
import com.railcab.config.setting.repository.ConfigValueRepository;
import com.railcab.config.setting.repository.ConfigVersionCounterRepository;

/**
 * All changes to setting values go through here.
 *
 * <p><b>Asking</b> ({@link #set}, {@link #remove}, {@link #rollback}): validates the request against the
 * definition, then either applies it now (LOW risk) or sends it to maker-checker (HIGH risk) and returns
 * PENDING_APPROVAL without touching the value.
 *
 * <p><b>Applying</b> ({@link #apply}): one transaction that takes a version from the global counter FIRST (its row
 * lock serialises all appliers, so the checks below see every earlier committed change and versions are handed
 * out in commit order), then checks idempotency and staleness, writes the value row, the history row and the
 * outbox event. A future {@code effectiveFrom} stores the change as pending instead; {@link #activatePending}
 * applies it when due.
 *
 * <p>Logs carry key, scope and version only, never values.
 */
@Service
public class SettingChangeService {
    private static final Logger log = LoggerFactory.getLogger(SettingChangeService.class);

    private final ConfigDefinitionRepository definitions;
    private final ConfigValueRepository values;
    private final ConfigValueHistoryRepository history;
    private final ConfigVersionCounterRepository counter;
    private final ConfigCityRepository cities;
    private final ConfigOutboxService outbox;
    private final ChangeRequestGateway gateway;
    private final ConfigValueValidator validator;
    private final SettingSnapshots snapshots;
    private final ConfigServiceProperties properties;
    private final ConfigMetrics metrics;
    private final Clock clock;
    private final TransactionOperations tx;

    public SettingChangeService(ConfigDefinitionRepository definitions, ConfigValueRepository values,
                                ConfigValueHistoryRepository history, ConfigVersionCounterRepository counter,
                                ConfigCityRepository cities, ConfigOutboxService outbox, ChangeRequestGateway gateway,
                                ConfigValueValidator validator, SettingSnapshots snapshots,
                                ConfigServiceProperties properties, ConfigMetrics metrics, Clock clock,
                                TransactionOperations tx) {
        this.definitions = definitions;
        this.values = values;
        this.history = history;
        this.counter = counter;
        this.cities = cities;
        this.outbox = outbox;
        this.gateway = gateway;
        this.validator = validator;
        this.snapshots = snapshots;
        this.properties = properties;
        this.metrics = metrics;
        this.clock = clock;
        this.tx = tx;
    }

    // ------------------------------------------------------------------ asking

    /** Sets a value (LOW: applied now or scheduled; HIGH: submitted for approval). */
    public ChangeOutcome set(String key, ScopeType scope, String cityCode, String value, String reason,
                             Instant effectiveFrom, Actor actor) {
        return guarded(() -> {
            ConfigDefinition def = requireActive(key);
            String scopeId = scopeId(def, scope, cityCode, true);
            String normalized = validator.validate(def, value);
            return propose(def, scope, scopeId, ChangeAction.SET, normalized, requireReason(reason), effectiveFrom, actor,
                    TenantAccess.stamp());
        });
    }

    /** Removes an override (or the global value, which falls back to the catalog default). */
    public ChangeOutcome remove(String key, ScopeType scope, String cityCode, String reason, Actor actor) {
        return guarded(() -> {
            ConfigDefinition def = requireActive(key);
            String scopeId = scopeId(def, scope, cityCode, false);
            return propose(def, scope, scopeId, ChangeAction.REMOVE, null, requireReason(reason), null, actor,
                    TenantAccess.stamp());
        });
    }

    /**
     * Restores the value the scope had AFTER the given history row ({@code historyId}) or after the given global
     * version ({@code toVersion}: the newest history row of the scope at or below it; none means "no override").
     */
    public ChangeOutcome rollback(String key, ScopeType scope, String cityCode, Long toVersion, Long historyId,
                                  String reason, Actor actor) {
        return guarded(() -> {
            ConfigDefinition def = requireActive(key);
            String scopeId = scopeId(def, scope, cityCode, false);
            if ((toVersion == null) == (historyId == null)) {
                throw new ConfigException("Give exactly one of toVersion or historyId");
            }
            String target;
            String tenantId = TenantAccess.stamp();
            if (historyId != null) {
                ConfigValueHistory h = history.findById(historyId)
                        .orElseThrow(() -> ConfigException.notFound("History entry not found"));
                if (!h.getSettingKey().equals(key) || h.getScopeType() != scope || !h.getScopeId().equals(scopeId)
                        || !Objects.equals(h.getTenantId(), tenantId)) {
                    throw new ConfigException("The history entry does not belong to this setting and scope");
                }
                target = h.getNewValue();
            } else {
                target = history.findLatestUpTo(key, scope, scopeId, toVersion, tenantId).map(ConfigValueHistory::getNewValue).orElse(null);
            }
            if (target != null) {
                scopeId(def, scope, cityCode, true);
                target = validator.validate(def, target);
            }
            return propose(def, scope, scopeId, ChangeAction.ROLLBACK, target, requireReason(reason), null, actor, tenantId);
        });
    }

    private ChangeOutcome propose(ConfigDefinition def, ScopeType scope, String scopeId, ChangeAction action,
                                  String newValue, String reason, Instant effectiveFrom, Actor actor, String tenantId) {
        State state = snapshots.current(def.getSettingKey(), scope, scopeId, tenantId);
        if (newValue == null) {
            if (state.value() == null && !state.hasPending()) {
                throw new ConfigException(scope == ScopeType.CITY
                        ? "There is no override for this city to remove" : "There is no stored global value to remove");
            }
        } else if (newValue.equals(state.value())) {
            throw new ConfigException("The value is unchanged");
        }
        Instant now = clock.instant();
        Instant effective = effectiveFrom != null && effectiveFrom.isAfter(now) ? effectiveFrom : null;
        if (def.getRisk() == Risk.HIGH && properties.getMakerChecker().isEnabled()) {
            return submitForApproval(def, scope, scopeId, action, newValue, reason, effective, state, actor, tenantId);
        }
        if (def.getRisk() == Risk.HIGH) {
            log.warn("config.change.high-risk-without-approval key={} scope={} reason=maker-checker-disabled",
                    def.getSettingKey(), scope);
        }
        return apply(new ApplyCommand(def.getSettingKey(), scope, scopeId, action, newValue, reason, actor.userId(),
                null, null, effective, null, tenantId));
    }

    private ChangeOutcome submitForApproval(ConfigDefinition def, ScopeType scope, String scopeId, ChangeAction action,
                                            String newValue, String reason, Instant effective, State state, Actor actor,
                                            String tenantId) {
        String key = def.getSettingKey();
        String base = properties.getCallbackBaseUrl();
        if (base == null || base.isBlank()) {
            throw ConfigException.unavailable("The approval callback address is not configured. Nothing was changed.");
        }
        ObjectNode before = snapshots.node(key, scope, scopeId, state.value(), state.version(), tenantId);
        ObjectNode after = snapshots.node(key, scope, scopeId, newValue, state.version(), tenantId);
        after.put(SettingConstants.SNAPSHOT_ACTION, action.name());
        after.put(SettingConstants.SNAPSHOT_REASON, reason);
        after.put(SettingConstants.SNAPSHOT_MAKER, actor.userId());
        if (effective != null) {
            after.put(SettingConstants.SNAPSHOT_EFFECTIVE_FROM, effective.toString());
        }
        String subjectId = key + SettingConstants.SUBJECT_ID_SEPARATOR + scope.name() + SettingConstants.SUBJECT_ID_SEPARATOR
                + (scope == ScopeType.CITY ? scopeId : "");
        var submission = new ChangeRequestGateway.Submission(SettingConstants.SUBJECT_TYPE, subjectId, "Change " + key,
                "Scope " + scope + (scope == ScopeType.CITY ? " " + scopeId : "") + ", action " + action
                        + (effective != null ? ", effective " + effective : ""),
                snapshots.map(before), snapshots.map(after),
                base.trim().replaceAll("/+$", "") + SettingConstants.APPLY_PATH, reason);
        ChangeRequestGateway.SubmittedChangeRequest created = gateway.submit(submission, actor.bearerToken());
        metrics.submittedForApproval();
        log.info("config.change.submitted key={} scope={} changeRequestId={}", key, scope, created.id());
        return new ChangeOutcome(ChangeOutcome.Status.PENDING_APPROVAL, null, created.id(), effective);
    }

    // ---------------------------------------------------------------- applying

    /** Applies (or schedules) one change in a single transaction; see the class comment. */
    public ChangeOutcome apply(ApplyCommand command) {
        return guarded(() -> tx.execute(status -> doApply(command, status)));
    }

    private ChangeOutcome doApply(ApplyCommand c, TransactionStatus status) {
        long version = counter.next(); // takes the global lock; keep this first
        if (c.changeRequestId() != null) {
            Optional<ConfigValueHistory> done = history.findByChangeRequestId(c.changeRequestId());
            if (done.isPresent()) {
                status.setRollbackOnly();
                return new ChangeOutcome(ChangeOutcome.Status.APPLIED, done.get().getVersion(), c.changeRequestId(), null);
            }
            Optional<ConfigValue> waiting = values.findByPendingChangeRequestId(c.changeRequestId());
            if (waiting.isPresent()) {
                status.setRollbackOnly();
                return new ChangeOutcome(ChangeOutcome.Status.SCHEDULED, null, c.changeRequestId(),
                        waiting.get().getPendingEffectiveFrom());
            }
        }
        ConfigDefinition def = definitions.findByKey(c.key()).filter(ConfigDefinition::isActive)
                .orElseThrow(() -> new ConfigException("Setting " + c.key() + " is no longer managed"));
        boolean setting = c.action() != ChangeAction.REMOVE && c.newValue() != null;
        if (c.action() == ChangeAction.REMOVE && c.newValue() != null) {
            throw new ConfigException("A removal cannot carry a value");
        }
        if (c.action() == ChangeAction.SET && c.newValue() == null) {
            throw new ConfigException("A value is required");
        }
        scopeId(def, c.scope(), c.scope() == ScopeType.CITY ? c.scopeId() : null, setting, c.tenantId());
        String normalized = setting ? validator.validate(def, c.newValue()) : null;
        ConfigValue row = values.find(c.key(), c.scope(), c.scopeId(), c.tenantId()).orElse(null);
        if (c.expectedBeforeHash() != null) {
            State now = snapshots.of(row, c.key(), c.scope(), c.scopeId(), c.tenantId());
            if (!snapshots.hash(c.key(), c.scope(), c.scopeId(), now, c.tenantId()).equals(c.expectedBeforeHash())) {
                metrics.stale();
                throw ConfigException.conflict("The setting changed after the request was made");
            }
        }
        Instant now = clock.instant();
        if (c.effectiveFrom() != null && c.effectiveFrom().isAfter(now)) {
            schedule(c, row, normalized);
            log.info("config.change.scheduled key={} scope={} effectiveFrom={}", c.key(), c.scope(), c.effectiveFrom());
            return new ChangeOutcome(ChangeOutcome.Status.SCHEDULED, null, c.changeRequestId(), c.effectiveFrom());
        }
        String old = row != null && row.isInForce() ? row.getValue() : null;
        if (normalized != null) {
            if (row == null) {
                row = newRow(c.key(), c.scope(), c.scopeId(), c.tenantId());
            }
            row.setValue(normalized);
            row.setStatus(ValueStatus.ACTIVE);
            row.setVersion(version);
            row.setEffectiveFrom(now);
            row.setSetBy(c.maker());
            row.setReason(c.reason());
            values.save(row);
        } else if (row != null) {
            values.delete(row);
        } else {
            throw new ConfigException("There is nothing to remove");
        }
        writeHistory(c.key(), c.scope(), c.scopeId(), c.tenantId(), version, old, normalized, c.action(), c.reason(),
                c.maker(), c.checker(), c.changeRequestId(), now, now);
        outbox.recordChange(version, List.of(c.key()), c.scope(), c.scopeId());
        metrics.applied(def.getRisk().name(), c.action().name());
        log.info("config.change.applied key={} scope={} scopeId={} version={} action={}", c.key(), c.scope(), c.scopeId(),
                version, c.action());
        return new ChangeOutcome(ChangeOutcome.Status.APPLIED, version, c.changeRequestId(), now);
    }

    private void schedule(ApplyCommand c, ConfigValue row, String normalized) {
        ConfigValue target = row != null ? row : newRow(c.key(), c.scope(), c.scopeId(), c.tenantId());
        if (row == null) {
            target.setStatus(ValueStatus.SCHEDULED);
        }
        target.setPendingAction(c.action());
        target.setPendingValue(normalized);
        target.setPendingEffectiveFrom(c.effectiveFrom());
        target.setPendingReason(c.reason());
        target.setPendingMaker(c.maker());
        target.setPendingChecker(c.checker());
        target.setPendingChangeRequestId(c.changeRequestId());
        values.save(target);
    }

    /**
     * Applies the pending change of one row if it is due. Safe to call repeatedly and from several instances: the
     * counter lock serialises them and the row is re-read after it.
     *
     * @return true when a change was activated
     */
    public boolean activatePending(String key, ScopeType scope, String scopeId) {
        return activatePending(key, scope, scopeId, null);
    }

    /** As {@link #activatePending(String, ScopeType, String)} for the row of one organization (null = the shared row). */
    public boolean activatePending(String key, ScopeType scope, String scopeId, String tenantId) {
        Boolean activated = tx.execute(status -> {
            long version = counter.next();
            ConfigValue row = values.find(key, scope, scopeId, tenantId).orElse(null);
            Instant now = clock.instant();
            if (row == null || !row.hasPending() || row.getPendingEffectiveFrom().isAfter(now)) {
                status.setRollbackOnly();
                return false;
            }
            ChangeAction pendingAction = row.getPendingAction();
            String pendingValue = row.getPendingValue();
            Instant due = row.getPendingEffectiveFrom();
            String reason = row.getPendingReason();
            String maker = row.getPendingMaker();
            String checker = row.getPendingChecker();
            String changeRequestId = row.getPendingChangeRequestId();
            String old = row.isInForce() ? row.getValue() : null;
            Optional<ConfigDefinition> def = definitions.findByKey(key).filter(ConfigDefinition::isActive);
            String normalized = pendingValue;
            if (pendingValue != null) {
                try {
                    normalized = def.map(d -> validator.validate(d, pendingValue)).orElseThrow(
                            () -> new ConfigException("Setting is no longer managed"));
                } catch (ConfigException e) {
                    log.warn("config.activation.dropped key={} scope={} reason=no-longer-valid", key, scope);
                    row.clearPending();
                    if (!row.isInForce()) {
                        values.delete(row);
                    } else {
                        values.save(row);
                    }
                    return false;
                }
            }
            if (normalized != null) {
                row.setValue(normalized);
                row.setStatus(ValueStatus.ACTIVE);
                row.setVersion(version);
                row.setEffectiveFrom(due);
                row.setSetBy(maker);
                row.setReason(reason);
                row.clearPending();
                values.save(row);
            } else {
                values.delete(row);
            }
            writeHistory(key, scope, scopeId, tenantId, version, old, normalized, ChangeAction.SCHEDULED_ACTIVATED, reason,
                    maker, checker, changeRequestId, due, now);
            outbox.recordChange(version, List.of(key), scope, scopeId);
            metrics.applied(def.map(d -> d.getRisk().name()).orElse(Risk.LOW.name()), ChangeAction.SCHEDULED_ACTIVATED.name());
            log.info("config.change.activated key={} scope={} scopeId={} version={} pendingAction={}", key, scope, scopeId,
                    version, pendingAction);
            return true;
        });
        return Boolean.TRUE.equals(activated);
    }

    private void writeHistory(String key, ScopeType scope, String scopeId, String tenantId, long version, String oldValue,
                              String newValue, ChangeAction action, String reason, String maker, String checker,
                              String changeRequestId, Instant effectiveFrom, Instant createdAt) {
        ConfigValueHistory h = new ConfigValueHistory();
        h.setTenantId(tenantId);
        h.setSettingKey(key);
        h.setScopeType(scope);
        h.setScopeId(scopeId);
        h.setVersion(version);
        h.setOldValue(oldValue);
        h.setNewValue(newValue);
        h.setAction(action);
        h.setReason(reason);
        h.setMaker(maker);
        h.setChecker(checker);
        h.setChangeRequestId(changeRequestId);
        h.setEffectiveFrom(effectiveFrom);
        h.setCreatedAt(createdAt);
        history.save(h);
    }

    private ConfigValue newRow(String key, ScopeType scope, String scopeId, String tenantId) {
        ConfigValue row = new ConfigValue();
        row.setTenantId(tenantId);
        row.setSettingKey(key);
        row.setScopeType(scope);
        row.setScopeId(scopeId);
        return row;
    }

    // ----------------------------------------------------------------- helpers

    /**
     * Normalises and checks the scope of a change. GLOBAL takes no city. CITY needs a city code; when
     * {@code strict} (the change puts a value in) the setting must be city-overridable and the city known and
     * active; removing an existing override is always allowed.
     *
     * @return the scope id to store: empty for GLOBAL, the upper-case city code for CITY
     */
    public String scopeId(ConfigDefinition def, ScopeType scope, String cityCode, boolean strict) {
        return scopeId(def, scope, cityCode, strict, TenantAccess.stamp());
    }

    /** As {@link #scopeId(ConfigDefinition, ScopeType, String, boolean)}; the city is looked up for this organization (its own, else shared). */
    public String scopeId(ConfigDefinition def, ScopeType scope, String cityCode, boolean strict, String tenantId) {
        if (scope == null) {
            throw new ConfigException("scope is required (GLOBAL or CITY)");
        }
        if (scope == ScopeType.GLOBAL) {
            if (cityCode != null && !cityCode.isBlank()) {
                throw new ConfigException("cityCode must be empty for a GLOBAL change");
            }
            return "";
        }
        if (cityCode == null || cityCode.isBlank()) {
            throw new ConfigException("cityCode is required for a CITY change");
        }
        String code = cityCode.trim().toUpperCase();
        if (!SettingConstants.CITY_CODE.matcher(code).matches()) {
            throw new ConfigException("cityCode must be 2 to 20 letters, digits, - or _");
        }
        if (strict) {
            if (!def.isCityOverridable()) {
                throw new ConfigException("Setting " + def.getSettingKey() + " cannot be overridden per city");
            }
            ConfigCity city = cities.findByCodeFor(code, tenantId).orElseThrow(() -> new ConfigException("Unknown city " + code));
            if (!city.isActive()) {
                throw new ConfigException("City " + code + " is not active");
            }
        }
        return code;
    }

    private ConfigDefinition requireActive(String key) {
        return definitions.findByKey(key).filter(ConfigDefinition::isActive)
                .orElseThrow(() -> ConfigException.notFound("Unknown setting " + key));
    }

    private String requireReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new ConfigException("A reason is required");
        }
        if (reason.length() > SettingConstants.MAX_REASON_LENGTH) {
            throw new ConfigException("The reason is longer than " + SettingConstants.MAX_REASON_LENGTH + " characters");
        }
        return reason.trim();
    }

    private <T> T guarded(Supplier<T> action) {
        try {
            return action.get();
        } catch (ConfigException e) {
            if (e.getStatus() == HttpStatus.BAD_REQUEST) {
                metrics.rejected(MetricsConstants.REASON_INVALID);
            } else if (e.getStatus() == HttpStatus.FORBIDDEN) {
                metrics.rejected(MetricsConstants.REASON_FORBIDDEN);
            }
            throw e;
        }
    }
}
