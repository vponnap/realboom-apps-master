package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.client.dto.PricingQuoteVerifyRequest;
import com.rider.rideservice.client.dto.PricingQuoteVerifyResponse;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.dto.CreateRideRequest;
import com.rider.rideservice.dto.PaymentResultRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.entity.TripHistoryEntity;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.model.PaymentStatus;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.shared.exception.NotFoundException;
import com.rider.rideservice.shared.exception.RideConflictException;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.websocket.RideEventPublisher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Ride creation, history, assignment, completion, payment result, stale-search expiry and quote verification. */
class RideServiceFlowTest {

    private static final String RIDE_ID = "ride-1";

    private RideRequestRepository repo;
    private TripHistoryRepository tripHistory;
    private RideLifecycleLogger logger;
    private RideEventPublisher publisher;
    private EventBusPublisher bus;
    private NmsServiceClient nms;
    private PricingServiceClient pricing;
    private RideService service;

    @BeforeEach
    void setUp() {
        repo = mock(RideRequestRepository.class);
        tripHistory = mock(TripHistoryRepository.class);
        logger = mock(RideLifecycleLogger.class);
        publisher = mock(RideEventPublisher.class);
        bus = mock(EventBusPublisher.class);
        nms = mock(NmsServiceClient.class);
        pricing = mock(PricingServiceClient.class);
        RideLockService lock = mock(RideLockService.class);
        when(lock.withLock(anyString(), any()))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
        when(repo.save(any(RideRequestEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new RideService(repo, tripHistory, new RideStateMachine(), logger, lock, publisher, pricing,
                mock(DispatchServiceClient.class), mock(LocationServiceClient.class), nms,
                new RideSettings(new RideServiceProperties(null, null, null, null, null)), bus);
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    private RideRequestEntity ride(RideStatus status) {
        RideRequestEntity r = RideRequestEntity.builder().id(RIDE_ID).customerId("cust-1").driverId("drv-1")
                .status(status).pickupLat(1.0).pickupLng(2.0).vehicleType("CAB_ECONOMY").build();
        when(repo.findById(RIDE_ID)).thenReturn(Optional.of(r));
        return r;
    }

    private CreateRideRequest createRequest(String vehicle, String payment, List<String> prefs) {
        return new CreateRideRequest("cust-1", 12.9, 77.6, "A", 13.0, 77.7, "B", vehicle, "PROMO", payment, "n", prefs);
    }

    @Test
    void createRide_persistsSearchingRide_stampsTenantAndPublishesSearchEvent() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("cust-1", "CUSTOMER", "org-a"), null, List.of()));

        RideRequestEntity saved = service.createRideWithFare(createRequest("auto", null, null), new BigDecimal("120.456"), 4.2);

        assertThat(saved.getStatus()).isEqualTo(RideStatus.SEARCHING);
        assertThat(saved.getTenantId()).isEqualTo("org-a");
        assertThat(saved.getPaymentMethod()).isEqualTo("Cash");
        assertThat(saved.getRidePreferences()).isEmpty();
        assertThat(saved.getEstimatedFare()).isEqualByComparingTo("120.46");
        assertThat(saved.getDistanceKm()).isEqualTo(4.2);
        verify(logger).log(eq(saved.getId()), eq("ride_created"), eq(null), eq(RideStatus.CREATED), eq("cust-1"), eq("USER"), eq(null));
        verify(logger).log(eq(saved.getId()), eq("search_started"), eq(RideStatus.CREATED), eq(RideStatus.SEARCHING),
                eq("SYSTEM"), eq("SYSTEM"), eq(null));
        verify(bus).publish(anyString(), any());
    }

    @Test
    void createRide_storesTheOperatorChosenAtBooking_orNoneWhenNotDecided() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("cust-1", "CUSTOMER", "org-a"), null, List.of()));

        RideRequestEntity franchised = service.createRideWithFare(createRequest("auto", null, null),
                new BigDecimal("100"), 4.2, "VJW", com.rider.rideservice.operator.SaleOperator.franchise("f-1"));
        assertThat(franchised.getOperatorType()).isEqualTo("FRANCHISE");
        assertThat(franchised.getOperatorId()).isEqualTo("f-1");

        RideRequestEntity direct = service.createRideWithFare(createRequest("auto", null, null),
                new BigDecimal("100"), 4.2, "HYD", com.rider.rideservice.operator.SaleOperator.organization("org-a"));
        assertThat(direct.getOperatorType()).isEqualTo("ORGANIZATION");
        assertThat(direct.getOperatorId()).isEqualTo("org-a");

        RideRequestEntity undecided = service.createRideWithFare(createRequest("auto", null, null), new BigDecimal("100"), 4.2, "HYD");
        assertThat(undecided.getOperatorType()).isNull();
        assertThat(undecided.getOperatorId()).isNull();
    }

    @Test
    void createRide_storesThePickupCity_andSendsItToDispatchAsTheLastEventField() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("cust-1", "CUSTOMER", "org-a"), null, List.of()));

        RideRequestEntity saved = service.createRideWithFare(createRequest("auto", null, null),
                new BigDecimal("100"), 4.2, "HYD");

        assertThat(saved.getCityCode()).isEqualTo("HYD");
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(bus).publish(eq(com.rider.rideservice.events.RideEventConstants.TOPIC_RIDE_CREATED), event.capture());
        com.rider.rideservice.events.RideCreatedEvent created = (com.rider.rideservice.events.RideCreatedEvent) event.getValue();
        assertThat(created.cityCode()).isEqualTo("HYD");
        assertThat(created.tenantId()).isEqualTo("org-a");
        assertThat(created.rideId()).isEqualTo(saved.getId());
    }

    @Test
    void createRide_withoutACity_sendsANullCity() {
        RideRequestEntity saved = service.createRideWithFare(createRequest("auto", null, null), null, null);

        assertThat(saved.getCityCode()).isNull();
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(bus).publish(anyString(), event.capture());
        assertThat(((com.rider.rideservice.events.RideCreatedEvent) event.getValue()).cityCode()).isNull();
    }

    @Test
    void createRide_keepsSuppliedPaymentMethodAndPreferences_withoutTenantWhenAnonymous() {
        RideRequestEntity saved = service.createRideWithFare(createRequest("auto", "Card", List.of("quiet")), null);
        assertThat(saved.getPaymentMethod()).isEqualTo("Card");
        assertThat(saved.getRidePreferences()).containsExactly("quiet");
        assertThat(saved.getTenantId()).isNull();
    }

    @Test
    void createRide_refusedWhileCustomerHasActiveRide() {
        when(repo.existsByCustomerIdAndStatusIn(eq("cust-1"), anyList())).thenReturn(true);
        assertThatThrownBy(() -> service.createRideWithFare(createRequest("auto", null, null), BigDecimal.TEN))
                .isInstanceOf(RideConflictException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void requireNoActiveRide_ignoresNullCustomer() {
        service.requireNoActiveRide(null);
        verify(repo, never()).existsByCustomerIdAndStatusIn(any(), anyList());
    }

    @Test
    void getRide_unknownThrowsNotFound() {
        when(repo.findById("nope")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getRide("nope")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void history_picksTheRightFilter_andRequiresOne() {
        Pageable p = PageRequest.of(0, 10);
        Page<RideRequestEntity> page = new PageImpl<>(List.of());
        when(repo.findByCustomerIdAndDriverId("c", "d", p)).thenReturn(page);
        when(repo.findByCustomerId("c", p)).thenReturn(page);
        when(repo.findByDriverId("d", p)).thenReturn(page);
        assertThat(service.history("c", "d", p)).isSameAs(page);
        assertThat(service.history("c", null, p)).isSameAs(page);
        assertThat(service.history(null, "d", p)).isSameAs(page);
        assertThatThrownBy(() -> service.history(null, null, p)).isInstanceOf(BookingException.class);
    }

    @Test
    void findActiveRide_mapsToResponse() {
        RideRequestEntity r = ride(RideStatus.SEARCHING);
        when(repo.findFirstByCustomerIdAndStatusNotInOrderByCreatedAtDesc(eq("cust-1"), any()))
                .thenReturn(Optional.of(r));
        assertThat(service.findActiveRide("cust-1").rideId()).isEqualTo(RIDE_ID);
    }

    @Test
    void assignDriver_movesToAssigned_generatesOtp_andNotifiesRider() {
        RideRequestEntity r = ride(RideStatus.SEARCHING);
        RideRequestEntity out = service.assignDriver(RIDE_ID, "drv-9");
        assertThat(out.getStatus()).isEqualTo(RideStatus.DRIVER_ASSIGNED);
        assertThat(r.getDriverId()).isEqualTo("drv-9");
        assertThat(r.getOtp()).matches("\\d{4}");
        assertThat(r.getOtpVerified()).isFalse();
        verify(publisher).publish(RIDE_ID, "DRIVER_ASSIGNED", "DRIVER_ASSIGNED");
        ArgumentCaptor<NotificationRequest> cap = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(nms).notify(cap.capture());
        assertThat(cap.getValue().getEvent()).isEqualTo("DRIVER_ASSIGNED");
        assertThat(cap.getValue().getUserIds()).containsExactly("cust-1");
        assertThat(cap.getValue().getVariables()).containsEntry("rideId", RIDE_ID).containsEntry("driverId", "drv-9");
    }

    @Test
    void assignDriver_rejectsDriverBusyOnAnotherRide() {
        ride(RideStatus.SEARCHING);
        when(repo.existsByDriverIdAndStatusInAndIdNot(eq("drv-9"), anyList(), eq(RIDE_ID))).thenReturn(true);
        assertThatThrownBy(() -> service.assignDriver(RIDE_ID, "drv-9")).isInstanceOf(RideConflictException.class);
        verify(repo, never()).save(any());
    }

    @Test
    void driverAccept_isIdempotentOnceAccepted_andAdvancesOtherwise() {
        RideRequestEntity r = ride(RideStatus.DRIVER_ACCEPTED);
        assertThat(service.driverAccept(RIDE_ID)).isSameAs(r);
        verify(repo, never()).save(any());

        r.setStatus(RideStatus.DRIVER_ASSIGNED);
        assertThat(service.driverAccept(RIDE_ID).getStatus()).isEqualTo(RideStatus.DRIVER_ACCEPTED);
        verify(publisher).publish(eq(RIDE_ID), eq("DRIVER_ACCEPTED"), eq("DRIVER_ACCEPTED"), eq(null), eq(null));
    }

    @Test
    void driverArrivingAndArrived_notifyTheRider() {
        ride(RideStatus.DRIVER_ACCEPTED);
        assertThat(service.driverArriving(RIDE_ID).getStatus()).isEqualTo(RideStatus.DRIVER_ARRIVING);
        assertThat(service.driverArrivedAtPickup(RIDE_ID).getStatus()).isEqualTo(RideStatus.DRIVER_AT_PICKUP);
        verify(nms, org.mockito.Mockito.times(2)).notify(any(NotificationRequest.class));
    }

    @Test
    void driverArriving_fromWrongStateFails() {
        ride(RideStatus.SEARCHING);
        assertThatThrownBy(() -> service.driverArriving(RIDE_ID)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void notifications_neverBreakTheTransition() {
        ride(RideStatus.DRIVER_ACCEPTED);
        doThrow(new RuntimeException("nms down")).when(nms).notify(any());
        assertThat(service.driverArriving(RIDE_ID).getStatus()).isEqualTo(RideStatus.DRIVER_ARRIVING);

        service.notifyRide(null, "X", java.util.Map.of());
        service.notifyRide(RideRequestEntity.builder().id("x").build(), "X", java.util.Map.of());
    }

    @Test
    void completeRide_withFinalFare_syncsNewTripHistoryAndAdvancesToPaymentPending() {
        RideRequestEntity r = ride(RideStatus.RIDE_STARTED);
        r.setPickupAddress("A");
        r.setCreatedAt(LocalDateTime.of(2025, 1, 1, 10, 0));
        when(tripHistory.findByRideId(RIDE_ID)).thenReturn(Optional.empty());

        RideRequestEntity out = service.completeRide(RIDE_ID, new BigDecimal("99.999"));

        assertThat(out.getStatus()).isEqualTo(RideStatus.PAYMENT_PENDING);
        assertThat(r.getFinalFare()).isEqualByComparingTo("100.00");
        ArgumentCaptor<TripHistoryEntity> cap = ArgumentCaptor.forClass(TripHistoryEntity.class);
        verify(tripHistory).save(cap.capture());
        assertThat(cap.getValue().getRideId()).isEqualTo(RIDE_ID);
        assertThat(cap.getValue().getDriverId()).isEqualTo("drv-1");
        assertThat(cap.getValue().getPickupAddress()).isEqualTo("A");
        assertThat(cap.getValue().getTimestamp()).isEqualTo(LocalDateTime.of(2025, 1, 1, 10, 0));
        assertThat(cap.getValue().getCompletedAt()).isNotNull();
    }

    @Test
    void completeRide_publishesTheCompletedSaleWithItsOperatorAndFare() {
        RideRequestEntity r = ride(RideStatus.RIDE_STARTED);
        r.setTenantId("org-a");
        r.setCityCode("VJW");
        r.setOperatorType("FRANCHISE");
        r.setOperatorId("f-1");
        r.setCustomerId("cust-1");
        when(tripHistory.findByRideId(RIDE_ID)).thenReturn(Optional.empty());
        service.completeRide(RIDE_ID, new BigDecimal("99.999"));
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(bus).publish(eq(com.rider.rideservice.events.RideEventConstants.TOPIC_RIDE_COMPLETED), event.capture());
        com.rider.rideservice.events.RideCompletedEvent sale = (com.rider.rideservice.events.RideCompletedEvent) event.getValue();
        assertThat(sale.saleId()).isEqualTo("ride-completed:" + RIDE_ID);
        assertThat(sale.rideId()).isEqualTo(RIDE_ID);
        assertThat(sale.tenantId()).isEqualTo("org-a");
        assertThat(sale.cityCode()).isEqualTo("VJW");
        assertThat(sale.operatorType()).isEqualTo("FRANCHISE");
        assertThat(sale.operatorId()).isEqualTo("f-1");
        assertThat(sale.customerId()).isEqualTo("cust-1");
        assertThat(sale.driverId()).isEqualTo("drv-1");
        assertThat(sale.vehicleType()).isEqualTo("CAB_ECONOMY");
        assertThat(sale.finalFare()).isEqualTo(new Money("INR", new BigDecimal("100.00")));
        assertThat(sale.completedAt()).isNotNull();
    }

    @Test
    void completeRide_withoutAFinalFare_publishesTheEstimate_andARideWithNoOperatorSaysSo() {
        ride(RideStatus.RIDE_STARTED).setEstimatedFare(new BigDecimal("75.00"));
        when(tripHistory.findByRideId(RIDE_ID)).thenReturn(Optional.empty());
        service.completeRide(RIDE_ID, null);
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(bus).publish(eq(com.rider.rideservice.events.RideEventConstants.TOPIC_RIDE_COMPLETED), event.capture());
        com.rider.rideservice.events.RideCompletedEvent sale = (com.rider.rideservice.events.RideCompletedEvent) event.getValue();
        assertThat(sale.finalFare().value()).isEqualByComparingTo("75.00");
        assertThat(sale.operatorType()).isNull();
        assertThat(sale.operatorId()).isNull();
    }

    @Test
    void aRefusedCompletionPublishesNoSale() {
        ride(RideStatus.RIDE_STARTED);

        assertThatThrownBy(() -> service.completeRide(RIDE_ID, null)).isInstanceOf(RuntimeException.class);

        verify(bus, never()).publish(eq(com.rider.rideservice.events.RideEventConstants.TOPIC_RIDE_COMPLETED), any());
    }

    @Test
    void completeRide_withoutFare_reusesExistingTripHistoryRow() {
        // no finalFare passed: the ride's estimate is charged (a ride with no amount at all is refused, see below)
        ride(RideStatus.RIDE_STARTED).setEstimatedFare(new BigDecimal("75.00"));
        TripHistoryEntity existing = TripHistoryEntity.builder().id("h1").rideId(RIDE_ID).build();
        when(tripHistory.findByRideId(RIDE_ID)).thenReturn(Optional.of(existing));

        service.completeRide(RIDE_ID, null);

        verify(tripHistory).save(existing);
        assertThat(existing.getCustomerId()).isEqualTo("cust-1");
    }

    @Test
    void completeRide_withNoAmountAnywhere_isRefused_andNothingIsWritten() {
        ride(RideStatus.RIDE_STARTED);

        assertThatThrownBy(() -> service.completeRide(RIDE_ID, null))
                .isInstanceOf(com.rider.rideservice.shared.exception.RideRuleException.class)
                .extracting(e -> ((com.rider.rideservice.shared.exception.RideRuleException) e).getErrorCode())
                .isEqualTo(com.rider.rideservice.shared.exception.RideErrorCodes.RIDE_FARE_UNAVAILABLE);
        verify(tripHistory, never()).save(any());
    }

    @Test
    void completeRide_fromWrongStateFails() {
        ride(RideStatus.SEARCHING);
        assertThatThrownBy(() -> service.completeRide(RIDE_ID, null)).isInstanceOf(IllegalStateException.class);
        verify(tripHistory, never()).save(any());
    }

    @Test
    void paymentCompleted_closesTheRide() {
        RideRequestEntity r = ride(RideStatus.PAYMENT_PENDING);
        RideRequestEntity out = service.applyPaymentResult(RIDE_ID,
                new PaymentResultRequest("completed", "pay-1", new Money("INR", new BigDecimal("55.5"))));
        assertThat(out.getStatus()).isEqualTo(RideStatus.CLOSED);
        assertThat(r.getPaymentStatus()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(r.getPaymentId()).isEqualTo("pay-1");
        assertThat(r.getFinalFare()).isEqualByComparingTo("55.50");
        // the payment outcome frame (with paymentStatus) always precedes RIDE_CLOSED
        org.mockito.InOrder order = org.mockito.Mockito.inOrder(publisher);
        order.verify(publisher).publish(frame("PAYMENT_COMPLETED", "PAYMENT_COMPLETED", "COMPLETED", new BigDecimal("55.50")));
        order.verify(publisher).publish(frame("RIDE_CLOSED", "CLOSED", "COMPLETED", new BigDecimal("55.50")));
    }

    private static com.rider.rideservice.websocket.RideEventMessage frame(String event, String status, String paymentStatus,
                                                                       BigDecimal finalFare) {
        return com.rider.rideservice.websocket.RideEventMessage.builder().event(event).rideId(RIDE_ID).status(status)
                .paymentStatus(paymentStatus).finalFare(Money.ofNullable(finalFare, "INR")).paymentMethod("CASH").build();
    }

    @Test
    void paymentFailed_thenRetryCompleted() {
        RideRequestEntity r = ride(RideStatus.PAYMENT_PENDING);
        service.applyPaymentResult(RIDE_ID, new PaymentResultRequest("FAILED", "pay-1", null));
        assertThat(r.getStatus()).isEqualTo(RideStatus.PAYMENT_FAILED);
        assertThat(r.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
        verify(publisher).publish(frame("PAYMENT_FAILED", "PAYMENT_FAILED", "FAILED", null));

        // a repeated failure is a no-op
        service.applyPaymentResult(RIDE_ID, new PaymentResultRequest("FAILED", "pay-1", null));
        verify(publisher).publish(frame("PAYMENT_FAILED", "PAYMENT_FAILED", "FAILED", null));

        RideRequestEntity out = service.applyPaymentResult(RIDE_ID, new PaymentResultRequest("COMPLETED", "pay-2", null));
        assertThat(out.getStatus()).isEqualTo(RideStatus.CLOSED);
    }

    @Test
    void paymentResult_isIdempotentPerPaymentId_andRejectsADifferentPayment() {
        RideRequestEntity r = ride(RideStatus.CLOSED);
        r.setPaymentStatus(PaymentStatus.COMPLETED);
        r.setPaymentId("pay-1");
        assertThat(service.applyPaymentResult(RIDE_ID, new PaymentResultRequest("COMPLETED", "pay-1", null))).isSameAs(r);
        assertThatThrownBy(() -> service.applyPaymentResult(RIDE_ID, new PaymentResultRequest("COMPLETED", "pay-2", null)))
                .isInstanceOf(BookingException.class).hasMessageContaining("already paid");
    }

    @Test
    void paymentResult_withUnknownStatusIsRejected() {
        ride(RideStatus.PAYMENT_PENDING);
        assertThatThrownBy(() -> service.applyPaymentResult(RIDE_ID, new PaymentResultRequest("PENDING", "p", null)))
                .isInstanceOf(BookingException.class).hasMessageContaining("Unsupported");
    }

    @Test
    void verifyQuote_delegatesWithRideDetails() {
        ride(RideStatus.CREATED);
        PricingQuoteVerifyResponse resp = new PricingQuoteVerifyResponse(true, 1.0, new Money("INR", BigDecimal.ONE), 1.0, "ok");
        when(pricing.verifyQuote(any(PricingQuoteVerifyRequest.class))).thenReturn(resp);
        assertThat(service.verifyQuote(RIDE_ID, "tok")).isSameAs(resp);
        ArgumentCaptor<PricingQuoteVerifyRequest> cap = ArgumentCaptor.forClass(PricingQuoteVerifyRequest.class);
        verify(pricing).verifyQuote(cap.capture());
        assertThat(cap.getValue().quoteToken()).isEqualTo("tok");
    }

    @Test
    void generateOtp_isFourDigits() {
        for (int i = 0; i < 20; i++) {
            assertThat(service.generateOtp()).matches("\\d{4}");
        }
    }
}
