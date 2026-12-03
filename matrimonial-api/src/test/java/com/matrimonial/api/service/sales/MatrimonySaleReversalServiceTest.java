package com.matrimonial.api.service.sales;

import com.matrimonial.api.config.MatrimonySalesJournalProperties;
import com.matrimonial.api.config.UamAuthProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Refund;
import com.matrimonial.api.domain.sales.MatrimonySale;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.OperatorType;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.PaymentSource;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.PostingStatus;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.ReversalStatus;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.SaleKind;
import com.matrimonial.api.domain.sales.MatrimonySaleReversal;
import com.matrimonial.api.repository.MatrimonySaleRepository;
import com.matrimonial.api.repository.MatrimonySaleReversalRepository;
import com.matrimonial.api.service.franchise.FranchiseLedgerClient;
import com.matrimonial.api.util.Money;
import com.railcab.resilient.DownstreamUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * A refunded purchase reverses its sale: a posted sale is given back through the franchise ledger (in proportion there), a sale never
 * sent is adjusted or cancelled instead, a purchase with no sale changes nothing, every reversal keyed per refund and booked under its
 * own sale's organization.
 */
class MatrimonySaleReversalServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-09T10:15:00Z");
    private static final String APP = "PASUPU_KUMKUMA_MATRIMONY_APP";

    private MatrimonySaleRepository sales;
    private MatrimonySaleReversalRepository reversals;
    private MatrimonySalesJournalProperties properties;
    private FranchiseLedgerClient ledger;
    private MatrimonySaleReversalService service;
    private final List<MatrimonySaleReversal> savedReversals = new ArrayList<>();
    private final List<MatrimonySale> savedSales = new ArrayList<>();

    @BeforeEach
    void setUp() {
        sales = mock(MatrimonySaleRepository.class);
        reversals = mock(MatrimonySaleReversalRepository.class);
        properties = new MatrimonySalesJournalProperties();
        properties.setEnabled(true);
        ledger = mock(FranchiseLedgerClient.class);
        UamAuthProperties uamAuth = mock(UamAuthProperties.class);
        when(uamAuth.primaryApplicationCode()).thenReturn(APP);
        when(sales.findByEventId(anyString())).thenReturn(Optional.empty());
        when(reversals.findByEventId(anyString())).thenReturn(Optional.empty());
        when(reversals.save(any(MatrimonySaleReversal.class))).thenAnswer(inv -> {
            MatrimonySaleReversal reversal = inv.getArgument(0);
            savedReversals.add(reversal.toBuilder().build());
            return reversal;
        });
        when(sales.save(any(MatrimonySale.class))).thenAnswer(inv -> {
            MatrimonySale sale = inv.getArgument(0);
            savedSales.add(sale.toBuilder().build());
            return sale;
        });
        service = new MatrimonySaleReversalService(sales, reversals, properties, ledger, uamAuth, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static MatrimonySale sale(String tenantId, String eventId, PostingStatus status, Instant firstSentAt) {
        return MatrimonySale.builder().id("s-" + eventId).tenantId(tenantId).eventId(eventId).kind(SaleKind.SUBSCRIPTION)
                .source(PaymentSource.GATEWAY).referenceId("txn-1").profileId("p1").customerUserId("u1")
                .operatorType(OperatorType.FRANCHISE).franchiseId("fr-a").amount(new BigDecimal("1000.00")).currency("INR")
                .occurredOn(LocalDate.of(2026, 11, 1)).status(status).firstSentAt(firstSentAt).attempts(0).build();
    }

    private static PaymentTransaction gatewayPayment() {
        return PaymentTransaction.builder().id("txn-1").profileId("p1").type(DomainEnums.PaymentTransactionType.SUBSCRIPTION)
                .amount(new BigDecimal("1000.00")).currency("INR").status(DomainEnums.PaymentStatus.SUCCEEDED)
                .gatewayType(DomainEnums.PaymentGatewayType.RAZORPAY).build();
    }

    private static Refund refund(String id, String amount) {
        return Refund.builder().id(id).paymentTransactionId("txn-1").profileId("p1").amount(new BigDecimal(amount)).currency("INR")
                .status(DomainEnums.RefundStatus.SUCCEEDED).build();
    }

    private void saleExists(MatrimonySale sale) {
        when(sales.findByEventId(sale.getEventId())).thenReturn(Optional.of(sale));
    }

    // --- posted sales -----------------------------------------------------------------------------------------------------------

    @Test
    void aPartRefundOfAPostedSaleIsReversedThroughTheLedgerKeyedByTheRefund() {
        saleExists(sale("org-a", "MATRIMONY:SALE:txn-1", PostingStatus.POSTED, NOW.minusSeconds(60)));

        service.recordRefund(refund("rf-1", "400.00"), gatewayPayment());

        ArgumentCaptor<FranchiseLedgerClient.Reversal> sent = ArgumentCaptor.forClass(FranchiseLedgerClient.Reversal.class);
        verify(ledger).reverse(sent.capture());
        assertThat(sent.getValue().tenantId()).isEqualTo("org-a");
        assertThat(sent.getValue().eventId()).isEqualTo("MATRIMONY:SALE:txn-1");
        assertThat(sent.getValue().refundEventId()).isEqualTo("MATRIMONY:SALE_REVERSAL:rf-1");
        assertThat(sent.getValue().vertical()).isEqualTo(APP);
        assertThat(sent.getValue().amount()).isEqualTo(Money.of(new BigDecimal("400.00"), "INR"));
        assertThat(savedReversals).last().satisfies(r -> {
            assertThat(r.getStatus()).isEqualTo(ReversalStatus.POSTED);
            assertThat(r.getTenantId()).isEqualTo("org-a");
            assertThat(r.getPostedAt()).isEqualTo(NOW);
        });
    }

    @Test
    void aFailedReversalStaysPendingAndBacksOff() {
        saleExists(sale("org-a", "MATRIMONY:SALE:txn-1", PostingStatus.POSTED, NOW.minusSeconds(60)));
        doThrow(new DownstreamUnavailableException("franchise-ledger", DownstreamUnavailableException.Reason.FAILED, null))
                .when(ledger).reverse(any());

        service.recordRefund(refund("rf-1", "1000.00"), gatewayPayment());

        assertThat(savedReversals).last().satisfies(r -> {
            assertThat(r.getStatus()).isEqualTo(ReversalStatus.PENDING);
            assertThat(r.getAttempts()).isEqualTo(1);
            assertThat(r.getNextAttemptAt()).isEqualTo(NOW.plus(Duration.ofMinutes(5)));
        });
    }

    @Test
    void theJobAppliesDueReversalsAndARepeatedRefundRecordsNothingTwice() {
        MatrimonySaleReversal due = MatrimonySaleReversal.builder().id("r1").tenantId("org-a").eventId("MATRIMONY:SALE_REVERSAL:rf-1")
                .saleEventId("MATRIMONY:SALE:txn-1").refundId("rf-1").amount(new BigDecimal("100.00")).currency("INR")
                .status(ReversalStatus.PENDING).build();
        saleExists(sale("org-a", "MATRIMONY:SALE:txn-1", PostingStatus.POSTED, NOW.minusSeconds(60)));
        when(reversals.findDue(NOW, 50)).thenReturn(List.of(due));
        when(reversals.findByEventId("MATRIMONY:SALE_REVERSAL:rf-1")).thenReturn(Optional.of(due));

        assertThat(service.applyDue()).isEqualTo(1);
        service.recordRefund(refund("rf-1", "100.00"), gatewayPayment());

        verify(ledger).reverse(any());
    }

    // --- sales not yet posted ---------------------------------------------------------------------------------------------------

    @Test
    void aFullRefundOfASaleNeverSentCancelsItInsteadOfPostingAndReversing() {
        MatrimonySale pending = sale("org-a", "MATRIMONY:SALE:txn-1", PostingStatus.PENDING, null);
        saleExists(pending);

        service.recordRefund(refund("rf-1", "1000.00"), gatewayPayment());

        verifyNoInteractions(ledger);
        assertThat(savedSales).last().satisfies(s -> {
            assertThat(s.getStatus()).isEqualTo(PostingStatus.CANCELLED);
            assertThat(s.getRefundedAmount()).isEqualByComparingTo("1000.00");
        });
        assertThat(savedReversals).last().satisfies(r -> assertThat(r.getStatus()).isEqualTo(ReversalStatus.APPLIED_BEFORE_POSTING));
    }

    @Test
    void aPartRefundOfASaleNeverSentLeavesItPendingForWhatIsLeft() {
        saleExists(sale("org-a", "MATRIMONY:SALE:txn-1", PostingStatus.PENDING, null));

        service.recordRefund(refund("rf-1", "250.00"), gatewayPayment());

        verifyNoInteractions(ledger);
        assertThat(savedSales).last().satisfies(s -> {
            assertThat(s.getStatus()).isEqualTo(PostingStatus.PENDING);
            assertThat(s.getRefundedAmount()).isEqualByComparingTo("250.00");
            assertThat(MatrimonySaleKeys.netAmount(s)).isEqualByComparingTo("750.00");
        });
    }

    @Test
    void applyingTheSameReversalAgainAfterACrashTakesNothingOffTwice() {
        MatrimonySale pending = sale("org-a", "MATRIMONY:SALE:txn-1", PostingStatus.PENDING, null);
        pending.setRefundedAmount(new BigDecimal("250.00"));
        saleExists(pending);
        MatrimonySaleReversal reversal = MatrimonySaleReversal.builder().id("r1").tenantId("org-a").eventId("MATRIMONY:SALE_REVERSAL:rf-1")
                .saleEventId("MATRIMONY:SALE:txn-1").amount(new BigDecimal("250.00")).currency("INR").status(ReversalStatus.PENDING).build();
        when(reversals.findBySaleEventId("MATRIMONY:SALE:txn-1")).thenReturn(List.of(reversal));

        assertThat(service.apply(reversal)).isTrue();

        assertThat(savedSales).last().satisfies(s -> assertThat(s.getRefundedAmount()).isEqualByComparingTo("250.00"));
    }

    @Test
    void aSaleSentButNotConfirmedIsReversedOnlyOnceItIsPosted() {
        MatrimonySale inFlight = sale("org-a", "MATRIMONY:SALE:txn-1", PostingStatus.PENDING, NOW.minusSeconds(5));
        saleExists(inFlight);

        service.recordRefund(refund("rf-1", "400.00"), gatewayPayment());

        verifyNoInteractions(ledger);
        verify(sales, never()).save(any());
        assertThat(savedReversals).last().satisfies(r -> {
            assertThat(r.getStatus()).isEqualTo(ReversalStatus.PENDING);
            assertThat(r.getAttempts()).isZero();
            assertThat(r.getLastError()).isEqualTo(MatrimonySalesConstants.WAITING_FOR_SALE);
        });
    }

    // --- nothing to reverse -----------------------------------------------------------------------------------------------------

    @Test
    void aRefundOfAPurchaseMadeBeforeTheSwitchChangesNothing() {
        service.recordRefund(refund("rf-1", "1000.00"), gatewayPayment());

        verify(reversals, never()).save(any());
        verifyNoInteractions(ledger);
    }

    @Test
    void anOfflineOnboardingFeeRefundReversesTheProfilesOfflineSale() {
        MatrimonySale offline = sale("org-a", "MATRIMONY:OFFLINE_SALE:p1", PostingStatus.POSTED, NOW.minusSeconds(60)).toBuilder()
                .kind(SaleKind.ONBOARDING_FEE).source(PaymentSource.OFFLINE).amount(new BigDecimal("500.00")).build();
        saleExists(offline);
        PaymentTransaction fee = PaymentTransaction.builder().id("pay-9").profileId("p1").type(DomainEnums.PaymentTransactionType.ONBOARDING_FEE)
                .amount(new BigDecimal("600.00")).currency("INR").status(DomainEnums.PaymentStatus.SUCCEEDED)
                .gatewayType(DomainEnums.PaymentGatewayType.OFFLINE).build();

        service.recordRefund(refund("rf-2", "600.00"), fee);

        ArgumentCaptor<FranchiseLedgerClient.Reversal> sent = ArgumentCaptor.forClass(FranchiseLedgerClient.Reversal.class);
        verify(ledger).reverse(sent.capture());
        assertThat(sent.getValue().eventId()).isEqualTo("MATRIMONY:OFFLINE_SALE:p1");
        // never more than the sale itself
        assertThat(sent.getValue().amount()).isEqualTo(Money.of(new BigDecimal("500.00"), "INR"));
    }

    @Test
    void aRecordingFailureNeverReachesTheRefund() {
        saleExists(sale("org-a", "MATRIMONY:SALE:txn-1", PostingStatus.POSTED, NOW.minusSeconds(60)));
        when(reversals.save(any(MatrimonySaleReversal.class))).thenThrow(new DataIntegrityViolationException("duplicate"));

        service.recordRefund(refund("rf-1", "100.00"), gatewayPayment());

        verifyNoInteractions(ledger);
    }

    @Test
    void withTheSwitchOffTheJobAppliesNothing() {
        properties.setEnabled(false);

        assertThat(service.applyDue()).isZero();

        verifyNoInteractions(reversals, ledger);
    }

    // --- tenant isolation -------------------------------------------------------------------------------------------------------

    @Test
    void aReversalIsBookedUnderItsSalesOrganizationNeverAnother() {
        MatrimonySale saleOfB = sale("org-b", "MATRIMONY:SALE:txn-1", PostingStatus.POSTED, NOW.minusSeconds(60));
        saleExists(saleOfB);

        service.recordRefund(refund("rf-1", "100.00"), gatewayPayment());

        ArgumentCaptor<FranchiseLedgerClient.Reversal> sent = ArgumentCaptor.forClass(FranchiseLedgerClient.Reversal.class);
        verify(ledger).reverse(sent.capture());
        assertThat(sent.getValue().tenantId()).isEqualTo("org-b");
        assertThat(savedReversals.get(0).getTenantId()).isEqualTo("org-b");
    }

    @Test
    void aReversalWhoseOrganizationDiffersFromItsSaleIsNeverPosted() {
        saleExists(sale("org-b", "MATRIMONY:SALE:txn-1", PostingStatus.POSTED, NOW.minusSeconds(60)));
        MatrimonySaleReversal foreign = MatrimonySaleReversal.builder().id("r1").tenantId("org-a").eventId("MATRIMONY:SALE_REVERSAL:rf-1")
                .saleEventId("MATRIMONY:SALE:txn-1").amount(new BigDecimal("100.00")).currency("INR").status(ReversalStatus.PENDING).build();

        assertThat(service.apply(foreign)).isFalse();

        verify(ledger, never()).reverse(any());
        verify(sales, never()).save(any());
        assertThat(foreign.getAttempts()).isEqualTo(1);
    }
}
