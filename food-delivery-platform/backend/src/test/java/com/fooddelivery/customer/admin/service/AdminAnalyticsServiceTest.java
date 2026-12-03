package com.fooddelivery.customer.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.payment.model.Payment;
import com.fooddelivery.customer.redis.JsonRedisCache;
import com.fooddelivery.customer.sales.application.FoodSalesJournalService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

class AdminAnalyticsServiceTest {
  private final MongoTemplate mongo = mock(MongoTemplate.class);
  private final JsonRedisCache cache = mock(JsonRedisCache.class);
  private final FoodSalesJournalService salesJournal = mock(FoodSalesJournalService.class);
  private final AdminAnalyticsService service =
      new AdminAnalyticsService(mongo, cache, new ObjectMapper(), salesJournal);

  @Test
  void returnsCachedDashboardWithoutQueryingMongo() {
    Map<String, Object> expected = Map.of("totalOrders", 12);
    when(cache.get("admin:dashboard:summary", Map.class)).thenReturn(Optional.of(expected));
    assertThat(service.dashboard()).isEqualTo(expected);
    verifyNoInteractions(mongo);
  }

  @Test
  void calculatesAndCachesDashboardOnMiss() {
    when(cache.get("admin:dashboard:summary", Map.class)).thenReturn(Optional.empty());
    when(mongo.findAll(any(Class.class))).thenReturn(List.of());
    when(mongo.find(any(Query.class), any(Class.class))).thenReturn(List.of());
    when(mongo.count(any(Query.class), any(Class.class))).thenReturn(0L);
    Map<String, Object> result = service.dashboard();
    assertThat(result)
        .containsKeys(
            "totalCustomers",
            "totalRestaurants",
            "revenueToday",
            "orderStatusBreakdown",
            "revenueTrend");
    verify(cache).put(eq("admin:dashboard:summary"), same(result), any());
  }

  private Map<String, Object> analyticsOverOneOrderWithFee() {
    Order order =
        Order.builder()
            .orderId("o1")
            .customerId("c1")
            .restaurantId("r1")
            .orderStatus(Order.OrderStatus.DELIVERED)
            .platformFee(new BigDecimal("5.00"))
            .totalAmount(new BigDecimal("105.00"))
            .createdAt(Instant.parse("2026-11-01T10:00:00Z"))
            .items(List.of())
            .build();
    when(mongo.find(any(Query.class), eq(Order.class))).thenReturn(List.of(order));
    when(mongo.find(any(Query.class), eq(Payment.class))).thenReturn(List.of());
    return service.analytics(
        Instant.parse("2026-11-01T00:00:00Z"), Instant.parse("2026-11-02T00:00:00Z"));
  }

  @Test
  void journalOffKeepsTheLocalPlatformRevenueFigure() {
    when(salesJournal.enabled()).thenReturn(false);
    Map<String, Object> result = analyticsOverOneOrderWithFee();
    assertThat(result.get("platformRevenue")).isEqualTo(new BigDecimal("5.00"));
    assertThat(result.get("platformFeeCollected")).isEqualTo(new BigDecimal("5.00"));
  }

  @Test
  void journalOnLeavesPlatformRevenueToTheFranchiseLedger() {
    when(salesJournal.enabled()).thenReturn(true);
    Map<String, Object> result = analyticsOverOneOrderWithFee();
    assertThat(result).containsKey("platformRevenue");
    assertThat(result.get("platformRevenue")).isNull();
    assertThat(result.get("platformFeeCollected")).isEqualTo(new BigDecimal("5.00"));
  }
}
