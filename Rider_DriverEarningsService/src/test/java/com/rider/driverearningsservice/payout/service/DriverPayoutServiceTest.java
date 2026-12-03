package com.rider.driverearningsservice.payout.service;


import com.rider.driverearningsservice.shared.money.Money;
import com.rider.driverearningsservice.earnings.service.EarningsCalculator;
import com.rider.driverearningsservice.payout.dto.DriverPayoutRequest;
import com.rider.driverearningsservice.payout.entity.DriverPayoutEntity;
import com.rider.driverearningsservice.payout.repository.DriverPayoutRepository;
import com.rider.driverearningsservice.shared.exception.DriverEarningsServiceException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DriverPayoutServiceTest {

    private final DriverPayoutRepository payoutRepository = mock(DriverPayoutRepository.class);
    private final EarningsCalculator earningsCalculator = mock(EarningsCalculator.class);
    private final DriverPayoutService payoutService = new DriverPayoutService(payoutRepository, earningsCalculator);

    private DriverPayoutRequest validRequest(String amount) {
        return new DriverPayoutRequest(Money.of(new BigDecimal(amount), "INR"), "Jane Driver", "1234567890", "IFSC0001", "Test Bank");
    }

    @Test
    void rejectsWhenAPendingPayoutAlreadyExists() {
        when(payoutRepository.existsByDriverIdAndStatus("driver-1", "PENDING")).thenReturn(true);

        assertThatThrownBy(() -> payoutService.requestPayout("driver-1", validRequest("200.00"), "Bearer token"))
                .isInstanceOf(DriverEarningsServiceException.class);
    }

    @Test
    void rejectsWhenRequestedAmountExceedsAvailable() {
        when(payoutRepository.existsByDriverIdAndStatus("driver-1", "PENDING")).thenReturn(false);
        when(earningsCalculator.availableForPayout("driver-1", "Bearer token")).thenReturn(new BigDecimal("100.00"));

        assertThatThrownBy(() -> payoutService.requestPayout("driver-1", validRequest("500.00"), "Bearer token"))
                .isInstanceOf(DriverEarningsServiceException.class);
    }

    @Test
    void createsPendingPayoutWhenWithinAvailableAmount() {
        when(payoutRepository.existsByDriverIdAndStatus("driver-1", "PENDING")).thenReturn(false);
        when(earningsCalculator.availableForPayout("driver-1", "Bearer token")).thenReturn(new BigDecimal("1000.00"));
        when(payoutRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var response = payoutService.requestPayout("driver-1", validRequest("500.00"), "Bearer token");

        assertThat(response.status()).isEqualTo("PENDING");
        assertThat(response.requestedAmount()).isEqualTo(Money.of(new BigDecimal("500.00"), "INR"));
        assertThat(response.accountNumber()).isEqualTo("****7890");
    }

    @Test
    void storesTheRequestedAmountWithTheDefaultCurrency() {
        when(earningsCalculator.availableForPayout("driver-1", "Bearer token")).thenReturn(new BigDecimal("1000.00"));
        when(payoutRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        payoutService.requestPayout("driver-1", validRequest("250.5"), "Bearer token");

        org.mockito.ArgumentCaptor<DriverPayoutEntity> saved = org.mockito.ArgumentCaptor.forClass(DriverPayoutEntity.class);
        org.mockito.Mockito.verify(payoutRepository).save(saved.capture());
        assertThat(saved.getValue().getRequestedAmount()).isEqualByComparingTo("250.50");
        assertThat(saved.getValue().getRequestedAmountCurrency()).isEqualTo("INR");
    }

    @Test
    void storesTheRequestedAmountWithTheConfiguredCurrency() {
        com.rider.driverearningsservice.earnings.service.DriverEarningsProperties aed =
                new com.rider.driverearningsservice.earnings.service.DriverEarningsProperties();
        aed.setCurrency("AED");
        DriverPayoutService service = new DriverPayoutService(payoutRepository, earningsCalculator, null, aed);
        when(earningsCalculator.availableForPayout("driver-1", "Bearer token")).thenReturn(new BigDecimal("1000.00"));
        when(payoutRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.requestPayout("driver-1", new DriverPayoutRequest(Money.of(new BigDecimal("300.00"), "AED"), "Jane Driver", "1234567890",
                "IFSC0001", "Test Bank"), "Bearer token");

        org.mockito.ArgumentCaptor<DriverPayoutEntity> saved = org.mockito.ArgumentCaptor.forClass(DriverPayoutEntity.class);
        org.mockito.Mockito.verify(payoutRepository).save(saved.capture());
        assertThat(saved.getValue().getRequestedAmountCurrency()).isEqualTo("AED");
    }

    @Test
    void aPayoutInAnotherCurrencyThanTheDeploymentsIsRefusedBeforeAnythingIsBooked() {
        DriverPayoutRequest usd = new DriverPayoutRequest(Money.of(new BigDecimal("300.00"), "USD"), "Jane Driver", "1234567890",
                "IFSC0001", "Test Bank");

        assertThatThrownBy(() -> payoutService.requestPayout("driver-1", usd, "Bearer token"))
                .isInstanceOf(DriverEarningsServiceException.class)
                .hasMessageContaining("INR");
        org.mockito.Mockito.verify(payoutRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void payoutHistoryIsCappedAndMostRecentFirstPerRepository() {
        DriverPayoutEntity payout = DriverPayoutEntity.builder()
                .id("p1").driverId("driver-1").requestedAmount(new BigDecimal("100.00")).status("COMPLETED")
                .requestedAt(LocalDateTime.now()).build();
        when(payoutRepository.findTop50ByDriverIdOrderByRequestedAtDesc("driver-1")).thenReturn(List.of(payout));

        var history = payoutService.getPayoutHistory("driver-1");

        assertThat(history).hasSize(1);
        assertThat(history.get(0).id()).isEqualTo("p1");
    }

    private final com.rider.driverearningsservice.client.WalletEarningsClient wallet =
            mock(com.rider.driverearningsservice.client.WalletEarningsClient.class);
    private final DriverPayoutService walletPayouts = new DriverPayoutService(payoutRepository, earningsCalculator, wallet,
            new com.rider.driverearningsservice.earnings.service.DriverEarningsProperties());

    @Test
    void withWalletPayoutsTheAmountIsBookedInTheWalletBeforeTheRequestIsStored() {
        when(earningsCalculator.walletPayouts()).thenReturn(true);
        when(earningsCalculator.availableForPayout("driver-1", "Bearer token")).thenReturn(new BigDecimal("500.00"));
        when(payoutRepository.save(any(DriverPayoutEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = walletPayouts.requestPayout("driver-1", validRequest("200.00"), "Bearer token");

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(wallet, payoutRepository);
        order.verify(wallet).bookPayout(org.mockito.ArgumentMatchers.eq("driver-1"), org.mockito.ArgumentMatchers.eq("BESTRIDE_RIDER_APP"),
                org.mockito.ArgumentMatchers.eq(response.id()), org.mockito.ArgumentMatchers.eq(Money.of(new BigDecimal("200"), "INR")));
        order.verify(payoutRepository).save(any(DriverPayoutEntity.class));
        org.mockito.Mockito.verify(wallet, org.mockito.Mockito.never()).returnPayout(any(), any(), any(), any());
    }

    @Test
    void withWalletPayoutsAFailedStoreGivesTheAmountBack() {
        when(earningsCalculator.walletPayouts()).thenReturn(true);
        when(earningsCalculator.availableForPayout(any(), any())).thenReturn(new BigDecimal("500.00"));
        when(payoutRepository.save(any(DriverPayoutEntity.class))).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> walletPayouts.requestPayout("driver-1", validRequest("200.00"), "Bearer token"))
                .isInstanceOf(IllegalStateException.class);

        org.mockito.Mockito.verify(wallet).returnPayout(org.mockito.ArgumentMatchers.eq("driver-1"), any(), any(), any());
    }

    @Test
    void withoutWalletPayoutsTheWalletIsNotTouched() {
        when(earningsCalculator.availableForPayout(any(), any())).thenReturn(new BigDecimal("500.00"));
        when(payoutRepository.save(any(DriverPayoutEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        walletPayouts.requestPayout("driver-1", validRequest("200.00"), "Bearer token");

        org.mockito.Mockito.verifyNoInteractions(wallet);
    }
}
