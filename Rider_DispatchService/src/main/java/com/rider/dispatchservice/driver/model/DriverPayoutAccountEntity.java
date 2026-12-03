package com.rider.dispatchservice.driver.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * A driver's payout bank account ({@code driver_payout_accounts}, V10), one per driver. Kept apart from
 * {@link DriverEntity} so the bank details never enter the Redis driver cache. {@code toString} is not generated, so
 * the account number cannot reach a log by accident.
 */
@Entity
@Table(name = "driver_payout_accounts")
@Getter
@Setter
@NoArgsConstructor
public class DriverPayoutAccountEntity {

    @Id
    @Column(name = "driver_id")
    private String driverId;

    /** Organization (tenant) of the driver; null for a driver stored before organizations existed. */
    @Column(name = "tenant_id")
    private String tenantId;

    @Column(name = "account_holder_name", nullable = false, length = 100)
    private String accountHolderName;

    @Column(name = "account_number", nullable = false, length = 18)
    private String accountNumber;

    @Column(name = "ifsc_code", nullable = false, length = 11)
    private String ifscCode;

    @Column(name = "bank_name", length = 100)
    private String bankName;

    /** The driver's own UPI id (V12), lower-case; null when none is set. */
    @Column(name = "upi_id", length = 100)
    private String upiId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
