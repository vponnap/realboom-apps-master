package com.rider.paymentservice.driver.service;

import java.math.BigDecimal;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.paymentservice.client.RideSplitClient;
import com.rider.paymentservice.client.dto.RideSplitResponse;
import com.rider.paymentservice.config.DriverSplitRetryProperties;
import com.rider.paymentservice.config.MoneyProperties;
import com.rider.paymentservice.driver.dto.DriverEarningsResponse;
import com.rider.paymentservice.driver.model.DriverPayment;
import com.rider.paymentservice.driver.model.DriverSplitStatus;
import com.rider.paymentservice.driver.repository.DriverPaymentRepository;
import com.rider.paymentservice.shared.money.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The driver payment record takes its fee only from the ride's own split; without one it is pending, never a fixed percent. */
class DriverEarningsServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-09T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    private DriverPaymentRepository repository;
    private DriverEarningsService service;
    private RideSplitClient splits;

    @BeforeEach
    void setUp() {
        repository = mock(DriverPaymentRepository.class);
        splits = mock(RideSplitClient.class);
        service = newService(new MoneyProperties());
        when(repository.save(any(DriverPayment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(repository.findByRideId(any())).thenReturn(Optional.empty());
    }

    private DriverEarningsService newService(MoneyProperties money) {
        return new DriverEarningsService(repository, splits, money, new DriverSplitRetryProperties(), CLOCK);
    }

    private static RideSplitResponse split(String rideId, String fare, String fee, String share) {
        return new RideSplitResponse(rideId, Money.of(new BigDecimal(fare), "INR"), Money.of(new BigDecimal(fee), "INR"),
                Money.of(new BigDecimal(share), "INR"), "plan-1", 2);
    }

    @Test
    void theRidesOwnSplitIsRecorded() {
        when(splits.splitOf("ride-4", null)).thenReturn(Optional.of(split("ride-4", "200.00", "30.00", "170.00")));

        DriverPayment result = service.computeEarnings("driver-1", "ride-4", new BigDecimal("200.00"), "INR");

        assertThat(result.getSplitStatus()).isEqualTo(DriverSplitStatus.SPLIT);
        assertThat(result.getPlatformFee()).isEqualByComparingTo("30.00");
        assertThat(result.getNetAmount()).isEqualByComparingTo("170.00");
        assertThat(result.getPlatformFeePercent()).isEqualByComparingTo("15.00");
        assertThat(result.getAmountCurrency()).isEqualTo("INR");
        assertThat(result.getPlatformFeeCurrency()).isEqualTo("INR");
        assertThat(result.getNetAmountCurrency()).isEqualTo("INR");
        assertThat(result.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void everyAmountTakesThePaymentsCurrency_orTheConfiguredOneWhenThePaymentHasNone() {
        when(splits.splitOf(any(), any())).thenReturn(Optional.of(split("r", "100.00", "10.00", "90.00")));

        DriverPayment aed = service.computeEarnings("driver-1", "ride-aed", new BigDecimal("100.00"), "aed");
        assertThat(aed.getAmountCurrency()).isEqualTo("AED");
        assertThat(aed.getPlatformFeeCurrency()).isEqualTo("AED");
        assertThat(aed.getNetAmountCurrency()).isEqualTo("AED");

        MoneyProperties money = new MoneyProperties();
        money.setCurrency("USD");
        DriverPayment fallback = newService(money).computeEarnings("driver-1", "ride-none", new BigDecimal("100.00"), null);
        assertThat(fallback.getAmountCurrency()).isEqualTo("USD");
        assertThat(fallback.getPlatformFeeCurrency()).isEqualTo("USD");
        assertThat(fallback.getNetAmountCurrency()).isEqualTo("USD");
    }

    @Test
    void isIdempotentPerRide_doesNotRecomputeIfAlreadyExists() {
        DriverPayment existing = DriverPayment.builder()
                .id("existing-id").driverId("driver-1").rideId("ride-3").splitStatus(DriverSplitStatus.SPLIT)
                .amount(new BigDecimal("100.0")).platformFee(new BigDecimal("20.0")).netAmount(new BigDecimal("80.0"))
                .build();
        when(repository.findByRideId("ride-3")).thenReturn(Optional.of(existing));

        DriverPayment result = service.computeEarnings("driver-1", "ride-3", new BigDecimal("999.0"), "INR");

        assertThat(result).isSameAs(existing);
        verify(repository, never()).save(any());
    }

    @Test
    void noSplitYetOrRideDownOrA409IsRecordedAsPendingWithNoFeeNeverAFixedPercent() {
        when(splits.splitOf("none", null)).thenReturn(Optional.empty());
        when(splits.splitOf("down", null)).thenThrow(new DownstreamUnavailableException(
                "ride-service", DownstreamUnavailableException.Reason.TIMEOUT, null));
        when(splits.splitOf("undecided", null)).thenThrow(new IllegalStateException("409 Conflict"));

        for (String ride : new String[] {"none", "down", "undecided", null}) {
            DriverPayment result = service.computeEarnings("driver-1", ride, new BigDecimal("100.00"), "INR");
            assertThat(result.getSplitStatus()).as(ride).isEqualTo(DriverSplitStatus.PENDING_SPLIT);
            assertThat(result.getPlatformFee()).as(ride).isNull();
            assertThat(result.getPlatformFeePercent()).as(ride).isNull();
            assertThat(result.getNetAmount()).as(ride).isNull();
            assertThat(result.getPlatformFeeCurrency()).as(ride).isNull();
            assertThat(result.getNetAmountCurrency()).as(ride).isNull();
            assertThat(result.getAmount()).as(ride).isEqualByComparingTo("100.00");
        }
    }

    @Test
    void aSplitForAnotherFareIsAMismatchWithNoFee() {
        when(splits.splitOf("other-fare", null)).thenReturn(Optional.of(split("other-fare", "150.00", "30.00", "120.00")));

        DriverPayment result = service.computeEarnings("driver-1", "other-fare", new BigDecimal("100.00"), "INR");

        assertThat(result.getSplitStatus()).isEqualTo(DriverSplitStatus.SPLIT_MISMATCH);
        assertThat(result.getPlatformFee()).isNull();
        assertThat(result.getNetAmount()).isNull();
    }

    @Test
    void theApiShowsThePendingStatusAndNoInventedAmounts() {
        when(splits.splitOf("none", null)).thenReturn(Optional.empty());
        DriverEarningsResponse response = DriverEarningsResponse.from(
                service.computeEarnings("driver-1", "none", new BigDecimal("100.00"), "INR"));

        assertThat(response.splitStatus()).isEqualTo(DriverSplitStatus.PENDING_SPLIT);
        assertThat(response.platformFee()).isNull();
        assertThat(response.netAmount()).isNull();
        assertThat(DriverEarningsResponse.from(DriverPayment.builder().build()).splitStatus())
                .as("a row written before V25").isEqualTo(DriverSplitStatus.SPLIT);
    }

    private static DriverPayment pending(String rideId, String tenant) {
        return DriverPayment.builder().id("p-" + rideId).driverId("driver-1").rideId(rideId).tenantId(tenant)
                .amount(new BigDecimal("200.00")).amountCurrency("INR").splitStatus(DriverSplitStatus.PENDING_SPLIT)
                .createdAt(NOW.minusHours(1)).build();
    }

    @Test
    void theRetryFillsPendingRecordsFromTheRidesSplitInTheirOwnOrganization() {
        DriverPayment ready = pending("ready", "org-a");
        DriverPayment stillWaiting = pending("waiting", "org-a");
        DriverPayment mismatch = pending("mismatch", "org-b");
        when(repository.findPendingSplit(NOW.minusDays(7), 50)).thenReturn(List.of(ready, stillWaiting, mismatch));
        when(splits.splitOf("ready", "org-a")).thenReturn(Optional.of(split("ready", "200.00", "30.00", "170.00")));
        when(splits.splitOf("waiting", "org-a")).thenThrow(new IllegalStateException("409 Conflict"));
        when(splits.splitOf("mismatch", "org-b")).thenReturn(Optional.of(split("mismatch", "250.00", "25.00", "225.00")));

        assertThat(service.completePendingSplits()).isEqualTo(1);

        assertThat(ready.getSplitStatus()).isEqualTo(DriverSplitStatus.SPLIT);
        assertThat(ready.getPlatformFee()).isEqualByComparingTo("30.00");
        assertThat(ready.getNetAmount()).isEqualByComparingTo("170.00");
        assertThat(stillWaiting.getSplitStatus()).isEqualTo(DriverSplitStatus.PENDING_SPLIT);
        assertThat(stillWaiting.getPlatformFee()).isNull();
        assertThat(mismatch.getSplitStatus()).isEqualTo(DriverSplitStatus.SPLIT_MISMATCH);
        verify(repository).save(ready);
        verify(repository).save(mismatch);
        verify(repository, never()).save(stillWaiting);
    }

    @Test
    void theRetryStopsWhenRideIsDown() {
        DriverPayment first = pending("first", "org-a");
        DriverPayment second = pending("second", "org-a");
        when(repository.findPendingSplit(any(), anyInt())).thenReturn(List.of(first, second));
        when(splits.splitOf("first", "org-a")).thenThrow(new DownstreamUnavailableException(
                "ride-service", DownstreamUnavailableException.Reason.TIMEOUT, null));

        assertThat(service.completePendingSplits()).isZero();

        verify(splits, never()).splitOf("second", "org-a");
        verify(repository, never()).save(any());
        assertThat(first.getPlatformFee()).isNull();
    }
}
