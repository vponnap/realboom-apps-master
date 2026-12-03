package com.railcab.config.qa.adapter.out.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.config.qa.adapter.out.QaPaging;
import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.adapter.out.QaStudioMapper;
import com.railcab.config.qa.domain.QaConflictException;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaStudioCase;
import com.railcab.config.qa.domain.QaStudioCaseFilter;
import com.railcab.config.qa.domain.QaStudioCaseRepository;
import com.railcab.config.qa.domain.QaStudioSlice;

/** JPA implementation of {@link QaStudioCaseRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class QaStudioCaseJpaAdapter implements QaStudioCaseRepository {

    private static final Sort BY_NUMBER = Sort.by(Sort.Order.asc(QaPersistenceConstants.FIELD_NUMBER));

    private final QaStudioCaseJpaRepository jpa;
    private final QaStudioCounterJpaRepository counters;
    private final QaStudioCounterSeeder seeder;

    public QaStudioCaseJpaAdapter(QaStudioCaseJpaRepository jpa, QaStudioCounterJpaRepository counters, QaStudioCounterSeeder seeder) {
        this.jpa = jpa;
        this.counters = counters;
        this.seeder = seeder;
    }

    @Override
    @Transactional
    public QaStudioCase create(QaStudioCase template) {
        return toDomain(jpa.saveAndFlush(toEntity(template.withNumber(nextNumber()), null)));
    }

    @Override
    @Transactional
    public QaStudioCase update(QaStudioCase changed) {
        if (!jpa.existsById(changed.id())) {
            throw new QaConflictException(QaConstants.MESSAGE_STUDIO_CHANGED);
        }
        try {
            return toDomain(jpa.saveAndFlush(toEntity(changed, changed.version())));
        } catch (OptimisticLockingFailureException e) {
            throw new QaConflictException(QaConstants.MESSAGE_STUDIO_CHANGED);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QaStudioCase> findById(String id) {
        return jpa.findById(id).map(QaStudioCaseJpaAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public QaStudioSlice search(QaStudioCaseFilter filter, int page, int size) {
        Page<QaStudioCaseEntity> result = jpa.findAll(QaStudioCaseSpecifications.of(filter),
                QaPaging.of(page, size, BY_NUMBER, QaConstants.MAX_PAGE_SIZE));
        return new QaStudioSlice(result.getContent().stream().map(QaStudioCaseJpaAdapter::toDomain).toList(), result.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public List<QaStudioCase> findEnabled(int limit) {
        QaStudioCaseFilter enabled = new QaStudioCaseFilter(null, null, null, true, null);
        return jpa.findAll(QaStudioCaseSpecifications.of(enabled), QaPaging.of(0, limit, BY_NUMBER, QaConstants.MAX_STUDIO_EXPORT))
                .getContent().stream().map(QaStudioCaseJpaAdapter::toDomain).toList();
    }

    @Override
    @Transactional
    public boolean deleteById(String id) {
        if (!jpa.existsById(id)) {
            return false;
        }
        jpa.deleteById(id);
        return true;
    }

    /** The next case number: the counter row is locked by the update until the transaction ends, so numbers are never shared. */
    private int nextNumber() {
        if (counters.increment(QaConstants.STUDIO_COUNTER_ID) == 0) {
            try {
                seeder.ensureRow();
            } catch (RuntimeException e) {
                // another creator made the row at the same moment: use it
            }
            counters.increment(QaConstants.STUDIO_COUNTER_ID);
        }
        Integer number = counters.current(QaConstants.STUDIO_COUNTER_ID);
        if (number == null) {
            throw new IllegalStateException("The studio case counter is missing");
        }
        return number;
    }

    private static QaStudioCaseEntity toEntity(QaStudioCase c, Long version) {
        QaStudioCaseEntity e = new QaStudioCaseEntity();
        e.setId(c.id());
        e.setNumber(c.number());
        e.setName(c.name());
        e.setDescription(c.description());
        e.setModule(c.module());
        e.setSubModule(c.subModule());
        e.setSuite(c.suite());
        e.setEnabled(c.enabled());
        e.setAuth(c.auth());
        e.setMethod(c.method());
        e.setPath(c.path());
        e.setQuery(QaStudioMapper.pairs(c.query()));
        e.setHeaders(QaStudioMapper.pairs(c.headers()));
        e.setBody(c.body());
        e.setAssertions(QaStudioMapper.toMaps(c.assertions()));
        e.setVersion(version);
        e.setCreatedBy(c.createdBy());
        e.setCreatedAt(c.createdAt());
        e.setUpdatedBy(c.updatedBy());
        e.setUpdatedAt(c.updatedAt());
        return e;
    }

    private static QaStudioCase toDomain(QaStudioCaseEntity e) {
        return new QaStudioCase(e.getId(), e.getNumber(), e.getName(), e.getDescription(), e.getModule(), e.getSubModule(), e.getSuite(),
                e.isEnabled(), e.getAuth(), e.getMethod(), e.getPath(), QaStudioMapper.pairs(e.getQuery()),
                QaStudioMapper.pairs(e.getHeaders()), e.getBody(), QaStudioMapper.fromMaps(e.getAssertions()), e.getVersion(),
                e.getCreatedBy(), e.getCreatedAt(), e.getUpdatedBy(), e.getUpdatedAt());
    }
}
