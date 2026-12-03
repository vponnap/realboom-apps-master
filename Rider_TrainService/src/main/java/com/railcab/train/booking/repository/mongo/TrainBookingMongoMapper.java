package com.railcab.train.booking.repository.mongo;

import com.railcab.train.common.money.AmountCurrency;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.persistence.mongo.TrainBookingDocument;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;

/** Converts between the {@link TrainBooking} domain object and its {@link TrainBookingDocument}. */
final class TrainBookingMongoMapper {

    private TrainBookingMongoMapper() {
    }

    /** Builds the document for an entity; status codes are normalised to upper case. */
    static TrainBookingDocument toDocument(TrainBooking e) {
        TrainBookingDocument d = new TrainBookingDocument();
        d.setId(e.getId());
        d.setVersion(e.getVersion());
        d.setTenantId(e.getTenantId());
        d.setUserId(e.getUserId());
        d.setIrctcUserLogin(e.getIrctcUserLogin());
        d.setClientTxnId(e.getClientTxnId());
        d.setTrainNo(e.getTrainNo());
        d.setTrainName(e.getTrainName());
        d.setFromStn(e.getFromStn());
        d.setToStn(e.getToStn());
        d.setBoardingPoint(e.getBoardingPoint());
        d.setJourneyDate(date(e.getJourneyDate()));
        d.setJClass(e.getJClass());
        d.setJQuota(e.getJQuota());
        d.setContactMobile(e.getContactMobile());
        d.setContactEmail(e.getContactEmail());
        d.setPassengers(e.getPassengers());
        d.setInfantList(e.getInfantList());
        d.setAvlResponse(e.getAvlResponse());
        d.setBookingResponse(e.getBookingResponse());
        d.setGstDetails(e.getGstDetails());
        d.setPnr(e.getPnr());
        d.setReservationId(e.getReservationId());
        d.setIrctcBookingStatus(upper(e.getIrctcBookingStatus()));
        d.setAttemptsCount(e.getAttemptsCount());
        d.setTicketFare(e.getTicketFare());
        d.setTicketFareCurrency(e.getTicketFareCurrency());
        d.setCateringCharge(e.getCateringCharge());
        d.setCateringChargeCurrency(e.getCateringChargeCurrency());
        d.setIrctcServiceCharge(e.getIrctcServiceCharge());
        d.setIrctcServiceChargeCurrency(e.getIrctcServiceChargeCurrency());
        d.setAgentServiceCharge(e.getAgentServiceCharge());
        d.setAgentServiceChargeCurrency(e.getAgentServiceChargeCurrency());
        d.setOurServiceCharge(e.getOurServiceCharge());
        d.setOurServiceChargeCurrency(e.getOurServiceChargeCurrency());
        d.setPlatformCommission(e.getPlatformCommission());
        d.setPlatformCommissionCurrency(e.getPlatformCommissionCurrency());
        d.setPlatformCommissionPct(e.getPlatformCommissionPct());
        d.setPlatformGst(e.getPlatformGst());
        d.setPlatformGstCurrency(e.getPlatformGstCurrency());
        d.setPaymentFee(e.getPaymentFee());
        d.setPaymentFeeCurrency(e.getPaymentFeeCurrency());
        d.setPaymentFeePct(e.getPaymentFeePct());
        d.setPaymentFeeGst(e.getPaymentFeeGst());
        d.setPaymentFeeGstCurrency(e.getPaymentFeeGstCurrency());
        d.setTotalAmount(e.getTotalAmount());
        d.setTotalAmountCurrency(e.getTotalAmountCurrency());
        d.setPaidAmount(e.getPaidAmount());
        d.setPaidAmountCurrency(e.getPaidAmountCurrency());
        d.setLocalPaymentStatus(upper(e.getLocalPaymentStatus()));
        d.setRazorpayOrderId(e.getRazorpayOrderId());
        d.setRazorpayPaymentId(e.getRazorpayPaymentId());
        d.setRazorpayRefundId(e.getRazorpayRefundId());
        d.setTransactionId(e.getTransactionId());
        d.setRefundAmount(e.getRefundAmount());
        d.setRefundAmountCurrency(e.getRefundAmountCurrency());
        d.setRefundedAt(instant(e.getRefundedAt()));
        d.setReconciliationStatus(upper(e.getReconciliationStatus()));
        d.setReconciliationNotes(e.getReconciliationNotes());
        d.setLastReconciliationAt(instant(e.getLastReconciliationAt()));
        d.setNextReconciliationAt(instant(e.getNextReconciliationAt()));
        d.setPaymentVerifiedAt(instant(e.getPaymentVerifiedAt()));
        d.setCallbackNonce(e.getCallbackNonce());
        d.setCallbackConsumedAt(instant(e.getCallbackConsumedAt()));
        d.setRefundStatus(upper(e.getRefundStatus()));
        d.setRefundedAmount(e.getRefundedAmount());
        d.setRefundedAmountCurrency(e.getRefundedAmountCurrency());
        d.setRefundReference(e.getRefundReference());
        d.setRefundFlaggedAt(instant(e.getRefundFlaggedAt()));
        d.setCreatedAt(instant(e.getCreatedAt()));
        d.setUpdatedAt(instant(e.getUpdatedAt()));
        d.setCreatedBy(e.getCreatedBy());
        d.setUpdatedBy(e.getUpdatedBy());
        return d;
    }

    /** Builds a fresh entity from a stored document. */
    static TrainBooking toEntity(TrainBookingDocument d) {
        TrainBooking e = new TrainBooking();
        e.setId(d.getId());
        e.setVersion(d.getVersion());
        e.setTenantId(d.getTenantId());
        e.setUserId(d.getUserId());
        e.setIrctcUserLogin(d.getIrctcUserLogin());
        e.setClientTxnId(d.getClientTxnId());
        e.setTrainNo(d.getTrainNo());
        e.setTrainName(d.getTrainName());
        e.setFromStn(d.getFromStn());
        e.setToStn(d.getToStn());
        e.setBoardingPoint(d.getBoardingPoint());
        e.setJourneyDate(date(d.getJourneyDate()));
        e.setJClass(d.getJClass());
        e.setJQuota(d.getJQuota());
        e.setContactMobile(d.getContactMobile());
        e.setContactEmail(d.getContactEmail());
        e.setPassengers(d.getPassengers());
        e.setInfantList(d.getInfantList());
        e.setAvlResponse(d.getAvlResponse());
        e.setBookingResponse(d.getBookingResponse());
        e.setGstDetails(d.getGstDetails());
        e.setPnr(d.getPnr());
        e.setReservationId(d.getReservationId());
        e.setIrctcBookingStatus(d.getIrctcBookingStatus());
        e.setAttemptsCount(d.getAttemptsCount());
        e.setTicketFare(d.getTicketFare());
        e.setTicketFareCurrency(AmountCurrency.stored(d.getTicketFareCurrency(), d.getTicketFare()));
        e.setCateringCharge(d.getCateringCharge());
        e.setCateringChargeCurrency(AmountCurrency.stored(d.getCateringChargeCurrency(), d.getCateringCharge()));
        e.setIrctcServiceCharge(d.getIrctcServiceCharge());
        e.setIrctcServiceChargeCurrency(AmountCurrency.stored(d.getIrctcServiceChargeCurrency(), d.getIrctcServiceCharge()));
        e.setAgentServiceCharge(d.getAgentServiceCharge());
        e.setAgentServiceChargeCurrency(AmountCurrency.stored(d.getAgentServiceChargeCurrency(), d.getAgentServiceCharge()));
        e.setOurServiceCharge(d.getOurServiceCharge());
        e.setOurServiceChargeCurrency(AmountCurrency.stored(d.getOurServiceChargeCurrency(), d.getOurServiceCharge()));
        e.setPlatformCommission(d.getPlatformCommission());
        e.setPlatformCommissionCurrency(AmountCurrency.stored(d.getPlatformCommissionCurrency(), d.getPlatformCommission()));
        e.setPlatformCommissionPct(d.getPlatformCommissionPct());
        e.setPlatformGst(d.getPlatformGst());
        e.setPlatformGstCurrency(AmountCurrency.stored(d.getPlatformGstCurrency(), d.getPlatformGst()));
        e.setPaymentFee(d.getPaymentFee());
        e.setPaymentFeeCurrency(AmountCurrency.stored(d.getPaymentFeeCurrency(), d.getPaymentFee()));
        e.setPaymentFeePct(d.getPaymentFeePct());
        e.setPaymentFeeGst(d.getPaymentFeeGst());
        e.setPaymentFeeGstCurrency(AmountCurrency.stored(d.getPaymentFeeGstCurrency(), d.getPaymentFeeGst()));
        e.setTotalAmount(d.getTotalAmount());
        e.setTotalAmountCurrency(AmountCurrency.stored(d.getTotalAmountCurrency(), d.getTotalAmount()));
        e.setPaidAmount(d.getPaidAmount());
        e.setPaidAmountCurrency(AmountCurrency.stored(d.getPaidAmountCurrency(), d.getPaidAmount()));
        e.setLocalPaymentStatus(d.getLocalPaymentStatus());
        e.setRazorpayOrderId(d.getRazorpayOrderId());
        e.setRazorpayPaymentId(d.getRazorpayPaymentId());
        e.setRazorpayRefundId(d.getRazorpayRefundId());
        e.setTransactionId(d.getTransactionId());
        e.setRefundAmount(d.getRefundAmount());
        e.setRefundAmountCurrency(AmountCurrency.stored(d.getRefundAmountCurrency(), d.getRefundAmount()));
        e.setRefundedAt(offset(d.getRefundedAt()));
        e.setReconciliationStatus(d.getReconciliationStatus());
        e.setReconciliationNotes(d.getReconciliationNotes());
        e.setLastReconciliationAt(offset(d.getLastReconciliationAt()));
        e.setNextReconciliationAt(offset(d.getNextReconciliationAt()));
        e.setPaymentVerifiedAt(offset(d.getPaymentVerifiedAt()));
        e.setCallbackNonce(d.getCallbackNonce());
        e.setCallbackConsumedAt(offset(d.getCallbackConsumedAt()));
        e.setRefundStatus(d.getRefundStatus());
        e.setRefundedAmount(d.getRefundedAmount());
        e.setRefundedAmountCurrency(AmountCurrency.stored(d.getRefundedAmountCurrency(), d.getRefundedAmount()));
        e.setRefundReference(d.getRefundReference());
        e.setRefundFlaggedAt(offset(d.getRefundFlaggedAt()));
        e.setCreatedAt(offset(d.getCreatedAt()));
        e.setUpdatedAt(offset(d.getUpdatedAt()));
        e.setCreatedBy(d.getCreatedBy());
        e.setUpdatedBy(d.getUpdatedBy());
        return e;
    }

    /** Copies the values the store generated or normalised (id, version, audit fields, upper-cased statuses). */
    static void copyGenerated(TrainBookingDocument d, TrainBooking e) {
        e.setId(d.getId());
        e.setVersion(d.getVersion());
        e.setCreatedAt(offset(d.getCreatedAt()));
        e.setUpdatedAt(offset(d.getUpdatedAt()));
        e.setIrctcBookingStatus(d.getIrctcBookingStatus());
        e.setLocalPaymentStatus(d.getLocalPaymentStatus());
        e.setRefundStatus(d.getRefundStatus());
        e.setReconciliationStatus(d.getReconciliationStatus());
    }

    /** ISO string used to store a journey date. */
    static String date(LocalDate date) {
        return date == null ? null : date.toString();
    }

    private static LocalDate date(String iso) {
        return iso == null ? null : LocalDate.parse(iso);
    }

    private static Instant instant(OffsetDateTime time) {
        return time == null ? null : time.toInstant();
    }

    /** Converts a stored instant to a UTC offset date-time. */
    static OffsetDateTime offset(Instant instant) {
        return instant == null ? null
                : instant.truncatedTo(java.time.temporal.ChronoUnit.MILLIS).atOffset(ZoneOffset.UTC);
    }

    /** Converts an offset date-time to the instant stored in a document. */
    static Instant toInstant(OffsetDateTime time) {
        return instant(time);
    }

    private static String upper(String status) {
        return status == null ? null : status.trim().toUpperCase(Locale.ROOT);
    }
}
