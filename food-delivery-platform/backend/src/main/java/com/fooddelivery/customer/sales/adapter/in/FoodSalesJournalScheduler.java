package com.fooddelivery.customer.sales.adapter.in;

import com.fooddelivery.customer.sales.application.FoodSalesJournalService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the food sales journal in the background, only when it is switched on. Safe on several
 * instances: each sale is claimed atomically with a lease, and the ledger is idempotent on its
 * event id.
 */
@Component
@ConditionalOnProperty(prefix = "food.sales-journal", name = "enabled", havingValue = "true")
public class FoodSalesJournalScheduler {

  private static final Logger log = LoggerFactory.getLogger(FoodSalesJournalScheduler.class);

  private final FoodSalesJournalService journal;

  public FoodSalesJournalScheduler(FoodSalesJournalService journal) {
    this.journal = journal;
  }

  @Scheduled(
      fixedDelayString = "${food.sales-journal.poll-interval-ms:30000}",
      initialDelayString = "${food.sales-journal.poll-interval-ms:30000}")
  public void run() {
    try {
      int booked = journal.postDue();
      if (booked > 0) {
        log.info("food.sales-journal.run booked={}", booked);
      }
    } catch (RuntimeException e) {
      // A scheduler boundary: log and wait for the next run (the outbox keeps every sale).
      log.error("food.sales-journal.run-failed reason={}", e.getMessage(), e);
    }
  }
}
