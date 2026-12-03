package com.fooddelivery.customer.sales.application;

import com.fooddelivery.customer.sales.domain.FoodSale;
import com.fooddelivery.customer.sales.domain.FoodSaleStatus;
import com.fooddelivery.customer.sales.domain.FoodSaleStore;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Test double of the outbox with the same semantics as the Mongo store. */
class InMemoryFoodSaleStore implements FoodSaleStore {

  final Map<String, FoodSale> rows = new LinkedHashMap<>();

  @Override
  public boolean recordIfAbsent(String eventId, String orderId, Instant now) {
    if (rows.containsKey(eventId)) {
      return false;
    }
    rows.put(eventId, new FoodSale(eventId, orderId, FoodSaleStatus.PENDING, 0, now, null));
    return true;
  }

  @Override
  public Optional<FoodSale> claimNextDue(Instant now, Duration lease) {
    Optional<FoodSale> due =
        rows.values().stream()
            .filter(s -> s.status() == FoodSaleStatus.PENDING && !s.nextAttemptAt().isAfter(now))
            .min(Comparator.comparing(FoodSale::nextAttemptAt));
    due.ifPresent(
        s ->
            rows.put(
                s.eventId(),
                new FoodSale(
                    s.eventId(),
                    s.orderId(),
                    s.status(),
                    s.attempts(),
                    now.plus(lease),
                    s.lastOutcome())));
    return due;
  }

  @Override
  public void markBooked(String eventId, Instant now, String outcome) {
    FoodSale s = rows.get(eventId);
    rows.put(
        eventId,
        new FoodSale(
            eventId, s.orderId(), FoodSaleStatus.BOOKED, s.attempts(), s.nextAttemptAt(), outcome));
  }

  @Override
  public void defer(String eventId, int attempts, Instant nextAttemptAt, String outcome) {
    FoodSale s = rows.get(eventId);
    rows.put(
        eventId, new FoodSale(eventId, s.orderId(), s.status(), attempts, nextAttemptAt, outcome));
  }

  @Override
  public void close(String eventId, FoodSaleStatus status, int attempts, String outcome) {
    FoodSale s = rows.get(eventId);
    rows.put(
        eventId, new FoodSale(eventId, s.orderId(), status, attempts, s.nextAttemptAt(), outcome));
  }

  FoodSale get(String eventId) {
    return rows.get(eventId);
  }
}
