package com.railcab.config.qa.adapter.out.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import com.railcab.config.common.CommonConstants;
import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.domain.QaConflictException;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaTestSet;
import com.railcab.config.qa.domain.QaTestSetRepository;

/** MongoDB implementation of {@link QaTestSetRepository}; active when {@code railcab.config.persistence.type=mongo}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "mongo")
public class QaTestSetMongoAdapter implements QaTestSetRepository {

    private static final Sort BY_NAME = Sort.by(Sort.Order.asc(QaPersistenceConstants.FIELD_NAME),
            Sort.Order.asc(QaPersistenceConstants.FIELD_MONGO_ID));

    private final MongoTemplate mongo;

    public QaTestSetMongoAdapter(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public QaTestSet save(QaTestSet testSet) {
        QaTestSetDocument d = new QaTestSetDocument();
        d.setId(testSet.id());
        d.setName(testSet.name());
        d.setWorkspace(testSet.workspace());
        d.setSuite(testSet.suite());
        d.setTagExpression(testSet.tagExpression());
        d.setDescription(testSet.description());
        d.setCreatedBy(testSet.createdBy());
        d.setCreatedAt(testSet.createdAt());
        d.setUpdatedAt(testSet.updatedAt());
        d.setVersion(testSet.version());
        try {
            return toDomain(mongo.save(d));
        } catch (OptimisticLockingFailureException ex) {
            throw new QaConflictException(QaConstants.MESSAGE_TEST_SET_CHANGED);
        } catch (DuplicateKeyException ex) {
            throw new QaConflictException(QaConstants.MESSAGE_TEST_SET_NAME_TAKEN);
        }
    }

    @Override
    public Optional<QaTestSet> findById(String id) {
        return Optional.ofNullable(mongo.findById(id, QaTestSetDocument.class)).map(QaTestSetMongoAdapter::toDomain);
    }

    @Override
    public Optional<QaTestSet> findByName(String name) {
        return Optional.ofNullable(mongo.findOne(new Query(Criteria.where(QaPersistenceConstants.FIELD_NAME).is(name)),
                QaTestSetDocument.class)).map(QaTestSetMongoAdapter::toDomain);
    }

    @Override
    public List<QaTestSet> findAll(int limit) {
        Query query = new Query().with(BY_NAME).limit(Math.min(Math.max(limit, 1), CommonConstants.MAX_LIST_SIZE));
        return mongo.find(query, QaTestSetDocument.class).stream().map(QaTestSetMongoAdapter::toDomain).toList();
    }

    @Override
    public boolean deleteById(String id) {
        return mongo.remove(new Query(Criteria.where(QaPersistenceConstants.FIELD_MONGO_ID).is(id)),
                QaTestSetDocument.class).getDeletedCount() > 0;
    }

    private static QaTestSet toDomain(QaTestSetDocument d) {
        return new QaTestSet(d.getId(), d.getName(), d.getWorkspace(), d.getSuite(), d.getTagExpression(),
                d.getDescription(), d.getCreatedBy(), d.getCreatedAt(), d.getUpdatedAt(), d.getVersion());
    }
}
