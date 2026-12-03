package com.matrimonial.api.service.sales;

import com.matrimonial.api.config.MatrimonySalesJournalProperties;
import com.matrimonial.api.config.UamAuthProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.domain.sales.MatrimonySaleEnums.OperatorType;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.franchise.FranchiseLedgerClient;
import com.matrimonial.api.service.sales.MatrimonyActivationCommissionService.Outcome;
import com.railcab.resilient.DownstreamUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The agent's activation commission is a franchise plan event (owner decision 2026-11-09): one MATRIMONY_ACTIVATION per customer,
 * naming the agent, only for a franchise-run customer with a paid onboarding fee, behind two switches (off by default), and never
 * with a payment so the fee is not booked as a second Wallet sale.
 */
class MatrimonyActivationCommissionServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-09T10:15:00Z");
    private static final String APP = "PASUPU_KUMKUMA_MATRIMONY_APP";

    private MatrimonySalesJournalProperties properties;
    private MatrimonySaleOperatorResolver operators;
    private FranchiseLedgerClient ledger;
    private UserRepository users;
    private ProfileRepository profiles;
    private PaymentTransactionRepository payments;
    private MatrimonyActivationCommissionService service;

    @BeforeEach
    void setUp() {
        properties = new MatrimonySalesJournalProperties();
        properties.setEnabled(true);
        properties.setActivationCommissionEnabled(true);
        operators = mock(MatrimonySaleOperatorResolver.class);
        ledger = mock(FranchiseLedgerClient.class);
        UamAuthProperties uamAuth = mock(UamAuthProperties.class);
        when(uamAuth.primaryApplicationCode()).thenReturn(APP);
        users = mock(UserRepository.class);
        profiles = mock(ProfileRepository.class);
        payments = mock(PaymentTransactionRepository.class);
        service = new MatrimonyActivationCommissionService(properties, operators, ledger, uamAuth, users, profiles, payments,
                Clock.fixed(NOW, ZoneOffset.UTC));
        when(ledger.post(any())).thenReturn(new FranchiseLedgerClient.PostingResult(false, 3));
    }

    private void customer(String tenant, String franchise) {
        when(users.findById("u1")).thenReturn(Optional.of(User.builder().id("u1").tenantId(tenant).franchiseId(franchise).build()));
        when(profiles.findByUserId("u1")).thenReturn(Optional.of(Profile.builder().id("p1").userId("u1").build()));
    }

    private void fee(DomainEnums.PaymentStatus status, String amount) {
        when(payments.findByProfileIdOrderByCreatedAtDesc("p1")).thenReturn(List.of(PaymentTransaction.builder().id("t1").profileId("p1")
                .type(DomainEnums.PaymentTransactionType.ONBOARDING_FEE).status(status).amount(new BigDecimal(amount))
                .currency("INR").build()));
    }

    private void franchiseRun() {
        customer("org-a", "fr-a");
        when(operators.resolve("org-a", "fr-a")).thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.FRANCHISE, "fr-a"));
        fee(DomainEnums.PaymentStatus.SUCCEEDED, "500.00");
    }

    @Test
    void offByDefaultSendsNothingAndLeavesTheReferralOpen() {
        MatrimonySalesJournalProperties defaults = new MatrimonySalesJournalProperties();
        assertThat(defaults.isActivationCommissionEnabled()).isFalse();
        assertThat(defaults.isEnabled()).isFalse();

        properties.setActivationCommissionEnabled(false);
        assertThat(service.post("agent-1", "u1")).isEqualTo(Outcome.OFF);
        properties.setActivationCommissionEnabled(true);
        properties.setEnabled(false);
        assertThat(service.post("agent-1", "u1")).isEqualTo(Outcome.OFF);

        assertThat(service.isEnabled()).isFalse();
        verifyNoInteractions(ledger, operators, users);
    }

    @Test
    void aFranchiseCustomerActivationIsOneEventNamingTheAgentWithNoPayment() {
        franchiseRun();

        assertThat(service.post("agent-1", "u1")).isEqualTo(Outcome.POSTED);

        ArgumentCaptor<FranchiseLedgerClient.Posting> sent = ArgumentCaptor.forClass(FranchiseLedgerClient.Posting.class);
        verify(ledger).post(sent.capture());
        FranchiseLedgerClient.Posting posting = sent.getValue();
        assertThat(posting.eventId()).isEqualTo("MATRIMONY:ACTIVATION:u1");
        assertThat(posting.eventType()).isEqualTo("MATRIMONY_ACTIVATION");
        assertThat(posting.tenantId()).isEqualTo("org-a");
        assertThat(posting.franchiseId()).isEqualTo("fr-a");
        assertThat(posting.agentUserId()).isEqualTo("agent-1");
        assertThat(posting.vertical()).isEqualTo(APP + "_ACTIVATION");
        assertThat(posting.gross().value()).isEqualByComparingTo("500.00");
        assertThat(posting.gross().code()).isEqualTo("INR");
        assertThat(posting.occurredOn()).isEqualTo(LocalDate.of(2026, 11, 9));
        assertThat(posting.payment()).as("no payment: the fee is already a sale, this must not book a second one").isNull();
    }

    @Test
    void theVerticalCanBeConfigured() {
        franchiseRun();
        properties.setActivationVertical(" MATRIMONY_AGENT ");

        service.post("agent-1", "u1");

        ArgumentCaptor<FranchiseLedgerClient.Posting> sent = ArgumentCaptor.forClass(FranchiseLedgerClient.Posting.class);
        verify(ledger).post(sent.capture());
        assertThat(sent.getValue().vertical()).isEqualTo("MATRIMONY_AGENT");
    }

    @Test
    void aRepeatIsReportedAsAlreadyPostedAndBooksNothingNew() {
        franchiseRun();
        when(ledger.post(any())).thenReturn(new FranchiseLedgerClient.PostingResult(true, 3));

        assertThat(service.post("agent-1", "u1")).isEqualTo(Outcome.ALREADY_POSTED);
    }

    @Test
    void anOrganizationRunCustomerHasNoAgentShare() {
        customer("org-a", null);
        when(operators.resolve("org-a", null)).thenReturn(new MatrimonySaleOperatorResolver.Operator(OperatorType.ORGANIZATION, null));
        fee(DomainEnums.PaymentStatus.SUCCEEDED, "500.00");

        assertThat(service.post("agent-1", "u1")).isEqualTo(Outcome.NOT_APPLICABLE);
        verify(ledger, never()).post(any());
    }

    @Test
    void noPaidOnboardingFeeMeansNothingToShare() {
        franchiseRun();
        fee(DomainEnums.PaymentStatus.PENDING, "500.00");
        assertThat(service.post("agent-1", "u1")).isEqualTo(Outcome.NOT_APPLICABLE);

        fee(DomainEnums.PaymentStatus.SUCCEEDED, "0.00");
        assertThat(service.post("agent-1", "u1")).isEqualTo(Outcome.NOT_APPLICABLE);
        verify(ledger, never()).post(any());
    }

    @Test
    void unknownCustomerOrBlankIdsPostNothing() {
        when(users.findById("ghost")).thenReturn(Optional.empty());
        assertThat(service.post("agent-1", "ghost")).isEqualTo(Outcome.NOT_APPLICABLE);
        assertThat(service.post(" ", "u1")).isEqualTo(Outcome.NOT_APPLICABLE);
        assertThat(service.post("agent-1", null)).isEqualTo(Outcome.NOT_APPLICABLE);

        customer(" ", null);
        assertThat(service.post("agent-1", "u1")).isEqualTo(Outcome.NOT_APPLICABLE);
        verifyNoInteractions(ledger);
    }

    @Test
    void aFranchiseOutageOrMissingPlanPropagatesSoTheReferralStaysReplayable() {
        franchiseRun();
        when(ledger.post(any())).thenThrow(new DownstreamUnavailableException("franchise", DownstreamUnavailableException.Reason.FAILED, null));

        assertThatThrownBy(() -> service.post("agent-1", "u1")).isInstanceOf(DownstreamUnavailableException.class);
    }
}
