package com.railcab.config.setting.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import com.railcab.config.persistence.TenantSpecifications;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;

import com.railcab.config.common.PageResult;
import com.railcab.config.persistence.PageRequests;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.persistence.ConfigValueHistory;

/** JPA implementation of {@link ConfigValueHistoryRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class ConfigValueHistoryJpaAdapter implements ConfigValueHistoryRepository {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("version"), Sort.Order.desc("id"));

    private final ConfigValueHistoryJpaRepository jpa;

    public ConfigValueHistoryJpaAdapter(ConfigValueHistoryJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ConfigValueHistory save(ConfigValueHistory history) {
        return jpa.saveAndFlush(history);
    }

    @Override
    public Optional<ConfigValueHistory> findById(Long id) {
        return jpa.findById(id);
    }

    @Override
    public Optional<ConfigValueHistory> findByChangeRequestId(String changeRequestId) {
        return jpa.findByChangeRequestId(changeRequestId);
    }

    @Override
    public long maxVersion(String settingKey, ScopeType scopeType, String scopeId, String tenantId) {
        return tenantId == null
                ? jpa.maxVersionShared(settingKey, scopeType, scopeId)
                : jpa.maxVersionOfTenant(settingKey, scopeType, scopeId, tenantId);
    }

    @Override
    public Optional<ConfigValueHistory> findLatestUpTo(String settingKey, ScopeType scopeType, String scopeId, long version,
                                                       String tenantId) {
        List<ConfigValueHistory> rows = tenantId == null
                ? jpa.findBySettingKeyAndScopeTypeAndScopeIdAndTenantIdIsNullAndVersionLessThanEqualOrderByVersionDesc(
                        settingKey, scopeType, scopeId, version, PageRequests.limit(1))
                : jpa.findBySettingKeyAndScopeTypeAndScopeIdAndTenantIdAndVersionLessThanEqualOrderByVersionDesc(
                        settingKey, scopeType, scopeId, tenantId, version, PageRequests.limit(1));
        return rows.stream().findFirst();
    }

    @Override
    public PageResult<ConfigValueHistory> findByKey(String settingKey, ScopeType scopeType, String scopeId, String tenantId,
                                                    int page, int size) {
        var pageable = PageRequests.of(page, size, NEWEST_FIRST);
        Page<ConfigValueHistory> result = jpa.findAll(visible(settingKey, scopeType, scopeId, tenantId), pageable);
        return PageResult.from(result);
    }

    @Override
    public List<ConfigValueHistory> findRecent(String settingKey, int limit, String tenantId) {
        return jpa.findAll(visible(settingKey, null, null, tenantId), PageRequests.of(0, limit, NEWEST_FIRST)).getContent();
    }

    /** The key's history rows the organization may see: shared changes plus its own, optionally for one scope. */
    private static Specification<ConfigValueHistory> visible(String settingKey, ScopeType scopeType, String scopeId,
                                                             String tenantId) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("settingKey"), settingKey));
            if (scopeType != null) {
                p.add(cb.equal(root.get("scopeType"), scopeType));
            }
            if (scopeType != null && scopeId != null) {
                p.add(cb.equal(root.get("scopeId"), scopeId));
            }
            p.add(TenantSpecifications.forTenant(root, cb, tenantId));
            return cb.and(p.toArray(Predicate[]::new));
        };
    }

    @Override
    public List<ConfigValueHistory> findChangedAfter(long since, int limit) {
        return jpa.findByVersionGreaterThanOrderByVersionAscIdAsc(since, PageRequests.limit(limit));
    }
}
