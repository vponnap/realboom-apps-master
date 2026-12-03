package com.fooddelivery.customer.redis;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class JsonRedisCache {
  private final StringRedisTemplate redis;
  private final ObjectMapper json;

  public JsonRedisCache(StringRedisTemplate redis, ObjectMapper json) {
    this.redis = redis;
    this.json = json;
  }

  public <T> Optional<T> get(String key, Class<T> type) {
    String value = redis.opsForValue().get(key);
    if (value == null) return Optional.empty();
    try {
      return Optional.of(json.readValue(value, type));
    } catch (JsonProcessingException exception) {
      redis.delete(key);
      return Optional.empty();
    }
  }

  public void put(String key, Object value, Duration ttl) {
    try {
      redis.opsForValue().set(key, json.writeValueAsString(value), ttl);
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Unable to serialize Redis value", exception);
    }
  }

  public void evict(String key) {
    redis.delete(key);
  }
}
