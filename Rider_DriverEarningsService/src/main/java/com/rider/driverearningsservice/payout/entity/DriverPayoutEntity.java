package com.rider.driverearningsservice.payout.entity;

import com.rider.driverearningsservice.payout.PayoutConstants;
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

/**
 * Ported field-for-field from Rider_BookingsAPI's driver_payouts table/DriverPayout model.
 * Bank details are snapshotted directly on the request DTO at request time (accountNumber/
 * ifscCode/accountHolderName/bankName) rather than looked up from a stored driver profile —
 * no service in the new architecture exposes a driver's stored bank details over HTTP
 * (Rider_DispatchService's DriverEntity explicitly leaves those columns unmapped), so this
 * service accepts them fresh on every payout request instead of guessing at a lookup that
 * doesn't exist.
 */
@Entity
@Table(name = "driver_payouts")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DriverPayoutEntity {

    @Id
    private String id;

    private String driverId;

    /** The organization this record belongs to (the creating caller's session organization); null for records stored before organizations. */
    private String tenantId;
    @Column(name = "requested_amount", precision = 14, scale = 2)
    private BigDecimal requestedAmount;

    /** Currency (ISO 4217 code) of {@link #requestedAmount}; set exactly when the amount is set (V4 check). */
    @Column(name = "requested_amount_currency", length = 3)
    private String requestedAmountCurrency;

    /** PENDING | PROCESSING | COMPLETED | FAILED */
    @Builder.Default
    private String status = PayoutConstants.STATUS_PENDING;

    private String accountHolderName;
    private String accountNumber;
    private String ifscCode;
    private String bankName;
    private String utrNumber;
    private String adminNotes;

    private LocalDateTime requestedAt;
    private LocalDateTime processedAt;
}
