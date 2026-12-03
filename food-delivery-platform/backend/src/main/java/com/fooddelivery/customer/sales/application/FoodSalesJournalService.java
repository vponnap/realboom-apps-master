package com.fooddelivery.customer.sales.application;

import com.fooddelivery.customer.sales.domain.FoodSale;
import com.fooddelivery.customer.sales.domain.FoodSaleStatus;
import com.fooddelivery.customer.sales.domain.FoodSaleStore;
import com.fooddelivery.customer.sales.domain.FoodSalesConstants;
import com.fooddelivery.customer.sales.domain.OrderSaleFacts;
import com.fooddelivery.customer.sales.domain.PaymentSource;
import com.fooddelivery.customer.sales.domain.SalePosting;
import com.fooddelivery.customer.sales.domain.SalesLedger;
import com.fooddelivery.customer.sales.domain.SalesLedgerUnavailableException;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Books every delivered, paid Royal Food order to the franchise ledger as one FOOD_ORDER_DELIVERED
 * sale (docs/FRANCHISE_PLAN.md, step 12). The franchise service computes every share (platform,
 * franchise owner, agent, referrer, restaurant, tax) and books them in Wallet; this product
 * computes no commission of its own.
 *
 * <p>Durability: the sale is recorded in the {@code food_sales} outbox <em>before</em> the order is
 * saved as delivered, so a crash between the two leaves a sale whose order is re-read at posting
 * time (not yet delivered: tried again later), never a delivered order without a sale. A background
 * run posts due sales oldest first under their stable event id, which the franchise service stores
 * once, so a repeat after a timeout or crash books nothing twice.
 */
@Service
public class FoodSalesJournalService {

  private static final Logger log = LoggerFactory.getLogger(FoodSalesJournalService.class);

  private final FoodSaleStore store;
  private final OrderSaleFacts.Source orders;
  private final SalesLedger ledger;
  private final FoodSalesJournalProperties properties;
  private final Clock clock;

  public FoodSalesJournalService(
      FoodSaleStore store,
      OrderSaleFacts.Source orders,
      SalesLedger ledger,
      FoodSalesJournalProperties properties,
      Clock clock) {
    this.store = store;
    this.orders = orders;
    this.ledger = ledger;
    this.properties = properties;
    this.clock = clock;
  }

  /** True when the journal is switched on ({@code food.sales-journal.enabled}). */
  public boolean enabled() {
    return properties.enabled();
  }

  /**
   * Records that an order is being delivered, so its sale is posted once it is delivered and paid.
   * Call it before the order is saved as DELIVERED. Does nothing while the journal is off; a repeat
   * records nothing twice.
   */
  public void recordDelivery(String orderId) {
    if (!properties.enabled() || orderId == null) {
      return;
    }
    if (store.recordIfAbsent(FoodSalesConstants.eventIdOf(orderId), orderId, clock.instant())) {
      log.info("food.sales-journal.recorded orderId={}", orderId);
    }
  }

  /**
   * One run: posts up to {@code batch-size} due sales. A franchise-service outage ends the run (the
   * sale that met it backs off); anything else that did not book backs off on its own.
   *
   * @return how many sales were booked
   */
  public int postDue() {
    if (!properties.enabled()) {
      return 0;
    }
    int booked = 0;
    for (int i = 0; i < properties.batchSize(); i++) {
      Instant now = clock.instant();
      Optional<FoodSale> next = store.claimNextDue(now, properties.lease());
      if (next.isEmpty()) {
        break;
      }
      FoodSale sale = next.get();
      try {
        if (post(sale, now)) {
          booked++;
        }
      } catch (SalesLedgerUnavailableException e) {
        log.warn(
            "food.sales-journal.ledger-unavailable eventId={} reason={}",
            sale.eventId(),
            e.getMessage());
        backOff(sale, now, FoodSalesConstants.LEDGER_UNAVAILABLE);
        break;
      } catch (RuntimeException e) {
        // One bad sale must not stop the others; it backs off and is tried again.
        log.error(
            "food.sales-journal.post-failed eventId={} reason={}", sale.eventId(), e.getMessage());
        backOff(sale, now, e.getClass().getSimpleName());
      }
    }
    return booked;
  }

  /** Posts one claimed sale; true when it is booked now. */
  private boolean post(FoodSale sale, Instant now) {
    Optional<OrderSaleFacts> found = orders.of(sale.orderId());
    if (found.isEmpty() || found.get().state() == OrderSaleFacts.State.CANCELLED) {
      store.close(
          sale.eventId(),
          FoodSaleStatus.CANCELLED,
          sale.attempts(),
          FoodSalesConstants.ORDER_CANCELLED);
      return false;
    }
    OrderSaleFacts facts = found.get();
    String waiting = waitingFor(facts);
    if (waiting != null) {
      backOff(sale, now, waiting);
      return false;
    }
    SalesLedger.Result result = ledger.post(postingOf(sale, facts));
    if (result.outcome() == SalesLedger.Outcome.BOOKED) {
      store.markBooked(sale.eventId(), now, result.status());
      log.info("food.sales-journal.booked eventId={}", sale.eventId());
      return true;
    }
    log.warn(
        "food.sales-journal.not-booked eventId={} outcome={} status={}",
        sale.eventId(),
        result.outcome(),
        result.status());
    backOff(sale, now, result.outcome() + ":" + result.status());
    return false;
  }

  /** Why the sale cannot be posted yet, or null when it can. */
  private static String waitingFor(OrderSaleFacts facts) {
    if (facts.state() != OrderSaleFacts.State.DELIVERED) {
      return FoodSalesConstants.WAITING_DELIVERY;
    }
    if (facts.paymentSource() == null) {
      return FoodSalesConstants.WAITING_PAYMENT;
    }
    if (facts.paymentSource() == PaymentSource.CASH && isBlank(facts.providerUserId())) {
      // The ledger contract needs the provider who kept the cash; link the restaurant's owner.
      return FoodSalesConstants.WAITING_PROVIDER;
    }
    return null;
  }

  SalePosting postingOf(FoodSale sale, OrderSaleFacts facts) {
    Instant at = facts.deliveredAt() == null ? clock.instant() : facts.deliveredAt();
    String payer = facts.paymentSource() == PaymentSource.WALLET ? facts.customerUserId() : null;
    return new SalePosting(
        properties.tenantId(),
        sale.eventId(),
        FoodSalesConstants.EVENT_TYPE,
        properties.appCode(),
        properties.currency(),
        facts.total().setScale(2, RoundingMode.HALF_UP),
        LocalDate.ofInstant(at, properties.zone()),
        facts.providerUserId(),
        facts.cityCode(),
        facts.customerUserId(),
        facts.paymentSource(),
        payer);
  }

  /** Never fails the run: a sale whose backoff could not be stored is due again after its lease. */
  private void backOff(FoodSale sale, Instant now, String outcome) {
    int attempts = sale.attempts() + 1;
    try {
      if (attempts >= properties.maxAttempts()) {
        store.close(sale.eventId(), FoodSaleStatus.PARKED, attempts, outcome);
        log.error(
            "food.sales-journal.parked eventId={} attempts={} lastOutcome={}",
            sale.eventId(),
            attempts,
            outcome);
        return;
      }
      Instant next =
          now.plus(
              RetryBackoff.delay(sale.attempts(), properties.retryBase(), properties.retryMax()));
      store.defer(sale.eventId(), attempts, next, outcome);
    } catch (RuntimeException e) {
      log.warn(
          "food.sales-journal.backoff-not-stored eventId={} reason={}",
          sale.eventId(),
          e.getMessage());
    }
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
