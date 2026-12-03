package com.railcab.config.qa.adapter.out.jpa;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.domain.QaRunFilter;

import jakarta.persistence.criteria.Predicate;

/** Builds the WHERE clause of the run queries from a {@link QaRunFilter}: only the given restrictions are applied. */
final class QaRunSpecifications {

    private QaRunSpecifications() {
    }

    static Specification<QaRunEntity> of(QaRunFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            if (filter.environment() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_ENVIRONMENT), filter.environment()));
            }
            if (filter.workspace() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_WORKSPACE), filter.workspace()));
            }
            if (filter.suite() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_SUITE), filter.suite()));
            }
            if (filter.release() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_RELEASE), filter.release()));
            }
            if (filter.from() != null) {
                all.add(cb.greaterThanOrEqualTo(root.get(QaPersistenceConstants.FIELD_STARTED_AT), filter.from()));
            }
            if (filter.to() != null) {
                all.add(cb.lessThan(root.get(QaPersistenceConstants.FIELD_STARTED_AT), filter.to()));
            }
            return cb.and(all.toArray(new Predicate[0]));
        };
    }

    static Specification<QaRunEntity> testSetIn(Collection<String> testSetIds) {
        return (root, query, cb) -> root.get(QaPersistenceConstants.FIELD_TEST_SET_ID).in(testSetIds);
    }
}
