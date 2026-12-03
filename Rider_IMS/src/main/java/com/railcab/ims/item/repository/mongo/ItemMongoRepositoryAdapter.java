package com.railcab.ims.item.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.item.Item;
import com.railcab.ims.item.ItemRepository;
import com.railcab.ims.item.persistence.mongo.ItemDocument;

/**
 * Mongo adapter. {@link #search} has no derived-query equivalent for a two-field
 * case-insensitive substring match, so it is implemented here with {@link MongoTemplate} —
 * same shape as {@code StockBucketBalanceMongoRepositoryAdapter#search}.
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class ItemMongoRepositoryAdapter implements ItemRepository {

    private final ItemMongoSpringRepository springRepository;
    private final MongoTemplate mongoTemplate;

    ItemMongoRepositoryAdapter(ItemMongoSpringRepository springRepository, MongoTemplate mongoTemplate) {
        this.springRepository = springRepository;
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public Item save(Item item) {
        return toDomain(springRepository.save(toDocument(item)));
    }

    @Override
    public Optional<Item> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<Item> findBySkuIgnoreCase(String sku) {
        return springRepository.findBySkuIgnoreCase(sku).map(this::toDomain);
    }

    @Override
    public boolean existsBySkuIgnoreCase(String sku) {
        return springRepository.existsBySkuIgnoreCase(sku);
    }

    @Override
    public Page<Item> search(String query, Pageable pageable) {
        Criteria criteria = new Criteria();
        if (StringUtils.hasText(query)) {
            criteria = new Criteria().orOperator(
                    Criteria.where("sku").regex(query, "i"),
                    Criteria.where("description").regex(query, "i"));
        }
        Query mongoQuery = Query.query(criteria).with(pageable);
        List<ItemDocument> content = mongoTemplate.find(mongoQuery, ItemDocument.class);
        long total = mongoTemplate.count(Query.query(criteria), ItemDocument.class);
        return new PageImpl<>(content.stream().map(this::toDomain).toList(), pageable, total);
    }

    private Item toDomain(ItemDocument doc) {
        return Item.builder()
                .id(doc.getId())
                .sku(doc.getSku())
                .description(doc.getDescription())
                .itemType(doc.getItemType())
                .status(doc.getStatus())
                .baseUom(doc.getBaseUom())
                .trackingMode(doc.getTrackingMode())
                .perishable(doc.isPerishable())
                .shelfLifeDays(doc.getShelfLifeDays())
                .categoryId(doc.getCategoryId())
                .hazmatClass(doc.getHazmatClass())
                .temperatureBand(doc.getTemperatureBand())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private ItemDocument toDocument(Item item) {
        return ItemDocument.builder()
                .id(item.getId())
                .sku(item.getSku())
                .description(item.getDescription())
                .itemType(item.getItemType())
                .status(item.getStatus())
                .baseUom(item.getBaseUom())
                .trackingMode(item.getTrackingMode())
                .perishable(item.isPerishable())
                .shelfLifeDays(item.getShelfLifeDays())
                .categoryId(item.getCategoryId())
                .hazmatClass(item.getHazmatClass())
                .temperatureBand(item.getTemperatureBand())
                .version(item.getVersion())
                .audit(toAuditInfoDocument(item.getAudit()))
                .build();
    }

    private AuditInfo toAuditInfo(AuditInfoDocument audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfo.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }

    private AuditInfoDocument toAuditInfoDocument(AuditInfo audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfoDocument.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }
}
