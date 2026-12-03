package com.railcab.config.content.appversion;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import com.railcab.config.persistence.TenantSpecifications;

import com.railcab.config.common.PageResult;
import com.railcab.config.persistence.PageRequests;

import jakarta.persistence.criteria.Predicate;

/** JPA implementation of {@link ConfigAppVersionRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class ConfigAppVersionJpaAdapter implements ConfigAppVersionRepository {

    private static final Sort ORDER = Sort.by("app").ascending().and(Sort.by("platform").ascending()).and(Sort.by("id").ascending());

    private final ConfigAppVersionJpaRepository jpa;

    public ConfigAppVersionJpaAdapter(ConfigAppVersionJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ConfigAppVersion save(ConfigAppVersion version) {
        return jpa.saveAndFlush(version);
    }

    @Override
    public Optional<ConfigAppVersion> findById(Long id) {
        return jpa.findById(id);
    }

    @Override
    public void deleteById(Long id) {
        jpa.deleteById(id);
    }

    @Override
    public PageResult<ConfigAppVersion> search(AppVersionFilter f, int page, int size) {
        Specification<ConfigAppVersion> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(TenantSpecifications.visible(root, cb));
            if (f.app() != null) {
                p.add(cb.equal(root.get("app"), f.app()));
            }
            if (f.platform() != null) {
                p.add(cb.equal(root.get("platform"), f.platform()));
            }
            if (f.cityCode() != null) {
                p.add(cb.equal(root.get("cityCode"), f.cityCode()));
            }
            if (f.active() != null) {
                p.add(cb.equal(root.get("active"), f.active()));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResult.from(jpa.findAll(spec, PageRequests.of(page, size, ORDER)));
    }

    @Override
    public List<ConfigAppVersion> findActive(String app, String platform) {
        Specification<ConfigAppVersion> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("app"), app),
                cb.equal(root.get("platform"), platform),
                cb.isTrue(root.get("active")),
                TenantSpecifications.visible(root, cb));
        return jpa.findAll(spec, ORDER);
    }
}
