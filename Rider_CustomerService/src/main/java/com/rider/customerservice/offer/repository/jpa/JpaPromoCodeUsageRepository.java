package com.rider.customerservice.offer.repository.jpa;

import com.rider.customerservice.offer.entity.PromoCodeUsageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/** Spring Data JPA binding for {@code promo_code_usages}. Not injected directly — see {@link PromoCodeUsageRepositoryImpl}. */
interface JpaPromoCodeUsageRepository extends JpaRepository<PromoCodeUsageEntity, String> {

    @Query("select count(u) from PromoCodeUsageEntity u where u.userId = :userId and u.promoCode = :promoCode"
            + " and (:unrestricted = true or u.tenantId is null or u.tenantId = :tenantId)")
    long countByUserIdAndPromoCode(@Param("userId") String userId, @Param("promoCode") String promoCode,
                                   @Param("unrestricted") boolean unrestricted, @Param("tenantId") String tenantId);

    /** Rows of (promoCode, count): the grouped form of {@link #countByUserIdAndPromoCode}. */
    @Query("select u.promoCode, count(u) from PromoCodeUsageEntity u where u.userId = :userId and u.promoCode in :promoCodes"
            + " and (:unrestricted = true or u.tenantId is null or u.tenantId = :tenantId) group by u.promoCode")
    List<Object[]> countByUserIdPerPromoCode(@Param("userId") String userId,
                                             @Param("promoCodes") Collection<String> promoCodes,
                                             @Param("unrestricted") boolean unrestricted,
                                             @Param("tenantId") String tenantId);
}
