package com.railcab.ims.item.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.item.Item;
import com.railcab.ims.item.ItemRepository;
import com.railcab.ims.item.persistence.jpa.ItemEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class ItemJpaRepositoryAdapter implements ItemRepository {

    private final ItemJpaSpringRepository springRepository;

    ItemJpaRepositoryAdapter(ItemJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Item save(Item item) {
        return toDomain(springRepository.save(toEntity(item)));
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
        return springRepository.search(query, pageable).map(this::toDomain);
    }

    private Item toDomain(ItemEntity entity) {
        return Item.builder()
                .id(entity.getId())
                .sku(entity.getSku())
                .description(entity.getDescription())
                .itemType(entity.getItemType())
                .status(entity.getStatus())
                .baseUom(entity.getBaseUom())
                .trackingMode(entity.getTrackingMode())
                .perishable(entity.isPerishable())
                .shelfLifeDays(entity.getShelfLifeDays())
                .categoryId(entity.getCategoryId())
                .hazmatClass(entity.getHazmatClass())
                .temperatureBand(entity.getTemperatureBand())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private ItemEntity toEntity(Item item) {
        return ItemEntity.builder()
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
                .audit(toAuditInfoEmbeddable(item.getAudit()))
                .build();
    }

    private AuditInfo toAuditInfo(AuditInfoEmbeddable audit) {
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

    private AuditInfoEmbeddable toAuditInfoEmbeddable(AuditInfo audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfoEmbeddable.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }
}
