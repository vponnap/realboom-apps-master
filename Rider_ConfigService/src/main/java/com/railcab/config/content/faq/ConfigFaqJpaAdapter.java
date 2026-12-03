package com.railcab.config.content.faq;

import com.railcab.config.content.ContentConstants;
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

/** JPA implementation of {@link ConfigFaqRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class ConfigFaqJpaAdapter implements ConfigFaqRepository {

    private static final Sort ORDER = Sort.by("displayOrder").ascending().and(Sort.by("id").ascending());

    private final ConfigFaqJpaRepository jpa;

    public ConfigFaqJpaAdapter(ConfigFaqJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ConfigFaq save(ConfigFaq faq) {
        return jpa.saveAndFlush(faq);
    }

    @Override
    public Optional<ConfigFaq> findById(Long id) {
        return jpa.findById(id);
    }

    @Override
    public void deleteById(Long id) {
        jpa.deleteById(id);
    }

    @Override
    public PageResult<ConfigFaq> search(FaqFilter f, int page, int size) {
        Specification<ConfigFaq> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(TenantSpecifications.visible(root, cb));
            if (f.q() != null && !f.q().isBlank()) {
                p.add(cb.like(cb.lower(root.get("question")), "%" + f.q().trim().toLowerCase() + "%"));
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
    public List<ConfigFaq> findVisible(String audience, String cityCode, String language) {
        Specification<ConfigFaq> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(TenantSpecifications.visible(root, cb));
            p.add(cb.isTrue(root.get("active")));
            p.add(audience == null ? cb.equal(root.get(ContentConstants.FIELD_AUDIENCE), ContentConstants.AUDIENCE_ALL)
                    : cb.or(cb.equal(root.get(ContentConstants.FIELD_AUDIENCE), ContentConstants.AUDIENCE_ALL), cb.equal(root.get(ContentConstants.FIELD_AUDIENCE), audience)));
            p.add(cb.equal(root.get("language"), language));
            p.add(cityCode == null ? cb.isNull(root.get("cityCode"))
                    : cb.or(cb.isNull(root.get("cityCode")), cb.equal(root.get("cityCode"), cityCode)));
            return cb.and(p.toArray(Predicate[]::new));
        };
        return jpa.findAll(spec, ORDER);
    }
}
