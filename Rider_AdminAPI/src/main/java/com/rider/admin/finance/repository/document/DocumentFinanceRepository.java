package com.rider.admin.finance.repository.document;

import com.rider.admin.finance.PayoutStatuses;
import com.rider.admin.finance.model.DriverEarnings;
import com.rider.admin.finance.model.EarningsDispute;
import com.rider.admin.finance.model.Invoice;
import com.rider.admin.finance.model.PayoutBatch;
import com.rider.admin.finance.model.VendorEarnings;
import com.rider.admin.finance.repository.FinanceRepository;
import com.rider.admin.shared.enums.DisputeStatus;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/** DocumentStore-backed (Mongo or Postgres, per rider.admin.persistence.type) adapter for {@link FinanceRepository}. */
@Repository
public class DocumentFinanceRepository implements FinanceRepository {

    private static final String FIELD_CREATED_AT = "createdAt";
    private static final String FIELD_STATUS = "status";

    private final DocumentStore store;

    public DocumentFinanceRepository(DocumentStore store) {
        this.store = store;
    }

    // ---- Driver Earnings ----
    @Override
    public List<DriverEarnings> findDriverEarnings(String driverId) {
        return store.find(DriverEarnings.class, DocQuery.where("driverId", driverId));
    }

    @Override
    public DriverEarnings saveDriverEarnings(DriverEarnings e) {
        return store.save(e);
    }

    @Override
    public List<DriverEarnings> findAllDriverEarnings() {
        return store.find(DriverEarnings.class, DocQuery.all());
    }

    @Override
    public List<DriverEarnings> findDriverEarningsCreatedBetween(Instant from, Instant toExclusive) {
        return store.find(DriverEarnings.class, createdBetween(from, toExclusive));
    }

    @Override
    public List<DriverEarnings> findPendingDriverEarnings() {
        return store.find(DriverEarnings.class, possiblyPending()).stream()
                .filter(e -> PayoutStatuses.isPending(e.getStatus())).toList();
    }

    // ---- Vendor Earnings ----
    @Override
    public List<VendorEarnings> findVendorEarnings(String vendorId) {
        return store.find(VendorEarnings.class, DocQuery.where("vendorId", vendorId));
    }

    @Override
    public List<VendorEarnings> findAllVendorEarnings() {
        return store.find(VendorEarnings.class, DocQuery.all());
    }

    @Override
    public List<VendorEarnings> findVendorEarningsCreatedBetween(Instant from, Instant toExclusive) {
        return store.find(VendorEarnings.class, createdBetween(from, toExclusive));
    }

    @Override
    public List<VendorEarnings> findPendingVendorEarnings() {
        return store.find(VendorEarnings.class, possiblyPending()).stream()
                .filter(e -> PayoutStatuses.isPending(e.getStatus())).toList();
    }

    static DocQuery createdBetween(Instant from, Instant toExclusive) {
        return DocQuery.all().gte(FIELD_CREATED_AT, from).lt(FIELD_CREATED_AT, toExclusive);
    }

    /**
     * No status, or a status containing "pending" in any case: a superset the store can filter on (it has no
     * case-insensitive equality), narrowed to the exact rule in memory, so only candidate rows are read.
     */
    static DocQuery possiblyPending() {
        return DocQuery.all().anyOf(
                q -> q.eq(FIELD_STATUS, null),
                q -> q.containsIgnoreCase(FIELD_STATUS, PayoutStatuses.PENDING));
    }

    // ---- Payout Batches ----
    @Override
    public PayoutBatch saveBatch(PayoutBatch batch) {
        return store.save(batch);
    }

    @Override
    public Page<PayoutBatch> findBatches(Pageable pageable) {
        return store.page(PayoutBatch.class, DocQuery.all(), pageable);
    }

    @Override
    public List<PayoutBatch> findAllBatches() {
        return store.find(PayoutBatch.class, DocQuery.all());
    }

    @Override
    public PayoutBatch findBatchById(String id) {
        return store.findById(PayoutBatch.class, id).orElseThrow(() -> riderException.notFound("PayoutBatch"));
    }

    // ---- Disputes ----
    @Override
    public Page<EarningsDispute> findDisputes(DisputeStatus status, Pageable pageable) {
        DocQuery query = DocQuery.all();
        if (status != null) query.eq("status", status);
        return store.page(EarningsDispute.class, query, pageable);
    }

    @Override
    public long countDisputes(DisputeStatus status) {
        DocQuery query = DocQuery.all();
        if (status != null) query.eq("status", status);
        return store.count(EarningsDispute.class, query);
    }

    @Override
    public long countInvoices() {
        return store.count(Invoice.class, DocQuery.all());
    }

    @Override
    public EarningsDispute saveDispute(EarningsDispute d) {
        return store.save(d);
    }

    @Override
    public EarningsDispute findDisputeById(String id) {
        return store.findById(EarningsDispute.class, id).orElseThrow(() -> riderException.notFound("Dispute"));
    }

    // ---- Invoices ----
    @Override
    public Page<Invoice> findInvoices(Pageable pageable) {
        return store.page(Invoice.class, DocQuery.all(), pageable);
    }

    @Override
    public Invoice findInvoiceById(String id) {
        return store.findById(Invoice.class, id).orElseThrow(() -> riderException.notFound("Invoice"));
    }

    @Override
    public Invoice saveInvoice(Invoice i) {
        return store.save(i);
    }
}
