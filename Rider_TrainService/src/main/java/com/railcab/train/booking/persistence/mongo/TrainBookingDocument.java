package com.railcab.train.booking.persistence.mongo;

import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * MongoDB representation of a train booking (collection {@code train_bookings}, same name as the SQL
 * table). The field set mirrors {@link com.railcab.train.booking.persistence.TrainBooking}.
 *
 * <p>Storage rules: timestamps are BSON dates ({@link Instant}); money is {@code BigDecimal} stored as
 * Decimal128; status columns are stored upper case so queries stay indexable; {@link #journeyDate} is
 * an ISO {@code yyyy-MM-dd} string, which sorts and range-compares correctly and, unlike a BSON date,
 * does not depend on the JVM time zone. The unique columns that may be absent use partial unique
 * indexes so any number of documents may leave them empty.
 */
@Document(collection = "train_bookings")
@CompoundIndexes({
        @CompoundIndex(name = "idx_train_bookings_user_created", def = "{'userId': 1, 'createdAt': -1}"),
        @CompoundIndex(name = "idx_train_bookings_user_journey", def = "{'userId': 1, 'journeyDate': 1}"),
        @CompoundIndex(name = "idx_train_bookings_reconciliation_due",
                def = "{'nextReconciliationAt': 1, 'irctcBookingStatus': 1}")
})
@Getter
@Setter
public class TrainBookingDocument {

    @Id
    private Long id;

    @Version
    private Long version;

    /** Organization the booking was made in; absent for bookings stored before organizations. */
    @Indexed(name = "idx_train_bookings_tenant")
    private String tenantId;

    private String userId;

    private String irctcUserLogin;

    @Indexed(name = "uk_train_bookings_client_txn_id", unique = true)
    private String clientTxnId;

    private String trainNo;

    private String trainName;

    private String fromStn;

    private String toStn;

    private String boardingPoint;

    private String journeyDate;

    @Indexed(name = "idx_train_bookings_j_class")
    private String jClass;

    private String jQuota;

    private String contactMobile;

    private String contactEmail;

    private String passengers;

    private String infantList;

    private String avlResponse;

    private String bookingResponse;

    private String gstDetails;

    @Indexed(name = "idx_train_bookings_pnr")
    private String pnr;

    private String reservationId;

    @Indexed(name = "idx_train_bookings_irctc_status")
    private String irctcBookingStatus;

    private Integer attemptsCount;

    private BigDecimal ticketFare;

    /** Currency (ISO 4217) of {@code ticketFare}; absent on documents written before it existed (read as INR). */
    private String ticketFareCurrency;

    private BigDecimal cateringCharge;

    /** Currency (ISO 4217) of {@code cateringCharge}; absent on documents written before it existed (read as INR). */
    private String cateringChargeCurrency;

    private BigDecimal irctcServiceCharge;

    /** Currency (ISO 4217) of {@code irctcServiceCharge}; absent on documents written before it existed (read as INR). */
    private String irctcServiceChargeCurrency;

    private BigDecimal agentServiceCharge;

    /** Currency (ISO 4217) of {@code agentServiceCharge}; absent on documents written before it existed (read as INR). */
    private String agentServiceChargeCurrency;

    private BigDecimal ourServiceCharge;

    /** Currency (ISO 4217) of {@code ourServiceCharge}; absent on documents written before it existed (read as INR). */
    private String ourServiceChargeCurrency;

    private BigDecimal platformCommission;

    /** Currency (ISO 4217) of {@code platformCommission}; absent on documents written before it existed (read as INR). */
    private String platformCommissionCurrency;

    private BigDecimal platformCommissionPct;

    private BigDecimal platformGst;

    /** Currency (ISO 4217) of {@code platformGst}; absent on documents written before it existed (read as INR). */
    private String platformGstCurrency;

    private BigDecimal paymentFee;

    /** Currency (ISO 4217) of {@code paymentFee}; absent on documents written before it existed (read as INR). */
    private String paymentFeeCurrency;

    private BigDecimal paymentFeePct;

    private BigDecimal paymentFeeGst;

    /** Currency (ISO 4217) of {@code paymentFeeGst}; absent on documents written before it existed (read as INR). */
    private String paymentFeeGstCurrency;

    private BigDecimal totalAmount;

    /** Currency (ISO 4217) of {@code totalAmount}; absent on documents written before it existed (read as INR). */
    private String totalAmountCurrency;

    private BigDecimal paidAmount;

    /** Currency (ISO 4217) of {@code paidAmount}; absent on documents written before it existed (read as INR). */
    private String paidAmountCurrency;

    @Indexed(name = "idx_train_bookings_payment_status")
    private String localPaymentStatus;

    @Indexed(name = "uk_train_bookings_razorpay_order_id", unique = true,
            partialFilter = "{ 'razorpayOrderId': { $type: 'string' } }")
    private String razorpayOrderId;

    @Indexed(name = "uk_train_bookings_razorpay_payment_id", unique = true,
            partialFilter = "{ 'razorpayPaymentId': { $type: 'string' } }")
    private String razorpayPaymentId;

    private String razorpayRefundId;

    private String transactionId;

    private BigDecimal refundAmount;

    /** Currency (ISO 4217) of {@code refundAmount}; absent on documents written before it existed (read as INR). */
    private String refundAmountCurrency;

    private Instant refundedAt;

    private String reconciliationStatus;

    private String reconciliationNotes;

    private Instant lastReconciliationAt;

    private Instant nextReconciliationAt;

    private Instant paymentVerifiedAt;

    private String callbackNonce;

    private Instant callbackConsumedAt;

    @Indexed(name = "idx_train_bookings_refund_status")
    private String refundStatus;

    private BigDecimal refundedAmount;

    /** Currency (ISO 4217) of {@code refundedAmount}; absent on documents written before it existed (read as INR). */
    private String refundedAmountCurrency;

    @Indexed(name = "uk_train_bookings_refund_reference", unique = true,
            partialFilter = "{ 'refundReference': { $type: 'string' } }")
    private String refundReference;

    private Instant refundFlaggedAt;

    @CreatedDate
    @Indexed(name = "idx_train_bookings_created_at")
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    private String createdBy;

    private String updatedBy;

}
