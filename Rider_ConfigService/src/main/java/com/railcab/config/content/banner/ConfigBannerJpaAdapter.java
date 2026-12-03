package com.railcab.config.content.banner;

import com.railcab.config.content.ContentConstants;
import java.time.Instant;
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

/** JPA implementation of {@link ConfigBannerRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class ConfigBannerJpaAdapter implements ConfigBannerRepository {

    private static final Sort ORDER = Sort.by("displayOrder").ascending().and(Sort.by("id").ascending());

    private final ConfigBannerJpaRepository jpa;

    public ConfigBannerJpaAdapter(ConfigBannerJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ConfigBanner save(ConfigBanner banner) {
        return jpa.saveAndFlush(banner);
    }

    @Override
    public Optional<ConfigBanner> findById(Long id) {
        return jpa.findById(id);
    }

    @Override
    public void deleteById(Long id) {
        jpa.deleteById(id);
    }

    @Override
    public PageResult<ConfigBanner> search(BannerFilter f, int page, int size) {
        Specification<ConfigBanner> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(TenantSpecifications.visible(root, cb));
            if (f.q() != null && !f.q().isBlank()) {
                p.add(cb.like(cb.lower(root.get("title")), "%" + f.q().trim().toLowerCase() + "%"));
            }
            if (f.audience() != null) {
                p.add(cb.equal(root.get(ContentConstants.FIELD_AUDIENCE), f.audience()));
            }
            if (f.cityCode() != null) {
                p.add(cb.equal(root.get("cityCode"), f.cityCode()));
            }
            if (f.language() != null) {
                p.add(cb.equal(root.get("language"), f.language()));
            }
            if (f.active() != null) {
                p.add(cb.equal(root.get("active"), f.active()));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResult.from(jpa.findAll(spec, PageRequests.of(page, size, ORDER)));
    }

    @Override
    public List<ConfigBanner> findVisible(String audience, String cityCode, String language, Instant now) {
        Specification<ConfigBanner> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(TenantSpecifications.visible(root, cb));
            p.add(cb.isTrue(root.get("active")));
            p.add(cb.or(cb.isNull(root.get("startsAt")), cb.lessThanOrEqualTo(root.<Instant>get("startsAt"), now)));
            p.add(cb.or(cb.isNull(root.get("endsAt")), cb.greaterThan(root.<Instant>get("endsAt"), now)));
            p.add(audience == null ? cb.equal(root.get(ContentConstants.FIELD_AUDIENCE), ContentConstants.AUDIENCE_ALL)
                    : cb.or(cb.equal(root.get(ContentConstants.FIELD_AUDIENCE), ContentConstants.AUDIENCE_ALL), cb.equal(root.get(ContentConstants.FIELD_AUDIENCE), audience)));
            p.add(cityCode == null ? cb.isNull(root.get("cityCode"))
                    : cb.or(cb.isNull(root.get("cityCode")), cb.equal(root.get("cityCode"), cityCode)));
            p.add(language == null ? cb.isNull(root.get("language"))
                    : cb.or(cb.isNull(root.get("language")), cb.equal(root.get("language"), language)));
            return cb.and(p.toArray(Predicate[]::new));
        };
        return jpa.findAll(spec, ORDER);
    }
}
