package com.railcab.config.setting.repository;

import com.railcab.config.setting.SettingConstants;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.config.persistence.PageRequests;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.persistence.ConfigValue;

/** JPA implementation of {@link ConfigValueRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class ConfigValueJpaAdapter implements ConfigValueRepository {

    private final ConfigValueJpaRepository jpa;

    public ConfigValueJpaAdapter(ConfigValueJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ConfigValue save(ConfigValue value) {
        return jpa.saveAndFlush(value);
    }

    @Override
    public void delete(ConfigValue value) {
        jpa.delete(value);
        jpa.flush();
    }

    @Override
    public Optional<ConfigValue> find(String settingKey, ScopeType scopeType, String scopeId, String tenantId) {
        return tenantId == null
                ? jpa.findBySettingKeyAndScopeTypeAndScopeIdAndTenantIdIsNull(settingKey, scopeType, scopeId)
                : jpa.findBySettingKeyAndScopeTypeAndScopeIdAndTenantId(settingKey, scopeType, scopeId, tenantId);
    }

    @Override
    public List<ConfigValue> findByKey(String settingKey, String tenantId) {
        return tenantId == null ? jpa.findSharedByKey(settingKey) : jpa.findVisibleByKey(settingKey, tenantId);
    }

    @Override
    public List<ConfigValue> findGlobal(String tenantId) {
        return tenantId == null ? jpa.findSharedGlobal() : jpa.findVisibleGlobal(tenantId);
    }

    @Override
    public List<ConfigValue> findActiveForResolution(Collection<String> keys, String cityCode, String tenantId) {
        String city = cityCode == null || cityCode.isBlank() ? SettingConstants.NO_CITY : cityCode;
        if (keys == null) {
            return tenantId == null ? jpa.findActiveAllKeysShared(city) : jpa.findActiveAllKeys(city, tenantId);
        }
        if (keys.isEmpty()) {
            return List.of();
        }
        return tenantId == null ? jpa.findActiveByKeysShared(keys, city) : jpa.findActiveByKeys(keys, city, tenantId);
    }

    @Override
    public Map<String, Long> countCityOverridesByKey(String tenantId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        List<Object[]> rows = tenantId == null ? jpa.countSharedCityOverrides() : jpa.countVisibleCityOverrides(tenantId);
        for (Object[] row : rows) {
            counts.put((String) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    @Override
    public List<ConfigValue> findDuePending(Instant now, int limit) {
        return jpa.findDuePending(now, PageRequests.limit(limit));
    }

    @Override
    public Optional<ConfigValue> findByPendingChangeRequestId(String changeRequestId) {
        return jpa.findByPendingChangeRequestId(changeRequestId);
    }
}
