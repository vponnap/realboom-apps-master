package com.railcab.train.account.repository.mongo;

import com.railcab.train.persistence.mongo.TenantCriteria;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.account.IrctcAccountConstants;
import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.account.persistence.mongo.IrctcAccountDocument;
import com.railcab.train.account.repository.IrctcAccountRepository;
import com.railcab.train.account.repository.IrctcAccountStatusCountRow;
import com.railcab.train.common.PageResult;
import com.railcab.train.persistence.PageRequests;
import com.railcab.train.persistence.SearchPatterns;
import com.railcab.train.persistence.mongo.MongoSequence;
import org.bson.Document;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * MongoDB implementation of {@link IrctcAccountRepository}; the default
 * ({@code railcab.train.persistence.type=mongo}). Statuses are stored upper-case. The unique
 * {@code (user_id, irctc_user_login)} index and the unique sparse {@code active_login_key} index raise
 * {@code DuplicateKeyException} for a duplicate link or a second non-deleted account for one login.
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
class IrctcAccountMongoAdapter implements IrctcAccountRepository {

    private static final String COLLECTION = "irctc_accounts";
    /** Another organization's account looks absent. */
    private static final java.util.function.Predicate<IrctcAccount> VISIBLE = a -> TenantAccess.canSee(a.getTenantId());
    private static final Sort PRIMARY_FIRST_NEWEST = Sort.by(
            Sort.Order.desc("isPrimary"), Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final MongoTemplate mongo;
    private final MongoSequence sequence;
    private final IrctcAccountMongoSpringRepository repository;

    /**
     * Creates the adapter.
     *
     * @param mongo      the Mongo template
     * @param sequence   the id sequence
     * @param repository the Spring Data repository
     */
    IrctcAccountMongoAdapter(MongoTemplate mongo, MongoSequence sequence, IrctcAccountMongoSpringRepository repository) {
        this.mongo = mongo;
        this.sequence = sequence;
        this.repository = repository;
    }

    @Override
    public IrctcAccount save(IrctcAccount a) {
        Instant now = Instant.now();
        if (a.getStatus() != null) {
            a.setStatus(SearchPatterns.upper(a.getStatus()));
        }
        if (a.getId() == null && a.getTenantId() == null) {
            a.setTenantId(TenantAccess.stamp());
        }
        IrctcAccountDocument doc = toDocument(a);
        doc.setUpdatedAt(now);
        if (a.getId() == null) {
            doc.setId(sequence.next(COLLECTION));
            doc.setCreatedAt(now);
            doc = mongo.insert(doc);
        } else {
            doc = mongo.save(doc);
        }
        a.setId(doc.getId());
        a.setCreatedAt(toOffset(doc.getCreatedAt()));
        a.setUpdatedAt(toOffset(doc.getUpdatedAt()));
        return a;
    }

    @Override
    public Optional<IrctcAccount> findById(Long id) {
        return repository.findById(id).map(IrctcAccountMongoAdapter::toEntity).filter(VISIBLE);
    }

    @Override
    public List<IrctcAccount> findByUserId(String userId) {
        return mongo.find(new Query(Criteria.where("userId").is(userId)), IrctcAccountDocument.class)
                .stream().map(IrctcAccountMongoAdapter::toEntity).filter(VISIBLE).toList();
    }

    @Override
    public List<IrctcAccount> findByUserIdExcludingStatus(String userId, String excludedStatus) {
        Query q = new Query(Criteria.where("userId").is(userId).and("status").ne(SearchPatterns.upper(excludedStatus)))
                .with(PRIMARY_FIRST_NEWEST);
        return mongo.find(q, IrctcAccountDocument.class).stream().map(IrctcAccountMongoAdapter::toEntity).filter(VISIBLE).toList();
    }

    @Override
    public Optional<IrctcAccount> findFirstByUserIdExcludingStatus(String userId, String excludedStatus) {
        Query q = new Query(Criteria.where("userId").is(userId).and("status").ne(SearchPatterns.upper(excludedStatus)))
                .with(PRIMARY_FIRST_NEWEST).limit(1);
        return Optional.ofNullable(mongo.findOne(q, IrctcAccountDocument.class)).map(IrctcAccountMongoAdapter::toEntity).filter(VISIBLE);
    }

    @Override
    public Optional<IrctcAccount> findPrimaryByUserIdExcludingStatus(String userId, String excludedStatus) {
        Query q = new Query(Criteria.where("userId").is(userId).and("isPrimary").is(true)
                .and("status").ne(SearchPatterns.upper(excludedStatus)))
                .with(Sort.by(Sort.Direction.DESC, "id")).limit(1);
        return Optional.ofNullable(mongo.findOne(q, IrctcAccountDocument.class)).map(IrctcAccountMongoAdapter::toEntity).filter(VISIBLE);
    }

    @Override
    public Optional<IrctcAccount> findByIdAndUserIdExcludingStatus(Long id, String userId, String excludedStatus) {
        Query q = new Query(Criteria.where("id").is(id).and("userId").is(userId)
                .and("status").ne(SearchPatterns.upper(excludedStatus)));
        return Optional.ofNullable(mongo.findOne(q, IrctcAccountDocument.class)).map(IrctcAccountMongoAdapter::toEntity).filter(VISIBLE);
    }

    @Override
    public Optional<IrctcAccount> findFirstByUserIdAndStatus(String userId, String status) {
        Query q = new Query(Criteria.where("userId").is(userId).and("status").is(SearchPatterns.upper(status)))
                .with(PRIMARY_FIRST_NEWEST).limit(1);
        return Optional.ofNullable(mongo.findOne(q, IrctcAccountDocument.class)).map(IrctcAccountMongoAdapter::toEntity).filter(VISIBLE);
    }

    @Override
    public Optional<IrctcAccount> findByUserIdAndIrctcUserLogin(String userId, String irctcUserLogin) {
        Query q = new Query(Criteria.where("userId").is(userId).and("irctcUserLogin").is(irctcUserLogin));
        return Optional.ofNullable(mongo.findOne(q, IrctcAccountDocument.class)).map(IrctcAccountMongoAdapter::toEntity).filter(VISIBLE);
    }

    @Override
    public Optional<IrctcAccount> findLinkedByIrctcUserLogin(String irctcUserLogin, String deletedStatus) {
        if (irctcUserLogin == null) {
            return Optional.empty();
        }
        Query q = new Query(Criteria.where("activeLoginKey").is(irctcUserLogin.toLowerCase(Locale.ROOT))
                .and("status").ne(SearchPatterns.upper(deletedStatus)))
                .with(Sort.by(Sort.Direction.DESC, "id")).limit(1);
        return Optional.ofNullable(mongo.findOne(q, IrctcAccountDocument.class)).map(IrctcAccountMongoAdapter::toEntity);
    }

    @Override
    public int clearPrimaryForUser(String userId) {
        Query q = new Query(Criteria.where("userId").is(userId).and("isPrimary").is(true));
        return (int) mongo.updateMulti(q, new Update().set("isPrimary", false), IrctcAccountDocument.class)
                .getModifiedCount();
    }

    @Override
    public long countDistinctUsers() {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(TenantCriteria.visible(TenantCriteria.SNAKE_FIELD)),
                Aggregation.group("user_id"),
                Aggregation.count().as("total"));
        Document result = mongo.aggregate(agg, COLLECTION, Document.class).getUniqueMappedResult();
        return result == null ? 0L : ((Number) result.get("total")).longValue();
    }

    @Override
    public PageResult<IrctcAccount> searchForAdmin(String status, String search, int page, int size) {
        List<Criteria> all = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            all.add(Criteria.where("status").is(SearchPatterns.upper(status)));
        }
        if (search != null && !search.isBlank()) {
            Pattern p = Pattern.compile(Pattern.quote(search.trim()), Pattern.CASE_INSENSITIVE);
            all.add(new Criteria().orOperator(
                    Criteria.where("irctcUserLogin").regex(p),
                    Criteria.where("userId").regex(p)));
        }
        Query q = new Query(TenantCriteria.and(all.isEmpty() ? new Criteria() : new Criteria().andOperator(all), TenantCriteria.SNAKE_FIELD));
        Pageable pageable = PageRequests.of(page, size, NEWEST_FIRST);
        long total = mongo.count(q, IrctcAccountDocument.class);
        List<IrctcAccount> content = mongo.find(q.with(pageable), IrctcAccountDocument.class)
                .stream().map(IrctcAccountMongoAdapter::toEntity).toList();
        return PageResult.from(new PageImpl<>(content, pageable, total));
    }

    @Override
    public List<IrctcAccountStatusCountRow> countByStatus() {
        Aggregation agg = Aggregation.newAggregation(Aggregation.match(TenantCriteria.visible(TenantCriteria.SNAKE_FIELD)),
                Aggregation.group("status").count().as("total"));
        List<IrctcAccountStatusCountRow> rows = new ArrayList<>();
        for (Document d : mongo.aggregate(agg, COLLECTION, Document.class).getMappedResults()) {
            rows.add(new IrctcAccountStatusCountRow(d.getString("_id"), ((Number) d.get("total")).longValue()));
        }
        return rows;
    }

    private static IrctcAccountDocument toDocument(IrctcAccount a) {
        IrctcAccountDocument d = new IrctcAccountDocument();
        d.setId(a.getId());
        d.setTenantId(a.getTenantId());
        d.setUserId(a.getUserId());
        d.setIrctcUserLogin(a.getIrctcUserLogin());
        d.setIsPrimary(a.getIsPrimary());
        d.setStatus(a.getStatus());
        boolean deleted = IrctcAccountConstants.STATUS_DELETED.equals(a.getStatus());
        d.setActiveLoginKey(deleted || a.getIrctcUserLogin() == null
                ? null : a.getIrctcUserLogin().toLowerCase(Locale.ROOT));
        d.setCreatedAt(a.getCreatedAt() == null ? null : a.getCreatedAt().toInstant());
        d.setCreatedBy(a.getCreatedBy());
        d.setUpdatedBy(a.getUpdatedBy());
        return d;
    }

    private static IrctcAccount toEntity(IrctcAccountDocument d) {
        IrctcAccount a = new IrctcAccount();
        a.setId(d.getId());
        a.setTenantId(d.getTenantId());
        a.setUserId(d.getUserId());
        a.setIrctcUserLogin(d.getIrctcUserLogin());
        a.setIsPrimary(d.getIsPrimary());
        a.setStatus(d.getStatus());
        a.setCreatedAt(toOffset(d.getCreatedAt()));
        a.setUpdatedAt(toOffset(d.getUpdatedAt()));
        a.setCreatedBy(d.getCreatedBy());
        a.setUpdatedBy(d.getUpdatedBy());
        return a;
    }

    private static OffsetDateTime toOffset(Instant t) {
        return t == null ? null : t.atOffset(ZoneOffset.UTC);
    }
}
