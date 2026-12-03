package com.rider.driverearningsservice.incentive.entity;

import com.rider.driverearningsservice.incentive.IncentiveConstants;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Ported field-for-field from Rider_BookingsAPI's driver_incentives table/DriverIncentive model. */
@Entity
@Table(name = "driver_incentives")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DriverIncentiveEntity {

    @Id
    private String id;

    private String driverId;

    /** The organization this record belongs to (the creating caller's session organization); null for records stored before organizations. */
    private String tenantId;
    private String ruleName;
    private String description;

    @Column(name = "bonus_amount", precision = 14, scale = 2)
    @Builder.Default
    private BigDecimal bonusAmount = BigDecimal.ZERO;

    /** Currency (ISO 4217 code) of {@link #bonusAmount}; set exactly when the amount is set (V4 check). */
    @Column(name = "bonus_amount_currency", length = 3)
    private String bonusAmountCurrency;

    private LocalDate weekStartDate;
    private LocalDateTime awardedAt;

    @Builder.Default
    private String status = IncentiveConstants.STATUS_PENDING;
}
