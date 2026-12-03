package com.railcab.config.qa.adapter.out.jpa;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.domain.QaEndpointFilter;

import jakarta.persistence.criteria.Predicate;

/** Builds the WHERE clause of the endpoint queries from a {@link QaEndpointFilter}: only the given restrictions apply. */
final class QaEndpointSpecifications {

    private QaEndpointSpecifications() {
    }

    static Specification<QaEndpointEntity> of(QaEndpointFilter f) {
        return (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            if (f.module() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_MODULE), f.module()));
            }
            if (f.subModule() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_SUB_MODULE), f.subModule()));
            }
            if (f.method() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_METHOD), f.method()));
            }
            if (f.tested() != null) {
                all.add(f.tested() ? cb.greaterThan(root.get(QaPersistenceConstants.FIELD_HIT_COUNT), 0L)
                        : cb.equal(root.get(QaPersistenceConstants.FIELD_HIT_COUNT), 0L));
            }
            if (f.documented() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_DOCUMENTED), f.documented()));
            }
            if (f.q() != null) {
                String pattern = "%" + QaTestCaseSpecifications.escape(f.q().toLowerCase(Locale.ROOT)) + "%";
                char esc = QaPersistenceConstants.LIKE_ESCAPE;
                all.add(cb.or(cb.like(cb.lower(root.get(QaPersistenceConstants.FIELD_PATH)), pattern, esc),
                        cb.like(cb.lower(root.get(QaPersistenceConstants.FIELD_MODULE)), pattern, esc),
                        cb.like(cb.lower(root.get(QaPersistenceConstants.FIELD_SUB_MODULE)), pattern, esc),
                        cb.like(cb.lower(root.get(QaPersistenceConstants.FIELD_PRIVILEGE_NAME)), pattern, esc)));
            }
            return cb.and(all.toArray(new Predicate[0]));
        };
    }
}
