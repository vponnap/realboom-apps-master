package com.fooddelivery.customer.sales.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fooddelivery.customer.sales.domain.FoodSaleStatus;
import com.fooddelivery.customer.sales.domain.FoodSalesConstants;
import com.fooddelivery.customer.sales.domain.OrderSaleFacts;
import com.fooddelivery.customer.sales.domain.PaymentSource;
import com.fooddelivery.customer.sales.domain.SalePosting;
import com.fooddelivery.customer.sales.domain.SalesLedger;
import com.fooddelivery.customer.sales.domain.SalesLedgerUnavailableException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class FoodSalesJournalServiceTest {

  private static final Instant NOW = Instant.parse("2026-11-09T20:00:00Z");
  private static final String EVENT = "food-order-delivered:o1";

  private final InMemoryFoodSaleStore store = new InMemoryFoodSaleStore();
  private final Map<String, OrderSaleFacts> orders = new HashMap<>();
  private final SalesLedger ledger = mock(SalesLedger.class);
  private Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

  static FoodSalesJournalProperties properties(boolean enabled, int maxAttempts) {
    return new FoodSalesJournalProperties(
        enabled,
        "http://franchise",
        "token",
        "default",
        "FOOD_DELIVER_APP",
        "INR",
        ZoneId.of("Asia/Kolkata"),
        10,
        30000,
        Duration.ofMinutes(1),
        Duration.ofHours(6),
        maxAttempts,
        Duration.ofMinutes(2),
        Duration.ofSeconds(10));
  }

  private FoodSalesJournalService service(boolean enabled, int maxAttempts) {
    return new FoodSalesJournalService(
        store,
        id -> Optional.ofNullable(orders.get(id)),
        ledger,
        properties(enabled, maxAttempts),
        clock);
  }

  private FoodSalesJournalService service() {
    return service(true, 50);
  }

  private static OrderSaleFacts delivered(String orderId, PaymentSource source, String provider) {
    return new OrderSaleFacts(
        orderId,
        OrderSaleFacts.State.DELIVERED,
        source,
        new BigDecimal("251.5"),
        "cust-1",
        provider,
        "HYDERABAD",
        Instant.parse("2026-11-09T19:00:00Z"));
  }

  private void booked() {
    when(ledger.post(any()))
        .thenReturn(new SalesLedger.Result(SalesLedger.Outcome.BOOKED, "SALE_BOOKED"));
  }

  @Test
  void flagOffRecordsNothingAndSendsNothing() {
    FoodSalesJournalService off = service(false, 50);
    orders.put("o1", delivered("o1", PaymentSource.GATEWAY, "owner-1"));
    off.recordDelivery("o1");
    store.recordIfAbsent(EVENT, "o1", NOW); // even a row left from an earlier "on" period
    assertThat(off.postDue()).isZero();
    assertThat(off.enabled()).isFalse();
    assertThat(store.get(EVENT).status()).isEqualTo(FoodSaleStatus.PENDING);
    verifyNoInteractions(ledger);
  }

  @Test
  void recordsOnceUnderTheStableEventId() {
    FoodSalesJournalService journal = service();
    journal.recordDelivery("o1");
    journal.recordDelivery("o1");
    journal.recordDelivery(null);
    assertThat(store.rows).containsOnlyKeys(EVENT);
    assertThat(store.get(EVENT).orderId()).isEqualTo("o1");
  }

  @Test
  void postsAGatewaySaleWithTheFullContract() {
    booked();
    orders.put("o1", delivered("o1", PaymentSource.GATEWAY, "owner-1"));
    FoodSalesJournalService journal = service();
    journal.recordDelivery("o1");

    assertThat(journal.postDue()).isEqualTo(1);

    ArgumentCaptor<SalePosting> sent = ArgumentCaptor.forClass(SalePosting.class);
    verify(ledger).post(sent.capture());
    SalePosting p = sent.getValue();
    assertThat(p.tenantId()).isEqualTo("default");
    assertThat(p.eventId()).isEqualTo(EVENT);
    assertThat(p.eventType()).isEqualTo(FoodSalesConstants.EVENT_TYPE);
    assertThat(p.vertical()).isEqualTo("FOOD_DELIVER_APP");
    assertThat(p.currency()).isEqualTo("INR");
    assertThat(p.gross()).isEqualByComparingTo("251.50");
    assertThat(p.gross().scale()).isEqualTo(2);
    // 19:00 UTC is 00:30 the next day in India
    assertThat(p.occurredOn()).isEqualTo(LocalDate.of(2026, 11, 10));
    assertThat(p.providerUserId()).isEqualTo("owner-1");
    assertThat(p.cityCode()).isEqualTo("HYDERABAD");
    assertThat(p.customerUserId()).isEqualTo("cust-1");
    assertThat(p.paymentSource()).isEqualTo(PaymentSource.GATEWAY);
    assertThat(p.payerUserId()).isNull();
    assertThat(store.get(EVENT).status()).isEqualTo(FoodSaleStatus.BOOKED);
    assertThat(store.get(EVENT).lastOutcome()).isEqualTo("SALE_BOOKED");
  }

  @Test
  void aBookedSaleIsNeverSentAgain() {
    booked();
    orders.put("o1", delivered("o1", PaymentSource.GATEWAY, "owner-1"));
    FoodSalesJournalService journal = service();
    journal.recordDelivery("o1");
    journal.postDue();
    journal.recordDelivery("o1"); // a repeated DELIVERED transition
    assertThat(journal.postDue()).isZero();
    verify(ledger, times(1)).post(any());
  }

  @Test
  void walletSaleNamesThePayer() {
    orders.put("o1", delivered("o1", PaymentSource.WALLET, "owner-1"));
    SalePosting p =
        service()
            .postingOf(
                new com.fooddelivery.customer.sales.domain.FoodSale(
                    EVENT, "o1", FoodSaleStatus.PENDING, 0, NOW, null),
                orders.get("o1"));
    assertThat(p.payerUserId()).isEqualTo("cust-1");
  }

  @Test
  void missingDeliveryTimeUsesTheClock() {
    OrderSaleFacts facts =
        new OrderSaleFacts(
            "o1",
            OrderSaleFacts.State.DELIVERED,
            PaymentSource.GATEWAY,
            BigDecimal.TEN,
            "c",
            null,
            null,
            null);
    SalePosting p =
        service()
            .postingOf(
                new com.fooddelivery.customer.sales.domain.FoodSale(
                    EVENT, "o1", FoodSaleStatus.PENDING, 0, NOW, null),
                facts);
    assertThat(p.occurredOn()).isEqualTo(LocalDate.of(2026, 11, 10));
  }

  @Test
  void onlySaleBookedCountsAsBooked() {
    when(ledger.post(any()))
        .thenReturn(
            new SalesLedger.Result(SalesLedger.Outcome.NOT_BOOKED, "SALES_JOURNAL_DISABLED"));
    orders.put("o1", delivered("o1", PaymentSource.GATEWAY, "owner-1"));
    FoodSalesJournalService journal = service();
    journal.recordDelivery("o1");

    assertThat(journal.postDue()).isZero();

    var row = store.get(EVENT);
    assertThat(row.status()).isEqualTo(FoodSaleStatus.PENDING);
    assertThat(row.attempts()).isEqualTo(1);
    assertThat(row.nextAttemptAt()).isEqualTo(NOW.plus(Duration.ofMinutes(1)));
    assertThat(row.lastOutcome()).isEqualTo("NOT_BOOKED:SALES_JOURNAL_DISABLED");
  }

  @Test
  void refusedSaleBacksOffExponentiallyAndIsBookedLater() {
    when(ledger.post(any()))
        .thenReturn(new SalesLedger.Result(SalesLedger.Outcome.REFUSED, "HTTP_404"))
        .thenReturn(new SalesLedger.Result(SalesLedger.Outcome.REFUSED, "HTTP_404"))
        .thenReturn(new SalesLedger.Result(SalesLedger.Outcome.BOOKED, "SALE_BOOKED"));
    orders.put("o1", delivered("o1", PaymentSource.GATEWAY, "owner-1"));
    service().recordDelivery("o1");

    service().postDue();
    assertThat(store.get(EVENT).nextAttemptAt()).isEqualTo(NOW.plus(Duration.ofMinutes(1)));
    assertThat(service().postDue()).isZero(); // not due yet
    clock = Clock.fixed(NOW.plus(Duration.ofMinutes(1)), ZoneOffset.UTC);
    service().postDue();
    assertThat(store.get(EVENT).attempts()).isEqualTo(2);
    assertThat(store.get(EVENT).nextAttemptAt())
        .isEqualTo(NOW.plus(Duration.ofMinutes(1)).plus(Duration.ofMinutes(2)));
    clock = Clock.fixed(NOW.plus(Duration.ofMinutes(3)), ZoneOffset.UTC);
    assertThat(service().postDue()).isEqualTo(1);
    assertThat(store.get(EVENT).status()).isEqualTo(FoodSaleStatus.BOOKED);
    verify(ledger, times(3)).post(any());
  }

  @Test
  void outageEndsTheRunAndBacksOffOnlyTheSaleThatMetIt() {
    when(ledger.post(any())).thenThrow(new SalesLedgerUnavailableException("down", null));
    orders.put("o1", delivered("o1", PaymentSource.GATEWAY, "owner-1"));
    orders.put("o2", delivered("o2", PaymentSource.GATEWAY, "owner-1"));
    FoodSalesJournalService journal = service();
    journal.recordDelivery("o1");
    journal.recordDelivery("o2");

    assertThat(journal.postDue()).isZero();

    verify(ledger, times(1)).post(any());
    assertThat(store.get(EVENT).lastOutcome()).isEqualTo(FoodSalesConstants.LEDGER_UNAVAILABLE);
    assertThat(store.get(EVENT).attempts()).isEqualTo(1);
    assertThat(store.get("food-order-delivered:o2").attempts()).isZero();
  }

  @Test
  void anUnexpectedErrorBacksOffAndTheRunGoesOn() {
    when(ledger.post(any()))
        .thenThrow(new IllegalStateException("boom"))
        .thenReturn(new SalesLedger.Result(SalesLedger.Outcome.BOOKED, "SALE_BOOKED"));
    orders.put("o1", delivered("o1", PaymentSource.GATEWAY, "owner-1"));
    orders.put("o2", delivered("o2", PaymentSource.GATEWAY, "owner-1"));
    FoodSalesJournalService journal = service();
    journal.recordDelivery("o1");
    journal.recordDelivery("o2");

    assertThat(journal.postDue()).isEqualTo(1);
    assertThat(store.get(EVENT).lastOutcome()).isEqualTo("IllegalStateException");
    assertThat(store.get("food-order-delivered:o2").status()).isEqualTo(FoodSaleStatus.BOOKED);
  }

  @Test
  void waitsWhileTheOrderIsNotDeliveredYet() {
    orders.put(
        "o1",
        new OrderSaleFacts(
            "o1",
            OrderSaleFacts.State.NOT_DELIVERED,
            PaymentSource.GATEWAY,
            BigDecimal.TEN,
            "c",
            "p",
            "X",
            NOW));
    FoodSalesJournalService journal = service();
    journal.recordDelivery("o1");
    journal.postDue();
    assertThat(store.get(EVENT).lastOutcome()).isEqualTo(FoodSalesConstants.WAITING_DELIVERY);
    verify(ledger, never()).post(any());
  }

  @Test
  void waitsUntilPaymentIsConfirmedOrCashCollected() {
    orders.put("o1", delivered("o1", null, "owner-1"));
    FoodSalesJournalService journal = service();
    journal.recordDelivery("o1");
    journal.postDue();
    assertThat(store.get(EVENT).lastOutcome()).isEqualTo(FoodSalesConstants.WAITING_PAYMENT);
    verify(ledger, never()).post(any());
  }

  @Test
  void cashSaleWaitsForTheRestaurantOwnerThenPosts() {
    orders.put("o1", delivered("o1", PaymentSource.CASH, null));
    FoodSalesJournalService journal = service();
    journal.recordDelivery("o1");
    journal.postDue();
    assertThat(store.get(EVENT).lastOutcome()).isEqualTo(FoodSalesConstants.WAITING_PROVIDER);
    verify(ledger, never()).post(any());

    booked();
    orders.put("o1", delivered("o1", PaymentSource.CASH, "owner-1"));
    clock = Clock.fixed(NOW.plus(Duration.ofHours(1)), ZoneOffset.UTC);
    assertThat(service().postDue()).isEqualTo(1);
    ArgumentCaptor<SalePosting> sent = ArgumentCaptor.forClass(SalePosting.class);
    verify(ledger).post(sent.capture());
    assertThat(sent.getValue().paymentSource()).isEqualTo(PaymentSource.CASH);
    assertThat(sent.getValue().providerUserId()).isEqualTo("owner-1");
  }

  @Test
  void cancelledOrMissingOrderClosesTheSaleWithoutSending() {
    orders.put(
        "o1",
        new OrderSaleFacts(
            "o1", OrderSaleFacts.State.CANCELLED, null, BigDecimal.TEN, "c", null, null, NOW));
    FoodSalesJournalService journal = service();
    journal.recordDelivery("o1");
    journal.recordDelivery("gone");
    journal.postDue();
    assertThat(store.get(EVENT).status()).isEqualTo(FoodSaleStatus.CANCELLED);
    assertThat(store.get("food-order-delivered:gone").status()).isEqualTo(FoodSaleStatus.CANCELLED);
    verifyNoInteractions(ledger);
  }

  @Test
  void parksASaleAfterTheLastAttempt() {
    when(ledger.post(any()))
        .thenReturn(new SalesLedger.Result(SalesLedger.Outcome.REFUSED, "HTTP_400"));
    orders.put("o1", delivered("o1", PaymentSource.GATEWAY, "owner-1"));
    FoodSalesJournalService journal = service(true, 2);
    journal.recordDelivery("o1");
    journal.postDue();
    assertThat(store.get(EVENT).status()).isEqualTo(FoodSaleStatus.PENDING);
    clock = Clock.fixed(NOW.plus(Duration.ofHours(1)), ZoneOffset.UTC);
    service(true, 2).postDue();
    assertThat(store.get(EVENT).status()).isEqualTo(FoodSaleStatus.PARKED);
    assertThat(store.get(EVENT).attempts()).isEqualTo(2);
    clock = Clock.fixed(NOW.plus(Duration.ofDays(10)), ZoneOffset.UTC);
    service(true, 2).postDue();
    verify(ledger, times(2)).post(any());
  }

  @Test
  void aBackoffThatCannotBeStoredDoesNotFailTheRun() {
    InMemoryFoodSaleStore failing =
        new InMemoryFoodSaleStore() {
          @Override
          public void defer(String eventId, int attempts, Instant next, String outcome) {
            throw new IllegalStateException("mongo down");
          }
        };
    failing.recordIfAbsent(EVENT, "o1", NOW);
    orders.put("o1", delivered("o1", null, null));
    FoodSalesJournalService journal =
        new FoodSalesJournalService(
            failing,
            id -> Optional.ofNullable(orders.get(id)),
            ledger,
            properties(true, 50),
            clock);
    assertThat(journal.postDue()).isZero();
    // the lease keeps it hidden until it expires, then it is due again
    assertThat(failing.get(EVENT).nextAttemptAt()).isEqualTo(NOW.plus(Duration.ofMinutes(2)));
  }
}
