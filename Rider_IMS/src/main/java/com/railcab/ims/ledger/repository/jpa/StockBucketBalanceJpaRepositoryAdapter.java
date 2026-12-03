package com.railcab.ims.ledger.repository.jpa;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.ims.ledger.MovementEndpoint;
import com.railcab.ims.ledger.StockBucketBalance;
import com.railcab.ims.ledger.StockBucketBalanceRepository;
import com.railcab.ims.ledger.persistence.jpa.StockBucketBalanceEntity;

import jakarta.persistence.EntityManager;

/**
 * MySQL adapter. {@link #applyDelta} uses a native {@code INSERT ... ON DUPLICATE KEY UPDATE} so
 * the increment is atomic at the database level — never a JPA read-then-save round trip, which
 * would lose updates under concurrent posting to the same bucket (BR-012's "concurrent allocation
 * is serialised per bucket" extends to every writer of a bucket's balance, not just allocation).
 */
@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class StockBucketBalanceJpaRepositoryAdapter implements StockBucketBalanceRepository {

    private static final String UPSERT_SQL = """
            INSERT INTO stock_bucket_balances
              (bucket_key, legal_entity_id, site_id, location_id, item_id, lot, serial, ownership, status, quantity, updated_at)
            VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11)
            ON DUPLICATE KEY UPDATE quantity = quantity + ?10, updated_at = ?11
            """;

    private final StockBucketBalanceJpaSpringRepository springRepository;
    private final EntityManager entityManager;

    StockBucketBalanceJpaRepositoryAdapter(StockBucketBalanceJpaSpringRepository springRepository,
            EntityManager entityManager) {
        this.springRepository = springRepository;
        this.entityManager = entityManager;
    }

    @Override
    public Optional<StockBucketBalance> findByBucketKey(String bucketKey) {
        return springRepository.findById(bucketKey).map(this::toDomain);
    }

    @Override
    @Transactional
    public StockBucketBalance applyDelta(MovementEndpoint endpoint, BigDecimal delta) {
        String key = endpoint.bucketKey();
        entityManager.createNativeQuery(UPSERT_SQL)
                .setParameter(1, key)
                .setParameter(2, endpoint.getLegalEntityId())
                .setParameter(3, endpoint.getSiteId())
                .setParameter(4, endpoint.getLocationId())
                .setParameter(5, endpoint.getItemId())
                .setParameter(6, endpoint.getLot())
                .setParameter(7, endpoint.getSerial())
                .setParameter(8, endpoint.getOwnership().name())
                .setParameter(9, endpoint.getStatus().name())
                .setParameter(10, delta)
                .setParameter(11, Instant.now())
                .executeUpdate();
        entityManager.clear();
        return springRepository.findById(key).map(this::toDomain)
                .orElseThrow(() -> new IllegalStateException("Upsert did not produce a balance row for " + key));
    }

    @Override
    public Page<StockBucketBalance> search(String legalEntityId, String siteId, String locationId, String itemId,
            String lot, String serial, Pageable pageable) {
        return springRepository.search(legalEntityId, siteId, locationId, itemId, lot, serial, pageable)
                .map(this::toDomain);
    }

    @Override
    public List<StockBucketBalance> findByLocationId(String locationId) {
        return springRepository.findByLocationId(locationId).stream().map(this::toDomain).toList();
    }

    @Override
    public boolean isOnHandZeroForItem(String itemId) {
        return springRepository.countNonZeroForItem(itemId) == 0;
    }

    private StockBucketBalance toDomain(StockBucketBalanceEntity e) {
        return StockBucketBalance.builder()
                .bucketKey(e.getBucketKey())
                .legalEntityId(e.getLegalEntityId())
                .siteId(e.getSiteId())
                .locationId(e.getLocationId())
                .itemId(e.getItemId())
                .lot(e.getLot())
                .serial(e.getSerial())
                .ownership(e.getOwnership())
                .status(e.getStatus())
                .quantity(e.getQuantity())
                .updatedAt(e.getUpdatedAt())
                .build();
    }
}
