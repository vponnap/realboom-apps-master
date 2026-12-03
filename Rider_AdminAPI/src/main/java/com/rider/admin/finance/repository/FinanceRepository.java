package com.rider.admin.finance.repository;

import com.rider.admin.finance.model.*;
import com.rider.admin.shared.enums.DisputeStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;

/**
 * Persistence port for finance data (driver/vendor earnings, payout batches, disputes,
 * invoices). Database-agnostic; see {@code mongo.MongoFinanceRepository} for the current
 * backing implementation.
 */
public interface FinanceRepository {

    // ---- Driver Earnings ----
    List<DriverEarnings> findDriverEarnings(String driverId);

    DriverEarnings saveDriverEarnings(DriverEarnings e);

    List<DriverEarnings> findAllDriverEarnings();

    /** Driver earnings created in [from, toExclusive). */
    List<DriverEarnings> findDriverEarningsCreatedBetween(Instant from, Instant toExclusive);

    /** Driver earnings not paid out yet ({@link com.rider.admin.finance.PayoutStatuses#isPending}). */
    List<DriverEarnings> findPendingDriverEarnings();

    // ---- Vendor Earnings ----
    List<VendorEarnings> findVendorEarnings(String vendorId);

    List<VendorEarnings> findAllVendorEarnings();

    /** Vendor earnings created in [from, toExclusive). */
    List<VendorEarnings> findVendorEarningsCreatedBetween(Instant from, Instant toExclusive);

    /** Vendor earnings not paid out yet ({@link com.rider.admin.finance.PayoutStatuses#isPending}). */
    List<VendorEarnings> findPendingVendorEarnings();

    // ---- Payout Batches ----
    PayoutBatch saveBatch(PayoutBatch batch);

    Page<PayoutBatch> findBatches(Pageable pageable);

    List<PayoutBatch> findAllBatches();

    PayoutBatch findBatchById(String id);

    // ---- Disputes ----
    Page<EarningsDispute> findDisputes(DisputeStatus status, Pageable pageable);

    long countDisputes(DisputeStatus status);

    long countInvoices();

    EarningsDispute saveDispute(EarningsDispute d);

    EarningsDispute findDisputeById(String id);

    // ---- Invoices ----
    Page<Invoice> findInvoices(Pageable pageable);

    Invoice findInvoiceById(String id);

    Invoice saveInvoice(Invoice i);
}
