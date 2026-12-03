package com.railcab.config.setting.repository;

import java.util.List;
import java.util.Optional;

import com.railcab.config.common.PageResult;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.persistence.ConfigValueHistory;

/** Persistence port for {@link ConfigValueHistory}. History rows are only ever inserted. */
public interface ConfigValueHistoryRepository {

    /** Inserts a history row; a repeated change request id or version clash raises a data-integrity violation. */
    ConfigValueHistory save(ConfigValueHistory history);

    Optional<ConfigValueHistory> findById(Long id);

    /** The history row written for the given change request, if any. */
    Optional<ConfigValueHistory> findByChangeRequestId(String changeRequestId);

    /** Highest version ever recorded for the key in the scope of exactly this organization (null = shared); 0 when none. */
    long maxVersion(String settingKey, ScopeType scopeType, String scopeId, String tenantId);

    /** Shared-scope variant of {@link #maxVersion(String, ScopeType, String, String)}. */
    default long maxVersion(String settingKey, ScopeType scopeType, String scopeId) {
        return maxVersion(settingKey, scopeType, scopeId, null);
    }

    /** The newest row of the key in the scope of exactly this organization (null = shared) whose version is at most {@code version}. */
    Optional<ConfigValueHistory> findLatestUpTo(String settingKey, ScopeType scopeType, String scopeId, long version,
                                                String tenantId);

    /** Shared-scope variant of {@link #findLatestUpTo(String, ScopeType, String, long, String)}. */
    default Optional<ConfigValueHistory> findLatestUpTo(String settingKey, ScopeType scopeType, String scopeId, long version) {
        return findLatestUpTo(settingKey, scopeType, scopeId, version, null);
    }

    /**
     * History of a key visible to the organization (its own plus the shared changes), newest first, optionally limited
     * to one scope ({@code scopeType} null = all scopes).
     */
    PageResult<ConfigValueHistory> findByKey(String settingKey, ScopeType scopeType, String scopeId, String tenantId,
                                             int page, int size);

    /** The newest {@code limit} rows of a key visible to the organization, all scopes. */
    List<ConfigValueHistory> findRecent(String settingKey, int limit, String tenantId);

    /** The newest {@code limit} shared rows of a key, all scopes. */
    default List<ConfigValueHistory> findRecent(String settingKey, int limit) {
        return findRecent(settingKey, limit, null);
    }

    /** Rows with version greater than {@code since}, oldest first. */
    List<ConfigValueHistory> findChangedAfter(long since, int limit);
}
