package com.railcab.config.qa.adapter.out.mongo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import com.railcab.config.qa.adapter.out.QaPaging;
import com.railcab.config.qa.adapter.out.QaPersistenceConstants;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaEndpoint;
import com.railcab.config.qa.domain.QaEndpointFilter;
import com.railcab.config.qa.domain.QaEndpointRepository;
import com.railcab.config.qa.domain.QaEndpointSlice;

/** MongoDB implementation of {@link QaEndpointRepository}; active when {@code railcab.config.persistence.type=mongo}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.config.persistence", name = "type", havingValue = "mongo")
public class QaEndpointMongoAdapter implements QaEndpointRepository {

    private static final Sort BY_MODULE = Sort.by(Sort.Order.asc(QaPersistenceConstants.FIELD_MODULE),
            Sort.Order.asc(QaPersistenceConstants.FIELD_SUB_MODULE), Sort.Order.asc(QaPersistenceConstants.FIELD_PATH),
            Sort.Order.asc(QaPersistenceConstants.FIELD_METHOD), Sort.Order.asc(QaPersistenceConstants.FIELD_MONGO_ID));

    private final MongoTemplate mongo;

    public QaEndpointMongoAdapter(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public List<QaEndpoint> findAll(int limit) {
        Query query = new Query().with(BY_MODULE).limit(QaPaging.limit(limit, QaConstants.MAX_ENDPOINT_ROWS));
        return mongo.find(query, QaEndpointDocument.class).stream().map(QaEndpointMongoAdapter::toDomain).toList();
    }

    @Override
    public void saveAll(Collection<QaEndpoint> endpoints) {
        endpoints.forEach(e -> mongo.save(toDocument(e)));
    }

    @Override
    public void deleteAllById(Collection<String> ids) {
        if (!ids.isEmpty()) {
            mongo.remove(new Query(Criteria.where(QaPersistenceConstants.FIELD_MONGO_ID).in(ids)), QaEndpointDocument.class);
        }
    }

    @Override
    public Optional<QaEndpoint> findById(String id) {
        return Optional.ofNullable(mongo.findById(id, QaEndpointDocument.class)).map(QaEndpointMongoAdapter::toDomain);
    }

    @Override
    public QaEndpointSlice search(QaEndpointFilter filter, int page, int size) {
        int safeSize = QaPaging.limit(size, QaConstants.MAX_EXPORT_ROWS);
        Query query = filter(filter);
        long total = mongo.count(query, QaEndpointDocument.class);
        query.with(BY_MODULE).skip((long) Math.max(page, 0) * safeSize).limit(safeSize);
        return new QaEndpointSlice(mongo.find(query, QaEndpointDocument.class).stream().map(QaEndpointMongoAdapter::toDomain)
                .toList(), total);
    }

    private static Query filter(QaEndpointFilter f) {
        List<Criteria> all = new ArrayList<>();
        if (f.module() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_MODULE).is(f.module()));
        }
        if (f.subModule() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_SUB_MODULE).is(f.subModule()));
        }
        if (f.method() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_METHOD).is(f.method()));
        }
        if (f.tested() != null) {
            all.add(f.tested() ? Criteria.where(QaPersistenceConstants.FIELD_HIT_COUNT).gt(0)
                    : Criteria.where(QaPersistenceConstants.FIELD_HIT_COUNT).is(0));
        }
        if (f.documented() != null) {
            all.add(Criteria.where(QaPersistenceConstants.FIELD_DOCUMENTED).is(f.documented()));
        }
        if (f.q() != null) {
            Pattern text = Pattern.compile(Pattern.quote(f.q()), Pattern.CASE_INSENSITIVE);
            all.add(new Criteria().orOperator(Criteria.where(QaPersistenceConstants.FIELD_PATH).regex(text),
                    Criteria.where(QaPersistenceConstants.FIELD_MODULE).regex(text),
                    Criteria.where(QaPersistenceConstants.FIELD_SUB_MODULE).regex(text),
                    Criteria.where(QaPersistenceConstants.FIELD_PRIVILEGE_NAME).regex(text)));
        }
        return all.isEmpty() ? new Query() : new Query(new Criteria().andOperator(all));
    }

    private static QaEndpointDocument toDocument(QaEndpoint e) {
        QaEndpointDocument d = new QaEndpointDocument();
        d.setId(e.id());
        d.setMethod(e.method());
        d.setPath(e.path());
        d.setPrivilegeName(e.privilegeName());
        d.setPrivilegeId(e.privilegeId());
        d.setService(e.service());
        d.setModule(e.module());
        d.setSubModule(e.subModule());
        d.setOperation(e.operation());
        d.setDescription(e.description());
        d.setDocumented(e.documented());
        d.setHitCount(e.hitCount());
        d.setCallCount(e.callCount());
        d.setLastHitAt(e.lastHitAt());
        d.setLastHitRunId(e.lastHitRunId());
        d.setMappedTestKeys(e.mappedTestKeys());
        d.setFirstSeenAt(e.firstSeenAt());
        d.setSyncedAt(e.syncedAt());
        return d;
    }

    private static QaEndpoint toDomain(QaEndpointDocument d) {
        return new QaEndpoint(d.getId(), d.getMethod(), d.getPath(), d.getPrivilegeName(), d.getPrivilegeId(), d.getService(),
                d.getModule(), d.getSubModule(), d.getOperation(), d.getDescription(), d.isDocumented(), d.getHitCount(),
                d.getCallCount(), d.getLastHitAt(), d.getLastHitRunId(),
                d.getMappedTestKeys() == null ? List.of() : d.getMappedTestKeys(), d.getFirstSeenAt(), d.getSyncedAt());
    }
}
