package com.rider.rideservice.signaling;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.JwtProperties;
import com.rider.rideservice.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RideSignalingTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef-secret";

    private final ObjectMapper mapper = new ObjectMapper();
    private StringRedisTemplate redis;
    private SetOperations<String, String> setOps;
    private RideSignalingService service;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        setOps = mock(SetOperations.class);
        when(redis.opsForSet()).thenReturn(setOps);
        service = new RideSignalingService(redis, mapper);
    }

    private WebSocketSession openSession(String id) {
        WebSocketSession s = mock(WebSocketSession.class);
        when(s.isOpen()).thenReturn(true);
        when(s.getId()).thenReturn(id);
        return s;
    }

    @Test
    void registerInRoomReturnsOtherPeersAndRefreshesTtl() {
        when(setOps.members("ride:signal:room:r1")).thenReturn(Set.of("a", "b"));
        List<String> peers = service.registerInRoom("r1", "a", openSession("s"));
        assertThat(peers).containsExactly("b");
        verify(setOps).add("ride:signal:room:r1", "a");
        verify(redis).expire("ride:signal:room:r1", SignalingConstants.ROOM_TTL);
    }

    @Test
    void registerInRoomToleratesNullMembers() {
        when(setOps.members(anyString())).thenReturn(null);
        assertThat(service.registerInRoom("r1", "a", openSession("s"))).isEmpty();
    }

    @Test
    void relayPublishesEnvelopeStampedWithSender() throws Exception {
        SignalingMessage m = SignalingMessage.builder().type("offer").sdp("x").build();
        service.relayMessage("r1", "u1", m);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(redis).convertAndSend(eq(SignalingConstants.RELAY_CHANNEL), json.capture());
        SignalingRelayEnvelope env = mapper.readValue(json.getValue(), SignalingRelayEnvelope.class);
        assertThat(env.rideId()).isEqualTo("r1");
        assertThat(env.message().getSenderId()).isEqualTo("u1");
    }

    @Test
    void relayFailureIsSwallowed() {
        doThrow(new IllegalStateException("down")).when(redis).convertAndSend(anyString(), anyString());
        service.relayMessage("r1", "u1", new SignalingMessage());
    }

    @Test
    void removeFromRoomForgetsSessionAndAnnouncesDisconnect() throws Exception {
        WebSocketSession s = openSession("s");
        service.registerInRoom("r1", "u1", s);

        service.removeFromRoom("r1", "u1");

        verify(setOps).remove("ride:signal:room:r1", "u1");
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(redis).convertAndSend(eq(SignalingConstants.RELAY_CHANNEL), json.capture());
        assertThat(mapper.readValue(json.getValue(), SignalingRelayEnvelope.class).message().getType())
                .isEqualTo(SignalingConstants.TYPE_PEER_DISCONNECTED);
        // nothing is delivered locally any more
        service.deliverLocally("r1", "other", SignalingMessage.builder().type("x").build());
        verify(s, never()).sendMessage(any());
    }

    @Test
    void removeFromUnknownRoomStillCleansRedis() {
        service.removeFromRoom("ghost", "u1");
        verify(setOps).remove("ride:signal:room:ghost", "u1");
    }

    @Test
    void deliverLocallyBroadcastsToEveryoneExceptSender() throws Exception {
        WebSocketSession a = openSession("a");
        WebSocketSession b = openSession("b");
        WebSocketSession closed = mock(WebSocketSession.class);
        when(closed.isOpen()).thenReturn(false);
        service.registerInRoom("r1", "a", a);
        service.registerInRoom("r1", "b", b);
        service.registerInRoom("r1", "c", closed);

        service.deliverLocally("r1", "a", SignalingMessage.builder().type("offer").build());

        verify(a, never()).sendMessage(any());
        verify(closed, never()).sendMessage(any());
        ArgumentCaptor<TextMessage> sent = ArgumentCaptor.forClass(TextMessage.class);
        verify(b).sendMessage(sent.capture());
        assertThat(sent.getValue().getPayload()).contains("\"offer\"");
    }

    @Test
    void deliverLocallyWithTargetOnlyReachesTarget() throws Exception {
        WebSocketSession a = openSession("a");
        WebSocketSession b = openSession("b");
        service.registerInRoom("r1", "a", a);
        service.registerInRoom("r1", "b", b);

        service.deliverLocally("r1", "a", SignalingMessage.builder().type("answer").targetId("b").build());
        service.deliverLocally("r1", "a", SignalingMessage.builder().type("answer").targetId("zzz").build());

        verify(b).sendMessage(any(TextMessage.class));
        verify(a, never()).sendMessage(any());
    }

    @Test
    void deliverLocallySurvivesSendErrorsAndUnknownRooms() throws Exception {
        WebSocketSession b = openSession("b");
        doThrow(new IOException("broken pipe")).when(b).sendMessage(any());
        service.registerInRoom("r1", "b", b);
        service.deliverLocally("r1", "a", SignalingMessage.builder().type("x").build());
        service.deliverLocally("nope", "a", SignalingMessage.builder().type("x").build());
        verify(b).sendMessage(any(TextMessage.class));
    }

    @Test
    void relayListenerDeliversDecodedEnvelopeAndIgnoresGarbage() throws Exception {
        RideSignalingService mockService = mock(RideSignalingService.class);
        SignalingRelayListener listener = new SignalingRelayListener(mockService, mapper);
        SignalingMessage m = SignalingMessage.builder().type("offer").build();
        Message msg = mock(Message.class);
        when(msg.getBody()).thenReturn(mapper.writeValueAsBytes(new SignalingRelayEnvelope("r1", "u1", m)));
        listener.onMessage(msg, null);
        // deliverLocally is package-private, same package as this test
        verify(mockService).deliverLocally(eq("r1"), eq("u1"), any(SignalingMessage.class));

        Message bad = mock(Message.class);
        when(bad.getBody()).thenReturn("garbage".getBytes(StandardCharsets.UTF_8));
        listener.onMessage(bad, null);
        verify(mockService, org.mockito.Mockito.times(1)).deliverLocally(anyString(), anyString(), any());
    }

    // ── WebSocket handler ────────────────────────────────────────────────────

    private final JwtService jwt = new JwtService(new JwtProperties(SECRET, 1), new MockEnvironment());

    private WebSocketSession handshake(String rideId, String query) {
        WebSocketSession s = mock(WebSocketSession.class);
        Map<String, Object> attrs = new HashMap<>();
        when(s.getAttributes()).thenReturn(attrs);
        when(s.getId()).thenReturn("sess");
        when(s.getUri()).thenReturn(URI.create("ws://h/api/v1/ride/ws-signal/" + rideId + (query == null ? "" : "?" + query)));
        return s;
    }

    private RideSignalingWebSocketHandler handler(RideSignalingService svc, RideRequestRepository repo) {
        return new RideSignalingWebSocketHandler(svc, jwt, repo, mapper);
    }

    @Test
    void handlerAdmitsParticipantAndAnnouncesPresence() throws Exception {
        RideSignalingService svc = mock(RideSignalingService.class);
        RideRequestRepository repo = mock(RideRequestRepository.class);
        when(repo.findById("r1")).thenReturn(Optional.of(
                RideRequestEntity.builder().id("r1").customerId("cust").driverId("drv").build()));
        when(svc.registerInRoom(eq("r1"), eq("cust"), any())).thenReturn(List.of("drv"));
        WebSocketSession s = handshake("r1", "x=1&token=" + jwt.generateToken("cust", "CUSTOMER"));

        handler(svc, repo).afterConnectionEstablished(s);

        assertThat(s.getAttributes()).containsEntry(SignalingConstants.ATTR_RIDE_ID, "r1")
                .containsEntry(SignalingConstants.ATTR_USER_ID, "cust");
        ArgumentCaptor<TextMessage> joined = ArgumentCaptor.forClass(TextMessage.class);
        verify(s).sendMessage(joined.capture());
        assertThat(joined.getValue().getPayload()).contains("joined").contains("drv");
        ArgumentCaptor<SignalingMessage> relayed = ArgumentCaptor.forClass(SignalingMessage.class);
        verify(svc).relayMessage(eq("r1"), eq("cust"), relayed.capture());
        assertThat(relayed.getValue().getType()).isEqualTo(SignalingConstants.TYPE_PEER_JOINED);
    }

    @Test
    void handlerDoesNotAnnounceWhenAlone() throws Exception {
        RideSignalingService svc = mock(RideSignalingService.class);
        RideRequestRepository repo = mock(RideRequestRepository.class);
        when(repo.findById("r1")).thenReturn(Optional.of(
                RideRequestEntity.builder().id("r1").customerId("cust").driverId("drv").build()));
        when(svc.registerInRoom(any(), any(), any())).thenReturn(List.of());
        handler(svc, repo).afterConnectionEstablished(handshake("r1", "token=" + jwt.generateToken("drv", "DRIVER")));
        verify(svc, never()).relayMessage(any(), any(), any());
    }

    @Test
    void handlerRejectsStrangerMissingTokenAndUnknownRide() throws Exception {
        RideSignalingService svc = mock(RideSignalingService.class);
        RideRequestRepository repo = mock(RideRequestRepository.class);
        when(repo.findById("r1")).thenReturn(Optional.of(
                RideRequestEntity.builder().id("r1").customerId("cust").driverId("drv").build()));
        when(repo.findById("r2")).thenReturn(Optional.empty());
        RideSignalingWebSocketHandler h = handler(svc, repo);

        WebSocketSession stranger = handshake("r1", "token=" + jwt.generateToken("intruder", "CUSTOMER"));
        h.afterConnectionEstablished(stranger);
        verify(stranger).close(CloseStatus.NOT_ACCEPTABLE);

        WebSocketSession noToken = handshake("r1", null);
        h.afterConnectionEstablished(noToken);
        verify(noToken).close(CloseStatus.NOT_ACCEPTABLE);

        WebSocketSession noRide = handshake("r2", "token=" + jwt.generateToken("cust", "CUSTOMER"));
        h.afterConnectionEstablished(noRide);
        verify(noRide).close(CloseStatus.NOT_ACCEPTABLE);

        WebSocketSession otherQuery = handshake("r1", "foo=bar");
        h.afterConnectionEstablished(otherQuery);
        verify(otherQuery).close(CloseStatus.NOT_ACCEPTABLE);

        verify(svc, never()).registerInRoom(any(), any(), any());
    }

    @Test
    void handlerRelaysClientMessagesOnlyForAdmittedSessions() throws Exception {
        RideSignalingService svc = mock(RideSignalingService.class);
        RideSignalingWebSocketHandler h = handler(svc, mock(RideRequestRepository.class));
        WebSocketSession s = handshake("r1", null);

        h.handleTextMessage(s, new TextMessage("{\"type\":\"offer\"}"));
        verify(svc, never()).relayMessage(any(), any(), any());

        s.getAttributes().put(SignalingConstants.ATTR_RIDE_ID, "r1");
        s.getAttributes().put(SignalingConstants.ATTR_USER_ID, "cust");
        h.handleTextMessage(s, new TextMessage("{\"type\":\"offer\"}"));
        verify(svc).relayMessage(eq("r1"), eq("cust"), any(SignalingMessage.class));
    }

    @Test
    void handlerLeavesRoomOnCloseOnlyForAdmittedSessions() {
        RideSignalingService svc = mock(RideSignalingService.class);
        RideSignalingWebSocketHandler h = handler(svc, mock(RideRequestRepository.class));
        WebSocketSession s = handshake("r1", null);

        h.afterConnectionClosed(s, CloseStatus.NORMAL);
        verify(svc, never()).removeFromRoom(any(), any());

        s.getAttributes().put(SignalingConstants.ATTR_RIDE_ID, "r1");
        s.getAttributes().put(SignalingConstants.ATTR_USER_ID, "cust");
        h.afterConnectionClosed(s, CloseStatus.NORMAL);
        verify(svc).removeFromRoom("r1", "cust");
    }
}
