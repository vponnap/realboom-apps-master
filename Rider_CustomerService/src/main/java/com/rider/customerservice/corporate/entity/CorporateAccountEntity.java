package com.rider.customerservice.corporate.entity;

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

/** Ported field-for-field from Rider_BookingsAPI's corporate/CorporateAccount.java. */
@Entity
@Table(name = "corporate_accounts")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CorporateAccountEntity {

    @Id
    private String id;

    /** The organization this record belongs to (the creating caller's session organization); null for records stored before organizations. */
    private String tenantId;

    private String name;

    /** Unique per organization (partial indexes in V7), enforced in code by the organization-scoped existence check. */
    private String gstin;

    private String billingEmail;
    private String contactPhone;

    @Builder.Default
    @Column(name = "credit_limit", precision = 14, scale = 2)
    private BigDecimal creditLimit = BigDecimal.ZERO;

    /** Currency of {@link #creditLimit} (ISO 4217); set exactly when the limit is set. */
    @Column(name = "credit_limit_currency", length = 3)
    private String creditLimitCurrency;

    @Builder.Default
    @Column(name = "used_credit", precision = 14, scale = 2)
    private BigDecimal usedCredit = BigDecimal.ZERO;

    /** Currency of {@link #usedCredit} (ISO 4217); set exactly when the used credit is set. */
    @Column(name = "used_credit_currency", length = 3)
    private String usedCreditCurrency;

    @Builder.Default
    private Boolean active = Boolean.TRUE;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
