package com.rider.customerservice.offer.repository;

import com.rider.customerservice.offer.entity.PromoCodeEntity;

import java.util.List;

/**
 * Database-agnostic persistence port for promo codes. Implementations (e.g.
 * {@code jpa.PromoCodeRepositoryImpl}) own the storage-specific details, so callers can
 * swap the backing store without touching the service layer.
 */
public interface PromoCodeRepository {

    List<PromoCodeEntity> findByIsActiveTrueOrderByValidUntilAsc();
}
