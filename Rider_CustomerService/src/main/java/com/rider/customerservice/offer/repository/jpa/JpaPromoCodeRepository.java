package com.rider.customerservice.offer.repository.jpa;

import com.rider.customerservice.offer.entity.PromoCodeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data JPA binding for {@code promo_codes}. Not injected directly — see {@link PromoCodeRepositoryImpl}. */
interface JpaPromoCodeRepository extends JpaRepository<PromoCodeEntity, String> {

    List<PromoCodeEntity> findByIsActiveTrueOrderByValidUntilAsc();
}
