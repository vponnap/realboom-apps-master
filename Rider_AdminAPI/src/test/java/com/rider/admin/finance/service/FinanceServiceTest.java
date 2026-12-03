package com.rider.admin.finance.service;


import com.rider.admin.shared.money.Money;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.finance.model.DriverEarnings;
import com.rider.admin.finance.model.EarningsDispute;
import com.rider.admin.finance.model.Invoice;
import com.rider.admin.finance.model.PayoutBatch;
import com.rider.admin.finance.model.VendorEarnings;
import com.rider.admin.finance.repository.FinanceRepository;
import com.rider.admin.integration.ride.RideServiceClient;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.enums.DisputeStatus;
import com.rider.admin.shared.enums.PayoutStatus;
import com.rider.admin.shared.security.AuthContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Monthly finance overview (earnings ledger first, completed rides as fallback), payouts and disputes. */
class FinanceServiceTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AuthContext ADMIN = new AuthContext("admin-1", "FINANCE");

    private FinanceRepository repo;
    private AuditService audit;
    private RideServiceClient rides;
    private FinanceService service;

    @BeforeEach
    void setUp() {
        repo = mock(FinanceRepository.class);
        audit = mock(AuditService.class);
        rides = mock(RideServiceClient.class);
        service = new FinanceService(repo, audit, rides, Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC));
        ledger(List.of(), List.of());
        when(rides.findAllRaw(any(), any())).thenReturn(List.of());
    }

    /**
     * Stubs the filtered repository reads the way the store answers them (created-at window [from, to), pending = no
     * status or PENDING in any case), over the given rows, so each overview is computed from the same ledger the old
     * read-everything code used.
     */
    private void ledger(List<DriverEarnings> drivers, List<VendorEarnings> vendors) {
        when(repo.findDriverEarningsCreatedBetween(any(), any())).thenAnswer(inv -> drivers.stream()
                .filter(e -> inWindow(e.getCreatedAt(), inv.getArgument(0), inv.getArgument(1))).toList());
        when(repo.findVendorEarningsCreatedBetween(any(), any())).thenAnswer(inv -> vendors.stream()
                .filter(e -> inWindow(e.getCreatedAt(), inv.getArgument(0), inv.getArgument(1))).toList());
        when(repo.findPendingDriverEarnings()).thenAnswer(inv -> drivers.stream()
                .filter(e -> e.getStatus() == null || "PENDING".equalsIgnoreCase(e.getStatus())).toList());
        when(repo.findPendingVendorEarnings()).thenAnswer(inv -> vendors.stream()
                .filter(e -> e.getStatus() == null || "PENDING".equalsIgnoreCase(e.getStatus())).toList());
    }

    private static boolean inWindow(Instant at, Instant from, Instant to) {
        return at != null && !at.isBefore(from) && at.isBefore(to);
    }

    private static DriverEarnings driverEarning(String driver, String status, Instant at, double gross) {
        DriverEarnings e = new DriverEarnings();
        e.setDriverId(driver);
        e.setStatus(status);
        e.setCreatedAt(at);
        e.setGrossAmountValue(BigDecimal.valueOf(gross));
        e.setPlatformCommissionValue(BigDecimal.valueOf(gross).multiply(new BigDecimal("0.1")));
        e.setGstAmountValue(BigDecimal.valueOf(gross).multiply(new BigDecimal("0.02")));
        e.setNetPayableValue(BigDecimal.valueOf(gross).multiply(new BigDecimal("0.88")));
        return e;
    }

    private static VendorEarnings vendorEarning(String vendor, String status, Instant at, double gross) {
        VendorEarnings e = new VendorEarnings();
        e.setVendorId(vendor);
        e.setStatus(status);
        e.setCreatedAt(at);
        e.setGrossAmountValue(BigDecimal.valueOf(gross));
        e.setNetPayableValue(BigDecimal.valueOf(gross));
        return e;
    }

    private static JsonNode ride(String status, String createdAt, double fare) {
        var n = JSON.createObjectNode();
        n.put("status", status);
        n.put("createdAt", createdAt);
        n.put("finalFare", fare);
        return n;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> summary(Map<String, Object> overview) {
        return (Map<String, Object>) overview.get("summary");
    }

    @Test
    void overviewSumsTheEarningsLedgerOfTheRequestedMonthAndPendingPayouts() {
        Instant june = Instant.parse("2026-06-03T10:00:00Z");
        ledger(List.of(
                driverEarning("d1", "PENDING", june, 1000),
                driverEarning("d2", "PAID", june, 500),
                driverEarning("d3", null, Instant.parse("2026-05-03T10:00:00Z"), 700)),
                List.of(vendorEarning("v1", "pending", june.plusSeconds(86400 * 20), 200)));
        when(repo.countDisputes(DisputeStatus.OPEN)).thenReturn(3L);
        when(repo.countInvoices()).thenReturn(9L);

        Map<String, Object> overview = service.getOverview("2026-06");
        // the month window goes to the store, and nothing reads the whole ledger any more
        verify(repo, atLeastOnce()).findDriverEarningsCreatedBetween(Instant.parse("2026-06-01T00:00:00Z"),
                Instant.parse("2026-07-01T00:00:00Z"));
        verify(repo, never()).findAllDriverEarnings();
        verify(repo, never()).findAllVendorEarnings();

        Map<String, Object> s = summary(overview);
        assertThat(s).containsEntry("month", "2026-06").containsEntry("gross_revenue", inr("1700"))
                .containsEntry("platform_commission", inr("150")).containsEntry("source", "earnings")
                .containsEntry("open_disputes", 3L).containsEntry("invoice_count", 9L)
                .containsEntry("pending_beneficiaries", 3L);
        // 1000 x 0.88 + 700 x 0.88 + 200 = 1696, exactly (no double rounding)
        assertThat(((Money) s.get("pending_payouts")).value()).isEqualByComparingTo("1696");
        @SuppressWarnings("unchecked") List<Map<String, Object>> trend = (List<Map<String, Object>>) overview.get("weekly_trend");
        assertThat(trend).hasSize(5);
        assertThat(trend.get(0)).containsEntry("week", "W1").containsEntry("gross", inr("1500"));
        assertThat(trend.get(3)).containsEntry("week", "W4").containsEntry("gross", inr("200"));
    }

    @Test
    void overviewFallsBackToCompletedRidesWhenTheLedgerIsEmpty() {
        var withSplit = (com.fasterxml.jackson.databind.node.ObjectNode) ride("RIDE_COMPLETED", "2026-06-02T10:00:00Z", 1000);
        withSplit.put("platformFee", 120);
        withSplit.put("driverShare", 880);
        when(rides.findAllRaw(any(), any())).thenReturn(List.of(
                withSplit,
                ride("CANCELLED", "2026-06-02T10:00:00Z", 900),
                ride("CLOSED", "2026-06-30T23:00:00Z", 100)));

        Map<String, Object> s = summary(service.getOverview("2026-06"));

        // the fixed split counts as is; the ride without one adds its gross and no guessed commission or GST
        assertThat(s).containsEntry("source", "rides").containsEntry("gross_revenue", inr("1100"))
                .containsEntry("platform_commission", inr("120")).containsEntry("gst_payable", inr("0"))
                .containsEntry("net_payout", inr("980"));
    }

    @Test
    void overviewDefaultsToTheCurrentMonthForBlankOrMalformedInput() {
        assertThat(summary(service.getOverview(null))).containsEntry("month", "2026-06");
        assertThat(summary(service.getOverview(" "))).containsEntry("month", "2026-06");
        assertThat(summary(service.getOverview("garbage"))).containsEntry("month", "2026-06");
    }

    @Test
    void gstReportDerivesFromTheOverview() {
        ledger(List.of(driverEarning("d1", "PAID", Instant.parse("2026-06-03T10:00:00Z"), 1000)), List.of());

        Map<String, Object> gst = service.getGstReport("2026-06");

        assertThat(gst).containsEntry("total_taxable_turnover", inr("1000")).containsEntry("output_gst_18pct", inr("20"))
                .containsEntry("net_gst_payable", inr("20")).containsEntry("export_ready", true).containsEntry("gstin", "N/A");
        assertThat(service.getGstReport("2026-01")).containsEntry("export_ready", false);
    }

    @Test
    void initiatePayoutCreatesAPendingBatchAndAudits() {
        when(repo.saveBatch(any(PayoutBatch.class))).thenAnswer(i -> {
            PayoutBatch b = i.getArgument(0);
            b.setId("b1");
            return b;
        });

        PayoutBatch batch = service.initiatePayout("DRIVER", "RAZORPAY", ADMIN);

        assertThat(batch.getStatus()).isEqualTo(PayoutStatus.PENDING);
        assertThat(batch.getBatchReference()).startsWith("BATCH-").hasSize(14);
        assertThat(batch.getInitiatedBy()).isEqualTo("admin-1");
        verify(audit).log(eq("admin-1"), eq("FINANCE"), eq("payout.initiate"), eq("PayoutBatch"), eq("b1"),
                isNull(), isNull(), eq(true), isNull(), isNull(), isNull());
    }

    @Test
    void resolveDisputeMarksItResolvedByTheCallerAndAudits() {
        EarningsDispute dispute = new EarningsDispute();
        when(repo.findDisputeById("x1")).thenReturn(dispute);
        when(repo.saveDispute(dispute)).thenReturn(dispute);

        EarningsDispute out = service.resolveDispute("x1", "refunded", ADMIN);

        assertThat(out.getStatus()).isEqualTo(DisputeStatus.RESOLVED);
        assertThat(out.getResolutionNotes()).isEqualTo("refunded");
        assertThat(out.getResolvedBy()).isEqualTo("admin-1");
        assertThat(out.getResolvedAt()).isNotNull();
        verify(audit).log(eq("admin-1"), eq("FINANCE"), eq("dispute.resolve"), eq("EarningsDispute"), eq("x1"),
                isNull(), isNull(), eq(true), isNull(), isNull(), isNull());
    }

    @Test
    void listAndLookupDelegateToTheRepository() {
        DriverEarnings d = new DriverEarnings();
        when(repo.findDriverEarnings("d1")).thenReturn(List.of(d));
        when(repo.findVendorEarnings("v1")).thenReturn(List.of());
        PayoutBatch b = new PayoutBatch();
        when(repo.findBatches(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(b)));
        when(repo.findBatchById("b")).thenReturn(b);
        when(repo.findDisputes(eq(DisputeStatus.OPEN), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        Invoice invoice = new Invoice();
        when(repo.findInvoices(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(invoice)));
        when(repo.findInvoiceById("i")).thenReturn(invoice);

        assertThat(service.getDriverEarnings("d1")).containsExactly(d);
        assertThat(service.getVendorEarnings("v1")).isEmpty();
        PageResponse<PayoutBatch> payouts = service.getPayouts(0, 10);
        assertThat(payouts.getContent()).containsExactly(b);
        assertThat(service.getPayoutById("b")).isSameAs(b);
        assertThat(service.getDisputes(DisputeStatus.OPEN, 0, 10).getContent()).isEmpty();
        assertThat(service.getInvoices(0, 10).getContent()).containsExactly(invoice);
        assertThat(service.getInvoiceById("i")).isSameAs(invoice);
    }

    /** An amount as the API answers it: {code: INR, value} at two decimals. */
    private static Money inr(String value) {
        return Money.of(new BigDecimal(value), "INR");
    }
}
