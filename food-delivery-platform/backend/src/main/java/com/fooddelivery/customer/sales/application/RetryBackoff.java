package com.fooddelivery.customer.sales.application;

import java.time.Duration;

/** Exponential backoff between posting attempts: base, 2×base, 4×base … capped at max. */
public final class RetryBackoff {

  /** Beyond this many doublings the cap is always reached; avoids overflow. */
  private static final int MAX_SHIFT = 30;

  private RetryBackoff() {}

  /** The wait after {@code failures} attempts that did not book (0 = first failure). */
  public static Duration delay(int failures, Duration base, Duration max) {
    int shift = Math.max(0, Math.min(failures, MAX_SHIFT));
    long millis = base.toMillis();
    long scaled = millis > (Long.MAX_VALUE >> shift) ? Long.MAX_VALUE : millis << shift;
    return Duration.ofMillis(Math.min(scaled, max.toMillis()));
  }
}
