package com.railcab.config.city.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import com.railcab.config.city.persistence.ConfigCity;
import com.railcab.config.persistence.PersistenceConstants;
import com.railcab.config.persistence.TenantSpecifications;

import jakarta.persistence.criteria.Predicate;

/** JPA implementation of {@link ConfigCityRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class ConfigCityJpaAdapter implements ConfigCityRepository {

    private static final Sort BY_CODE = Sort.by("code").ascending().and(Sort.by("id").ascending());

    private final ConfigCityJpaRepository jpa;

    public ConfigCityJpaAdapter(ConfigCityJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ConfigCity save(ConfigCity city) {
        return jpa.saveAndFlush(city);
    }

    @Override
    public Optional<ConfigCity> findExact(String code, String tenantId) {
        return tenantId == null ? jpa.findByCodeAndTenantIdIsNull(code) : jpa.findByCodeAndTenantId(code, tenantId);
    }

    @Override
    public List<ConfigCity> findAll(boolean activeOnly) {
        Specification<ConfigCity> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(TenantSpecifications.visible(root, cb));
            if (activeOnly) {
                p.add(cb.isTrue(root.get("active")));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return jpa.findAll(spec, BY_CODE);
    }

    @Override
    public List<ConfigCity> findAllOwnedBy(String tenantId) {
        Specification<ConfigCity> spec = (root, query, cb) -> tenantId == null
                ? cb.isNull(root.get(PersistenceConstants.TENANT_ATTRIBUTE))
                : cb.equal(root.get(PersistenceConstants.TENANT_ATTRIBUTE), tenantId);
        return jpa.findAll(spec, BY_CODE);
    }

    @Override
    public List<ConfigCity> findActiveVisibleTo(String tenantId) {
        Specification<ConfigCity> spec = (root, query, cb) -> cb.and(
                TenantSpecifications.forTenant(root, cb, tenantId), cb.isTrue(root.get("active")));
        return jpa.findAll(spec, BY_CODE);
    }
}
