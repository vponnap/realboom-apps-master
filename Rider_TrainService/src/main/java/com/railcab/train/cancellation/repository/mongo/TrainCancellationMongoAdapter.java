package com.railcab.train.cancellation.repository.mongo;

import com.railcab.train.cancellation.persistence.TrainCancellationCurrencies;
import com.railcab.train.config.TrainMoneyProperties;
import com.railcab.train.common.money.AmountCurrency;
import com.railcab.train.persistence.mongo.TenantCriteria;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.persistence.mongo.TrainCancellationDocument;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.common.PageResult;
import com.railcab.train.persistence.PageRequests;
import com.railcab.train.persistence.SearchPatterns;
import com.railcab.train.persistence.mongo.MongoSequence;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/**
 * MongoDB implementation of {@link TrainCancellationRepository}; the default
 * ({@code railcab.train.persistence.type=mongo}). Optimistic locking uses the document {@code @Version}; the
 * unique {@code agent_can_txn_id} index surfaces duplicates as a {@code DuplicateKeyException}.
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
class TrainCancellationMongoAdapter implements TrainCancellationRepository {

    private static final String COLLECTION = "train_cancellations";

    private final MongoTemplate mongo;
    private final MongoSequence sequence;
    private final TrainCancellationMongoSpringRepository repository;
    private final TrainMoneyProperties money;

    /**
     * Creates the adapter.
     *
     * @param mongo      the Mongo template
     * @param sequence   the id sequence
     * @param repository the Spring Data repository
     * @param money      the currency for a new amount (railcab.train.currency)
     */
    TrainCancellationMongoAdapter(MongoTemplate mongo, MongoSequence sequence,
                                  TrainCancellationMongoSpringRepository repository, TrainMoneyProperties money) {
        this.mongo = mongo;
        this.sequence = sequence;
        this.repository = repository;
        this.money = money;
    }

    @Override
    public TrainCancellation save(TrainCancellation c) {
        Instant now = Instant.now();
        boolean isNew = c.getId() == null;
        if (isNew && c.getTenantId() == null) {
            c.setTenantId(TenantAccess.stamp());
        }
        if (c.getTdrStatus() != null) {
            c.setTdrStatus(SearchPatterns.upper(c.getTdrStatus()));
        }
        TrainCancellationCurrencies.fill(c, money.getCurrency());
        TrainCancellationDocument doc = toDocument(c);
        doc.setUpdatedAt(now);
        if (isNew) {
            doc.setId(sequence.next(COLLECTION));
            doc.setVersion(null);
            doc.setCreatedAt(now);
            if (doc.getCancelledAt() == null) {
                doc.setCancelledAt(now);
            }
            doc = mongo.insert(doc);
        } else {
            doc = mongo.save(doc);
        }
        c.setId(doc.getId());
        c.setVersion(doc.getVersion());
        c.setCreatedAt(toOffset(doc.getCreatedAt()));
        c.setCancelledAt(toOffset(doc.getCancelledAt()));
        c.setUpdatedAt(toOffset(doc.getUpdatedAt()));
        return c;
    }

    @Override
    public Optional<TrainCancellation> findById(Long id) {
        return repository.findById(id).map(TrainCancellationMongoAdapter::toEntity)
                .filter(c -> TenantAccess.canSee(c.getTenantId()));
    }

    @Override
    public Optional<TrainCancellation> findByAgentCanTxnId(String agentCanTxnId) {
        Query q = new Query(Criteria.where("agentCanTxnId").is(agentCanTxnId));
        return Optional.ofNullable(mongo.findOne(q, TrainCancellationDocument.class))
                .map(TrainCancellationMongoAdapter::toEntity).filter(c -> TenantAccess.canSee(c.getTenantId()));
    }

    @Override
    public List<TrainCancellation> findByBookingId(Long bookingId) {
        Query q = new Query(Criteria.where("bookingId").is(bookingId))
                .with(Sort.by(Sort.Direction.ASC, "cancelledAt", "id"));
        return mongo.find(q, TrainCancellationDocument.class).stream()
                .map(TrainCancellationMongoAdapter::toEntity).filter(c -> TenantAccess.canSee(c.getTenantId())).toList();
    }

    @Override
    public long countByBookingId(Long bookingId) {
        return mongo.count(new Query(Criteria.where("bookingId").is(bookingId)), TrainCancellationDocument.class);
    }

    @Override
    public BigDecimal sumRefundAmountByBookingId(Long bookingId) {
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("booking_id").is(bookingId)),
                Aggregation.group().sum("refund_amount").as("total"));
        Document result = mongo.aggregate(agg, COLLECTION, Document.class).getUniqueMappedResult();
        Object total = result == null ? null : result.get("total");
        if (total == null) {
            return BigDecimal.ZERO;
        }
        if (total instanceof Decimal128 d) {
            return d.bigDecimalValue();
        }
        return new BigDecimal(total.toString());
    }

    @Override
    public PageResult<TrainCancellation> findByTdrStatus(String tdrStatus, int page, int size) {
        Pageable pageable = PageRequests.of(page, size);
        Query q = new Query(TenantCriteria.and(Criteria.where("tdrStatus").is(SearchPatterns.upper(tdrStatus)), TenantCriteria.SNAKE_FIELD));
        long total = mongo.count(q, TrainCancellationDocument.class);
        List<TrainCancellation> content = mongo.find(
                        q.with(pageable).with(Sort.by(Sort.Direction.DESC, "createdAt", "id")),
                        TrainCancellationDocument.class)
                .stream().map(TrainCancellationMongoAdapter::toEntity).toList();
        return PageResult.from(new PageImpl<>(content, pageable, total));
    }

    @Override
    public PageResult<TrainCancellation> findTdrFilings(String idPrefix, String tdrStatus, int page, int size) {
        Pageable pageable = PageRequests.of(page, size);
        Criteria criteria = Criteria.where("agentCanTxnId").regex("^" + java.util.regex.Pattern.quote(idPrefix));
        if (tdrStatus != null) {
            criteria = criteria.and("tdrStatus").is(SearchPatterns.upper(tdrStatus));
        }
        Query q = new Query(TenantCriteria.and(criteria, TenantCriteria.SNAKE_FIELD));
        long total = mongo.count(q, TrainCancellationDocument.class);
        List<TrainCancellation> content = mongo.find(
                        q.with(pageable).with(Sort.by(Sort.Direction.DESC, "createdAt", "id")),
                        TrainCancellationDocument.class)
                .stream().map(TrainCancellationMongoAdapter::toEntity).toList();
        return PageResult.from(new PageImpl<>(content, pageable, total));
    }

    private static TrainCancellationDocument toDocument(TrainCancellation c) {
        TrainCancellationDocument d = new TrainCancellationDocument();
        d.setId(c.getId());
        d.setVersion(c.getVersion());
        d.setTenantId(c.getTenantId());
        d.setBookingId(c.getBookingId());
        d.setClientTxnId(c.getClientTxnId());
        d.setAgentCanTxnId(c.getAgentCanTxnId());
        d.setPsgnToken(c.getPsgnToken());
        d.setCancellationCharges(c.getCancellationCharges());
        d.setCancellationChargesCurrency(c.getCancellationChargesCurrency());
        d.setCashDeducted(c.getCashDeducted());
        d.setCashDeductedCurrency(c.getCashDeductedCurrency());
        d.setRefundAmount(c.getRefundAmount());
        d.setRefundAmountCurrency(c.getRefundAmountCurrency());
        d.setIrctcResponse(c.getIrctcResponse());
        d.setTdrStatus(c.getTdrStatus());
        d.setCancelledAt(toInstant(c.getCancelledAt()));
        d.setCreatedAt(toInstant(c.getCreatedAt()));
        d.setCreatedBy(c.getCreatedBy());
        d.setUpdatedBy(c.getUpdatedBy());
        d.setCancelReason(c.getCancelReason());
        d.setTdrReasonIndex(c.getTdrReasonIndex());
        return d;
    }

    private static TrainCancellation toEntity(TrainCancellationDocument d) {
        TrainCancellation c = new TrainCancellation();
        c.setId(d.getId());
        c.setVersion(d.getVersion());
        c.setTenantId(d.getTenantId());
        c.setBookingId(d.getBookingId());
        c.setClientTxnId(d.getClientTxnId());
        c.setAgentCanTxnId(d.getAgentCanTxnId());
        c.setPsgnToken(d.getPsgnToken());
        c.setCancellationCharges(d.getCancellationCharges());
        c.setCancellationChargesCurrency(AmountCurrency.stored(d.getCancellationChargesCurrency(), d.getCancellationCharges()));
        c.setCashDeducted(d.getCashDeducted());
        c.setCashDeductedCurrency(AmountCurrency.stored(d.getCashDeductedCurrency(), d.getCashDeducted()));
        c.setRefundAmount(d.getRefundAmount());
        c.setRefundAmountCurrency(AmountCurrency.stored(d.getRefundAmountCurrency(), d.getRefundAmount()));
        c.setIrctcResponse(d.getIrctcResponse());
        c.setTdrStatus(d.getTdrStatus());
        c.setCancelledAt(toOffset(d.getCancelledAt()));
        c.setCreatedAt(toOffset(d.getCreatedAt()));
        c.setUpdatedAt(toOffset(d.getUpdatedAt()));
        c.setCreatedBy(d.getCreatedBy());
        c.setUpdatedBy(d.getUpdatedBy());
        c.setCancelReason(d.getCancelReason());
        c.setTdrReasonIndex(d.getTdrReasonIndex());
        return c;
    }

    private static Instant toInstant(OffsetDateTime t) {
        return t == null ? null : t.toInstant();
    }

    private static OffsetDateTime toOffset(Instant t) {
        return t == null ? null : t.atOffset(ZoneOffset.UTC);
    }
}
