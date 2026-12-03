package com.railcab.train.booking.repository.mongo;

import com.railcab.train.booking.persistence.mongo.TrainBookingDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

/**
 * Spring Data repository behind {@link TrainBookingMongoAdapter} for the simple key lookups. Queries
 * with sorting, paging or aggregation go through {@code MongoTemplate} in the adapter instead.
 */
interface TrainBookingMongoSpringRepository extends MongoRepository<TrainBookingDocument, Long> {

    /** Finds by external reference. */
    Optional<TrainBookingDocument> findByClientTxnId(String clientTxnId);

    /** Finds by external reference and owner. */
    Optional<TrainBookingDocument> findByClientTxnIdAndUserId(String clientTxnId, String userId);

    /** Existence check on the external reference. */
    boolean existsByClientTxnId(String clientTxnId);

    /** Newest booking carrying the PNR. */
    Optional<TrainBookingDocument> findFirstByPnrOrderByIdDesc(String pnr);

    /** Finds by Razorpay order id. */
    Optional<TrainBookingDocument> findByRazorpayOrderId(String razorpayOrderId);

    /** Finds by Razorpay payment id. */
    Optional<TrainBookingDocument> findByRazorpayPaymentId(String razorpayPaymentId);

    /** Finds by refund reference. */
    Optional<TrainBookingDocument> findByRefundReference(String refundReference);
}
