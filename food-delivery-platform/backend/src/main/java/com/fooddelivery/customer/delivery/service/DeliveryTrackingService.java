package com.fooddelivery.customer.delivery.service;

import com.fooddelivery.customer.delivery.model.DeliveryTracking;
import com.fooddelivery.customer.delivery.repository.DeliveryTrackingRepository;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.order.service.OrderService;
import com.fooddelivery.customer.order.service.OrderStatusPublisher;
import com.fooddelivery.customer.sales.application.FoodSalesJournalService;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class DeliveryTrackingService {
  private final DeliveryTrackingRepository tracking;
  private final OrderService orders;
  private final OrderStatusPublisher publisher;
  private final FoodSalesJournalService salesJournal;

  public DeliveryTrackingService(
      DeliveryTrackingRepository tracking,
      OrderService orders,
      OrderStatusPublisher publisher,
      FoodSalesJournalService salesJournal) {
    this.tracking = tracking;
    this.orders = orders;
    this.publisher = publisher;
    this.salesJournal = salesJournal;
  }

  public DeliveryTracking getForCustomer(String orderId) {
    orders.get(orderId);
    return tracking
        .findByOrderId(orderId)
        .orElseGet(
            () ->
                DeliveryTracking.builder()
                    .orderId(orderId)
                    .state(DeliveryTracking.DeliveryState.UNASSIGNED)
                    .build());
  }

  public DeliveryTracking assign(String orderId, Assignment request) {
    Order order = findOrder(orderId);
    DeliveryTracking value = tracking.findByOrderId(orderId).orElseGet(DeliveryTracking::new);
    value.setOrderId(orderId);
    value.setCustomerId(order.getCustomerId());
    value.setDeliveryPartnerId(request.partnerId());
    value.setDeliveryPartnerName(request.name());
    value.setDeliveryPartnerMobile(request.mobile());
    value.setState(DeliveryTracking.DeliveryState.ASSIGNED);
    value.setAssignedAt(Instant.now());
    return tracking.save(value);
  }

  public DeliveryTracking updateLocation(String orderId, LocationUpdate request) {
    DeliveryTracking value =
        tracking
            .findByOrderId(orderId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        "DELIVERY_NOT_ASSIGNED", "Delivery is not assigned", HttpStatus.CONFLICT));
    value.setLatitude(request.latitude());
    value.setLongitude(request.longitude());
    value.setState(request.state());
    DeliveryTracking saved = tracking.save(value);
    Order order = findOrder(orderId);
    Order.OrderStatus mapped = map(request.state());
    if (mapped != null) {
      if (mapped == Order.OrderStatus.DELIVERED) {
        // Outbox first: a crash after this leaves a sale that waits for delivery, never a lost one.
        salesJournal.recordDelivery(orderId);
      }
      order = orders.updateStatus(orderId, mapped);
      publisher.publish(order);
    }
    return saved;
  }

  private Order findOrder(String orderId) {
    return orders.findAny(orderId);
  }

  private Order.OrderStatus map(DeliveryTracking.DeliveryState state) {
    return switch (state) {
      case PICKED_UP -> Order.OrderStatus.PICKED_UP;
      case OUT_FOR_DELIVERY -> Order.OrderStatus.OUT_FOR_DELIVERY;
      case DELIVERED -> Order.OrderStatus.DELIVERED;
      default -> null;
    };
  }

  public record Assignment(String partnerId, String name, String mobile) {}

  public record LocationUpdate(
      double latitude, double longitude, DeliveryTracking.DeliveryState state) {}
}
