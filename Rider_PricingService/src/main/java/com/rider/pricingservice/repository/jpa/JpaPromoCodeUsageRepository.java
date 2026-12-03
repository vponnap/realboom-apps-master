package com.rider.pricingservice.repository.jpa;

import com.rider.pricingservice.domain.PromoCodeUsageEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data JPA binding for {@code promo_code_usages}. Not injected directly — see {@link PromoCodeUsageRepositoryImpl}. */
interface JpaPromoCodeUsageRepository extends JpaRepository<PromoCodeUsageEntity, String> {

    long countByUserIdAndPromoCode(String userId, String promoCode);

    long countByUserIdAndPromoCodeAndTenantIdIsNull(String userId, String promoCode);

    @Query("SELECT COUNT(u) FROM PromoCodeUsageEntity u WHERE u.userId = :userId AND u.promoCode = :promoCode "
            + "AND (u.tenantId IS NULL OR u.tenantId = :tenantId)")
    long countVisibleToTenant(@Param("userId") String userId, @Param("promoCode") String promoCode,
                              @Param("tenantId") String tenantId);
}
