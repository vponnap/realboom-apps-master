package com.rider.driverearningsservice.payout.service;


import com.rider.driverearningsservice.shared.money.Money;
import com.rider.driverearningsservice.client.WalletEarningsClient;
import com.rider.driverearningsservice.earnings.service.DriverEarningsProperties;
import com.rider.driverearningsservice.earnings.service.EarningsCalculator;
import com.rider.driverearningsservice.payout.entity.DriverPayoutEntity;
import com.rider.driverearningsservice.payout.repository.DriverPayoutRepository;
import com.rider.driverearningsservice.shared.exception.ConflictException;
import com.rider.driverearningsservice.shared.exception.DriverEarningsServiceException;
import com.rider.driverearningsservice.shared.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Staff mark a payout sent or rejected once; a rejection gives the amount back to Wallet, and retrying it only retries that. */
class DriverPayoutAdminServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-08T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    private DriverPayoutRepository payouts;
    private EarningsCalculator calculator;
    private WalletEarningsClient wallet;
    private DriverPayoutAdminService service;

    @BeforeEach
    void setUp() {
        payouts = mock(DriverPayoutRepository.class);
        calculator = mock(EarningsCalculator.class);
        wallet = mock(WalletEarningsClient.class);
        service = new DriverPayoutAdminService(payouts, calculator, wallet, new DriverEarningsProperties(), CLOCK);
    }

    private static DriverPayoutEntity payout(String status) {
        return DriverPayoutEntity.builder().id("po-1").driverId("drv-1").tenantId("org-a").status(status)
                .requestedAmount(new BigDecimal("250.00")).requestedAt(NOW.minusDays(1)).build();
    }

    @Test
    void listsNewestFirstWithACappedPageAndAnUpperCaseStatus() {
        when(payouts.findForStaff(any(), anyInt(), anyInt())).thenReturn(new PageImpl<>(List.of(payout("PENDING")), PageRequest.of(0, 100), 1));

        assertThat(service.list(" pending ", -2, 1000).getContent()).hasSize(1);

        verify(payouts).findForStaff("PENDING", 0, 100);
        service.list(null, 0, 0);
        verify(payouts).findForStaff(null, 0, 1);
    }

    @Test
    void aPayoutSentToTheBankNeedsItsReferenceAndIsMarkedOnce() {
        when(payouts.findById("po-1")).thenReturn(Optional.of(payout("PENDING")));
        when(payouts.process("po-1", "PENDING", "COMPLETED", "UTR123", "paid", NOW)).thenReturn(1);

        assertThatThrownBy(() -> service.process("po-1", "COMPLETED", " ", null)).isInstanceOf(DriverEarningsServiceException.class);
        service.process("po-1", "completed", "UTR123", "paid");

        verify(payouts).process("po-1", "PENDING", "COMPLETED", "UTR123", "paid", NOW);
        verifyNoInteractions(wallet);
    }

    @Test
    void anAlreadyProcessedPayoutIsAConflictAndOnlyCompletedOrRejectedAreAllowed() {
        when(payouts.findById("po-1")).thenReturn(Optional.of(payout("COMPLETED")));
        when(payouts.process(any(), any(), any(), any(), any(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.process("po-1", "REJECTED", null, "late")).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.process("po-1", "PENDING", null, null)).isInstanceOf(DriverEarningsServiceException.class);
        verifyNoInteractions(wallet);
    }

    @Test
    void aRejectionGivesTheAmountBackToWalletAndRejectingAgainOnlyRetriesThat() {
        when(calculator.walletPayouts()).thenReturn(true);
        when(payouts.findById("po-1")).thenReturn(Optional.of(payout("PENDING")));
        when(payouts.process("po-1", "PENDING", "REJECTED", null, "wrong account", NOW)).thenReturn(1);

        service.process("po-1", "REJECTED", null, "wrong account");
        verify(wallet).returnPayout("drv-1", "BESTRIDE_RIDER_APP", "po-1", Money.of(new BigDecimal("250.00"), "INR"));

        // the give-back failed the first time: rejecting the rejected payout retries it without touching the status
        when(payouts.findById("po-1")).thenReturn(Optional.of(payout("REJECTED")));
        service.process("po-1", "REJECTED", null, "retry");
        verify(payouts, never()).process(eq("po-1"), eq("REJECTED"), any(), any(), any(), any());
        verify(wallet, org.mockito.Mockito.times(2)).returnPayout("drv-1", "BESTRIDE_RIDER_APP", "po-1", Money.of(new BigDecimal("250.00"), "INR"));
    }

    @Test
    void anotherOrganizationsPayoutIsNotFound() {
        when(payouts.findById("po-x")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.process("po-x", "REJECTED", null, null)).isInstanceOf(NotFoundException.class);
    }
}
