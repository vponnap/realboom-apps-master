package com.fooddelivery.customer.delivery.service;

import java.time.*;
import java.util.HashMap;
import java.util.Map;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

@Service
public class DriverRealtimeService {
  private final StringRedisTemplate redis;
  private final SimpMessagingTemplate ws;

  public DriverRealtimeService(StringRedisTemplate redis, SimpMessagingTemplate ws) {
    this.redis = redis;
    this.ws = ws;
  }

  public void availability(String id, String value) {
    redis.opsForValue().set("driver:availability:" + id, value, Duration.ofMinutes(10));
  }

  public void location(String driverId, String orderId, Location value) {
    String key = "driver:location:" + driverId;
    redis
        .opsForHash()
        .putAll(
            key,
            Map.of(
                "latitude",
                String.valueOf(value.latitude()),
                "longitude",
                String.valueOf(value.longitude()),
                "heading",
                String.valueOf(value.heading()),
                "speed",
                String.valueOf(value.speed()),
                "timestamp",
                value.timestamp().toString()));
    redis.expire(key, Duration.ofMinutes(5));
    if (orderId != null) ws.convertAndSend("/topic/orders/" + orderId + "/driver-location", value);
  }

  public record Location(
      double latitude, double longitude, double heading, double speed, Instant timestamp) {}

  public void lifecycle(String orderId, String status) {
    Map<String, Object> event = new HashMap<>();
    event.put("orderId", orderId);
    event.put("deliveryStatus", status);
    event.put("timestamp", Instant.now().toString());
    ws.convertAndSend("/topic/orders/" + orderId, event);
  }
}
