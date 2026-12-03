package com.railcab.train.commission.persistence;

import com.railcab.train.common.money.MoneyConstants;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Platform commission configured per IRCTC journey class (table {@code train_class_commissions}).
 * {@link #classCode} is unique.
 */
@Entity
@Table(name = "train_class_commissions", uniqueConstraints =
        @UniqueConstraint(name = "uk_train_class_commissions_class_tenant", columnNames = {"class_code", "tenant_id"}))
@Getter
@Setter
public class TrainClassCommission {

    /** Internal surrogate key. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Organization the record belongs to; null for records stored before organizations (V7 migration). */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    /** IRCTC class code (SL, 3A, ...); unique. */
    @Column(name = "class_code", nullable = false, length = 10)
    private String classCode;

    /** {@code percentage} or {@code flat}. */
    @Column(name = "commission_type", nullable = false, length = 20)
    private String commissionType = "percentage";

    /** A percentage when type is percentage, otherwise a flat rupee amount. */
    @Column(name = "commission_value", nullable = false, precision = 12, scale = 3)
    private BigDecimal commissionValue;

    /** Currency (ISO 4217) of {@code commissionValue}; set only when the value is a flat amount, not a percentage (V9). */
    @Column(name = "commission_value_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String commissionValueCurrency;

    @Column(name = "description", length = 200)
    private String description;

    /** Why the admin last changed the row; null for rows never edited with a reason. */
    @Column(name = "last_change_reason", length = 200)
    private String lastChangeReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** UAM id of the admin that created the row. */
    @Column(name = "created_by", length = 64)
    private String createdBy;

    /** UAM id of the admin that last changed the row. */
    @Column(name = "updated_by", length = 64)
    private String updatedBy;
}
