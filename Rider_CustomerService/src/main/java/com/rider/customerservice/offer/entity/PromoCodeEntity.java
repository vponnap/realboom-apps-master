package com.rider.customerservice.offer.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Ported field-for-field from Rider_BookingsAPI's booking/persistence/jpa/PromoCodeEntity.java. */
@Entity
@Table(name = "promo_codes")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PromoCodeEntity {
    @Id
    private String id;

    /** Unique per organization and once among shared rows (partial indexes in V7). */
    private String code;

    /** The organization this promo belongs to; null = shared by every organization (and the fallback when an organization has no own promo). */
    private String tenantId;

    private String description;
    private String discountType;
    @Column(name = "discount_value", precision = 14, scale = 4)
    private BigDecimal discountValue;

    /** Currency of {@link #discountValue} when the promo is a flat amount; null for a PERCENTAGE promo. */
    @Column(name = "discount_value_currency", length = 3)
    private String discountValueCurrency;

    @Column(name = "max_discount_amount", precision = 14, scale = 2)
    private BigDecimal maxDiscountAmount;

    /** Currency of {@link #maxDiscountAmount} (ISO 4217); set exactly when the cap is set. */
    @Column(name = "max_discount_amount_currency", length = 3)
    private String maxDiscountAmountCurrency;

    @Builder.Default
    @Column(name = "min_order_amount", precision = 14, scale = 2)
    private BigDecimal minOrderAmount = BigDecimal.ZERO;

    /** Currency of {@link #minOrderAmount} (ISO 4217); set exactly when the minimum is set. */
    @Column(name = "min_order_amount_currency", length = 3)
    private String minOrderAmountCurrency;

    @Builder.Default
    private Integer usageLimit = 0;

    @Builder.Default
    private Integer usedCount = 0;

    @Builder.Default
    private Integer perUserLimit = 1;

    private LocalDateTime validFrom;
    private LocalDateTime validUntil;

    @Builder.Default
    private Boolean isActive = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "promo_code_vehicle_types", joinColumns = @JoinColumn(name = "promo_code_id"))
    @Column(name = "vehicle_type")
    private List<String> applicableVehicleTypes;
}
