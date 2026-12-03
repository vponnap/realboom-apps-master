package com.railcab.config.setting.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.persistence.ConfigValueHistory;

/** Spring Data repository behind {@link ConfigValueHistoryJpaAdapter}. */
public interface ConfigValueHistoryJpaRepository
        extends JpaRepository<ConfigValueHistory, Long>, JpaSpecificationExecutor<ConfigValueHistory> {

    Optional<ConfigValueHistory> findByChangeRequestId(String changeRequestId);

    @Query("select coalesce(max(h.version), 0) from ConfigValueHistory h where h.settingKey = :key "
            + "and h.scopeType = :scopeType and h.scopeId = :scopeId and h.tenantId = :tenant")
    long maxVersionOfTenant(@Param("key") String key, @Param("scopeType") ScopeType scopeType,
                            @Param("scopeId") String scopeId, @Param("tenant") String tenant);

    @Query("select coalesce(max(h.version), 0) from ConfigValueHistory h where h.settingKey = :key "
            + "and h.scopeType = :scopeType and h.scopeId = :scopeId and h.tenantId is null")
    long maxVersionShared(@Param("key") String key, @Param("scopeType") ScopeType scopeType, @Param("scopeId") String scopeId);

    List<ConfigValueHistory> findBySettingKeyAndScopeTypeAndScopeIdAndTenantIdAndVersionLessThanEqualOrderByVersionDesc(
            String key, ScopeType scopeType, String scopeId, String tenantId, long version, Pageable pageable);

    List<ConfigValueHistory> findBySettingKeyAndScopeTypeAndScopeIdAndTenantIdIsNullAndVersionLessThanEqualOrderByVersionDesc(
            String key, ScopeType scopeType, String scopeId, long version, Pageable pageable);

    Page<ConfigValueHistory> findBySettingKeyOrderByVersionDescIdDesc(String key, Pageable pageable);

    Page<ConfigValueHistory> findBySettingKeyAndScopeTypeAndScopeIdOrderByVersionDescIdDesc(
            String key, ScopeType scopeType, String scopeId, Pageable pageable);

    Page<ConfigValueHistory> findBySettingKeyAndScopeTypeOrderByVersionDescIdDesc(
            String key, ScopeType scopeType, Pageable pageable);

    List<ConfigValueHistory> findByVersionGreaterThanOrderByVersionAscIdAsc(long version, Pageable pageable);
}
