package com.fooddelivery.customer.sales.adapter.out;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fooddelivery.customer.delivery.model.DeliveryAssignment;
import com.fooddelivery.customer.delivery.repository.DeliveryAssignmentRepository;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.order.repository.OrderRepository;
import com.fooddelivery.customer.restaurant.model.Restaurant;
import com.fooddelivery.customer.restaurant.repository.RestaurantRepository;
import com.fooddelivery.customer.sales.domain.OrderSaleFacts;
import com.fooddelivery.customer.sales.domain.PaymentSource;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class MongoOrderSaleFactsTest {

  private static final Instant DELIVERED_AT = Instant.parse("2026-11-09T19:00:00Z");
  private static final Instant UPDATED_AT = Instant.parse("2026-11-09T19:05:00Z");

  private final OrderRepository orders = mock(OrderRepository.class);
  private final RestaurantRepository restaurants = mock(RestaurantRepository.class);
  private final DeliveryAssignmentRepository assignments = mock(DeliveryAssignmentRepository.class);
  private final MongoOrderSaleFacts facts =
      new MongoOrderSaleFacts(orders, restaurants, assignments);

  private Order order(Order.OrderStatus status, Order.PaymentStatus payment) {
    Order o =
        Order.builder()
            .orderId("o1")
            .customerId("c1")
            .restaurantId("r1")
            .orderStatus(status)
            .paymentStatus(payment)
            .totalAmount(new BigDecimal("251.50"))
            .updatedAt(UPDATED_AT)
            .build();
    when(orders.findById("o1")).thenReturn(Optional.of(o));
    return o;
  }

  @Test
  void prepaidDeliveredOrderIsAGatewaySaleWithOwnerAndCity() {
    order(Order.OrderStatus.DELIVERED, Order.PaymentStatus.SUCCESS);
    when(restaurants.findById("r1"))
        .thenReturn(
            Optional.of(Restaurant.builder().ownerUserId(" owner-1 ").city("New Delhi").build()));
    when(assignments.findFirstByOrderId("o1"))
        .thenReturn(Optional.of(DeliveryAssignment.builder().deliveredAt(DELIVERED_AT).build()));

    OrderSaleFacts f = facts.of("o1").orElseThrow();

    assertThat(f.state()).isEqualTo(OrderSaleFacts.State.DELIVERED);
    assertThat(f.paymentSource()).isEqualTo(PaymentSource.GATEWAY);
    assertThat(f.total()).isEqualByComparingTo("251.50");
    assertThat(f.customerUserId()).isEqualTo("c1");
    assertThat(f.providerUserId()).isEqualTo("owner-1");
    assertThat(f.cityCode()).isEqualTo("NEW_DELHI");
    assertThat(f.deliveredAt()).isEqualTo(DELIVERED_AT);
  }

  @Test
  void codOrderIsCashOnlyOnceTheDriverCollectedIt() {
    order(Order.OrderStatus.DELIVERED, Order.PaymentStatus.PENDING);
    when(restaurants.findById("r1"))
        .thenReturn(Optional.of(Restaurant.builder().cityCode("HYD").city("Hyderabad").build()));
    when(assignments.findFirstByOrderId("o1"))
        .thenReturn(Optional.of(DeliveryAssignment.builder().cashCollected(false).build()));
    assertThat(facts.of("o1").orElseThrow().paymentSource()).isNull();

    when(assignments.findFirstByOrderId("o1"))
        .thenReturn(Optional.of(DeliveryAssignment.builder().cashCollected(true).build()));
    OrderSaleFacts f = facts.of("o1").orElseThrow();
    assertThat(f.paymentSource()).isEqualTo(PaymentSource.CASH);
    assertThat(f.cityCode()).isEqualTo("HYD");
    assertThat(f.providerUserId()).isNull();
  }

  @Test
  void noAssignmentOrRestaurantFallsBackToTheOrder() {
    order(Order.OrderStatus.DELIVERED, Order.PaymentStatus.PENDING);
    when(restaurants.findById("r1")).thenReturn(Optional.empty());
    when(assignments.findFirstByOrderId("o1")).thenReturn(Optional.empty());
    OrderSaleFacts f = facts.of("o1").orElseThrow();
    assertThat(f.paymentSource()).isNull();
    assertThat(f.providerUserId()).isNull();
    assertThat(f.cityCode()).isNull();
    assertThat(f.deliveredAt()).isEqualTo(UPDATED_AT);
  }

  @ParameterizedTest
  @EnumSource(
      value = Order.OrderStatus.class,
      names = {"CANCELLED", "REFUND_PENDING", "REFUNDED"})
  void cancelledOrRefundedOrdersAreCancelled(Order.OrderStatus status) {
    order(status, Order.PaymentStatus.SUCCESS);
    when(assignments.findFirstByOrderId("o1")).thenReturn(Optional.empty());
    assertThat(facts.of("o1").orElseThrow().state()).isEqualTo(OrderSaleFacts.State.CANCELLED);
  }

  @Test
  void refundedPaymentIsCancelledAndOnTheWayIsNotDelivered() {
    order(Order.OrderStatus.OUT_FOR_DELIVERY, Order.PaymentStatus.REFUNDED);
    when(assignments.findFirstByOrderId("o1")).thenReturn(Optional.empty());
    assertThat(facts.of("o1").orElseThrow().state()).isEqualTo(OrderSaleFacts.State.CANCELLED);

    order(Order.OrderStatus.OUT_FOR_DELIVERY, Order.PaymentStatus.SUCCESS);
    assertThat(facts.of("o1").orElseThrow().state()).isEqualTo(OrderSaleFacts.State.NOT_DELIVERED);
  }

  @Test
  void unknownOrderIsEmpty() {
    when(orders.findById("x")).thenReturn(Optional.empty());
    assertThat(facts.of("x")).isEmpty();
  }
}
