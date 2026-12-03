package com.rider.rideservice.chat.service;

import com.rider.rideservice.chat.controller.CallController;
import com.rider.rideservice.chat.dto.CallEventMessage;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.shared.exception.NotFoundException;
import com.rider.rideservice.websocket.WebSocketRelayPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CallSignalingServiceTest {

    private RideRequestRepository repo;
    private WebSocketRelayPublisher relay;
    private CallSignalingService service;
    private final AuthPrincipal customer = new AuthPrincipal("cust", "CUSTOMER");
    private final AuthPrincipal driver = new AuthPrincipal("drv", "DRIVER");

    @BeforeEach
    void setUp() {
        repo = mock(RideRequestRepository.class);
        relay = mock(WebSocketRelayPublisher.class);
        service = new CallSignalingService(repo, relay);
    }

    private void ride(RideStatus status) {
        when(repo.findById("r1")).thenReturn(Optional.of(
                RideRequestEntity.builder().id("r1").customerId("cust").driverId("drv").status(status).build()));
    }

    private CallEventMessage lastEvent() {
        ArgumentCaptor<Object> cap = ArgumentCaptor.forClass(Object.class);
        verify(relay).relay(eq("/topic/rides/r1/call"), cap.capture());
        return (CallEventMessage) cap.getValue();
    }

    @Test
    void initiateByCustomerWhileDriverEnRouteBroadcastsInvite() {
        ride(RideStatus.DRIVER_ARRIVING);
        service.initiateCall("r1", customer);
        assertThat(lastEvent().getEvent()).isEqualTo("call_invite");
        assertThat(lastEvent().getActorRole()).isEqualTo("CUSTOMER");
    }

    @Test
    void initiateOutsideEligibleWindowIsRefused() {
        ride(RideStatus.RIDE_STARTED);
        assertThatThrownBy(() -> service.initiateCall("r1", driver)).isInstanceOf(BookingException.class);
        verify(relay, never()).relay(anyString(), any());
    }

    @Test
    void declineAnswerEndRecordTheActorRole() {
        ride(RideStatus.RIDE_STARTED);
        service.declineCall("r1", driver);
        service.answerCall("r1", driver);
        service.endCall("r1", customer);
        ArgumentCaptor<Object> cap = ArgumentCaptor.forClass(Object.class);
        verify(relay, org.mockito.Mockito.times(3)).relay(eq("/topic/rides/r1/call"), cap.capture());
        assertThat(cap.getAllValues()).extracting(o -> ((CallEventMessage) o).getEvent())
                .containsExactly("call_declined", "call_answered", "call_ended");
        assertThat(((CallEventMessage) cap.getAllValues().get(2)).getActorRole()).isEqualTo("CUSTOMER");
    }

    @Test
    void nonParticipantIsDeniedAndUnknownRideIs404() {
        ride(RideStatus.DRIVER_ASSIGNED);
        assertThatThrownBy(() -> service.answerCall("r1", new AuthPrincipal("x", "CUSTOMER")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.answerCall("r1", null)).isInstanceOf(AccessDeniedException.class);
        when(repo.findById("zz")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.endCall("zz", customer)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void participantAccessResolvesAdminOnlyWhenAllowed() {
        RideRequestEntity r = RideRequestEntity.builder().customerId("c").driverId("d").build();
        AuthPrincipal admin = new AuthPrincipal("a", "ADMIN");
        assertThat(RideParticipantAccess.resolveRole(r, admin, true)).isEqualTo("ADMIN");
        assertThatThrownBy(() -> RideParticipantAccess.resolveRole(r, admin, false))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(RideParticipantAccess.resolveRole(r, new AuthPrincipal("d", "DRIVER"), false)).isEqualTo("DRIVER");
    }

    @Test
    void controllerDelegatesEachActionAndReturnsOk() {
        CallSignalingService svc = mock(CallSignalingService.class);
        CallController controller = new CallController(svc);
        for (ResponseEntity<?> r : new ResponseEntity<?>[]{
                controller.initiate("r1", customer), controller.decline("r1", customer),
                controller.answer("r1", customer), controller.end("r1", customer)}) {
            assertThat(r.getStatusCode().value()).isEqualTo(200);
        }
        verify(svc).initiateCall("r1", customer);
        verify(svc).declineCall("r1", customer);
        verify(svc).answerCall("r1", customer);
        verify(svc).endCall("r1", customer);
    }
}
