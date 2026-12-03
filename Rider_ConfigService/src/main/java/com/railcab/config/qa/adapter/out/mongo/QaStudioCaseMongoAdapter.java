package com.railcab.config.qa.adapter.out.mongo;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import com.railcab.config.qa.adapter.out.QaPaging;
import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.adapter.out.QaStudioMapper;
import com.railcab.config.qa.domain.QaConflictException;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaStudioCase;
import com.railcab.config.qa.domain.QaStudioCaseFilter;
import com.railcab.config.qa.domain.QaStudioCaseRepository;
import com.railcab.config.qa.domain.QaStudioSlice;

/** MongoDB implementation of {@link QaStudioCaseRepository}; active when {@code railcab.config.persistence.type=mongo}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "mongo")
public class QaStudioCaseMongoAdapter implements QaStudioCaseRepository {

    private static final Sort BY_NUMBER = Sort.by(Sort.Order.asc(QaPersistenceConstants.FIELD_NUMBER));
    private static final Pattern CASE_NUMBER = Pattern.compile("(?i)^rou_st_0*(\\d{1,9})$");

    private final MongoTemplate mongo;

    public QaStudioCaseMongoAdapter(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public QaStudioCase create(QaStudioCase template) {
        return toDomain(mongo.insert(toDocument(template.withNumber(nextNumber()), null)));
    }

    @Override
    public QaStudioCase update(QaStudioCase changed) {
        try {
            return toDomain(mongo.save(toDocument(changed, changed.version())));
        } catch (OptimisticLockingFailureException e) {
            throw new QaConflictException(QaConstants.MESSAGE_STUDIO_CHANGED);
        }
    }

    @Override
    public Optional<QaStudioCase> findById(String id) {
        return Optional.ofNullable(mongo.findById(id, QaStudioCaseDocument.class)).map(QaStudioCaseMongoAdapter::toDomain);
    }

    @Override
    public QaStudioSlice search(QaStudioCaseFilter filter, int page, int size) {
        int safeSize = QaPaging.limit(size, QaConstants.MAX_PAGE_SIZE);
        Query query = filter(filter);
        long total = mongo.count(query, QaStudioCaseDocument.class);
        query.with(BY_NUMBER).skip((long) Math.max(page, 0) * safeSize).limit(safeSize);
        return new QaStudioSlice(mongo.find(query, QaStudioCaseDocument.class).stream().map(QaStudioCaseMongoAdapter::toDomain).toList(),
                total);
    }

    @Override
    public List<QaStudioCase> findEnabled(int limit) {
        Query query = new Query(Criteria.where(QaPersistenceConstants.FIELD_ENABLED).is(true)).with(BY_NUMBER)
                .limit(QaPaging.limit(limit, QaConstants.MAX_STUDIO_EXPORT));
        return mongo.find(query, QaStudioCaseDocument.class).stream().map(QaStudioCaseMongoAdapter::toDomain).toList();
    }

    @Override
    public boolean deleteById(String id) {
        return mongo.remove(new Query(Criteria.where(QaPersistenceConstants.FIELD_MONGO_ID).is(id)), QaStudioCaseDocument.class)
                .getDeletedCount() > 0;
    }

    /** The next case number: one atomic increment of the counter document (created on first use). */
    private int nextNumber() {
        QaStudioCounterDocument counter = mongo.findAndModify(
                new Query(Criteria.where(QaPersistenceConstants.FIELD_MONGO_ID).is(QaConstants.STUDIO_COUNTER_ID)),
                new Update().inc(QaPersistenceConstants.FIELD_LAST_NUMBER, 1),
                FindAndModifyOptions.options().upsert(true).returnNew(true), QaStudioCounterDocument.class);
        if (counter == null) {
            throw new IllegalStateException("The studio case counter is missing");
        }
        return counter.getLastNumber();
    }

    private static Query filter(QaStudioCaseFilter f) {
        List<Criteria> all = new ArrayList<>();
        if (f.module() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_MODULE).is(f.module()));
        }
        if (f.subModule() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_SUB_MODULE).is(f.subModule()));
        }
        if (f.suite() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_SUITE).is(f.suite()));
        }
        if (f.enabled() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_ENABLED).is(f.enabled()));
        }
        if (f.q() != null) {
            Pattern text = Pattern.compile(Pattern.quote(f.q()), Pattern.CASE_INSENSITIVE);
            List<Criteria> any = new ArrayList<>();
            any.add(Criteria.where(QaPersistenceConstants.FIELD_NAME).regex(text));
            any.add(Criteria.where(QaPersistenceConstants.FIELD_PATH).regex(text));
            Matcher number = CASE_NUMBER.matcher(f.q().strip());
            if (number.matches()) {
                any.add(Criteria.where(QaPersistenceConstants.FIELD_NUMBER).is(Integer.parseInt(number.group(1))));
            }
            all.add(new Criteria().orOperator(any));
        }
        return all.isEmpty() ? new Query() : new Query(new Criteria().andOperator(all));
    }

    private static QaStudioCaseDocument toDocument(QaStudioCase c, Long version) {
        QaStudioCaseDocument d = new QaStudioCaseDocument();
        d.setId(c.id());
        d.setNumber(c.number());
        d.setName(c.name());
        d.setDescription(c.description());
        d.setModule(c.module());
        d.setSubModule(c.subModule());
        d.setSuite(c.suite());
        d.setEnabled(c.enabled());
        d.setAuth(c.auth());
        d.setMethod(c.method());
        d.setPath(c.path());
        d.setQuery(QaStudioMapper.pairs(c.query()));
        d.setHeaders(QaStudioMapper.pairs(c.headers()));
        d.setBody(c.body());
        d.setAssertions(QaStudioMapper.toMaps(c.assertions()));
        d.setVersion(version);
        d.setCreatedBy(c.createdBy());
        d.setCreatedAt(c.createdAt());
        d.setUpdatedBy(c.updatedBy());
        d.setUpdatedAt(c.updatedAt());
        return d;
    }

    private static QaStudioCase toDomain(QaStudioCaseDocument d) {
        return new QaStudioCase(d.getId(), d.getNumber(), d.getName(), d.getDescription(), d.getModule(), d.getSubModule(), d.getSuite(),
                d.isEnabled(), d.getAuth(), d.getMethod(), d.getPath(), QaStudioMapper.pairs(d.getQuery()),
                QaStudioMapper.pairs(d.getHeaders()), d.getBody(), QaStudioMapper.fromMaps(d.getAssertions()), d.getVersion(),
                d.getCreatedBy(), d.getCreatedAt(), d.getUpdatedBy(), d.getUpdatedAt());
    }
}
