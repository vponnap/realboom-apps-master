package com.railcab.config.qa.adapter.out.jpa;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.domain.QaTestCaseFilter;

import jakarta.persistence.criteria.Predicate;

/** Builds the WHERE clause of the test case queries from a {@link QaTestCaseFilter}: only the given restrictions apply. */
final class QaTestCaseSpecifications {

    private QaTestCaseSpecifications() {
    }

    /** All restrictions of the filter, including its status. */
    static Specification<QaTestCaseEntity> of(QaTestCaseFilter filter) {
        return build(filter, true);
    }

    /** All restrictions except the status (for the tab counts). */
    static Specification<QaTestCaseEntity> withoutStatus(QaTestCaseFilter filter) {
        return build(filter, false);
    }

    /** The restrictions of the filter, with the status forced to the given one. */
    static Specification<QaTestCaseEntity> withStatus(QaTestCaseFilter filter, String status) {
        Specification<QaTestCaseEntity> base = build(filter, false);
        return base.and((root, query, cb) -> cb.equal(root.get(QaPersistenceConstants.FIELD_LATEST_STATUS), status));
    }

    private static Specification<QaTestCaseEntity> build(QaTestCaseFilter f, boolean withStatus) {
        return (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_WORKSPACE), f.workspace()));
            if (f.environment() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_ENVIRONMENT), f.environment()));
            }
            if (f.suite() != null) {
                all.add(cb.like(root.get(QaPersistenceConstants.FIELD_SUITES),
                        "%" + QaPersistenceConstants.SUITE_SEPARATOR + f.suite() + QaPersistenceConstants.SUITE_SEPARATOR + "%"));
            }
            if (f.module() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_MODULE), f.module()));
            }
            if (f.subModule() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_SUB_MODULE), f.subModule()));
            }
            if (withStatus && f.status() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_LATEST_STATUS), f.status()));
            }
            if (f.release() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_LAST_RELEASE), f.release()));
            }
            if (f.from() != null) {
                all.add(cb.greaterThanOrEqualTo(root.get(QaPersistenceConstants.FIELD_LAST_RUN_AT), f.from()));
            }
            if (f.to() != null) {
                all.add(cb.lessThan(root.get(QaPersistenceConstants.FIELD_LAST_RUN_AT), f.to()));
            }
            if (f.q() != null) {
                String pattern = "%" + escape(f.q().toLowerCase(Locale.ROOT)) + "%";
                char esc = QaPersistenceConstants.LIKE_ESCAPE;
                all.add(cb.or(cb.like(cb.lower(root.get(QaPersistenceConstants.FIELD_NAME)), pattern, esc),
                        cb.like(cb.lower(root.get(QaPersistenceConstants.FIELD_TEST_KEY)), pattern, esc),
                        cb.like(cb.lower(root.get(QaPersistenceConstants.FIELD_TC_ID)), pattern, esc)));
            }
            return cb.and(all.toArray(new Predicate[0]));
        };
    }

    /** Makes the text match literally in a LIKE pattern. */
    static String escape(String text) {
        String esc = String.valueOf(QaPersistenceConstants.LIKE_ESCAPE);
        return text.replace(esc, esc + esc).replace("%", esc + "%").replace("_", esc + "_");
    }
}
