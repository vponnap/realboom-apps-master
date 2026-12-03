package com.matrimonial.api.service.sales;

import com.matrimonial.api.config.MatrimonySalesJournalProperties;
import com.matrimonial.api.config.UamAuthProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.domain.sales.MatrimonySale;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.OperatorType;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.PaymentSource;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.PostingStatus;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.SaleKind;
import com.matrimonial.api.repository.MatrimonySaleRepository;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.franchise.FranchiseLedgerClient;
import com.matrimonial.api.util.Money;
import com.railcab.resilient.DownstreamUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessResourceFailureException;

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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Matrimony sales in the Wallet-only ledger: off changes nothing; a gateway purchase is one GATEWAY sale keyed by its payment; a
 * new offline fee is one OFFLINE sale and never also the old journal; DIRECT sales carry no franchise or agent; each sale is posted
 * with its own organization, retried with backoff, and never with another organization's operator.
 */
class MatrimonySalesJournalServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-09T10:15:00Z");
    private static final String APP = "PASUPU_KUMKUMA_MATRIMONY_APP";

    private MatrimonySaleRepository sales;
    private MatrimonySalesJournalProperties properties;
    private MatrimonySaleOperatorResolver operators;
    private FranchiseLedgerClient ledger;
    private ProfileRepository profiles;
    private UserRepository users;
    private ReferralRepository referrals;
    private PaymentTransactionRepository payments;
    private MatrimonySalesJournalService service;
    private final List<MatrimonySale> saved = new ArrayList<>();

    @BeforeEach
    void setUp() {
        sales = mock(MatrimonySaleRepository.class);
        properties = new MatrimonySalesJournalProperties();
        properties.setEnabled(true);
        operators = mock(MatrimonySaleOperatorResolver.class);
        ledger = mock(FranchiseLedgerClient.class);
        UamAuthProperties uamAuth = mock(UamAuthProperties.class);
        when(uamAuth.primaryApplicationCode()).thenReturn(APP);
        profiles = mock(ProfileRepository.class);
        users = mock(UserRepository.class);
        referrals = mock(ReferralRepository.class);
        payments = mock(PaymentTransactionRepository.class);
        when(sales.findByEventId(anyString())).thenReturn(Optional.empty());
        when(sales.save(any(MatrimonySale.class))).thenAnswer(inv -> {
            MatrimonySale sale = inv.getArgument(0);
            saved.add(copy(sale));
            return sale;
        });
        service = new MatrimonySalesJournalService(sales, properties, operators, ledger, uamAuth, profiles, users, referrals, payments,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static MatrimonySale copy(MatrimonySale sale) {
        return sale.toBuilder().build();
    }

    private void customer(String profileId, String userId, String tenantId, String franchiseId) {
        when(profiles.findById(profileId)).thenReturn(Optional.of(Profile.builder().id(profileId).userId(userId).build()));
        when(users.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).tenantId(tenantId).franchiseId(franchiseId).build()));
    }

    private static PaymentTransaction gatewayPayment(String id, DomainEnums.PaymentTransactionType type) {
        return PaymentTransaction.builder().id(id).profileId("p1").type(type).referenceId("plan-1")
                .amount(new BigDecimal("999.00")).currency("INR").status(DomainEnums.PaymentStatus.SUCCEEDED)
                .gatewayType(DomainEnums.PaymentGatewayType.RAZORPAY).build();
    }

    private static PaymentTransaction agentCollection(String id) {
        return PaymentTransaction.builder().id(id).profileId("p1").type(DomainEnums.PaymentTransactionType.ONBOARDING_FEE)
                .referenceId("p1").amount(new BigDecimal("500.00")).currency("INR").status(DomainEnums.PaymentStatus.PENDING)
                .gatewayType(DomainEnums.PaymentGatewayType.OFFLINE).gatewayReference("CASH - r1 - collected by agent agent-9").build();
    }

    // --- switch off --------------------------------------------------------------------------------------------------------

    @Test
    void offRecordsAndPostsNothingSoTheOldOfflineJournalStays() {
        properties.setEnabled(false);

        service.recordGatewaySale(gatewayPayment("txn-1", DomainEnums.PaymentTransactionType.SUBSCRIPTION));
        boolean ownedBySale = service.recordOfflineSale("agent-9", "p1", Money.of(new BigDecimal("500"), "INR"));
        int booked = service.postDue();

        assertThat(service.isEnabled()).isFalse();
        assertThat(ownedBySale).isFalse();
        assertThat(booked).isZero();
        verifyNoInteractions(sales, ledger, operators);
    }

    // --- decision 1 and 2: gateway purchases ---------------------------------------------------------------------------------

    @Test
    void aConfirmedSubscriptionIsOneGatewaySaleKeyedByItsPaymentWithTheCustomersOrganization() {
        customer("p1", "u1", "org-a", "fr-a");
        when(operators.resolve("org-a", "fr-a")).thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.FRANCHISE, "fr-a"));
        when(referrals.findByReferredUserId("u1")).thenReturn(List.of(Referral.builder().agentUserId("agent-7").referredUserId("u1").build()));

        service.recordGatewaySale(gatewayPayment("txn-1", DomainEnums.PaymentTransactionType.SUBSCRIPTION));

        assertThat(saved).singleElement().satisfies(sale -> {
            assertThat(sale.getEventId()).isEqualTo("MATRIMONY:SALE:txn-1");
            assertThat(sale.getTenantId()).isEqualTo("org-a");
            assertThat(sale.getKind()).isEqualTo(SaleKind.SUBSCRIPTION);
            assertThat(sale.getSource()).isEqualTo(PaymentSource.GATEWAY);
            assertThat(sale.getReferenceId()).isEqualTo("txn-1");
            assertThat(sale.getCustomerUserId()).isEqualTo("u1");
            assertThat(sale.getOperatorType()).isEqualTo(OperatorType.FRANCHISE);
            assertThat(sale.getFranchiseId()).isEqualTo("fr-a");
            assertThat(sale.getAgentUserId()).isEqualTo("agent-7");
            assertThat(sale.getAmount()).isEqualByComparingTo("999.00");
            assertThat(sale.getCurrency()).isEqualTo("INR");
            assertThat(sale.getOccurredOn()).isEqualTo(LocalDate.of(2026, 11, 9));
            assertThat(sale.getStatus()).isEqualTo(PostingStatus.PENDING);
        });
        // recorded only: the background job posts it
        verifyNoInteractions(ledger);
    }

    @Test
    void aCreditPackIsASaleTooNotATopUp() {
        customer("p1", "u1", "org-a", null);
        when(operators.resolve("org-a", null)).thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.ORGANIZATION, null));

        service.recordGatewaySale(gatewayPayment("txn-2", DomainEnums.PaymentTransactionType.CREDIT_PACK));

        assertThat(saved).singleElement().satisfies(sale -> {
            assertThat(sale.getKind()).isEqualTo(SaleKind.CREDIT_PACK);
            assertThat(sale.getEventId()).isEqualTo("MATRIMONY:SALE:txn-2");
        });
        assertThat(service.postingOf(saved.get(0)).eventType()).isEqualTo("MATRIMONY_CREDIT_PACK");
    }

    @Test
    void unpaidOfflineOrOnboardingPaymentsAreNotGatewaySales() {
        PaymentTransaction pending = gatewayPayment("t1", DomainEnums.PaymentTransactionType.SUBSCRIPTION);
        pending.setStatus(DomainEnums.PaymentStatus.PENDING);
        PaymentTransaction offline = gatewayPayment("t2", DomainEnums.PaymentTransactionType.SUBSCRIPTION);
        offline.setGatewayType(DomainEnums.PaymentGatewayType.OFFLINE);
        PaymentTransaction onboarding = gatewayPayment("t3", DomainEnums.PaymentTransactionType.ONBOARDING_FEE);

        service.recordGatewaySale(pending);
        service.recordGatewaySale(offline);
        service.recordGatewaySale(onboarding);
        service.recordGatewaySale(null);

        verify(sales, never()).save(any());
    }

    @Test
    void aGatewaySaleAlreadyRecordedIsNotRecordedTwice() {
        when(sales.findByEventId("MATRIMONY:SALE:txn-1")).thenReturn(Optional.of(MatrimonySale.builder().eventId("MATRIMONY:SALE:txn-1").build()));

        service.recordGatewaySale(gatewayPayment("txn-1", DomainEnums.PaymentTransactionType.SUBSCRIPTION));

        verify(sales, never()).save(any());
    }

    @Test
    void aCustomerWithoutAnOrganizationIsNotBookedAndTheConfirmationNeverFails() {
        customer("p1", "u1", null, null);

        service.recordGatewaySale(gatewayPayment("txn-1", DomainEnums.PaymentTransactionType.SUBSCRIPTION));

        verify(sales, never()).save(any());
    }

    @Test
    void aStorageFailureNeverUndoesThePurchase() {
        when(sales.findByEventId(anyString())).thenThrow(new DataAccessResourceFailureException("db down"));

        service.recordGatewaySale(gatewayPayment("txn-1", DomainEnums.PaymentTransactionType.SUBSCRIPTION));

        verify(sales, never()).save(any());
    }

    // --- decision 3 and 4: the offline onboarding fee -------------------------------------------------------------------------

    @Test
    void aNewOfflineFeeInADirectOrganizationIsAnOfflineSaleWithTheCollectorOnlyAsCollector() {
        customer("p1", "u1", "org-a", "fr-a");
        when(payments.findByProfileIdOrderByCreatedAtDesc("p1")).thenReturn(List.of(agentCollection("t1")));
        when(operators.resolve("org-a", "fr-a")).thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.ORGANIZATION, null));

        boolean ownedBySale = service.recordOfflineSale("staff-3", "p1", Money.of(new BigDecimal("500"), "INR"));

        assertThat(ownedBySale).isTrue();
        MatrimonySale sale = saved.get(0);
        assertThat(sale.getEventId()).isEqualTo("MATRIMONY:OFFLINE_SALE:p1");
        assertThat(sale.getKind()).isEqualTo(SaleKind.ONBOARDING_FEE);
        assertThat(sale.getSource()).isEqualTo(PaymentSource.OFFLINE);
        assertThat(sale.getOperatorType()).isEqualTo(OperatorType.ORGANIZATION);
        assertThat(sale.getFranchiseId()).isNull();
        assertThat(sale.getAgentUserId()).isNull();

        FranchiseLedgerClient.Posting posting = service.postingOf(sale);
        assertThat(posting.franchiseId()).isNull();
        assertThat(posting.agentUserId()).isNull();
        assertThat(posting.eventType()).isEqualTo("MATRIMONY_ONBOARDING_FEE");
        assertThat(posting.payment().source()).isEqualTo("OFFLINE");
        // the staff member is the collector (payer of the offline sales account), never a payee
        assertThat(posting.payment().payerUserId()).isEqualTo("staff-3");
    }

    @Test
    void aNewOfflineFeeInAFranchisePlaceKeepsTheCollectingAgentOnRecordButNeverAsAPayee() {
        customer("p1", "u1", "org-a", "fr-a");
        when(payments.findByProfileIdOrderByCreatedAtDesc("p1")).thenReturn(List.of(agentCollection("t1")));
        when(operators.resolve("org-a", "fr-a")).thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.FRANCHISE, "fr-a"));

        service.recordOfflineSale("agent-9", "p1", Money.of(new BigDecimal("500"), "INR"));

        FranchiseLedgerClient.Posting posting = service.postingOf(saved.get(0));
        assertThat(posting.franchiseId()).isEqualTo("fr-a");
        // owner decision: the agent earns only the Wallet activation commission, never the plan's AGENT share
        assertThat(posting.agentUserId()).isNull();
        assertThat(saved.get(0).getAgentUserId()).isEqualTo("agent-9");
        assertThat(posting.payment().payerUserId()).isEqualTo("agent-9");
    }

    @Test
    void aSalePostingNamesTheBuyerSoTheFranchiseServiceCanFindTheirAgentUnlessSwitchedOff() {
        customer("p1", "u1", "org-a", "fr-a");
        when(payments.findByProfileIdOrderByCreatedAtDesc("p1")).thenReturn(List.of(agentCollection("t1")));
        when(operators.resolve("org-a", "fr-a")).thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.FRANCHISE, "fr-a"));
        service.recordOfflineSale("agent-9", "p1", Money.of(new BigDecimal("500"), "INR"));

        assertThat(service.postingOf(saved.get(0)).customerUserId()).isEqualTo(saved.get(0).getCustomerUserId()).isNotBlank();
        properties.setSendCustomer(false);
        assertThat(service.postingOf(saved.get(0)).customerUserId()).isNull();
    }

    @Test
    void anOfflineFeeAlreadyBookedAsASaleOwnsTheCollectionAndIsNotRecordedAgain() {
        when(sales.findByEventId("MATRIMONY:OFFLINE_SALE:p1")).thenReturn(Optional.of(MatrimonySale.builder().build()));

        boolean ownedBySale = service.recordOfflineSale("agent-9", "p1", Money.of(new BigDecimal("500"), "INR"));

        assertThat(ownedBySale).isTrue();
        assertThat(service.hasOfflineSale("p1")).isTrue();
        verify(sales, never()).save(any());
    }

    @Test
    void aProfileWhoseFirstCollectionWentTheOldWayStaysOnTheOldKey() {
        customer("p1", "u1", "org-a", null);
        when(payments.findByProfileIdOrderByCreatedAtDesc("p1")).thenReturn(List.of(agentCollection("t2"), agentCollection("t1")));

        boolean ownedBySale = service.recordOfflineSale("agent-9", "p1", Money.of(new BigDecimal("500"), "INR"));

        // false: the caller posts MATRIMONY:OFFLINE_COLLECTION:p1, which Wallet answers with the original journal
        assertThat(ownedBySale).isFalse();
        verify(sales, never()).save(any());
    }

    @Test
    void aCustomerWithoutAnOrganizationKeepsTheOldJournal() {
        customer("p1", "u1", " ", null);

        assertThat(service.recordOfflineSale("agent-9", "p1", Money.of(new BigDecimal("500"), "INR"))).isFalse();
        verify(sales, never()).save(any());
    }

    @Test
    void aSaleRecordedMeanwhileByAnotherCallStillOwnsTheCollection() {
        customer("p1", "u1", "org-a", null);
        when(payments.findByProfileIdOrderByCreatedAtDesc("p1")).thenReturn(List.of(agentCollection("t1")));
        when(operators.resolve("org-a", null)).thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.ORGANIZATION, null));
        when(sales.save(any(MatrimonySale.class))).thenThrow(new DataIntegrityViolationException("uk_matrimony_sales_event_id"));

        assertThat(service.recordOfflineSale("agent-9", "p1", Money.of(new BigDecimal("500"), "INR"))).isTrue();
    }

    @Test
    void anUnexpectedFailureNeverFallsBackToTheOldJournal() {
        when(sales.findByEventId(anyString())).thenThrow(new DataAccessResourceFailureException("db down"));

        // true: the caller must not post OFFLINE_COLLECTION, the sale may already exist
        assertThat(service.recordOfflineSale("agent-9", "p1", Money.of(new BigDecimal("500"), "INR"))).isTrue();
    }

    // --- posting ------------------------------------------------------------------------------------------------------------

    private MatrimonySale pendingSale(String tenantId, String eventId, OperatorType type, String franchiseId) {
        return MatrimonySale.builder().id("s-" + eventId).tenantId(tenantId).eventId(eventId).kind(SaleKind.SUBSCRIPTION)
                .source(PaymentSource.GATEWAY).referenceId("txn").profileId("p1").customerUserId("u-" + tenantId)
                .operatorType(type).franchiseId(franchiseId).amount(new BigDecimal("999.00")).currency("INR")
                .occurredOn(LocalDate.of(2026, 11, 9)).status(PostingStatus.PENDING).attempts(0).build();
    }

    @Test
    void aDueSaleIsPostedWithItsEventIdAndMarkedPosted() {
        MatrimonySale sale = pendingSale("org-a", "MATRIMONY:SALE:txn-1", OperatorType.ORGANIZATION, null);
        when(sales.findDue(NOW, 50)).thenReturn(List.of(sale));

        int booked = service.postDue();

        assertThat(booked).isEqualTo(1);
        ArgumentCaptor<FranchiseLedgerClient.Posting> posting = ArgumentCaptor.forClass(FranchiseLedgerClient.Posting.class);
        verify(ledger).post(posting.capture());
        FranchiseLedgerClient.Posting sent = posting.getValue();
        assertThat(sent.tenantId()).isEqualTo("org-a");
        assertThat(sent.eventId()).isEqualTo("MATRIMONY:SALE:txn-1");
        assertThat(sent.eventType()).isEqualTo("MATRIMONY_SUBSCRIPTION");
        assertThat(sent.vertical()).isEqualTo(APP);
        assertThat(sent.gross()).isEqualTo(Money.of(new BigDecimal("999.00"), "INR"));
        assertThat(sent.payment().source()).isEqualTo("GATEWAY");
        assertThat(sent.payment().payerUserId()).isNull();
        assertThat(saved).last().satisfies(s -> {
            assertThat(s.getStatus()).isEqualTo(PostingStatus.POSTED);
            assertThat(s.getPostedAt()).isEqualTo(NOW);
            assertThat(s.getLastError()).isNull();
        });
    }

    @Test
    void aFailedPostingStaysPendingAndBacksOffDoublingUpToTheMaximum() {
        MatrimonySale sale = pendingSale("org-a", "MATRIMONY:SALE:txn-1", OperatorType.ORGANIZATION, null);
        when(sales.findDue(NOW, 50)).thenReturn(List.of(sale));
        doThrow(new DownstreamUnavailableException("franchise-ledger", DownstreamUnavailableException.Reason.FAILED, null))
                .when(ledger).post(any());

        assertThat(service.postDue()).isZero();
        assertThat(sale.getStatus()).isEqualTo(PostingStatus.PENDING);
        assertThat(sale.getAttempts()).isEqualTo(1);
        assertThat(sale.getNextAttemptAt()).isEqualTo(NOW.plus(Duration.ofMinutes(5)));
        assertThat(sale.getLastError()).isNotBlank();

        service.postDue();
        assertThat(sale.getAttempts()).isEqualTo(2);
        assertThat(sale.getNextAttemptAt()).isEqualTo(NOW.plus(Duration.ofMinutes(10)));
    }

    @Test
    void aSaleTheSalesJournalDidNotBookIsNeverMarkedPostedAndIsRetried() {
        for (String status : new String[] {"SALES_JOURNAL_DISABLED", "SALE_REVERSED", "ORGANIZATION_SALE", "SOMETHING_NEW", null}) {
            MatrimonySale sale = pendingSale("org-a", "MATRIMONY:SALE:txn-" + status, OperatorType.ORGANIZATION, null);
            when(sales.findDue(NOW, 50)).thenReturn(List.of(sale));
            doThrow(new com.matrimonial.api.service.franchise.SaleNotBookedException(sale.getEventId(), status))
                    .when(ledger).post(any());

            assertThat(service.postDue()).isZero();
            assertThat(sale.getStatus()).isEqualTo(PostingStatus.PENDING);
            assertThat(sale.getPostedAt()).isNull();
            assertThat(sale.getAttempts()).isEqualTo(1);
            assertThat(sale.getNextAttemptAt()).isEqualTo(NOW.plus(Duration.ofMinutes(5)));
            assertThat(sale.getLastError()).contains("not booked").contains(String.valueOf(status));
        }
    }

    @Test
    void anOperatorUnresolvedWhenRecordedIsResolvedBeforePostingNeverGuessed() {
        customer("p1", "u1", "org-a", "fr-a");
        when(payments.findByProfileIdOrderByCreatedAtDesc("p1")).thenReturn(List.of(agentCollection("t1")));
        when(operators.resolve("org-a", "fr-a"))
                .thenThrow(new DownstreamUnavailableException("uam-operating-model", DownstreamUnavailableException.Reason.FAILED, null))
                .thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.FRANCHISE, "fr-a"));

        service.recordOfflineSale("agent-9", "p1", Money.of(new BigDecimal("500"), "INR"));
        MatrimonySale recorded = saved.get(0);
        assertThat(recorded.getOperatorType()).isNull();

        // UAM answers when the job posts it: resolved once, then booked with the franchise, its agent kept on record only
        when(sales.findDue(NOW, 50)).thenReturn(List.of(recorded));
        assertThat(service.post(recorded)).isTrue();

        ArgumentCaptor<FranchiseLedgerClient.Posting> posting = ArgumentCaptor.forClass(FranchiseLedgerClient.Posting.class);
        verify(ledger).post(posting.capture());
        assertThat(posting.getValue().franchiseId()).isEqualTo("fr-a");
        assertThat(posting.getValue().agentUserId()).isNull();
        assertThat(recorded.getAgentUserId()).isEqualTo("agent-9");
    }

    @Test
    void anUnresolvableOperatorIsNotPostedAndBacksOff() {
        MatrimonySale sale = pendingSale("org-a", "MATRIMONY:SALE:txn-1", null, null);
        when(users.findById("u-org-a")).thenReturn(Optional.of(User.builder().id("u-org-a").tenantId("org-a").build()));
        when(operators.resolve("org-a", null))
                .thenThrow(new DownstreamUnavailableException("uam-operating-model", DownstreamUnavailableException.Reason.FAILED, null));

        assertThat(service.post(sale)).isFalse();

        verify(ledger, never()).post(any());
        assertThat(sale.getOperatorType()).isNull();
        assertThat(sale.getAttempts()).isEqualTo(1);
    }

    // --- tenant isolation -----------------------------------------------------------------------------------------------------

    @Test
    void eachOrganizationsSaleIsPostedWithItsOwnOrganizationOperatorAndSplitNeverAnothers() {
        MatrimonySale saleOfA = pendingSale("org-a", "MATRIMONY:SALE:txn-a", null, null);
        MatrimonySale saleOfB = pendingSale("org-b", "MATRIMONY:SALE:txn-b", null, null);
        when(users.findById("u-org-a")).thenReturn(Optional.of(User.builder().id("u-org-a").tenantId("org-a").franchiseId("fr-a").build()));
        when(users.findById("u-org-b")).thenReturn(Optional.of(User.builder().id("u-org-b").tenantId("org-b").franchiseId("fr-b").build()));
        // org-a runs through franchises, org-b is DIRECT
        when(operators.resolve("org-a", "fr-a")).thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.FRANCHISE, "fr-a"));
        when(operators.resolve("org-b", "fr-b")).thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.ORGANIZATION, null));
        when(sales.findDue(NOW, 50)).thenReturn(List.of(saleOfA, saleOfB));

        assertThat(service.postDue()).isEqualTo(2);

        ArgumentCaptor<FranchiseLedgerClient.Posting> posting = ArgumentCaptor.forClass(FranchiseLedgerClient.Posting.class);
        verify(ledger, times(2)).post(posting.capture());
        FranchiseLedgerClient.Posting ofA = posting.getAllValues().get(0);
        FranchiseLedgerClient.Posting ofB = posting.getAllValues().get(1);
        assertThat(ofA.tenantId()).isEqualTo("org-a");
        assertThat(ofA.franchiseId()).isEqualTo("fr-a");
        assertThat(ofB.tenantId()).isEqualTo("org-b");
        // org-b's sale never carries org-a's franchise (its accounts and split), nor its own customer's franchise under DIRECT
        assertThat(ofB.franchiseId()).isNull();
        assertThat(ofB.agentUserId()).isNull();
        verify(operators, never()).resolve("org-b", "fr-a");
        verify(operators, never()).resolve("org-a", "fr-b");
    }

    @Test
    void aCustomerNowInAnotherOrganizationNeverGivesTheSaleThatOrganizationsOperator() {
        MatrimonySale saleOfA = pendingSale("org-a", "MATRIMONY:SALE:txn-a", null, null);
        when(users.findById("u-org-a")).thenReturn(Optional.of(User.builder().id("u-org-a").tenantId("org-b").franchiseId("fr-b").build()));

        assertThat(service.post(saleOfA)).isFalse();

        verify(operators, never()).resolve(any(), any());
        verify(ledger, never()).post(any());
        assertThat(saleOfA.getStatus()).isEqualTo(PostingStatus.PENDING);
    }

    // --- decision 3: the agent earns only the activation commission ------------------------------------------------------------

    @Test
    void aGatewayPurchaseInAFranchisePlaceNamesNoAgentSoThePlanTreatsItAsANoAgentSale() {
        customer("p1", "u1", "org-a", "fr-a");
        when(operators.resolve("org-a", "fr-a")).thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.FRANCHISE, "fr-a"));
        when(referrals.findByReferredUserId("u1")).thenReturn(List.of(Referral.builder().agentUserId("agent-7").referredUserId("u1").build()));

        service.recordGatewaySale(gatewayPayment("txn-1", DomainEnums.PaymentTransactionType.SUBSCRIPTION));

        FranchiseLedgerClient.Posting posting = service.postingOf(saved.get(0));
        assertThat(posting.franchiseId()).isEqualTo("fr-a");
        assertThat(posting.agentUserId()).isNull();
        assertThat(saved.get(0).getAgentUserId()).isEqualTo("agent-7");
    }

    // --- refunds taken off before posting --------------------------------------------------------------------------------------

    @Test
    void aSalePartlyRefundedBeforePostingIsPostedForWhatIsLeft() {
        MatrimonySale sale = pendingSale("org-a", "MATRIMONY:SALE:txn-1", OperatorType.ORGANIZATION, null);
        sale.setRefundedAmount(new BigDecimal("400.00"));

        assertThat(service.postingOf(sale).gross()).isEqualTo(Money.of(new BigDecimal("599.00"), "INR"));
    }

    @Test
    void aSaleIsMarkedSentBeforeTheFirstCallSoARefundNeverChangesItAfterwards() {
        MatrimonySale sale = pendingSale("org-a", "MATRIMONY:SALE:txn-1", OperatorType.ORGANIZATION, null);
        when(sales.findDue(NOW, 50)).thenReturn(List.of(sale));

        service.postDue();

        // first save: marked sent (still PENDING) before the ledger is called; last save: POSTED
        assertThat(saved.get(0).getFirstSentAt()).isEqualTo(NOW);
        assertThat(saved.get(0).getStatus()).isEqualTo(PostingStatus.PENDING);
        assertThat(saved).last().satisfies(s -> assertThat(s.getStatus()).isEqualTo(PostingStatus.POSTED));
    }

    @Test
    void aSaleChangedByARefundMeanwhileIsNotSentThisRun() {
        MatrimonySale sale = pendingSale("org-a", "MATRIMONY:SALE:txn-1", OperatorType.ORGANIZATION, null);
        when(sales.findDue(NOW, 50)).thenReturn(List.of(sale));
        when(sales.save(any(MatrimonySale.class)))
                .thenThrow(new org.springframework.dao.OptimisticLockingFailureException("changed by a refund"));

        assertThat(service.postDue()).isZero();

        verify(ledger, never()).post(any());
    }

    // --- decision 4: fees confirmed only by Ops ----------------------------------------------------------------------------------

    private static PaymentTransaction opsSettled(String gatewayReference) {
        return PaymentTransaction.builder().id("pay-2").profileId("p1").type(DomainEnums.PaymentTransactionType.ONBOARDING_FEE)
                .referenceId("p1").amount(new BigDecimal("1500.00")).currency("INR").status(DomainEnums.PaymentStatus.SUCCEEDED)
                .gatewayType(DomainEnums.PaymentGatewayType.OFFLINE).gatewayReference(gatewayReference).build();
    }

    @Test
    void aFeeOnlyOpsConfirmedIsOneOfflineSaleUnderTheProfileKeyWithOpsAsCollector() {
        customer("p1", "u1", "org-a", null);
        when(operators.resolve("org-a", null)).thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.ORGANIZATION, null));

        boolean recorded = service.recordOpsConfirmedSale("ops-1", opsSettled("paid to the team; confirmed by ops: NEFT-9"));

        assertThat(recorded).isTrue();
        assertThat(saved).singleElement().satisfies(sale -> {
            assertThat(sale.getEventId()).isEqualTo("MATRIMONY:OFFLINE_SALE:p1");
            assertThat(sale.getTenantId()).isEqualTo("org-a");
            assertThat(sale.getSource()).isEqualTo(PaymentSource.OFFLINE);
            assertThat(sale.getKind()).isEqualTo(SaleKind.ONBOARDING_FEE);
            assertThat(sale.getCollectorUserId()).isEqualTo("ops-1");
            assertThat(sale.getOperatorType()).isEqualTo(OperatorType.ORGANIZATION);
            assertThat(sale.getAgentUserId()).isNull();
            assertThat(sale.getAmount()).isEqualByComparingTo("1500.00");
        });
        FranchiseLedgerClient.Posting posting = service.postingOf(saved.get(0));
        assertThat(posting.franchiseId()).isNull();
        assertThat(posting.agentUserId()).isNull();
        assertThat(posting.payment().payerUserId()).isEqualTo("ops-1");
    }

    @Test
    void aFeeAnAgentCollectedIsNeverBookedAgainWhenOpsConfirmsIt() {
        assertThat(service.recordOpsConfirmedSale("ops-1", opsSettled("CASH - r1 - collected by agent agent-9 | settled by ops: x"))).isFalse();

        verifyNoInteractions(sales);
    }

    @Test
    void aFeeAlreadyBookedForTheProfileIsNotBookedTwice() {
        when(sales.findByEventId("MATRIMONY:OFFLINE_SALE:p1")).thenReturn(Optional.of(pendingSale("org-a", "MATRIMONY:OFFLINE_SALE:p1",
                OperatorType.ORGANIZATION, null)));

        assertThat(service.recordOpsConfirmedSale("ops-1", opsSettled("paid to the team"))).isTrue();

        verify(sales, never()).save(any());
    }

    @Test
    void withTheSwitchOffAnOpsConfirmationBooksNothing() {
        properties.setEnabled(false);

        assertThat(service.recordOpsConfirmedSale("ops-1", opsSettled("paid to the team"))).isFalse();

        verifyNoInteractions(sales, ledger);
    }

    @Test
    void anOpsConfirmedSaleTakesTheCustomersOrganizationNeverAnother() {
        customer("p1", "u1", "org-b", "fr-b");
        when(operators.resolve("org-b", "fr-b")).thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.FRANCHISE, "fr-b"));

        service.recordOpsConfirmedSale("ops-a", opsSettled("paid to the team"));

        assertThat(saved).singleElement().satisfies(sale -> {
            assertThat(sale.getTenantId()).isEqualTo("org-b");
            assertThat(sale.getFranchiseId()).isEqualTo("fr-b");
        });
        verify(operators, never()).resolve(org.mockito.ArgumentMatchers.eq("org-a"), any());
    }
}
