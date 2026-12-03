package com.railcab.train.cancellation.persistence;

import com.railcab.train.common.money.MoneyConstants;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * One IRCTC cancellation request against a booking (table {@code train_cancellations}); a booking
 * may have several (partial cancellations). {@link #version} gives optimistic locking.
 */
@Entity
@Table(name = "train_cancellations", uniqueConstraints =
        @UniqueConstraint(name = "uk_train_cancellations_agent_can_txn_id", columnNames = "agent_can_txn_id"))
@Getter
@Setter
public class TrainCancellation {

    /** Internal surrogate key. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Organization the record belongs to; null for records stored before organizations (V7 migration). */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    /** Optimistic-lock counter. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** Id of the owning {@code train_bookings} row. */
    @Column(name = "booking_id", nullable = false)
    private Long bookingId;

    /** Client transaction id of the booking (denormalised for IRCTC calls). */
    @Column(name = "client_txn_id", nullable = false, length = 100)
    private String clientTxnId;

    /** Agent-side cancellation transaction id sent to IRCTC; unique. */
    @Column(name = "agent_can_txn_id", nullable = false, length = 50)
    private String agentCanTxnId;

    /** Passenger token of the cancelled passenger(s). */
    @Column(name = "psgn_token", nullable = false, length = 6)
    private String psgnToken;

    @Column(name = "cancellation_charges", precision = 12, scale = 2)
    private BigDecimal cancellationCharges;

    /** Currency (ISO 4217) of {@code cancellationCharges}; set exactly when that amount is set (V9). */
    @Column(name = "cancellation_charges_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String cancellationChargesCurrency;

    @Column(name = "cash_deducted", precision = 12, scale = 2)
    private BigDecimal cashDeducted;

    /** Currency (ISO 4217) of {@code cashDeducted}; set exactly when that amount is set (V9). */
    @Column(name = "cash_deducted_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String cashDeductedCurrency;

    /** Refund IRCTC owes for this cancellation. */
    @Column(name = "refund_amount", precision = 12, scale = 2)
    private BigDecimal refundAmount;

    /** Currency (ISO 4217) of {@code refundAmount}; set exactly when that amount is set (V9). */
    @Column(name = "refund_amount_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String refundAmountCurrency;

    /** Raw JSON: IRCTC cancellation response. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "irctc_response")
    private String irctcResponse;

    /** TDR workflow state: PENDING, FILED, REFUND_PROCESSED or REJECTED. */
    @Column(name = "tdr_status", nullable = false, length = 32)
    private String tdrStatus = "PENDING";

    @CreationTimestamp
    @Column(name = "cancelled_at", nullable = false, updatable = false)
    private OffsetDateTime cancelledAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Why an admin cancelled on the customer's behalf; null for customer-initiated rows. */
    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    /** IRCTC reason index a TDR was filed with; null on cancellation rows. */
    @Column(name = "tdr_reason_index", length = 10)
    private String tdrReasonIndex;

    /** UAM id of the actor that created the row. */
    @Column(name = "created_by", length = 64)
    private String createdBy;

    /** UAM id of the actor that last changed the row. */
    @Column(name = "updated_by", length = 64)
    private String updatedBy;
}
