package com.railcab.config.setting.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.persistence.ConfigValue;

/** Spring Data repository behind {@link ConfigValueJpaAdapter}. */
public interface ConfigValueJpaRepository extends JpaRepository<ConfigValue, Long> {

    Optional<ConfigValue> findBySettingKeyAndScopeTypeAndScopeIdAndTenantId(String settingKey, ScopeType scopeType,
                                                                            String scopeId, String tenantId);

    Optional<ConfigValue> findBySettingKeyAndScopeTypeAndScopeIdAndTenantIdIsNull(String settingKey, ScopeType scopeType,
                                                                                  String scopeId);

    @Query("select v from ConfigValue v where v.settingKey = :key and (v.tenantId is null or v.tenantId = :tenant) "
            + "order by v.scopeType asc, v.scopeId asc, v.id asc")
    List<ConfigValue> findVisibleByKey(@Param("key") String key, @Param("tenant") String tenant);

    @Query("select v from ConfigValue v where v.settingKey = :key and v.tenantId is null order by v.scopeType asc, v.scopeId asc")
    List<ConfigValue> findSharedByKey(@Param("key") String key);

    @Query("select v from ConfigValue v where v.scopeType = com.railcab.config.setting.model.ScopeType.GLOBAL "
            + "and (v.tenantId is null or v.tenantId = :tenant)")
    List<ConfigValue> findVisibleGlobal(@Param("tenant") String tenant);

    @Query("select v from ConfigValue v where v.scopeType = com.railcab.config.setting.model.ScopeType.GLOBAL and v.tenantId is null")
    List<ConfigValue> findSharedGlobal();

    Optional<ConfigValue> findByPendingChangeRequestId(String changeRequestId);

    @Query("select v from ConfigValue v where v.status = com.railcab.config.setting.model.ValueStatus.ACTIVE "
            + "and v.value is not null and (v.tenantId is null or v.tenantId = :tenant) "
            + "and (v.scopeType = com.railcab.config.setting.model.ScopeType.GLOBAL "
            + "or (v.scopeType = com.railcab.config.setting.model.ScopeType.CITY and v.scopeId = :city))")
    List<ConfigValue> findActiveAllKeys(@Param("city") String city, @Param("tenant") String tenant);

    @Query("select v from ConfigValue v where v.status = com.railcab.config.setting.model.ValueStatus.ACTIVE "
            + "and v.value is not null and v.tenantId is null "
            + "and (v.scopeType = com.railcab.config.setting.model.ScopeType.GLOBAL "
            + "or (v.scopeType = com.railcab.config.setting.model.ScopeType.CITY and v.scopeId = :city))")
    List<ConfigValue> findActiveAllKeysShared(@Param("city") String city);

    @Query("select v from ConfigValue v where v.status = com.railcab.config.setting.model.ValueStatus.ACTIVE "
            + "and v.value is not null and v.settingKey in :keys and (v.tenantId is null or v.tenantId = :tenant) "
            + "and (v.scopeType = com.railcab.config.setting.model.ScopeType.GLOBAL "
            + "or (v.scopeType = com.railcab.config.setting.model.ScopeType.CITY and v.scopeId = :city))")
    List<ConfigValue> findActiveByKeys(@Param("keys") Collection<String> keys, @Param("city") String city,
                                       @Param("tenant") String tenant);

    @Query("select v from ConfigValue v where v.status = com.railcab.config.setting.model.ValueStatus.ACTIVE "
            + "and v.value is not null and v.settingKey in :keys and v.tenantId is null "
            + "and (v.scopeType = com.railcab.config.setting.model.ScopeType.GLOBAL "
            + "or (v.scopeType = com.railcab.config.setting.model.ScopeType.CITY and v.scopeId = :city))")
    List<ConfigValue> findActiveByKeysShared(@Param("keys") Collection<String> keys, @Param("city") String city);

    @Query("select v.settingKey, count(v) from ConfigValue v where v.scopeType = com.railcab.config.setting.model.ScopeType.CITY "
            + "and v.status = com.railcab.config.setting.model.ValueStatus.ACTIVE and v.value is not null "
            + "and (v.tenantId is null or v.tenantId = :tenant) group by v.settingKey")
    List<Object[]> countVisibleCityOverrides(@Param("tenant") String tenant);

    @Query("select v.settingKey, count(v) from ConfigValue v where v.scopeType = com.railcab.config.setting.model.ScopeType.CITY "
            + "and v.status = com.railcab.config.setting.model.ValueStatus.ACTIVE and v.value is not null "
            + "and v.tenantId is null group by v.settingKey")
    List<Object[]> countSharedCityOverrides();

    @Query("select v from ConfigValue v where v.pendingEffectiveFrom is not null and v.pendingEffectiveFrom <= :now "
            + "order by v.pendingEffectiveFrom asc, v.id asc")
    List<ConfigValue> findDuePending(@Param("now") Instant now, Pageable pageable);
}
