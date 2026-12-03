package com.fooddelivery.customer.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class RefreshTokenStore {
  private final StringRedisTemplate redis;
  private final Duration ttl;

  public RefreshTokenStore(
      StringRedisTemplate redis, @Value("${app.jwt.refresh-expiry-ms}") long refreshExpiryMs) {
    this.redis = redis;
    this.ttl = Duration.ofMillis(refreshExpiryMs);
  }

  public void save(String customerId, String token) {
    redis.opsForValue().set(key(customerId, token), "active", ttl);
  }

  public boolean consume(String customerId, String token) {
    return Boolean.TRUE.equals(redis.delete(key(customerId, token)));
  }

  public void revoke(String customerId, String token) {
    redis.delete(key(customerId, token));
  }

  private String key(String customerId, String token) {
    return "refresh-token:" + customerId + ":" + hash(token);
  }

  private String hash(String token) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException(exception);
    }
  }
}
