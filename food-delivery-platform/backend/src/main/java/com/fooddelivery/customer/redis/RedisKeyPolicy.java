package com.fooddelivery.customer.redis;

import java.time.Duration;
import org.springframework.stereotype.Component;

@Component
public class RedisKeyPolicy {
  public String cart(String customerId) {
    return "cart:" + customerId;
  }

  public String restaurant(String restaurantId) {
    return "restaurant:" + restaurantId;
  }

  public String menu(String restaurantId) {
    return "restaurant:menu:" + restaurantId;
  }

  public String search(String city, String query) {
    return "search:" + normalize(city) + ":" + normalize(query);
  }

  public String popularSearches(String city) {
    return "popular:searches:" + normalize(city);
  }

  public String checkout(String customerId) {
    return "checkout:" + customerId;
  }

  public Duration cartTtl() {
    return Duration.ofDays(7);
  }

  public Duration catalogTtl() {
    return Duration.ofMinutes(15);
  }

  public Duration searchTtl() {
    return Duration.ofMinutes(10);
  }

  private String normalize(String value) {
    return value == null ? "all" : value.trim().toLowerCase().replaceAll("[^a-z0-9]+", "-");
  }
}
