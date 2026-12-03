package com.fooddelivery.customer.sales.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** Port: the durable outbox of delivered orders whose sale must reach the franchise ledger. */
public interface FoodSaleStore {

  /**
   * Records the sale once, keyed by its event id; a repeat changes nothing.
   *
   * @return true when it was recorded now, false when it already existed
   */
  boolean recordIfAbsent(String eventId, String orderId, Instant now);

  /**
   * Takes the oldest due PENDING sale and pushes its due time forward by {@code lease} in the same
   * atomic step, so two instances never post the same sale at the same moment (a crashed run's sale
   * becomes due again when the lease ends).
   */
  Optional<FoodSale> claimNextDue(Instant now, Duration lease);

  /** The franchise service booked it. */
  void markBooked(String eventId, Instant now, String outcome);

  /** Not booked this time: try again at {@code nextAttemptAt}. */
  void defer(String eventId, int attempts, Instant nextAttemptAt, String outcome);

  /** Moves the sale to a final state that is never posted (CANCELLED or PARKED). */
  void close(String eventId, FoodSaleStatus status, int attempts, String outcome);
}
