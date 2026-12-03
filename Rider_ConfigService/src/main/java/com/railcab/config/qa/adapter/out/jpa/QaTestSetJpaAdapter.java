package com.railcab.config.qa.adapter.out.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.config.persistence.PageRequests;
import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.domain.QaConflictException;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaTestSet;
import com.railcab.config.qa.domain.QaTestSetRepository;

/** JPA implementation of {@link QaTestSetRepository}; active when {@code railcab.config.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "postgres")
public class QaTestSetJpaAdapter implements QaTestSetRepository {

    private static final Sort BY_NAME = Sort.by(Sort.Order.asc(QaPersistenceConstants.FIELD_NAME),
            Sort.Order.asc(QaPersistenceConstants.FIELD_ID));

    private final QaTestSetJpaRepository jpa;

    public QaTestSetJpaAdapter(QaTestSetJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional
    public QaTestSet save(QaTestSet testSet) {
        QaTestSetEntity e = new QaTestSetEntity();
        e.setId(testSet.id());
        e.setName(testSet.name());
        e.setWorkspace(testSet.workspace());
        e.setSuite(testSet.suite());
        e.setTagExpression(testSet.tagExpression());
        e.setDescription(testSet.description());
        e.setCreatedBy(testSet.createdBy());
        e.setCreatedAt(testSet.createdAt());
        e.setUpdatedAt(testSet.updatedAt());
        e.setVersion(testSet.version());
        try {
            return toDomain(jpa.saveAndFlush(e));
        } catch (OptimisticLockingFailureException ex) {
            throw new QaConflictException(QaConstants.MESSAGE_TEST_SET_CHANGED);
        } catch (DataIntegrityViolationException ex) {
            throw new QaConflictException(QaConstants.MESSAGE_TEST_SET_NAME_TAKEN);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QaTestSet> findById(String id) {
        return jpa.findById(id).map(QaTestSetJpaAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QaTestSet> findByName(String name) {
        return jpa.findByName(name).map(QaTestSetJpaAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<QaTestSet> findAll(int limit) {
        return jpa.findAllBy(PageRequests.of(0, limit, BY_NAME)).stream().map(QaTestSetJpaAdapter::toDomain).toList();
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

    private static QaTestSet toDomain(QaTestSetEntity e) {
        return new QaTestSet(e.getId(), e.getName(), e.getWorkspace(), e.getSuite(), e.getTagExpression(),
                e.getDescription(), e.getCreatedBy(), e.getCreatedAt(), e.getUpdatedAt(), e.getVersion());
    }
}
