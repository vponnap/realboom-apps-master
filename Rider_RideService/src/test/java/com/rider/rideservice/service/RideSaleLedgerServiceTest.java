package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.SaleLedgerClient;
import com.rider.rideservice.client.dto.SaleLedgerDtos.PostingRequest;
import com.rider.rideservice.config.RideWalletProperties;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.repository.RideRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Each finished ride's sale is booked to the commission ledger once, company-run or franchise; failures back off. */
class RideSaleLedgerServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-08T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    private RideRequestRepository rides;
    private SaleLedgerClient ledger;
    private RideSaleLedgerProperties properties;
    private RideSaleLedgerService service;

    @BeforeEach
    void setUp() {
        rides = mock(RideRequestRepository.class);
        ledger = mock(SaleLedgerClient.class);
        properties = new RideSaleLedgerProperties();
        properties.setEnabled(true);
        service = new RideSaleLedgerService(rides, ledger, properties, new RideWalletProperties(), CLOCK);
    }

    private static RideRequestEntity ride(String id, String operatorType, String operatorId) {
        return RideRequestEntity.builder().id(id).tenantId("org-a").driverId("drv-1").cityCode("HYD")
                .operatorType(operatorType).operatorId(operatorId).createdAt(LocalDateTime.of(2026, 11, 7, 21, 15))
                .platformFee(new BigDecimal("15.00")).driverShare(new BigDecimal("85.00")).build();
    }

    @Test
    void offByDefaultNothingIsRead() {
        properties.setEnabled(false);

        assertThat(service.postDueSales()).isZero();
        verifyNoInteractions(rides, ledger);
    }

    @Test
    void aCompanyRunRideIsBookedWithNoFranchiseItsDriverAndItsOwnDay() {
        when(rides.findSalesDueForLedger(NOW.minusDays(7), NOW, 50)).thenReturn(List.of(ride("r1", "ORGANIZATION", "org-a")));
        when(ledger.post(any())).thenReturn(SaleLedgerClient.Outcome.BOOKED);

        assertThat(service.postDueSales()).isEqualTo(1);

        ArgumentCaptor<PostingRequest> sent = ArgumentCaptor.forClass(PostingRequest.class);
        verify(ledger).post(sent.capture());
        assertThat(sent.getValue()).isEqualTo(new PostingRequest("org-a", null, "ride-completed:r1", "RIDE_COMPLETED",
                "BESTRIDE_RIDER_APP", new Money("INR", new BigDecimal("100.00")), "2026-11-07", "drv-1", "HYD", null, null));
        verify(rides).markSalePosted("r1", NOW);
    }

    @Test
    void theRiderIsSentAsTheCustomerSoTheFranchiseServiceCanFindTheirAgent() {
        RideRequestEntity ride = ride("r5", "FRANCHISE", "f-9");
        ride.setCustomerId("rider-7");
        when(rides.findSalesDueForLedger(any(), any(), anyInt())).thenReturn(List.of(ride));
        when(ledger.post(any())).thenReturn(SaleLedgerClient.Outcome.BOOKED);

        service.postDueSales();

        ArgumentCaptor<PostingRequest> sent = ArgumentCaptor.forClass(PostingRequest.class);
        verify(ledger).post(sent.capture());
        assertThat(sent.getValue().customerUserId()).isEqualTo("rider-7");
    }

    @Test
    void aFranchiseRideNamesItsFranchise() {
        when(rides.findSalesDueForLedger(any(), any(), anyInt())).thenReturn(List.of(ride("r2", "FRANCHISE", "f-9")));
        when(ledger.post(any())).thenReturn(SaleLedgerClient.Outcome.BOOKED);

        service.postDueSales();

        ArgumentCaptor<PostingRequest> sent = ArgumentCaptor.forClass(PostingRequest.class);
        verify(ledger).post(sent.capture());
        assertThat(sent.getValue().franchiseId()).isEqualTo("f-9");
    }

    @Test
    void theSaleIsBookedInTheCurrencyTheRideIsRecordedIn() {
        RideRequestEntity ride = ride("r4", "ORGANIZATION", "org-a");
        ride.setDriverShareCurrency("AED");
        when(rides.findSalesDueForLedger(any(), any(), anyInt())).thenReturn(List.of(ride));
        when(ledger.post(any())).thenReturn(SaleLedgerClient.Outcome.BOOKED);

        service.postDueSales();

        ArgumentCaptor<PostingRequest> sent = ArgumentCaptor.forClass(PostingRequest.class);
        verify(ledger).post(sent.capture());
        assertThat(sent.getValue().gross().code()).isEqualTo("AED");
        assertThat(sent.getValue().gross().value()).isEqualByComparingTo("100");
    }

    @Test
    void aRefusedSaleBacksOffAndIsNotMarkedBooked() {
        RideRequestEntity ride = ride("r3", "ORGANIZATION", "org-a");
        ride.setSalePostAttempts(2);
        when(rides.findSalesDueForLedger(any(), any(), anyInt())).thenReturn(List.of(ride));
        when(ledger.post(any())).thenReturn(SaleLedgerClient.Outcome.REFUSED);

        assertThat(service.postDueSales()).isZero();

        // 5 minutes doubled for each of the 2 earlier failures
        verify(rides).deferSalePost("r3", NOW.plusMinutes(20));
        verify(rides, never()).markSalePosted(anyString(), any());
    }

    @Test
    void anOutageEndsTheRunAndTheRestWait() {
        RideRequestEntity first = ride("r4", "ORGANIZATION", "org-a");
        RideRequestEntity second = ride("r5", "ORGANIZATION", "org-a");
        when(rides.findSalesDueForLedger(any(), any(), anyInt())).thenReturn(List.of(first, second));
        when(ledger.post(any())).thenThrow(new DownstreamUnavailableException("franchise-service",
                DownstreamUnavailableException.Reason.TIMEOUT, null));

        assertThat(service.postDueSales()).isZero();

        verify(ledger).post(any());
        verify(rides).deferSalePost(eq("r4"), any());
        verify(rides, never()).deferSalePost(eq("r5"), any());
    }

    private RideRequestEntity paid(String id, String method, com.rider.rideservice.model.RideStatus status) {
        RideRequestEntity ride = ride(id, "ORGANIZATION", "org-a");
        ride.setPaymentMethod(method);
        ride.setStatus(status);
        ride.setCustomerId("rider-1");
        return ride;
    }

    @Test
    void withTheSaleJournalEachRideSaysHowItWasPaidAndIsBookedOnlyOncePaid() {
        properties.setSalesJournal(true);
        RideRequestEntity cash = paid("c1", "Cash", com.rider.rideservice.model.RideStatus.CLOSED);
        RideRequestEntity card = paid("g1", "UPI", com.rider.rideservice.model.RideStatus.PAYMENT_COMPLETED);
        RideRequestEntity unpaid = paid("g2", "UPI", com.rider.rideservice.model.RideStatus.PAYMENT_PENDING);
        RideRequestEntity walletRide = paid("w1", "Wallet", com.rider.rideservice.model.RideStatus.CLOSED);
        when(rides.findSalesDueForLedger(any(), any(), anyInt())).thenReturn(List.of(cash, card, unpaid, walletRide));
        when(ledger.post(any())).thenReturn(SaleLedgerClient.Outcome.BOOKED);

        assertThat(service.postDueSales()).isEqualTo(2);

        ArgumentCaptor<PostingRequest> sent = ArgumentCaptor.forClass(PostingRequest.class);
        verify(ledger, org.mockito.Mockito.times(2)).post(sent.capture());
        assertThat(sent.getAllValues()).extracting(r -> r.payment().source()).containsExactly("CASH", "GATEWAY");
        verify(rides).deferSalePost(eq("g2"), any());
        verify(rides).deferSalePost(eq("w1"), any());
    }

    @Test
    void aDirectCollectionIsACashSaleWithItsChannel() {
        RideRequestEntity upi = paid("u1", "UPI", com.rider.rideservice.model.RideStatus.CLOSED);
        upi.setCollectionChannel("UPI");
        RideRequestEntity cashByUpi = paid("u2", "Cash", com.rider.rideservice.model.RideStatus.CLOSED);
        cashByUpi.setCollectionChannel("UPI");
        RideRequestEntity oldCash = paid("c9", "cash", com.rider.rideservice.model.RideStatus.CLOSED);
        RideRequestEntity gatewayUpi = paid("g9", "UPI", com.rider.rideservice.model.RideStatus.CLOSED);
        RideRequestEntity unknownChannel = paid("x9", "Card", com.rider.rideservice.model.RideStatus.CLOSED);
        unknownChannel.setCollectionChannel("CHEQUE");

        assertThat(RideSaleLedgerService.paymentOf(upi))
                .isEqualTo(new com.rider.rideservice.client.dto.SaleLedgerDtos.Payment("CASH", null, "UPI"));
        assertThat(RideSaleLedgerService.paymentOf(cashByUpi).channel()).isEqualTo("UPI");
        assertThat(RideSaleLedgerService.paymentOf(oldCash))
                .isEqualTo(new com.rider.rideservice.client.dto.SaleLedgerDtos.Payment("CASH", null, "CASH"));
        // UPI before direct collection meant the gateway: a UPI ride with no confirmed channel was paid online
        assertThat(RideSaleLedgerService.paymentOf(gatewayUpi))
                .isEqualTo(new com.rider.rideservice.client.dto.SaleLedgerDtos.Payment("GATEWAY", null));
        assertThat(RideSaleLedgerService.paymentOf(unknownChannel).source()).isEqualTo("GATEWAY");
    }

    @Test
    void theChannelGoesOnTheSalePosting() {
        properties.setSalesJournal(true);
        RideRequestEntity upi = paid("u3", "UPI", com.rider.rideservice.model.RideStatus.CLOSED);
        upi.setCollectionChannel("UPI");

        assertThat(service.postingOf(upi).payment().channel()).isEqualTo("UPI");
    }

    @Test
    void aWalletRideIsPaidFromTheRidersWalletAndMarkedBooked() {
        properties.setSalesJournal(true);
        RideRequestEntity ride = paid("w2", "wallet", com.rider.rideservice.model.RideStatus.PAYMENT_PENDING);
        when(ledger.post(any())).thenReturn(SaleLedgerClient.Outcome.BOOKED);

        assertThat(service.settlesWalletRides(ride)).isTrue();
        assertThat(service.payWalletRide(ride)).isEqualTo(SaleLedgerClient.Outcome.BOOKED);

        ArgumentCaptor<PostingRequest> sent = ArgumentCaptor.forClass(PostingRequest.class);
        verify(ledger).post(sent.capture());
        assertThat(sent.getValue().payment()).isEqualTo(new com.rider.rideservice.client.dto.SaleLedgerDtos.Payment("WALLET", "rider-1"));
        verify(rides).markSalePosted("w2", NOW);
        properties.setSalesJournal(false);
        assertThat(service.settlesWalletRides(ride)).isFalse();
    }

    @Test
    void aWalletRideTheJournalDidNotBookIsNotMarkedBooked() {
        properties.setSalesJournal(true);
        RideRequestEntity ride = paid("w3", "wallet", com.rider.rideservice.model.RideStatus.PAYMENT_PENDING);
        when(ledger.post(any())).thenReturn(SaleLedgerClient.Outcome.NOT_BOOKED);

        assertThat(service.payWalletRide(ride)).isEqualTo(SaleLedgerClient.Outcome.NOT_BOOKED);
        verify(rides, never()).markSalePosted(anyString(), any());
    }

    @Test
    void aPaidRideTheJournalDidNotBookBacksOffAndIsNotMarkedBooked() {
        properties.setSalesJournal(true);
        RideRequestEntity cash = paid("c2", "Cash", com.rider.rideservice.model.RideStatus.CLOSED);
        cash.setSalePostAttempts(1);
        when(rides.findSalesDueForLedger(any(), any(), anyInt())).thenReturn(List.of(cash));
        when(ledger.post(any())).thenReturn(SaleLedgerClient.Outcome.NOT_BOOKED);

        assertThat(service.postDueSales()).isZero();

        verify(rides).deferSalePost("c2", NOW.plusMinutes(10));
        verify(rides, never()).markSalePosted(anyString(), any());
    }

    @Test
    void theNotBookedWarningIsLoggedOncePerRide() {
        ch.qos.logback.classic.Logger logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(RideSaleLedgerService.class);
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> appender = new ch.qos.logback.core.read.ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            RideSaleLedgerService.warnNotBookedOnce("r1", null);
            RideSaleLedgerService.warnNotBookedOnce("r1", 1);
            RideSaleLedgerService.warnNotBookedOnce("r1", 5);
            RideSaleLedgerService.warnNotBookedOnce("r2", 0);
        } finally {
            logger.detachAppender(appender);
        }
        assertThat(appender.list).filteredOn(e -> e.getLevel() == ch.qos.logback.classic.Level.WARN)
                .extracting(ch.qos.logback.classic.spi.ILoggingEvent::getFormattedMessage)
                .hasSize(2).anyMatch(m -> m.contains("r1")).anyMatch(m -> m.contains("r2"));
    }
}
