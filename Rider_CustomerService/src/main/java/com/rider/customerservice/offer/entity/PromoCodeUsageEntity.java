package com.rider.customerservice.offer.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Ported field-for-field from Rider_BookingsAPI's booking/persistence/jpa/PromoCodeUsageEntity.java. */
@Entity
@Table(name = "promo_code_usages")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PromoCodeUsageEntity {
    @Id
    private String id;
    private String userId;
    private String promoCode;
    /** The organization of the user who redeemed it (also for a shared promo); null for rows stored before organizations. */
    private String tenantId;
    private String rideId;
    @Column(name = "discount_amount", precision = 14, scale = 2)
    private BigDecimal discountAmount;
    /** Currency of {@link #discountAmount} (ISO 4217); set exactly when the amount is set. */
    @Column(name = "discount_amount_currency", length = 3)
    private String discountAmountCurrency;
    private LocalDateTime usedAt;
}
