package com.railcab.ims.ledger.repository.mongo;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import com.railcab.ims.ledger.MovementEndpoint;
import com.railcab.ims.ledger.StockBucketBalance;
import com.railcab.ims.ledger.StockBucketBalanceRepository;
import com.railcab.ims.ledger.persistence.mongo.StockBucketBalanceDocument;

/**
 * Mongo adapter. {@link #applyDelta} uses {@code findAndModify} with {@code $inc} and
 * {@code upsert(true)} — atomic at the document level, the Mongo equivalent of the JPA adapter's
 * native {@code ON DUPLICATE KEY UPDATE}.
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class StockBucketBalanceMongoRepositoryAdapter implements StockBucketBalanceRepository {

    private final StockBucketBalanceMongoSpringRepository springRepository;
    private final MongoTemplate mongoTemplate;

    StockBucketBalanceMongoRepositoryAdapter(StockBucketBalanceMongoSpringRepository springRepository,
            MongoTemplate mongoTemplate) {
        this.springRepository = springRepository;
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public Optional<StockBucketBalance> findByBucketKey(String bucketKey) {
        return springRepository.findById(bucketKey).map(this::toDomain);
    }

    @Override
    public StockBucketBalance applyDelta(MovementEndpoint endpoint, BigDecimal delta) {
        String key = endpoint.bucketKey();
        Query query = Query.query(Criteria.where("_id").is(key));
        Update update = new Update()
                .inc("quantity", delta)
                .set("updatedAt", Instant.now())
                .setOnInsert("legalEntityId", endpoint.getLegalEntityId())
                .setOnInsert("siteId", endpoint.getSiteId())
                .setOnInsert("locationId", endpoint.getLocationId())
                .setOnInsert("itemId", endpoint.getItemId())
                .setOnInsert("lot", endpoint.getLot())
                .setOnInsert("serial", endpoint.getSerial())
                .setOnInsert("ownership", endpoint.getOwnership())
                .setOnInsert("status", endpoint.getStatus());
        StockBucketBalanceDocument result = mongoTemplate.findAndModify(query, update,
                FindAndModifyOptions.options().upsert(true).returnNew(true), StockBucketBalanceDocument.class);
        if (result == null) {
            throw new IllegalStateException("Upsert did not produce a balance document for " + key);
        }
        return toDomain(result);
    }

    @Override
    public Page<StockBucketBalance> search(String legalEntityId, String siteId, String locationId, String itemId,
            String lot, String serial, Pageable pageable) {
        Criteria criteria = new Criteria();
        List<Criteria> filters = new java.util.ArrayList<>();
        addIfPresent(filters, "legalEntityId", legalEntityId);
        addIfPresent(filters, "siteId", siteId);
        addIfPresent(filters, "locationId", locationId);
        addIfPresent(filters, "itemId", itemId);
        addIfPresent(filters, "lot", lot);
        addIfPresent(filters, "serial", serial);
        if (!filters.isEmpty()) {
            criteria = criteria.andOperator(filters.toArray(new Criteria[0]));
        }
        Query query = Query.query(criteria).with(pageable);
        List<StockBucketBalanceDocument> content = mongoTemplate.find(query, StockBucketBalanceDocument.class);
        long total = mongoTemplate.count(Query.query(criteria), StockBucketBalanceDocument.class);
        return new PageImpl<>(content.stream().map(this::toDomain).toList(), pageable, total);
    }

    private void addIfPresent(List<Criteria> filters, String field, String value) {
        if (StringUtils.hasText(value)) {
            filters.add(Criteria.where(field).is(value));
        }
    }

    @Override
    public List<StockBucketBalance> findByLocationId(String locationId) {
        return springRepository.findByLocationId(locationId).stream().map(this::toDomain).toList();
    }

    @Override
    public boolean isOnHandZeroForItem(String itemId) {
        return springRepository.countByItemIdAndQuantityNot(itemId, BigDecimal.ZERO) == 0;
    }

    private StockBucketBalance toDomain(StockBucketBalanceDocument d) {
        return StockBucketBalance.builder()
                .bucketKey(d.getBucketKey())
                .legalEntityId(d.getLegalEntityId())
                .siteId(d.getSiteId())
                .locationId(d.getLocationId())
                .itemId(d.getItemId())
                .lot(d.getLot())
                .serial(d.getSerial())
                .ownership(d.getOwnership())
                .status(d.getStatus())
                .quantity(d.getQuantity())
                .updatedAt(d.getUpdatedAt())
                .build();
    }
}
