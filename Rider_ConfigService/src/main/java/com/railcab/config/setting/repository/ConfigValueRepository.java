package com.railcab.config.setting.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.persistence.ConfigValue;

/**
 * Persistence port for {@link ConfigValue}. A row belongs to one organization ({@code tenantId}) or, when that is
 * null, is shared by every organization; reads that take a {@code tenantId} return the shared rows plus that
 * organization's own (shared rows only when it is null).
 */
public interface ConfigValueRepository {

    /** Inserts or updates a row (flushed, so a unique-key clash surfaces immediately). */
    ConfigValue save(ConfigValue value);

    /** Deletes a row. */
    void delete(ConfigValue value);

    /** The row of one key in one scope owned by exactly this organization ({@code tenantId} null = the shared row). */
    Optional<ConfigValue> find(String settingKey, ScopeType scopeType, String scopeId, String tenantId);

    /** The shared row of one key in one scope ({@code scopeId} is empty for GLOBAL). */
    default Optional<ConfigValue> find(String settingKey, ScopeType scopeType, String scopeId) {
        return find(settingKey, scopeType, scopeId, null);
    }

    /** Every row of one key visible to the organization (all scopes), global first then cities by code. */
    List<ConfigValue> findByKey(String settingKey, String tenantId);

    /** The shared rows of one key. */
    default List<ConfigValue> findByKey(String settingKey) {
        return findByKey(settingKey, null);
    }

    /** All GLOBAL rows visible to the organization. */
    List<ConfigValue> findGlobal(String tenantId);

    /** All shared GLOBAL rows. */
    default List<ConfigValue> findGlobal() {
        return findGlobal(null);
    }

    /**
     * Rows that can take part in resolving {@code keys} for a city and an organization: the GLOBAL rows and, when
     * {@code cityCode} is given, that city's rows, owned by the organization or shared. {@code keys == null} means
     * every key. Only ACTIVE rows are returned.
     */
    List<ConfigValue> findActiveForResolution(Collection<String> keys, String cityCode, String tenantId);

    /** Shared rows only; see {@link #findActiveForResolution(Collection, String, String)}. */
    default List<ConfigValue> findActiveForResolution(Collection<String> keys, String cityCode) {
        return findActiveForResolution(keys, cityCode, null);
    }

    /** Number of CITY rows holding a value, grouped by key, among the rows visible to the organization. */
    Map<String, Long> countCityOverridesByKey(String tenantId);

    /** Number of shared CITY rows holding a value, grouped by key. */
    default Map<String, Long> countCityOverridesByKey() {
        return countCityOverridesByKey(null);
    }

    /** Rows whose pending change is due at {@code now}, oldest first (every organization: the activation job). */
    List<ConfigValue> findDuePending(Instant now, int limit);

    /** The row holding a pending change that came from the given change request, if any. */
    Optional<ConfigValue> findByPendingChangeRequestId(String changeRequestId);
}
