package com.fooddelivery.customer.sales.adapter.out;

import com.fooddelivery.customer.delivery.model.DeliveryAssignment;
import com.fooddelivery.customer.delivery.repository.DeliveryAssignmentRepository;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.order.repository.OrderRepository;
import com.fooddelivery.customer.restaurant.model.Restaurant;
import com.fooddelivery.customer.restaurant.repository.RestaurantRepository;
import com.fooddelivery.customer.sales.domain.OrderSaleFacts;
import com.fooddelivery.customer.sales.domain.PaymentSource;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Reads an order's sale facts from this product's own collections: the order, its restaurant (owner
 * and city) and its delivery assignment (cash collected, delivery time).
 */
@Component
public class MongoOrderSaleFacts implements OrderSaleFacts.Source {

  /** Orders whose sale must never be posted. */
  private static final Set<Order.OrderStatus> CANCELLED =
      EnumSet.of(
          Order.OrderStatus.CANCELLED,
          Order.OrderStatus.REFUND_PENDING,
          Order.OrderStatus.REFUNDED);

  private final OrderRepository orders;
  private final RestaurantRepository restaurants;
  private final DeliveryAssignmentRepository assignments;

  public MongoOrderSaleFacts(
      OrderRepository orders,
      RestaurantRepository restaurants,
      DeliveryAssignmentRepository assignments) {
    this.orders = orders;
    this.restaurants = restaurants;
    this.assignments = assignments;
  }

  @Override
  public Optional<OrderSaleFacts> of(String orderId) {
    return orders.findById(orderId).map(this::factsOf);
  }

  private OrderSaleFacts factsOf(Order order) {
    Optional<DeliveryAssignment> assignment = assignments.findFirstByOrderId(order.getOrderId());
    Restaurant restaurant =
        order.getRestaurantId() == null
            ? null
            : restaurants.findById(order.getRestaurantId()).orElse(null);
    Instant deliveredAt =
        assignment.map(DeliveryAssignment::getDeliveredAt).orElse(order.getUpdatedAt());
    return new OrderSaleFacts(
        order.getOrderId(),
        stateOf(order),
        sourceOf(order, assignment.orElse(null)),
        order.getTotalAmount(),
        order.getCustomerId(),
        restaurant == null ? null : blankToNull(restaurant.getOwnerUserId()),
        restaurant == null ? null : CityCodes.of(restaurant.getCityCode(), restaurant.getCity()),
        deliveredAt);
  }

  private static OrderSaleFacts.State stateOf(Order order) {
    if (order.getOrderStatus() == Order.OrderStatus.DELIVERED) {
      return OrderSaleFacts.State.DELIVERED;
    }
    return CANCELLED.contains(order.getOrderStatus())
            || order.getPaymentStatus() == Order.PaymentStatus.REFUNDED
        ? OrderSaleFacts.State.CANCELLED
        : OrderSaleFacts.State.NOT_DELIVERED;
  }

  /**
   * Paid through the gateway when the order's payment succeeded; paid in cash when the driver
   * confirmed collecting it; otherwise not confirmed yet (null).
   */
  static PaymentSource sourceOf(Order order, DeliveryAssignment assignment) {
    if (order.getPaymentStatus() == Order.PaymentStatus.SUCCESS) {
      return PaymentSource.GATEWAY;
    }
    if (assignment != null && assignment.isCashCollected()) {
      return PaymentSource.CASH;
    }
    return null;
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
