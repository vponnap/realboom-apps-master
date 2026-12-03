package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.exception.InvalidCustomerActivationException;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfflinePaymentServiceTest {

    @Mock
    private PaymentTransactionRepository repository;

    private OfflinePaymentService service;

    @BeforeEach
    void setUp() {
        service = new OfflinePaymentService(repository);
    }

    private PaymentTransaction collected() {
        return PaymentTransaction.builder().id("t-1").profileId("p-1").amount(new BigDecimal("500"))
                .currency("INR").type(DomainEnums.PaymentTransactionType.ONBOARDING_FEE)
                .gatewayType(DomainEnums.PaymentGatewayType.OFFLINE).status(DomainEnums.PaymentStatus.PENDING)
                .gatewayReference("CASH - r1 - collected by agent a-1").build();
    }

    @Test
    void collectedFeeIsRecordedAsAPendingOfflinePayment() {
        when(repository.save(any(PaymentTransaction.class))).thenAnswer(i -> i.getArgument(0));

        PaymentTransaction saved = service.recordCollected("p-1", "agent-1", new BigDecimal("500"), "INR",
                DomainEnums.OfflinePaymentMode.CASH, "receipt 42");

        assertThat(saved.getStatus()).isEqualTo(DomainEnums.PaymentStatus.PENDING);
        assertThat(saved.getGatewayType()).isEqualTo(DomainEnums.PaymentGatewayType.OFFLINE);
        assertThat(saved.getType()).isEqualTo(DomainEnums.PaymentTransactionType.ONBOARDING_FEE);
        assertThat(saved.getGatewayReference()).contains("CASH").contains("receipt 42").contains("agent-1");
    }

    @Test
    void zeroFeeOrMissingModeCannotBeRecorded() {
        assertThatThrownBy(() -> service.recordCollected("p-1", "a", BigDecimal.ZERO, "INR", DomainEnums.OfflinePaymentMode.CASH, null))
                .isInstanceOf(InvalidCustomerActivationException.class);
        assertThatThrownBy(() -> service.recordCollected("p-1", "a", BigDecimal.TEN, "INR", null, null))
                .isInstanceOf(InvalidCustomerActivationException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void activationSettlesTheAgentsPendingRecordInsteadOfCreatingASecond() {
        PaymentTransaction pending = collected();
        when(repository.findByProfileIdOrderByCreatedAtDesc("p-1")).thenReturn(List.of(pending));
        when(repository.save(any(PaymentTransaction.class))).thenAnswer(i -> i.getArgument(0));

        Optional<PaymentTransaction> settled = service.settle("p-1", new BigDecimal("450"), new BigDecimal("500"), "INR", "UPI-9");

        assertThat(settled).isPresent();
        assertThat(settled.get().getId()).isEqualTo("t-1");
        assertThat(settled.get().getStatus()).isEqualTo(DomainEnums.PaymentStatus.SUCCEEDED);
        assertThat(settled.get().getAmount()).isEqualByComparingTo("450");
        assertThat(settled.get().getGatewayReference()).contains("settled by ops: UPI-9");
    }

    @Test
    void directPaymentToTheTeamIsRecordedAsSettledAtTheConfiguredFee() {
        when(repository.findByProfileIdOrderByCreatedAtDesc("p-1")).thenReturn(List.of());
        when(repository.save(any(PaymentTransaction.class))).thenAnswer(i -> i.getArgument(0));

        Optional<PaymentTransaction> settled = service.settle("p-1", null, new BigDecimal("500"), "INR", "CASH-2");

        ArgumentCaptor<PaymentTransaction> captor = ArgumentCaptor.forClass(PaymentTransaction.class);
        verify(repository).save(captor.capture());
        assertThat(settled).isPresent();
        assertThat(captor.getValue().getStatus()).isEqualTo(DomainEnums.PaymentStatus.SUCCEEDED);
        assertThat(captor.getValue().getAmount()).isEqualByComparingTo("500");
    }

    @Test
    void nothingIsRecordedForAFreeOnboardingOrACustomerWithoutAProfile() {
        when(repository.findByProfileIdOrderByCreatedAtDesc("p-1")).thenReturn(List.of());

        assertThat(service.settle("p-1", null, BigDecimal.ZERO, "INR", "x")).isEmpty();
        assertThat(service.settle(null, new BigDecimal("500"), new BigDecimal("500"), "INR", "x")).isEmpty();
        verify(repository, never()).save(any());
    }
}
