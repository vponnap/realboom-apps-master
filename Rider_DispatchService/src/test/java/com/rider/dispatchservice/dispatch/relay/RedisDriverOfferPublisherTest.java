package com.rider.dispatchservice.dispatch.relay;


import com.rider.dispatchservice.shared.money.Money;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.dispatchservice.client.dto.RideDetails;
import com.rider.dispatchservice.shared.VehicleTypeCodes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class RedisDriverOfferPublisherTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private StringRedisTemplate redis;
    private RedisDriverOfferPublisher publisher;

    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        publisher = new RedisDriverOfferPublisher(redis, mapper);
    }

    private JsonNode captureEnvelope() throws Exception {
        ArgumentCaptor<String> channel = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(redis).convertAndSend(channel.capture(), message.capture());
        assertEquals("ride-ws-relay", channel.getValue());
        return mapper.readTree(message.getValue());
    }

    @Test
    void rideOffered_publishesFullOfferPayload() throws Exception {
        RideDetails ride = new RideDetails();
        ride.setCustomerId("c1");
        ride.setPickupAddress("A");
        ride.setDropAddress("B");
        ride.setPickupLat(12.9);
        ride.setPickupLng(77.6);
        ride.setDropLat(13.0);
        ride.setDropLng(77.7);
        ride.setEstimatedFare(Money.of(new BigDecimal("150.50"), "INR"));
        ride.setPaymentMethod("Cash");
        ride.setVehicleType(VehicleTypeCodes.CAB_ECONOMY);

        publisher.rideOffered("r1", ride, "d1");

        JsonNode env = captureEnvelope();
        assertEquals("/topic/drivers/d1/offers", env.get("destination").asText());
        JsonNode p = mapper.readTree(env.get("payloadJson").asText());
        assertEquals("ride_offer", p.get("event").asText());
        assertEquals("r1", p.get("id").asText());
        assertEquals("c1", p.get("customerId").asText());
        assertEquals("A", p.get("pickupAddress").asText());
        assertEquals("B", p.get("dropAddress").asText());
        assertEquals(12.9, p.get("pickupLat").asDouble());
        assertEquals(77.6, p.get("pickupLng").asDouble());
        assertEquals(13.0, p.get("dropLat").asDouble());
        assertEquals(77.7, p.get("dropLng").asDouble());
        // {code, value} on the wire; the value a JSON number (not a string), exact
        assertEquals("INR", p.get("estimatedFare").get("code").asText());
        assertTrue(p.get("estimatedFare").get("value").isNumber());
        assertEquals(0, new BigDecimal("150.5").compareTo(p.get("estimatedFare").get("value").decimalValue()));
        assertEquals("Cash", p.get("paymentMethod").asText());
        assertEquals("CAB_ECONOMY", p.get("vehicleType").asText());
    }

    @Test
    void rideOffered_carriesTheOfferWindowWhenKnown() throws Exception {
        publisher.rideOffered("r1", new RideDetails(), "d1", java.time.Instant.parse("2026-11-08T10:00:20Z"), 20);

        JsonNode p = mapper.readTree(captureEnvelope().get("payloadJson").asText());
        assertEquals(20, p.get("offerTtlSeconds").asInt());
        assertEquals("2026-11-08T10:00:20Z", p.get("expiresAt").asText());
    }

    @Test
    void rideOffered_withoutAWindowSendsNoWindowFields() throws Exception {
        publisher.rideOffered("r1", new RideDetails(), "d1");

        JsonNode p = mapper.readTree(captureEnvelope().get("payloadJson").asText());
        assertFalse(p.has("offerTtlSeconds"));
        assertFalse(p.has("expiresAt"));
    }

    @Test
    void offerExpired_tellsTheDriverWhichOfferClosed() throws Exception {
        publisher.offerExpired("r1", "d3");

        JsonNode env = captureEnvelope();
        assertEquals("/topic/drivers/d3/offers", env.get("destination").asText());
        JsonNode p = mapper.readTree(env.get("payloadJson").asText());
        assertEquals("offer_expired", p.get("event").asText());
        assertEquals("r1", p.get("rideId").asText());
    }

    @Test
    void rideTaken_publishesEventAndRideId() throws Exception {
        publisher.rideTaken("r1", "d2");

        JsonNode env = captureEnvelope();
        assertEquals("/topic/drivers/d2/offers", env.get("destination").asText());
        JsonNode p = mapper.readTree(env.get("payloadJson").asText());
        assertEquals("ride_taken", p.get("event").asText());
        assertEquals("r1", p.get("rideId").asText());
    }

    @Test
    void rideCancelled_includesReasonOnlyWhenPresent() throws Exception {
        publisher.rideCancelled("r1", "d1", "CANCELLED");
        JsonNode p = mapper.readTree(captureEnvelope().get("payloadJson").asText());
        assertEquals("ride_cancelled_by_user", p.get("event").asText());
        assertEquals("r1", p.get("rideId").asText());
        assertEquals("CANCELLED", p.get("reason").asText());

        StringRedisTemplate redis2 = mock(StringRedisTemplate.class);
        new RedisDriverOfferPublisher(redis2, mapper).rideCancelled("r2", "d1", null);
        ArgumentCaptor<String> msg = ArgumentCaptor.forClass(String.class);
        verify(redis2).convertAndSend(anyString(), msg.capture());
        JsonNode p2 = mapper.readTree(mapper.readTree(msg.getValue()).get("payloadJson").asText());
        assertTrue(p2.has("rideId"));
        assertFalse(p2.has("reason"));
    }

    @Test
    void redisFailure_isSwallowed() {
        doThrow(new RuntimeException("down")).when(redis).convertAndSend(anyString(), anyString());
        assertDoesNotThrow(() -> publisher.rideTaken("r1", "d1"));
        assertDoesNotThrow(() -> publisher.rideOffered("r1", new RideDetails(), "d1"));
    }
}
