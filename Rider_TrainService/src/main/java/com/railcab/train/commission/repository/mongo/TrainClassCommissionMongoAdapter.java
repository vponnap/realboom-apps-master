package com.railcab.train.commission.repository.mongo;

import com.railcab.train.config.TrainMoneyProperties;
import com.railcab.train.commission.persistence.TrainClassCommissionCurrencies;
import com.railcab.train.common.money.MoneyConstants;
import java.util.TreeMap;
import java.util.Map;
import java.util.ArrayList;
import com.railcab.train.persistence.mongo.TenantCriteria;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.commission.persistence.TrainClassCommission;
import com.railcab.train.commission.persistence.mongo.TrainClassCommissionDocument;
import com.railcab.train.commission.repository.TrainClassCommissionRepository;
import com.railcab.train.persistence.mongo.MongoSequence;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/**
 * MongoDB implementation of {@link TrainClassCommissionRepository}; the default
 * ({@code railcab.train.persistence.type=mongo}). A duplicate class code raises a {@code DuplicateKeyException}.
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
class TrainClassCommissionMongoAdapter implements TrainClassCommissionRepository {

    private static final String COLLECTION = "train_class_commissions";

    private final MongoTemplate mongo;
    private final MongoSequence sequence;
    private final TrainClassCommissionMongoSpringRepository repository;
    private final TrainMoneyProperties money;

    /**
     * Creates the adapter.
     *
     * @param mongo      the Mongo template
     * @param sequence   the id sequence
     * @param repository the Spring Data repository
     * @param money      the currency for a new amount (railcab.train.currency)
     */
    TrainClassCommissionMongoAdapter(MongoTemplate mongo, MongoSequence sequence,
                                     TrainClassCommissionMongoSpringRepository repository, TrainMoneyProperties money) {
        this.mongo = mongo;
        this.sequence = sequence;
        this.repository = repository;
        this.money = money;
    }

    @Override
    public TrainClassCommission save(TrainClassCommission c) {
        Instant now = Instant.now();
        if (c.getId() == null && c.getTenantId() == null) {
            c.setTenantId(TenantAccess.stamp());
        }
        TrainClassCommissionCurrencies.fill(c, money.getCurrency());
        TrainClassCommissionDocument doc = toDocument(c);
        doc.setUpdatedAt(now);
        if (c.getId() == null) {
            doc.setId(sequence.next(COLLECTION));
            doc.setCreatedAt(now);
            doc = mongo.insert(doc);
        } else {
            doc = mongo.save(doc);
        }
        c.setId(doc.getId());
        c.setCreatedAt(toOffset(doc.getCreatedAt()));
        c.setUpdatedAt(toOffset(doc.getUpdatedAt()));
        return c;
    }

    @Override
    public Optional<TrainClassCommission> findById(Long id) {
        return repository.findById(id).map(TrainClassCommissionMongoAdapter::toEntity)
                .filter(c -> TenantAccess.canSee(c.getTenantId()));
    }

    @Override
    public boolean existsById(Long id) {
        return findById(id).isPresent();
    }

    @Override
    public Optional<TrainClassCommission> findExact(String classCode, String tenantId) {
        Query q = new Query(Criteria.where("classCode").is(classCode).and("tenant_id").is(tenantId));
        return Optional.ofNullable(mongo.findOne(q, TrainClassCommissionDocument.class))
                .map(TrainClassCommissionMongoAdapter::toEntity);
    }

    @Override
    public boolean existsByClassCode(String classCode) {
        return mongo.exists(new Query(Criteria.where("classCode").is(classCode).and("tenant_id").is(TenantAccess.stamp())),
                TrainClassCommissionDocument.class);
    }

    @Override
    public List<TrainClassCommission> findAllOrderByClassCode() {
        // Own rates and shared rates; where both define a class, the organization's own rate is the one it sees.
        Map<String, TrainClassCommission> byClass = new TreeMap<>();
        mongo.find(new Query(TenantCriteria.visible(TenantCriteria.SNAKE_FIELD)).with(Sort.by(Sort.Direction.ASC, "classCode")),
                        TrainClassCommissionDocument.class)
                .stream().map(TrainClassCommissionMongoAdapter::toEntity)
                .forEach(c -> byClass.merge(c.getClassCode(), c, (a, b) -> a.getTenantId() != null ? a : b));
        return new ArrayList<>(byClass.values());
    }

    @Override
    public void deleteById(Long id) {
        repository.deleteById(id);
    }

    private static TrainClassCommissionDocument toDocument(TrainClassCommission c) {
        TrainClassCommissionDocument d = new TrainClassCommissionDocument();
        d.setId(c.getId());
        d.setTenantId(c.getTenantId());
        d.setClassCode(c.getClassCode());
        d.setCommissionType(c.getCommissionType());
        d.setCommissionValue(c.getCommissionValue());
        d.setCommissionValueCurrency(c.getCommissionValueCurrency());
        d.setDescription(c.getDescription());
        d.setLastChangeReason(c.getLastChangeReason());
        d.setCreatedAt(c.getCreatedAt() == null ? null : c.getCreatedAt().toInstant());
        d.setCreatedBy(c.getCreatedBy());
        d.setUpdatedBy(c.getUpdatedBy());
        return d;
    }

    private static TrainClassCommission toEntity(TrainClassCommissionDocument d) {
        TrainClassCommission c = new TrainClassCommission();
        c.setId(d.getId());
        c.setTenantId(d.getTenantId());
        c.setClassCode(d.getClassCode());
        c.setCommissionType(d.getCommissionType());
        c.setCommissionValue(d.getCommissionValue());
        c.setCommissionValueCurrency(d.getCommissionValueCurrency());
        TrainClassCommissionCurrencies.fill(c, MoneyConstants.DEFAULT_CURRENCY);   // a document without it reads as INR
        c.setDescription(d.getDescription());
        c.setLastChangeReason(d.getLastChangeReason());
        c.setCreatedAt(toOffset(d.getCreatedAt()));
        c.setUpdatedAt(toOffset(d.getUpdatedAt()));
        c.setCreatedBy(d.getCreatedBy());
        c.setUpdatedBy(d.getUpdatedBy());
        return c;
    }

    private static OffsetDateTime toOffset(Instant t) {
        return t == null ? null : t.atOffset(ZoneOffset.UTC);
    }
}
