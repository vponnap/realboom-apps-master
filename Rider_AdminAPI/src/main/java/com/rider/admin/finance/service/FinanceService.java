package com.rider.admin.finance.service;


import com.rider.admin.shared.money.Amounts;
import com.fasterxml.jackson.databind.JsonNode;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.finance.model.*;
import com.rider.admin.finance.repository.FinanceRepository;
import com.rider.admin.integration.ride.RideServiceClient;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.enums.DisputeStatus;
import com.rider.admin.shared.enums.PayoutStatus;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.shared.time.TolerantTimestamps;
import org.bson.Document;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

@Service
public class FinanceService {

    private final FinanceRepository financeRepository;
    private final AuditService auditService;
    private final RideServiceClient rideServiceClient;
    private final Clock legacyClock;

    public FinanceService(FinanceRepository financeRepository,
                          AuditService auditService,
                          RideServiceClient rideServiceClient,
                          Clock legacyClock) {
        this.legacyClock = legacyClock;
        this.financeRepository = financeRepository;
        this.auditService = auditService;
        this.rideServiceClient = rideServiceClient;
    }

    public List<DriverEarnings> getDriverEarnings(String driverId) {
        return financeRepository.findDriverEarnings(driverId);
    }

    public List<VendorEarnings> getVendorEarnings(String vendorId) {
        return financeRepository.findVendorEarnings(vendorId);
    }

    public Map<String, Object> getOverview(String month) {
        YearMonth period = parseMonth(month);
        Instant from = period.atDay(1).atStartOfDay(legacyClock.getZone()).toInstant();
        Instant to = period.plusMonths(1).atDay(1).atStartOfDay(legacyClock.getZone()).toInstant();

        List<EarningRow> earnings = monthlyEarnings(from, to);
        boolean hasEarnings = !earnings.isEmpty();
        if (!hasEarnings) {
            earnings = completedRideEarnings(from, to);
        }

        BigDecimal grossRevenue = FinanceAmounts.sum(earnings.stream().map(EarningRow::grossAmount));
        BigDecimal platformCommission = FinanceAmounts.sum(earnings.stream().map(EarningRow::platformCommission));
        BigDecimal gstCollected = FinanceAmounts.sum(earnings.stream().map(EarningRow::gstAmount));
        BigDecimal netPayout = FinanceAmounts.sum(earnings.stream().map(EarningRow::netPayable));

        // Only unpaid rows are read (once each), instead of every earnings row twice over.
        List<DriverEarnings> pendingDrivers = financeRepository.findPendingDriverEarnings();
        List<VendorEarnings> pendingVendors = financeRepository.findPendingVendorEarnings();
        BigDecimal pendingPayouts = FinanceAmounts.sum(Stream.concat(
                        pendingDrivers.stream().map(DriverEarnings::netPayableValue),
                        pendingVendors.stream().map(VendorEarnings::netPayableValue)));
        long pendingBeneficiaries = Stream.concat(
                        pendingDrivers.stream().map(DriverEarnings::getDriverId),
                        pendingVendors.stream().map(VendorEarnings::getVendorId))
                .filter(Objects::nonNull)
                .distinct()
                .count();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("month", period.toString());
        summary.put("gross_revenue", FinanceAmounts.money(grossRevenue));
        summary.put("platform_commission", FinanceAmounts.money(platformCommission));
        summary.put("pending_payouts", FinanceAmounts.money(pendingPayouts));
        summary.put("pending_beneficiaries", pendingBeneficiaries);
        summary.put("gst_payable", FinanceAmounts.money(gstCollected));
        summary.put("net_payout", FinanceAmounts.money(netPayout));
        summary.put("open_disputes", financeRepository.countDisputes(DisputeStatus.OPEN));
        summary.put("invoice_count", financeRepository.countInvoices());
        summary.put("source", hasEarnings ? "earnings" : "rides");

        return Map.of(
                "summary", summary,
                "weekly_trend", weeklyTrend(period, earnings)
        );
    }

    public Map<String, Object> getGstReport(String month) {
        Map<String, Object> summary = (Map<String, Object>) getOverview(month).get("summary");
        BigDecimal taxableTurnover = FinanceAmounts.of(summary.get("gross_revenue"));
        BigDecimal outputGst = FinanceAmounts.of(summary.get("gst_payable"));
        BigDecimal inputTaxCredit = BigDecimal.ZERO;
        return Map.of(
                "total_taxable_turnover", FinanceAmounts.money(taxableTurnover),
                "output_gst_18pct", FinanceAmounts.money(outputGst),
                "input_tax_credit", FinanceAmounts.money(inputTaxCredit),
                "net_gst_payable", FinanceAmounts.money(outputGst.subtract(inputTaxCredit).max(BigDecimal.ZERO)),
                "gstin", "N/A",
                "export_ready", taxableTurnover.signum() > 0
        );
    }

    public PayoutBatch initiatePayout(String payoutType, String mode, AuthContext auth) {
        PayoutBatch batch = new PayoutBatch();
        batch.setBatchReference("BATCH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        batch.setPayoutType(payoutType);
        batch.setMode(mode);
        batch.setStatus(PayoutStatus.PENDING);
        batch.setInitiatedBy(auth.getUserId());
        batch.setInitiatedAt(Instant.now());
        PayoutBatch saved = financeRepository.saveBatch(batch);
        auditService.log(auth.getUserId(), auth.getRole(), "payout.initiate", "PayoutBatch", saved.getId(), null, null, true, null, null, null);
        return saved;
    }

    public PageResponse<PayoutBatch> getPayouts(int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return PageResponse.of(financeRepository.findBatches(pageable));
    }

    public PayoutBatch getPayoutById(String id) {
        return financeRepository.findBatchById(id);
    }

    public PageResponse<EarningsDispute> getDisputes(DisputeStatus status, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return PageResponse.of(financeRepository.findDisputes(status, pageable));
    }

    public EarningsDispute resolveDispute(String id, String notes, AuthContext auth) {
        EarningsDispute dispute = financeRepository.findDisputeById(id);
        dispute.setStatus(DisputeStatus.RESOLVED);
        dispute.setResolutionNotes(notes);
        dispute.setResolvedBy(auth.getUserId());
        dispute.setResolvedAt(Instant.now());
        EarningsDispute saved = financeRepository.saveDispute(dispute);
        auditService.log(auth.getUserId(), auth.getRole(), "dispute.resolve", "EarningsDispute", id, null, null, true, null, null, null);
        return saved;
    }

    public PageResponse<Invoice> getInvoices(int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return PageResponse.of(financeRepository.findInvoices(pageable));
    }

    public Invoice getInvoiceById(String id) {
        return financeRepository.findInvoiceById(id);
    }

    private YearMonth parseMonth(String month) {
        if (month == null || month.isBlank()) {
            return YearMonth.now(legacyClock);
        }
        try {
            return YearMonth.parse(month);
        } catch (DateTimeParseException ex) {
            return YearMonth.now(legacyClock);
        }
    }

    private List<EarningRow> monthlyEarnings(Instant from, Instant to) {
        // The store filters on the month; the in-memory check stays as the exact rule.
        List<EarningRow> rows = new ArrayList<>();
        financeRepository.findDriverEarningsCreatedBetween(from, to).stream()
                .filter(e -> isBetween(e.getCreatedAt(), from, to))
                .map(e -> new EarningRow(e.getCreatedAt(), FinanceAmounts.orZero(e.grossAmountValue()), FinanceAmounts.orZero(e.platformCommissionValue()),
                        FinanceAmounts.orZero(e.gstAmountValue()), FinanceAmounts.orZero(e.netPayableValue())))
                .forEach(rows::add);
        financeRepository.findVendorEarningsCreatedBetween(from, to).stream()
                .filter(e -> isBetween(e.getCreatedAt(), from, to))
                .map(e -> new EarningRow(e.getCreatedAt(), FinanceAmounts.orZero(e.grossAmountValue()), FinanceAmounts.orZero(e.platformCommissionValue()),
                        FinanceAmounts.orZero(e.gstAmountValue()), FinanceAmounts.orZero(e.netPayableValue())))
                .forEach(rows::add);
        return rows;
    }

    /**
     * Completed rides when the earnings ledger has nothing for the month. Each ride counts with the split Rider_RideService
     * fixed for it (the commission plan in force); a ride without one counts its gross only, never a guessed commission.
     * GST is not known from a ride (the earnings ledger carries it), so it is zero here.
     */
    private List<EarningRow> completedRideEarnings(Instant from, Instant to) {
        List<EarningRow> rows = new ArrayList<>();
        mergedBookingRides(from, to).stream()
                .filter(ride -> "COMPLETED".equals(status(ride)))
                .forEach(ride -> {
                    BigDecimal gross = rideFare(ride);
                    BigDecimal commission = FinanceAmounts.of(ride.get("platformFee"));
                    BigDecimal net = ride.get("driverShare") != null ? FinanceAmounts.of(ride.get("driverShare")) : gross.subtract(commission);
                    rows.add(new EarningRow(rideInstant(ride), gross, commission, BigDecimal.ZERO, net.max(BigDecimal.ZERO)));
                });
        return rows;
    }

    private List<Map<String, Object>> weeklyTrend(YearMonth period, List<EarningRow> earnings) {
        Map<Integer, WeekTotals> weeks = new LinkedHashMap<>();
        for (int i = 1; i <= 5; i++) {
            weeks.put(i, new WeekTotals());
        }
        for (EarningRow row : earnings) {
            if (row.createdAt() == null) continue;
            LocalDate date = row.createdAt().atZone(legacyClock.getZone()).toLocalDate();
            if (!YearMonth.from(date).equals(period)) continue;
            int week = Math.min(((date.getDayOfMonth() - 1) / 7) + 1, 5);
            weeks.get(week).add(row);
        }
        List<Map<String, Object>> trend = new ArrayList<>();
        weeks.forEach((week, totals) -> trend.add(Map.of(
                "week", "W" + week,
                "gross", FinanceAmounts.money(totals.gross),
                "net", FinanceAmounts.money(totals.net)
        )));
        return trend;
    }

    /** Rides sourced from Rider_RideService (the authoritative owner -- see RideServiceClient)
     *  rather than a direct cross-service database read, normalized into the Document shape this
     *  class's existing helpers (status()/rideFare()/rideInstant()) already expect. */
    private List<Document> mergedBookingRides(Instant from, Instant to) {
        List<Document> rides = new ArrayList<>();
        for (JsonNode node : rideServiceClient.findAllRaw(from, to)) {
            rides.add(toDocument(node));
        }
        return rides;
    }

    private Document toDocument(JsonNode node) {
        Document doc = new Document();
        doc.put("_id", text(node, "id"));
        doc.put("status", RideServiceClient.toUiStatus(text(node, "status")).toUpperCase());
        doc.put("createdAt", parseLocalDateTime(text(node, "createdAt")));
        doc.put("totalAmount", numberOrZero(node, "finalFare"));
        doc.put("fareAmount", numberOrZero(node, "estimatedFare"));
        // the split the ride service fixed for a finished ride (absent until fixed)
        if (node.path("platformFee").isNumber()) doc.put("platformFee", node.path("platformFee").decimalValue());
        if (node.path("driverShare").isNumber()) doc.put("driverShare", node.path("driverShare").decimalValue());
        return doc;
    }

    private String text(JsonNode node, String field) {
        return node.path(field).isMissingNode() || node.path(field).isNull() ? null : node.path(field).asText();
    }

    private BigDecimal numberOrZero(JsonNode node, String field) {
        return Amounts.orZero(Amounts.of(node, field));
    }

    private Instant parseLocalDateTime(String value) {
        return TolerantTimestamps.toInstant(value, legacyClock.getZone());
    }

    private boolean isBetween(Instant value, Instant from, Instant to) {
        return value != null && !value.isBefore(from) && value.isBefore(to);
    }

    private Instant rideInstant(Document ride) {
        Object value = firstPresent(ride.get("completedAt"), ride.get("createdAt"), ride.get("requestedAt"), ride.get("timestamp"));
        return TolerantTimestamps.toInstant(value, legacyClock.getZone());
    }

    private BigDecimal rideFare(Document ride) {
        BigDecimal total = FinanceAmounts.of(ride.get("totalAmount"));
        return total.signum() > 0 ? total : FinanceAmounts.of(ride.get("fareAmount"));
    }

    private String status(Document ride) {
        String status = string(ride, "status");
        return status == null ? "" : status.toUpperCase();
    }


    private String string(Document document, String key) {
        Object value = document == null ? null : document.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private Object firstPresent(Object... values) {
        for (Object value : values) {
            if (value != null) return value;
        }
        return null;
    }

    private record EarningRow(Instant createdAt, BigDecimal grossAmount, BigDecimal platformCommission, BigDecimal gstAmount,
                              BigDecimal netPayable) {}

    private static class WeekTotals {
        private BigDecimal gross = BigDecimal.ZERO;
        private BigDecimal net = BigDecimal.ZERO;

        private void add(EarningRow row) {
            gross = gross.add(row.grossAmount());
            net = net.add(row.netPayable());
        }
    }
}
