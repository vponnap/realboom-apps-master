package com.railcab.train.booking.persistence;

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
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * An IRCTC ticket booking (table {@code train_bookings}).
 *
 * <p>A booking is addressed externally by its unique {@link #clientTxnId}; {@link #id} is an internal
 * surrogate key. Money columns are {@code numeric(12,2)} rupees (not paise). Status columns hold
 * upper-case codes ({@code PENDING}, {@code CONFIRMED}, ...) but every repository comparison is
 * case-insensitive. The JSON columns are stored as {@code jsonb} and exposed as raw JSON text.
 *
 * <p>{@link #version} provides optimistic locking: a concurrent update surfaces as
 * {@link org.springframework.dao.OptimisticLockingFailureException} and is never swallowed here.
 */
@Entity
@Table(name = "train_bookings", uniqueConstraints = {
        @UniqueConstraint(name = "uk_train_bookings_client_txn_id", columnNames = "client_txn_id"),
        @UniqueConstraint(name = "uk_train_bookings_razorpay_order_id", columnNames = "razorpay_order_id"),
        @UniqueConstraint(name = "uk_train_bookings_razorpay_payment_id", columnNames = "razorpay_payment_id"),
        @UniqueConstraint(name = "uk_train_bookings_refund_reference", columnNames = "refund_reference")
})
@Getter
@Setter
public class TrainBooking {

    /** Internal surrogate key. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Optimistic-lock counter, incremented by Hibernate on every update. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** Organization the booking was made in; null for bookings stored before organizations (V7 migration). */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    /** UAM user id of the booker. */
    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    /** IRCTC login the ticket is booked under. */
    @Column(name = "irctc_user_login", nullable = false, length = 100)
    private String irctcUserLogin;

    /** External booking reference; unique. */
    @Column(name = "client_txn_id", nullable = false, length = 100)
    private String clientTxnId;

    @Column(name = "train_no", nullable = false, length = 20)
    private String trainNo;

    @Column(name = "train_name", length = 200)
    private String trainName;

    @Column(name = "from_stn", nullable = false, length = 20)
    private String fromStn;

    @Column(name = "to_stn", nullable = false, length = 20)
    private String toStn;

    @Column(name = "boarding_point", nullable = false, length = 20)
    private String boardingPoint;

    @Column(name = "journey_date", nullable = false)
    private LocalDate journeyDate;

    /** IRCTC journey class code, e.g. {@code SL}, {@code 3A}. */
    @Column(name = "j_class", nullable = false, length = 10)
    private String jClass;

    @Column(name = "j_quota", nullable = false, length = 10)
    private String jQuota;

    @Column(name = "contact_mobile", length = 20)
    private String contactMobile;

    @Column(name = "contact_email", length = 200)
    private String contactEmail;

    /** Raw JSON array of passenger objects. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "passengers", nullable = false)
    private String passengers = "[]";

    /** Raw JSON array of infant passenger objects. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "infant_list")
    private String infantList;

    /** Raw JSON: IRCTC availability-enquiry response. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "avl_response")
    private String avlResponse;

    /** Raw JSON: IRCTC booking response. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "booking_response")
    private String bookingResponse;

    /** Raw JSON: GST details for the invoice. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "gst_details")
    private String gstDetails;

    @Column(name = "pnr", length = 20)
    private String pnr;

    @Column(name = "reservation_id", length = 100)
    private String reservationId;

    /** IRCTC booking status code (PENDING, CONFIRMED, FAILED, CANCELLED, ...). */
    @Column(name = "irctc_booking_status", nullable = false, length = 50)
    private String irctcBookingStatus = "PENDING";

    @Column(name = "attempts_count", nullable = false)
    private Integer attemptsCount = 0;

    @Column(name = "ticket_fare", precision = 12, scale = 2)
    private BigDecimal ticketFare;

    /** Currency (ISO 4217) of {@code ticketFare}; set exactly when that amount is set (V9). */
    @Column(name = "ticket_fare_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String ticketFareCurrency;

    @Column(name = "catering_charge", precision = 12, scale = 2)
    private BigDecimal cateringCharge;

    /** Currency (ISO 4217) of {@code cateringCharge}; set exactly when that amount is set (V9). */
    @Column(name = "catering_charge_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String cateringChargeCurrency;

    @Column(name = "irctc_service_charge", precision = 12, scale = 2)
    private BigDecimal irctcServiceCharge;

    /** Currency (ISO 4217) of {@code irctcServiceCharge}; set exactly when that amount is set (V9). */
    @Column(name = "irctc_service_charge_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String irctcServiceChargeCurrency;

    @Column(name = "agent_service_charge", precision = 12, scale = 2)
    private BigDecimal agentServiceCharge;

    /** Currency (ISO 4217) of {@code agentServiceCharge}; set exactly when that amount is set (V9). */
    @Column(name = "agent_service_charge_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String agentServiceChargeCurrency;

    @Column(name = "our_service_charge", precision = 12, scale = 2)
    private BigDecimal ourServiceCharge;

    /** Currency (ISO 4217) of {@code ourServiceCharge}; set exactly when that amount is set (V9). */
    @Column(name = "our_service_charge_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String ourServiceChargeCurrency;

    @Column(name = "platform_commission", precision = 12, scale = 2)
    private BigDecimal platformCommission;

    /** Currency (ISO 4217) of {@code platformCommission}; set exactly when that amount is set (V9). */
    @Column(name = "platform_commission_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String platformCommissionCurrency;

    @Column(name = "platform_commission_pct", precision = 6, scale = 3)
    private BigDecimal platformCommissionPct;

    @Column(name = "platform_gst", precision = 12, scale = 2)
    private BigDecimal platformGst;

    /** Currency (ISO 4217) of {@code platformGst}; set exactly when that amount is set (V9). */
    @Column(name = "platform_gst_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String platformGstCurrency;

    @Column(name = "payment_fee", precision = 12, scale = 2)
    private BigDecimal paymentFee;

    /** Currency (ISO 4217) of {@code paymentFee}; set exactly when that amount is set (V9). */
    @Column(name = "payment_fee_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String paymentFeeCurrency;

    @Column(name = "payment_fee_pct", precision = 6, scale = 3)
    private BigDecimal paymentFeePct;

    @Column(name = "payment_fee_gst", precision = 12, scale = 2)
    private BigDecimal paymentFeeGst;

    /** Currency (ISO 4217) of {@code paymentFeeGst}; set exactly when that amount is set (V9). */
    @Column(name = "payment_fee_gst_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String paymentFeeGstCurrency;

    @Column(name = "total_amount", precision = 12, scale = 2)
    private BigDecimal totalAmount;

    /** Currency (ISO 4217) of {@code totalAmount}; set exactly when that amount is set (V9). */
    @Column(name = "total_amount_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String totalAmountCurrency;

    /** Amount actually captured from the customer. */
    @Column(name = "paid_amount", precision = 12, scale = 2)
    private BigDecimal paidAmount;

    /** Currency (ISO 4217) of {@code paidAmount}; set exactly when that amount is set (V9). */
    @Column(name = "paid_amount_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String paidAmountCurrency;

    /** Local payment status (PENDING, PAID, FAILED, REFUNDED, ...). */
    @Column(name = "local_payment_status", nullable = false, length = 50)
    private String localPaymentStatus = "PENDING";

    @Column(name = "razorpay_order_id", length = 100)
    private String razorpayOrderId;

    @Column(name = "razorpay_payment_id", length = 100)
    private String razorpayPaymentId;

    @Column(name = "razorpay_refund_id", length = 100)
    private String razorpayRefundId;

    @Column(name = "transaction_id", length = 100)
    private String transactionId;

    /** Legacy: the refund amount computed for this booking (what should be refunded). */
    @Column(name = "refund_amount", precision = 12, scale = 2)
    private BigDecimal refundAmount;

    /** Currency (ISO 4217) of {@code refundAmount}; set exactly when that amount is set (V9). */
    @Column(name = "refund_amount_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String refundAmountCurrency;

    /** Legacy: when the refund was completed. */
    @Column(name = "refunded_at")
    private OffsetDateTime refundedAt;

    @Column(name = "reconciliation_status", length = 20)
    private String reconciliationStatus = "PENDING";

    @Column(name = "reconciliation_notes", columnDefinition = "text")
    private String reconciliationNotes;

    @Column(name = "last_reconciliation_at")
    private OffsetDateTime lastReconciliationAt;

    @Column(name = "next_reconciliation_at")
    private OffsetDateTime nextReconciliationAt;

    /** When the Razorpay payment was verified server-side. */
    @Column(name = "payment_verified_at")
    private OffsetDateTime paymentVerifiedAt;

    /** One-time token that signs the IRCTC return link. */
    @Column(name = "callback_nonce", length = 64)
    private String callbackNonce;

    /** When the IRCTC return link was used; set once. */
    @Column(name = "callback_consumed_at")
    private OffsetDateTime callbackConsumedAt;

    /** Refund state: NONE, PENDING, PROCESSING, REFUNDED or FAILED. */
    @Column(name = "refund_status", nullable = false, length = 32)
    private String refundStatus = "NONE";

    /** Amount confirmed refunded to the customer. */
    @Column(name = "refunded_amount", precision = 12, scale = 2)
    private BigDecimal refundedAmount;

    /** Currency (ISO 4217) of {@code refundedAmount}; set exactly when that amount is set (V9). */
    @Column(name = "refunded_amount_currency", length = MoneyConstants.CURRENCY_CODE_LENGTH)
    private String refundedAmountCurrency;

    /** Idempotency reference of the refund request; unique when set. */
    @Column(name = "refund_reference", length = 64)
    private String refundReference;

    /** When the booking was flagged as needing a refund (e.g. paid but IRCTC failed). */
    @Column(name = "refund_flagged_at")
    private OffsetDateTime refundFlaggedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** UAM id of the actor that created the row (the booker, or an admin). */
    @Column(name = "created_by", length = 64)
    private String createdBy;

    /** UAM id of the actor that last changed the row (user, admin or {@code system}). */
    @Column(name = "updated_by", length = 64)
    private String updatedBy;
}
