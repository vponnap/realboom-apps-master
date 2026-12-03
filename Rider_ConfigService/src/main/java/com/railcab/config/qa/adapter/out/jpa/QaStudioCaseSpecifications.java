package com.railcab.config.qa.adapter.out.jpa;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.data.jpa.domain.Specification;

import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.domain.QaStudioCaseFilter;

import jakarta.persistence.criteria.Predicate;

/** Builds the WHERE clause of the studio case queries from a {@link QaStudioCaseFilter}: only the given restrictions apply. */
final class QaStudioCaseSpecifications {

    private static final Pattern CASE_NUMBER = Pattern.compile("(?i)^rou_st_0*(\\d{1,9})$");

    private QaStudioCaseSpecifications() {
    }

    static Specification<QaStudioCaseEntity> of(QaStudioCaseFilter f) {
        return (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            if (f.module() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_MODULE), f.module()));
            }
            if (f.subModule() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_SUB_MODULE), f.subModule()));
            }
            if (f.suite() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_SUITE), f.suite()));
            }
            if (f.enabled() != null) {
                all.add(cb.equal(root.get(QaPersistenceConstants.FIELD_ENABLED), f.enabled()));
            }
            if (f.q() != null) {
                String pattern = "%" + QaTestCaseSpecifications.escape(f.q().toLowerCase(Locale.ROOT)) + "%";
                char esc = QaPersistenceConstants.LIKE_ESCAPE;
                List<Predicate> any = new ArrayList<>();
                any.add(cb.like(cb.lower(root.get(QaPersistenceConstants.FIELD_NAME)), pattern, esc));
                any.add(cb.like(cb.lower(root.get(QaPersistenceConstants.FIELD_PATH)), pattern, esc));
                Matcher number = CASE_NUMBER.matcher(f.q().strip());
                if (number.matches()) {
                    any.add(cb.equal(root.get(QaPersistenceConstants.FIELD_NUMBER), Integer.parseInt(number.group(1))));
                }
                all.add(cb.or(any.toArray(new Predicate[0])));
            }
            return cb.and(all.toArray(new Predicate[0]));
        };
    }
}
